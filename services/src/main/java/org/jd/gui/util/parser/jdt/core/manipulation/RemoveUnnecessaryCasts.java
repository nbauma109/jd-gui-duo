package org.jd.gui.util.parser.jdt.core.manipulation;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Set;

import org.eclipse.jdt.core.compiler.IProblem;
import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.ArrayAccess;
import org.eclipse.jdt.core.dom.Block;
import org.eclipse.jdt.core.dom.BodyDeclaration;
import org.eclipse.jdt.core.dom.BooleanLiteral;
import org.eclipse.jdt.core.dom.CastExpression;
import org.eclipse.jdt.core.dom.CharacterLiteral;
import org.eclipse.jdt.core.dom.ClassInstanceCreation;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.EnumConstantDeclaration;
import org.eclipse.jdt.core.dom.Expression;
import org.eclipse.jdt.core.dom.FieldAccess;
import org.eclipse.jdt.core.dom.LambdaExpression;
import org.eclipse.jdt.core.dom.MethodInvocation;
import org.eclipse.jdt.core.dom.MethodReference;
import org.eclipse.jdt.core.dom.Name;
import org.eclipse.jdt.core.dom.NodeFinder;
import org.eclipse.jdt.core.dom.NullLiteral;
import org.eclipse.jdt.core.dom.NumberLiteral;
import org.eclipse.jdt.core.dom.ParenthesizedExpression;
import org.eclipse.jdt.core.dom.Statement;
import org.eclipse.jdt.core.dom.StringLiteral;
import org.eclipse.jdt.core.dom.SuperFieldAccess;
import org.eclipse.jdt.core.dom.SuperMethodInvocation;
import org.eclipse.jdt.core.dom.TextBlock;
import org.eclipse.jdt.core.dom.ThisExpression;
import org.eclipse.jdt.core.dom.TypeLiteral;
import org.eclipse.jdt.core.dom.rewrite.ASTRewrite;
import org.eclipse.jface.text.BadLocationException;
import org.eclipse.jface.text.Document;
import org.eclipse.text.edits.MalformedTreeException;
import org.jd.core.v1.service.converter.classfiletojavasyntax.util.ExceptionUtil;
import org.jd.gui.api.API;
import org.jd.gui.api.model.Container;
import org.jd.gui.util.parser.jdt.ASTParserFactory;

public final class RemoveUnnecessaryCasts {

    private final Container.Entry entry;
    private final API api;

    public RemoveUnnecessaryCasts(API api, Container.Entry entry) {
        this.api = api;
        this.entry = entry;
    }

    public String process(String source) {
        String unitName = entry.getPath();
        URI jarURI = entry.getContainer().getRoot().getParent().getUri();
        Document document = new Document(source);
        // Reparse after each batch so nested casts and binding-dependent diagnostics
        // are evaluated against the current source, not stale source positions.
        try {
            while (true) {
                ASTParser parser = ASTParserFactory.getInstanceWithBindings()
                        .newASTParser(api, document.get().toCharArray(), unitName, jarURI);
                CompilationUnit cu = (CompilationUnit) parser.createAST(null);
                Set<CastExpression> casts = new LinkedHashSet<>();
                for (IProblem problem : cu.getProblems()) {
                    if (problem.getID() != IProblem.UnnecessaryCast) {
                        continue;
                    }
                    ASTNode node = new NodeFinder(cu, problem.getSourceStart(),
                            problem.getSourceEnd() - problem.getSourceStart() + 1).getCoveringNode();
                    while (node instanceof ParenthesizedExpression parentheses) {
                        node = parentheses.getExpression();
                    }
                    if (node instanceof CastExpression cast) {
                        casts.add(cast);
                    }
                }
                if (casts.isEmpty()) {
                    return document.get();
                }
                ASTRewrite rewrite = ASTRewrite.create(cu.getAST());
                Set<ASTNode> rewrittenGroups = new LinkedHashSet<>();
                for (CastExpression cast : casts) {
                    // Independently redundant casts in a single invocation can jointly
                    // change overload resolution. Recheck that expression after one edit.
                    if (!rewrittenGroups.add(rewriteGroup(cast))) {
                        continue;
                    }
                    Expression operand = cast.getExpression();
                    Expression replacement = (Expression) rewrite.createMoveTarget(operand);
                    if (needsParentheses(operand)) {
                        ParenthesizedExpression grouping = cu.getAST().newParenthesizedExpression();
                        grouping.setExpression(replacement);
                        replacement = grouping;
                    }
                    rewrite.replace(cast, replacement, null);
                }
                String previous = document.get();
                rewrite.rewriteAST(document, null).apply(document);
                if (document.get().equals(previous)) {
                    return previous;
                }
            }
        } catch (MalformedTreeException | BadLocationException e) {
            assert ExceptionUtil.printStackTrace(e);
            return source;
        }
    }

    private static ASTNode rewriteGroup(CastExpression cast) {
        ASTNode group = cast;
        for (ASTNode parent = cast.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof EnumConstantDeclaration) {
                return parent; // Constructor arguments can affect overload resolution together.
            }
            if (parent instanceof BodyDeclaration) {
                break;
            }
            if (parent instanceof Expression || (parent instanceof Statement && !(parent instanceof Block))) {
                group = parent;
            }
        }
        return group;
    }

    // Only primary expressions are safe in every surrounding precedence context.
    // Keep grouping for operators; lambda and method reference operands retain
    // their target-typing context, as indicated by the compiler's diagnostic.
    private static boolean needsParentheses(Expression operand) {
        return !(operand instanceof Name || operand instanceof ParenthesizedExpression
                || operand instanceof MethodInvocation || operand instanceof SuperMethodInvocation
                || operand instanceof FieldAccess || operand instanceof SuperFieldAccess
                || operand instanceof ArrayAccess || operand instanceof ClassInstanceCreation
                || operand instanceof ThisExpression || operand instanceof TypeLiteral
                || operand instanceof BooleanLiteral || operand instanceof CharacterLiteral
                || operand instanceof NumberLiteral || operand instanceof StringLiteral
                || operand instanceof TextBlock || operand instanceof NullLiteral
                || operand instanceof LambdaExpression || operand instanceof MethodReference);
    }
}
