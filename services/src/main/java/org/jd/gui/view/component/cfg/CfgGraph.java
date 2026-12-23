/*
 * © 2008, 2019 Emmanuel Dupuy
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.cfg;

import org.apache.bcel.classfile.Method;
import org.jd.core.v1.service.converter.classfiletojavasyntax.model.cfg.BasicBlock;
import org.jd.core.v1.service.converter.classfiletojavasyntax.model.cfg.BasicBlock.ExceptionHandler;
import org.jd.core.v1.service.converter.classfiletojavasyntax.model.cfg.BasicBlock.SwitchCase;
import org.jd.core.v1.service.converter.classfiletojavasyntax.model.cfg.ControlFlowGraph;
import org.jd.core.v1.service.converter.classfiletojavasyntax.util.ByteCodeWriter;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.jd.core.v1.service.converter.classfiletojavasyntax.model.cfg.BasicBlock.*;

/** The boxes and arrows which show a control flow graph. A loop is a box which contains the boxes of its body. */
final class CfgGraph {

    enum Style { DEFAULT, REDUCED, SYNTHETIC, TO_REDUCE, START, END }

    static final class Node {
        final String title;
        final Style style;
        final Node parent;
        final List<String> lines = new ArrayList<>();
        final List<Node> children = new ArrayList<>();
        /** Where the box is drawn. The bounds of a box with children follow from theirs. */
        final Rectangle bounds = new Rectangle();

        private Node(String title, Style style, Node parent) {
            this.title = title;
            this.style = style;
            this.parent = parent;
        }
    }

    /** An arrow; a catch arrow also tells which exceptions it catches. */
    record Edge(Node from, Node to, String label, List<String> caught) {

        Edge(Node from, Node to, String label) {
            this(from, to, label, List.of());
        }
    }

    /** A block and the loop which holds it, null outside of loops. */
    private record Placed(BasicBlock basicBlock, Node loop) {
    }

    /** The boxes which are inside no other box. */
    final List<Node> roots = new ArrayList<>();
    final List<Edge> edges = new ArrayList<>();

    private final Map<Integer, Node> nodesByIndex = new HashMap<>();
    private final Map<String, Node> markers = new HashMap<>();
    private final List<Placed> blocks = new ArrayList<>();

    private CfgGraph() {
    }

    static CfgGraph of(ControlFlowGraph cfg) {
        CfgGraph graph = new CfgGraph();
        if (cfg.getBasicBlocks() != null) {
            Set<BasicBlock> set = newBlockSet();
            search(set, cfg.getStart());
            set.forEach(basicBlock -> graph.addNode(cfg.getMethod(), basicBlock, null));
            // the arrows are added once all the boxes exist
            graph.blocks.forEach(entry -> graph.addEdges(entry.basicBlock(), entry.loop()));
        }
        return graph;
    }

    private static Set<BasicBlock> newBlockSet() {
        return new TreeSet<>(Comparator.comparingInt(BasicBlock::getIndex));
    }

    private static void search(Set<BasicBlock> set, BasicBlock basicBlock) {
        if (basicBlock == null || !set.add(basicBlock)) {
            return;
        }
        switch (basicBlock.getType()) {
            case TYPE_START, TYPE_STATEMENTS, TYPE_LOOP, TYPE_GOTO, TYPE_GOTO_IN_TERNARY_OPERATOR -> search(set, basicBlock.getNext());
            case TYPE_CONDITIONAL_BRANCH, TYPE_JSR -> {
                search(set, basicBlock.getNext());
                search(set, basicBlock.getBranch());
            }
            case TYPE_SWITCH, TYPE_SWITCH_DECLARATION -> {
                if (basicBlock.getType() == TYPE_SWITCH) {
                    search(set, basicBlock.getNext());
                }
                basicBlock.getSwitchCases().forEach(switchCase -> search(set, switchCase.getBasicBlock()));
            }
            case TYPE_TRY, TYPE_TRY_JSR, TYPE_TRY_ECLIPSE, TYPE_TRY_DECLARATION -> {
                if (basicBlock.getType() != TYPE_TRY_DECLARATION) {
                    search(set, basicBlock.getSub1());
                }
                search(set, basicBlock.getNext());
                basicBlock.getExceptionHandlers().forEach(handler -> search(set, handler.getBasicBlock()));
            }
            case TYPE_IF -> {
                search(set, basicBlock.getCondition());
                search(set, basicBlock.getNext());
                search(set, basicBlock.getSub1());
            }
            case TYPE_IF_ELSE, TYPE_TERNARY_OPERATOR, TYPE_CONDITION_TERNARY_OPERATOR -> {
                if (basicBlock.getType() != TYPE_CONDITION_TERNARY_OPERATOR) {
                    search(set, basicBlock.getNext());
                }
                search(set, basicBlock.getCondition());
                search(set, basicBlock.getSub1());
                search(set, basicBlock.getSub2());
            }
            case TYPE_CONDITION, TYPE_CONDITION_OR, TYPE_CONDITION_AND -> {
                search(set, basicBlock.getSub1());
                search(set, basicBlock.getSub2());
            }
            default -> {
                // no successor
            }
        }
    }

    private Node newNode(String title, Style style, Node parent) {
        Node node = new Node(title, style, parent);
        (parent == null ? roots : parent.children).add(node);
        return node;
    }

    private static Style styleOf(int type) {
        return switch (type) {
            case TYPE_JSR, TYPE_CONDITIONAL_BRANCH, TYPE_LOOP -> Style.DEFAULT;
            case TYPE_TRY_DECLARATION, TYPE_GOTO, TYPE_SWITCH_DECLARATION -> Style.TO_REDUCE;
            case TYPE_JUMP -> Style.SYNTHETIC;
            default -> Style.REDUCED;
        };
    }

    private void addNode(Method method, BasicBlock basicBlock, Node parent) {
        int type = basicBlock.getType();
        // the start is drawn as a marker, the ends of the graph and of a loop by the arrows which reach them
        if (basicBlock.getIndex() < 0 || basicBlock.matchType(TYPE_DELETED | TYPE_END) || nodesByIndex.containsKey(basicBlock.getIndex())) {
            return;
        }
        blocks.add(new Placed(basicBlock, parent));
        if (type == TYPE_START) {
            return;
        }
        Node node = newNode(basicBlock.getTypeName() + " : " + basicBlock.getIndex(), styleOf(type), parent);
        nodesByIndex.put(basicBlock.getIndex(), node);
        describe(node, method, basicBlock);

        if (type == TYPE_LOOP) {
            Node start = marker(Style.START, node);
            Set<BasicBlock> body = newBlockSet();
            search(body, basicBlock.getSub1());
            body.remove(basicBlock);
            body.forEach(member -> addNode(method, member, node));
            Node first = resolve(basicBlock.getSub1(), node);
            if (first != null) {
                edges.add(new Edge(start, first, ""));
            }
        }
    }

    private void describe(Node node, Method method, BasicBlock basicBlock) {
        List<String> lines = node.lines;
        if (basicBlock.getType() == TYPE_JUMP) {
            lines.add("offset = " + basicBlock.getFromOffset());
            lines.add("targetOffset = " + basicBlock.getToOffset());
            return;
        }
        lines.add("fromOffset = " + basicBlock.getFromOffset());
        lines.add("toOffset = " + basicBlock.getToOffset());
        if (basicBlock.getType() != TYPE_LOOP) {
            if (basicBlock.getFirstLineNumber() > 0) {
                lines.add("firstLineNumber = " + basicBlock.getFirstLineNumber());
            }
            if (basicBlock.getLastLineNumber() > 0) {
                lines.add("lastLineNumber = " + basicBlock.getLastLineNumber());
            }
        }
        if (basicBlock.matchType(TYPE_STATEMENTS | TYPE_IF | TYPE_IF_ELSE | TYPE_TERNARY_OPERATOR | TYPE_TRY | TYPE_TRY_JSR
                | TYPE_TRY_ECLIPSE | TYPE_JSR | TYPE_LOOP) && basicBlock.getNext() == END) {
            lines.add("next = \u25c9");
        }
        if (basicBlock.getType() == TYPE_JSR && basicBlock.getBranch() == END) {
            lines.add("branch = \u25c9");
        }
        if (!basicBlock.getPredecessors().isEmpty()) {
            lines.add("predecessors = " + basicBlock.getPredecessors().stream()
                    .map(predecessor -> Integer.toString(predecessor.getIndex()))
                    .collect(Collectors.joining(", ", "[", "]")));
        }
        if (basicBlock.matchType(TYPE_CONDITION | TYPE_CONDITION_TERNARY_OPERATOR)) {
            lines.add("inverseCondition = " + basicBlock.mustInverseCondition());
        }
        if (method != null && basicBlock.matchType(GROUP_CODE) && basicBlock.getFromOffset() < basicBlock.getToOffset()) {
            lines.add("code =");
            new ByteCodeWriter().write("  ", method, basicBlock.getFromOffset(), basicBlock.getToOffset()).lines().forEach(lines::add);
        }
    }

    /** The start or end marker of a loop, or of the whole graph. */
    private Node marker(Style style, Node parent) {
        String key = style + ":" + System.identityHashCode(parent);
        return markers.computeIfAbsent(key, k -> newNode("", style, parent));
    }

    /** The box of a block, or the end marker. */
    private Node resolve(BasicBlock basicBlock, Node parent) {
        if (basicBlock == END || basicBlock == LOOP_END) {
            return marker(Style.END, parent);
        }
        return basicBlock == null ? null : nodesByIndex.get(basicBlock.getIndex());
    }

    private void addEdges(BasicBlock basicBlock, Node parent) {
        if (basicBlock.getType() == TYPE_START) {
            Node first = resolve(basicBlock.getNext(), parent);
            if (first != null) {
                edges.add(new Edge(marker(Style.START, parent), first, ""));
            }
            return;
        }
        Node from = nodesByIndex.get(basicBlock.getIndex());

        switch (basicBlock.getType()) {
            case TYPE_STATEMENTS, TYPE_GOTO, TYPE_GOTO_IN_TERNARY_OPERATOR, TYPE_LOOP -> addEdge(from, basicBlock.getNext(), "next");
            case TYPE_CONDITION, TYPE_CONDITIONAL_BRANCH -> addBranchEdges(from, basicBlock);
            case TYPE_SWITCH, TYPE_SWITCH_DECLARATION -> addSwitchEdges(from, basicBlock);
            case TYPE_TRY, TYPE_TRY_JSR, TYPE_TRY_ECLIPSE, TYPE_TRY_DECLARATION -> addTryEdges(from, basicBlock);
            case TYPE_JSR -> {
                addEdge(from, basicBlock.getNext(), "next");
                addEdge(from, basicBlock.getBranch(), "jsr");
            }
            case TYPE_IF, TYPE_IF_ELSE, TYPE_TERNARY_OPERATOR -> addIfEdges(from, basicBlock);
            case TYPE_CONDITION_TERNARY_OPERATOR, TYPE_CONDITION_OR, TYPE_CONDITION_AND -> addOperandEdges(from, basicBlock);
            default -> {
                // no successor
            }
        }
    }

    private void addBranchEdges(Node from, BasicBlock basicBlock) {
        if (basicBlock.getType() == TYPE_CONDITION) {
            addEdge(from, basicBlock.getSub1(), "sub1");
            addEdge(from, basicBlock.getSub2(), "sub2");
        }
        addEdge(from, basicBlock.getNext(), "next");
        addEdge(from, basicBlock.getBranch(), "branch");
    }

    private void addSwitchEdges(Node from, BasicBlock basicBlock) {
        if (basicBlock.getType() == TYPE_SWITCH) {
            addEdge(from, basicBlock.getNext(), "next");
        }
        for (SwitchCase switchCase : basicBlock.getSwitchCases()) {
            if (switchCase.getBasicBlock() != END && switchCase.getBasicBlock() != basicBlock.getNext()) {
                addEdge(from, switchCase.getBasicBlock(), switchCase.isDefaultCase() ? "default" : "case: " + switchCase.getValue());
            }
        }
    }

    private void addTryEdges(Node from, BasicBlock basicBlock) {
        if (basicBlock.getType() == TYPE_TRY_DECLARATION) {
            addEdge(from, basicBlock.getNext(), "try");
        } else {
            addEdge(from, basicBlock.getSub1(), "try");
            addEdge(from, basicBlock.getNext(), "next");
        }
        basicBlock.getExceptionHandlers().forEach(handler -> addHandlerEdge(from, handler));
    }

    private void addIfEdges(Node from, BasicBlock basicBlock) {
        if (basicBlock.getType() != TYPE_IF) {
            addEdge(from, basicBlock.getSub2(), "else");
        }
        addEdge(from, basicBlock.getCondition(), "condition");
        addEdge(from, basicBlock.getNext(), "next");
        addEdge(from, basicBlock.getSub1(), "then");
    }

    private void addOperandEdges(Node from, BasicBlock basicBlock) {
        if (basicBlock.getType() == TYPE_CONDITION_TERNARY_OPERATOR) {
            addEdge(from, basicBlock.getCondition(), "condition");
        }
        addEdge(from, basicBlock.getSub1(), "left");
        addEdge(from, basicBlock.getSub2(), "right");
    }

    private void addHandlerEdge(Node from, ExceptionHandler handler) {
        String label = "finally";
        List<String> caught = new ArrayList<>();
        if (handler.getInternalThrowableName() != null) {
            label = "catch";
            caught.add(handler.getInternalThrowableName());
            if (handler.getOtherInternalThrowableNames() != null) {
                caught.addAll(handler.getOtherInternalThrowableNames());
            }
            caught.replaceAll(name -> name.replace('/', '.'));
        }
        Node to = resolve(handler.getBasicBlock(), from.parent);
        if (to != null) {
            edges.add(new Edge(from, to, label, caught));
        }
    }

    /** An arrow to the end of the graph is not drawn: the box says it instead. */
    private void addEdge(Node from, BasicBlock to, String label) {
        if (to == null || to == END) {
            return;
        }
        Node target;
        if (to == SWITCH_BREAK || to == LOOP_START || to == LOOP_CONTINUE || to == LOOP_END || to == RETURN) {
            // these blocks are shared: each box which reaches one gets its own copy
            String key = to.getTypeName() + ":" + System.identityHashCode(from);
            target = markers.computeIfAbsent(key, k -> newNode(to.getTypeName(), Style.DEFAULT, from.parent));
        } else {
            target = nodesByIndex.computeIfAbsent(to.getIndex(), index -> newNode(to.getTypeName() + " : " + index, Style.DEFAULT, null));
        }
        edges.add(new Edge(from, target, label));
    }
}
