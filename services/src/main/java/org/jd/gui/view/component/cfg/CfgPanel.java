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
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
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
    private static final int TWO_WAY_SHIFT = 8;
    private static final double MIN_ZOOM = 0.2;
    private static final double MAX_ZOOM = 3;

    private final transient CfgGraph graph;
    private double zoom = 1;
    /** The boxes and labels of the arrows, by source and target; several arrows between two boxes are drawn as one. */
    private final transient Map<List<Node>, String> arrows = new LinkedHashMap<>();
    /** The way of each arrow between two boxes, until a box moves. */
    private transient Map<List<Node>, CubicCurve2D> routes;
    /** The area of each arrow label, until a box moves. */
    private transient Map<List<Node>, Rectangle> labelAreas;

    public CfgPanel(ControlFlowGraph cfg) {
        graph = CfgGraph.of(cfg);
        for (Edge edge : graph.edges) {
            arrows.merge(List.of(edge.from(), edge.to()), edge.label(), (first, second) -> first + "\n" + second);
        }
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

    private static boolean isWithin(Node node, Node container) {
        Node current = node;
        while (current != null && current != container) {
            current = current.parent;
        }
        return current != null;
    }

    /** How far up and left a box can go while the loops which hold it, and their headers, stay on the canvas. */
    private Point topLeftLimit(Node node) {
        Point limit = new Point();
        for (Node loop = node.parent; loop != null; loop = loop.parent) {
            limit.translate(CfgLayout.GROUP_PADDING, CfgLayout.GROUP_PADDING + size(loop).height);
        }
        return limit;
    }

    /** An arrow goes around the boxes, but crosses the loops which hold its ends. */
    Map<List<Node>, CubicCurve2D> routes() {
        if (routes == null) {
            graph.roots.forEach(this::boundsOf);
            List<Node> nodes = nodes();
            routes = new LinkedHashMap<>();
            for (List<Node> ends : arrows.keySet()) {
                Node from = ends.get(0);
                Node to = ends.get(1);
                if (from != to) {
                    List<Rectangle> obstacles = nodes.stream()
                            .filter(node -> !isWithin(from, node) && !isWithin(to, node) && !isWithin(node, from) && !isWithin(node, to))
                            .map(node -> node.bounds)
                            .toList();
                    int shift = arrows.containsKey(List.of(to, from)) ? TWO_WAY_SHIFT : 0;
                    routes.put(ends, CfgRouter.route(from.bounds, to.bounds, obstacles, shift));
                }
            }
        }
        return routes;
    }

    /** Where each label is written, clear of the boxes and of the other labels. */
    Map<List<Node>, Rectangle> labelAreas() {
        if (labelAreas == null) {
            Map<List<Node>, CubicCurve2D> ways = routes();
            List<Node> nodes = nodes();
            List<Rectangle> boxes = new ArrayList<>();
            List<Rectangle> loops = new ArrayList<>();
            for (Node node : nodes) {
                if (node.children.isEmpty()) {
                    boxes.add(node.bounds);
                } else {
                    boxes.add(new Rectangle(node.bounds.x, node.bounds.y, node.bounds.width, size(node).height));
                    loops.add(node.bounds);
                }
            }
            CfgLabels labels = new CfgLabels(boxes, loops);
            labelAreas = new LinkedHashMap<>();
            arrows.forEach((ends, label) -> {
                if (!label.isEmpty()) {
                    labelAreas.put(ends, placeLabel(labels, ends, label, ways.get(ends)));
                }
            });
        }
        return labelAreas;
    }

    /** A missing route is the one of an arrow from a box to itself. */
    private Rectangle placeLabel(CfgLabels labels, List<Node> ends, String label, CubicCurve2D route) {
        FontMetrics metrics = getFontMetrics(LABEL_FONT);
        String[] lines = label.split("\n");
        int width = Arrays.stream(lines).mapToInt(metrics::stringWidth).max().orElse(0);
        CubicCurve2D way = route;
        if (way == null) {
            // the side of the arrow from a box to itself
            Rectangle r = ends.get(0).bounds;
            double x = r.x + r.width + 30.0;
            way = new CubicCurve2D.Double(x, r.y + 10.0, x, r.y + 17.0, x, r.y + 23.0, x, r.y + 30.0);
        }
        // the arrows which leave one box are apart near their targets, those which reach one box near their sources
        boolean fanOut = arrows.keySet().stream().filter(other -> other.get(0) == ends.get(0)).count() > 1;
        return labels.place(way, new Dimension(width, lines.length * metrics.getHeight()), fanOut ? 0.5 : 0.4);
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
        for (CubicCurve2D route : routes().values()) {
            Rectangle2D extent = CfgRouter.extent(route);
            width = Math.max(width, (int) Math.ceil(extent.getMaxX()));
            height = Math.max(height, (int) Math.ceil(extent.getMaxY()));
        }
        for (Rectangle area : labelAreas().values()) {
            width = Math.max(width, area.x + area.width);
            height = Math.max(height, area.y + area.height);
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
            Map<List<Node>, CubicCurve2D> ways = routes();
            // loops first, then the arrows, so that the arrows are drawn above the loops and below the other boxes
            nodes.stream().filter(node -> !node.children.isEmpty()).forEach(node -> paintNode(g2, node));
            arrows.keySet().forEach(ends -> paintArrow(g2, ends.get(0), ways.get(ends)));
            nodes.stream().filter(node -> node.children.isEmpty()).forEach(node -> paintNode(g2, node));
            labelAreas().forEach((ends, area) -> paintLabel(g2, area, arrows.get(ends)));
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

    /** A missing route is the one of an arrow from a box to itself. */
    private static void paintArrow(Graphics2D g, Node from, CubicCurve2D route) {
        g.setColor(ARROW);
        double angle;
        double x;
        double y;
        if (route == null) {
            Rectangle r = from.bounds;
            int right = r.x + r.width;
            g.drawLine(right, r.y + 10, right + 30, r.y + 10);
            g.drawLine(right + 30, r.y + 10, right + 30, r.y + 30);
            g.drawLine(right + 30, r.y + 30, right, r.y + 30);
            x = right;
            y = r.y + 30.0;
            angle = Math.PI;
        } else {
            g.draw(route);
            x = route.getX2();
            y = route.getY2();
            angle = Math.atan2(y - route.getCtrlY2(), x - route.getCtrlX2());
        }
        Path2D head = new Path2D.Double();
        head.moveTo(x, y);
        head.lineTo(x - 10 * Math.cos(angle - 0.4), y - 10 * Math.sin(angle - 0.4));
        head.lineTo(x - 10 * Math.cos(angle + 0.4), y - 10 * Math.sin(angle + 0.4));
        head.closePath();
        g.fill(head);
    }

    private static void paintLabel(Graphics2D g, Rectangle area, String label) {
        g.setFont(LABEL_FONT);
        g.setColor(ARROW_TEXT);
        FontMetrics metrics = g.getFontMetrics();
        int y = area.y + metrics.getAscent();
        for (String line : label.split("\n")) {
            g.drawString(line, area.x, y);
            y += metrics.getHeight();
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
            Point limit = topLeftLimit(dragged);
            CfgLayout.translate(dragged, Math.max(limit.x, point.x - grab.x) - dragged.bounds.x, Math.max(limit.y, point.y - grab.y) - dragged.bounds.y);
            routes = null;
            labelAreas = null;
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
