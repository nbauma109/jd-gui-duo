/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.cfg;

import org.jd.core.v1.service.converter.classfiletojavasyntax.model.cfg.ControlFlowGraph;
import org.jd.gui.view.component.cfg.CfgGraph.Edge;
import org.jd.gui.view.component.cfg.CfgGraph.Node;
import org.jd.gui.view.component.cfg.CfgGraph.Style;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;

/**
 * The boxes of a control flow graph, which can be dragged with the mouse. The arrows follow them. Dragging the
 * background scrolls, and the mouse wheel zooms while Ctrl (or Cmd) is down.
 */
public class CfgPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private static final Color BACKGROUND = new Color(0x2B2B2B);
    private static final Color ARROW = new Color(0x999999);
    private static final Color ARROW_TEXT = new Color(0xAAAAAA);
    private static final Color GROUP_FILL = new Color(255, 255, 255, 18);

    private static final Font TITLE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    private static final Font TEXT_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 12);
    private static final Font LABEL_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 12);

    private static final int INSET = 8;
    private static final int MARKER_SIZE = 20;
    private static final double MIN_ZOOM = 0.2;
    private static final double MAX_ZOOM = 3;

    private final transient CfgGraph graph;
    private double zoom = 1;

    public CfgPanel(ControlFlowGraph cfg) {
        graph = CfgGraph.of(cfg);
        new CfgLayout(graph, this::size).apply();
        setBackground(BACKGROUND);
        MouseHandler handler = new MouseHandler();
        addMouseListener(handler);
        addMouseMotionListener(handler);
        addMouseWheelListener(handler);
    }

    CfgGraph getGraph() {
        return graph;
    }

    double getZoom() {
        return zoom;
    }

    /** The size of a box without children, and of the header of a box with children. */
    private Dimension size(Node node) {
        if (node.style == Style.START || node.style == Style.END) {
            return new Dimension(MARKER_SIZE, MARKER_SIZE);
        }
        FontMetrics title = getFontMetrics(TITLE_FONT);
        FontMetrics text = getFontMetrics(TEXT_FONT);
        int width = title.stringWidth(node.title);
        for (String line : node.lines) {
            width = Math.max(width, text.stringWidth(line));
        }
        return new Dimension(width + 2 * INSET, title.getHeight() + node.lines.size() * text.getHeight() + 2 * INSET);
    }

    Rectangle boundsOf(Node node) {
        if (node.children.isEmpty()) {
            return node.bounds;
        }
        node.children.forEach(this::boundsOf);
        node.bounds.setBounds(CfgLayout.surround(node, size(node)));
        return node.bounds;
    }

    /** All the boxes, each one before the boxes it holds. */
    private List<Node> nodes() {
        List<Node> nodes = new ArrayList<>(graph.roots);
        for (int i = 0; i < nodes.size(); i++) {
            nodes.addAll(nodes.get(i).children);
        }
        return nodes;
    }

    @Override
    public Dimension getPreferredSize() {
        int width = 0;
        int height = 0;
        for (Node node : graph.roots) {
            Rectangle bounds = boundsOf(node);
            width = Math.max(width, bounds.x + bounds.width);
            height = Math.max(height, bounds.y + bounds.height);
        }
        return new Dimension((int) ((width + CfgLayout.GROUP_PADDING) * zoom), (int) ((height + CfgLayout.GROUP_PADDING) * zoom));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.scale(zoom, zoom);
            List<Node> nodes = nodes();
            graph.roots.forEach(this::boundsOf);
            // loops first, then the arrows, so that the arrows are drawn above the loops and below the other boxes
            nodes.stream().filter(node -> !node.children.isEmpty()).forEach(node -> paintNode(g2, node));
            Map<List<Node>, String> arrows = new LinkedHashMap<>();
            for (Edge edge : graph.edges) {
                arrows.merge(List.of(edge.from(), edge.to()), edge.label(), (first, second) -> first + "\n" + second);
            }
            arrows.forEach((ends, label) -> paintArrow(g2, ends.get(0), ends.get(1), arrows.containsKey(List.of(ends.get(1), ends.get(0)))));
            nodes.stream().filter(node -> node.children.isEmpty()).forEach(node -> paintNode(g2, node));
            arrows.forEach((ends, label) -> {
                boolean fanOut = arrows.keySet().stream().filter(other -> other.get(0) == ends.get(0)).count() > 1;
                paintLabel(g2, ends.get(0), ends.get(1), label, arrows.containsKey(List.of(ends.get(1), ends.get(0))), fanOut);
            });
        } finally {
            g2.dispose();
        }
    }

    private static Color fill(Style style) {
        return switch (style) {
            case DEFAULT -> new Color(0xD6BF55);
            case REDUCED -> new Color(0xBBD7B7);
            case SYNTHETIC -> new Color(0xB0E0E6);
            case TO_REDUCE -> new Color(0xFFA500);
            case START, END -> ARROW;
        };
    }

    private static Color border(Style style) {
        return switch (style) {
            case DEFAULT -> new Color(0xF6DF57);
            case REDUCED -> new Color(0x008000);
            case SYNTHETIC -> new Color(0x1E90FF);
            case TO_REDUCE -> new Color(0xFF740E);
            case START, END -> ARROW;
        };
    }

    private void paintNode(Graphics2D g, Node node) {
        Rectangle r = node.bounds;
        if (node.style == Style.START || node.style == Style.END) {
            g.setColor(ARROW);
            if (node.style == Style.START) {
                g.fillOval(r.x, r.y, r.width, r.height);
            } else {
                g.drawOval(r.x, r.y, r.width, r.height);
                g.fillOval(r.x + 5, r.y + 5, r.width - 10, r.height - 10);
            }
            return;
        }
        boolean group = !node.children.isEmpty();
        g.setColor(group ? GROUP_FILL : fill(node.style));
        g.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
        g.setColor(border(node.style));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 12, 12);

        g.setColor(group ? fill(node.style) : Color.BLACK);
        g.setFont(TITLE_FONT);
        FontMetrics metrics = g.getFontMetrics();
        int y = r.y + INSET + metrics.getAscent();
        g.drawString(node.title, r.x + (r.width - metrics.stringWidth(node.title)) / 2, y);
        y += metrics.getDescent();
        g.setFont(TEXT_FONT);
        metrics = g.getFontMetrics();
        for (String line : node.lines) {
            y += metrics.getHeight();
            g.drawString(line, r.x + INSET, y - metrics.getDescent());
        }
    }

    /** Where the segment from the center of a box towards a point leaves the box. */
    private static Point edgePoint(Rectangle r, double x, double y) {
        double dx = x - r.getCenterX();
        double dy = y - r.getCenterY();
        double scale = 1 / Math.max(1e-9, Math.max(Math.abs(dx) * 2 / r.width, Math.abs(dy) * 2 / r.height));
        return new Point((int) Math.round(r.getCenterX() + dx * scale), (int) Math.round(r.getCenterY() + dy * scale));
    }

    /** The ends of an arrow. Two arrows in opposite directions are drawn side by side. */
    private static Point[] ends(Node from, Node to, boolean twoWay) {
        Rectangle a = from.bounds;
        Rectangle b = to.bounds;
        double dx = b.getCenterX() - a.getCenterX();
        double dy = b.getCenterY() - a.getCenterY();
        double length = Math.max(1, Math.hypot(dx, dy));
        double shift = twoWay ? 8 : 0;
        int sx = (int) Math.round(-dy / length * shift);
        int sy = (int) Math.round(dx / length * shift);
        Point start = edgePoint(a, b.getCenterX(), b.getCenterY());
        Point end = edgePoint(b, a.getCenterX(), a.getCenterY());
        start.translate(sx, sy);
        end.translate(sx, sy);
        return new Point[] {start, end};
    }

    private static void paintArrow(Graphics2D g, Node from, Node to, boolean twoWay) {
        g.setColor(ARROW);
        Point start;
        Point end;
        if (from == to) {
            Rectangle r = from.bounds;
            int x = r.x + r.width;
            start = new Point(x + 30, r.y + 30);
            end = new Point(x, r.y + 30);
            g.drawLine(x, r.y + 10, x + 30, r.y + 10);
            g.drawLine(x + 30, r.y + 10, start.x, start.y);
        } else {
            Point[] ends = ends(from, to, twoWay);
            start = ends[0];
            end = ends[1];
        }
        g.drawLine(start.x, start.y, end.x, end.y);
        double angle = Math.atan2(end.y - (double) start.y, end.x - (double) start.x);
        Polygon head = new Polygon();
        head.addPoint(end.x, end.y);
        head.addPoint((int) Math.round(end.x - 10 * Math.cos(angle - 0.4)), (int) Math.round(end.y - 10 * Math.sin(angle - 0.4)));
        head.addPoint((int) Math.round(end.x - 10 * Math.cos(angle + 0.4)), (int) Math.round(end.y - 10 * Math.sin(angle + 0.4)));
        g.fillPolygon(head);
    }

    private static void paintLabel(Graphics2D g, Node from, Node to, String label, boolean twoWay,
            boolean fanOut) {
        if (label.isEmpty()) {
            return;
        }
        int x;
        int y;
        if (from == to) {
            x = from.bounds.x + from.bounds.width + 34;
            y = from.bounds.y + 24;
        } else {
            Point[] ends = ends(from, to, twoWay);
            // the arrows which leave one box are apart near their targets, those which reach one box near their sources
            int tenths = fanOut ? 5 : 4;
            x = ends[0].x + (ends[1].x - ends[0].x) * tenths / 10 + 4;
            y = ends[0].y + (ends[1].y - ends[0].y) * tenths / 10;
        }
        g.setFont(LABEL_FONT);
        g.setColor(ARROW_TEXT);
        for (String line : label.split("\n")) {
            g.drawString(line, x, y);
            y += g.getFontMetrics().getHeight();
        }
    }

    /** The box under a point of the graph: a box in a loop rather than the loop. */
    Node nodeAt(Point point) {
        List<Node> nodes = nodes();
        for (int i = nodes.size() - 1; i >= 0; i--) {
            if (boundsOf(nodes.get(i)).contains(point)) {
                return nodes.get(i);
            }
        }
        return null;
    }

    private final class MouseHandler extends MouseAdapter {

        private Node dragged;
        /** Where the box was grabbed, relative to its corner; where the background was grabbed otherwise. */
        private Point grab;

        private Point toGraph(MouseEvent e) {
            return new Point((int) (e.getX() / zoom), (int) (e.getY() / zoom));
        }

        @Override
        public void mousePressed(MouseEvent e) {
            if (!SwingUtilities.isLeftMouseButton(e)) {
                return;
            }
            Point point = toGraph(e);
            dragged = nodeAt(point);
            grab = dragged == null ? e.getPoint() : new Point(point.x - dragged.bounds.x, point.y - dragged.bounds.y);
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (grab == null) {
                return;
            }
            if (dragged == null) {
                if (getParent() instanceof JViewport viewport) {
                    Point position = viewport.getViewPosition();
                    position.translate(grab.x - e.getX(), grab.y - e.getY());
                    position.x = Math.clamp(position.x, 0, Math.max(0, getWidth() - viewport.getWidth()));
                    position.y = Math.clamp(position.y, 0, Math.max(0, getHeight() - viewport.getHeight()));
                    viewport.setViewPosition(position);
                }
                return;
            }
            Point point = toGraph(e);
            // no further than the top left corner, which the scroll bars cannot go beyond
            CfgLayout.translate(dragged, Math.max(0, point.x - grab.x) - dragged.bounds.x, Math.max(0, point.y - grab.y) - dragged.bounds.y);
            revalidate();
            repaint();
            scrollRectToVisible(new Rectangle(e.getX(), e.getY(), 1, 1));
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            dragged = null;
            grab = null;
            setCursor(Cursor.getDefaultCursor());
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent e) {
            if ((e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK)) != 0) {
                setZoom(zoom * Math.pow(1.1, -e.getPreciseWheelRotation()));
            } else if (getParent() != null) {
                getParent().dispatchEvent(SwingUtilities.convertMouseEvent(CfgPanel.this, e, getParent()));
            }
        }

        private void setZoom(double value) {
            zoom = Math.clamp(value, MIN_ZOOM, MAX_ZOOM);
            revalidate();
            repaint();
        }
    }
}
