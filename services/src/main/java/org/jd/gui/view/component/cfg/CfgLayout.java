/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.cfg;

import org.jd.gui.view.component.cfg.CfgGraph.Edge;
import org.jd.gui.view.component.cfg.CfgGraph.Node;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The first positions of the boxes: in rows from top to bottom, following the arrows. The body of a loop is laid out
 * on its own, then the loop is placed as one box.
 */
final class CfgLayout {

    static final int HORIZONTAL_GAP = 60;
    static final int VERTICAL_GAP = 60;
    static final int GROUP_PADDING = 30;

    private final CfgGraph graph;
    /** The size of a box without children, and of the header of a box with children. */
    private final Function<Node, Dimension> sizes;

    CfgLayout(CfgGraph graph, Function<Node, Dimension> sizes) {
        this.graph = graph;
        this.sizes = sizes;
    }

    void apply() {
        layout(null, graph.roots, GROUP_PADDING, GROUP_PADDING);
    }

    static void translate(Node node, int dx, int dy) {
        node.bounds.translate(dx, dy);
        node.children.forEach(child -> translate(child, dx, dy));
    }

    /** The bounds of a box with children surround them, below its header. */
    static Rectangle surround(Node node, Dimension header) {
        Rectangle union = null;
        for (Node child : node.children) {
            union = union == null ? new Rectangle(child.bounds) : union.union(child.bounds);
        }
        if (union == null) {
            return new Rectangle(node.bounds.x, node.bounds.y, header.width, header.height);
        }
        union.grow(GROUP_PADDING, GROUP_PADDING);
        union.y -= header.height;
        union.height += header.height;
        union.width = Math.max(union.width, header.width);
        return union;
    }

    /** Places the boxes of one container from (x, y). */
    private void layout(Node container, List<Node> nodes, int x, int y) {
        // children first: the size of a loop follows from its body
        for (Node node : nodes) {
            Dimension size = sizes.apply(node);
            if (node.children.isEmpty()) {
                node.bounds.setSize(size);
            } else {
                layout(node, node.children, 0, 0);
                Rectangle bounds = surround(node, size);
                node.children.forEach(child -> translate(child, -bounds.x, -bounds.y));
                node.bounds.setBounds(0, 0, bounds.width, bounds.height);
            }
        }

        List<List<Node>> rows = rows(container, nodes);
        int width = rows.stream().mapToInt(CfgLayout::width).max().orElse(0);
        int top = y;
        for (List<Node> row : rows) {
            int left = x + (width - width(row)) / 2;
            int height = 0;
            for (Node node : row) {
                translate(node, left - node.bounds.x, top - node.bounds.y);
                left += node.bounds.width + HORIZONTAL_GAP;
                height = Math.max(height, node.bounds.height);
            }
            top += height + VERTICAL_GAP;
        }
    }

    private static int width(List<Node> row) {
        return row.stream().mapToInt(node -> node.bounds.width).sum() + HORIZONTAL_GAP * (row.size() - 1);
    }

    /** The box of the container which is, or holds, the given box; null if it is outside of the container. */
    private static Node memberOf(Node container, Node node) {
        Node member = node;
        while (member != null && member.parent != container) {
            member = member.parent;
        }
        return member;
    }

    /** A box is one row below the lowest box which points to it, ignoring the arrows which go back up. */
    private List<List<Node>> rows(Node container, List<Node> nodes) {
        Map<Node, List<Node>> successors = new IdentityHashMap<>();
        nodes.forEach(node -> successors.put(node, new ArrayList<>()));
        for (Edge edge : graph.edges) {
            Node from = memberOf(container, edge.from());
            Node to = memberOf(container, edge.to());
            if (from != null && to != null && from != to) {
                successors.get(from).add(to);
            }
        }

        // depth first from the start marker, to tell the arrows which go back
        List<Node> ordered = new ArrayList<>();
        Map<Node, Boolean> done = new IdentityHashMap<>();
        nodes.stream()
                .sorted(Comparator.comparing(node -> node.style != CfgGraph.Style.START))
                .forEach(node -> visit(node, successors, done, ordered));

        Map<Node, Integer> depths = new IdentityHashMap<>();
        Map<Node, Integer> positions = new IdentityHashMap<>();
        for (int i = 0; i < ordered.size(); i++) {
            positions.put(ordered.get(i), i);
        }
        List<List<Node>> rows = new ArrayList<>();
        for (Node node : ordered) {
            int depth = depths.getOrDefault(node, 0);
            while (rows.size() <= depth) {
                rows.add(new ArrayList<>());
            }
            rows.get(depth).add(node);
            for (Node successor : successors.get(node)) {
                if (positions.get(successor) > positions.get(node)) {
                    depths.merge(successor, depth + 1, Math::max);
                }
            }
        }
        return rows;
    }

    /** Adds the boxes reachable from a box in reverse post-order, without recursion: a method may have many blocks. */
    private static void visit(Node root, Map<Node, List<Node>> successors, Map<Node, Boolean> done, List<Node> ordered) {
        if (done.putIfAbsent(root, Boolean.TRUE) != null) {
            return;
        }
        List<Node> stack = new ArrayList<>(List.of(root));
        List<Integer> next = new ArrayList<>(List.of(0));
        List<Node> postOrder = new ArrayList<>();
        while (!stack.isEmpty()) {
            int top = stack.size() - 1;
            Node node = stack.get(top);
            int i = next.get(top);
            if (i < successors.get(node).size()) {
                next.set(top, i + 1);
                Node successor = successors.get(node).get(i);
                if (done.putIfAbsent(successor, Boolean.TRUE) == null) {
                    stack.add(successor);
                    next.add(0);
                }
            } else {
                stack.remove(top);
                next.remove(top);
                postOrder.add(node);
            }
        }
        // a box which was not reached from the previous roots goes after them
        for (int i = postOrder.size() - 1; i >= 0; i--) {
            ordered.add(postOrder.get(i));
        }
    }
}
