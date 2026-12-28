package org.jd.gui.util.parser.jdt.core.manipulation;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Set;

import org.eclipse.jdt.core.compiler.IProblem;
import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.Block;
import org.eclipse.jdt.core.dom.BodyDeclaration;
import org.eclipse.jdt.core.dom.CastExpression;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.EnumConstantDeclaration;
import org.eclipse.jdt.core.dom.Expression;
import org.eclipse.jdt.core.dom.NodeFinder;
import org.eclipse.jdt.core.dom.ParenthesizedExpression;
import org.eclipse.jdt.core.dom.PrefixExpression;
import org.eclipse.jdt.core.dom.Statement;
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
                Set<CastExpression> casts = unnecessaryCasts(cu);
                if (casts.isEmpty()) {
                    return document.get();
                }
                removeCasts(cu, casts).rewriteAST(document, null).apply(document);
            }
        } catch (MalformedTreeException | BadLocationException e) {
            assert ExceptionUtil.printStackTrace(e);
            return source;
        }
    }

    private static Set<CastExpression> unnecessaryCasts(CompilationUnit cu) {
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
        return casts;
    }

    private static ASTRewrite removeCasts(CompilationUnit cu, Set<CastExpression> casts) {
        ASTRewrite rewrite = ASTRewrite.create(cu.getAST());
        Set<ASTNode> rewrittenGroups = new LinkedHashSet<>();
        for (CastExpression cast : casts) {
            // Independently redundant casts in a single invocation can jointly
            // change overload resolution. Recheck that expression after one edit.
            if (rewrittenGroups.add(rewriteGroup(cast))) {
                rewrite.replace(cast, replacement(rewrite, cast.getExpression()), null);
            }
        }
        return rewrite;
    }

    // The operand of a cast binds at least as tightly as the cast, so it can take its place as it is.
    // A sign is the exception: without the cast, it could merge with the preceding operator (a-(int)-b).
    private static Expression replacement(ASTRewrite rewrite, Expression operand) {
        Expression moved = (Expression) rewrite.createMoveTarget(operand);
        if (operand instanceof PrefixExpression) {
            ParenthesizedExpression grouping = rewrite.getAST().newParenthesizedExpression();
            grouping.setExpression(moved);
            return grouping;
        }
        return moved;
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
}
