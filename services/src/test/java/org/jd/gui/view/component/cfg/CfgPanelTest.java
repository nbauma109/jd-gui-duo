/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.cfg;

import org.apache.bcel.classfile.ClassParser;
import org.apache.bcel.classfile.JavaClass;
import org.apache.bcel.classfile.Method;
import org.jd.core.v1.service.converter.classfiletojavasyntax.model.cfg.ControlFlowGraph;
import org.jd.core.v1.service.converter.classfiletojavasyntax.util.ControlFlowGraphGotoReducer;
import org.jd.core.v1.service.converter.classfiletojavasyntax.util.ControlFlowGraphLoopReducer;
import org.jd.core.v1.service.converter.classfiletojavasyntax.util.ControlFlowGraphMaker;
import org.jd.core.v1.service.converter.classfiletojavasyntax.util.ControlFlowGraphReducer;
import org.jd.gui.view.component.cfg.CfgGraph.Edge;
import org.jd.gui.view.component.cfg.CfgGraph.Node;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.CubicCurve2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import javax.imageio.ImageIO;
import javax.swing.JViewport;
import javax.tools.ToolProvider;

import static org.assertj.core.api.Assertions.assertThat;

/** The boxes and arrows of the control flow graph of a method, and how they are dragged. */
class CfgPanelTest {

    @TempDir
    static Path directory;

    private static JavaClass type;

    @BeforeAll
    static void compile() throws IOException {
        Path source = Files.writeString(directory.resolve("Sample.java"), """
                public class Sample {
                    int sum(int n) { int s = 0; for (int i = 0; i < n; i++) { if (i % 2 == 0) s += i; else s--; } return s; }
                    int all(int n, String t) {
                        try {
                            switch (n) { case 1: return 1; case 2: n++; break; default: n--; }
                            for (int i = 0; i < n; i++) { for (int j = i; j > 0 && j < 9; j--) { if (j == 3) break; n += j; } }
                        } catch (IllegalStateException | IllegalArgumentException e) { n = 0; } finally { n++; }
                        return t == null || t.isEmpty() ? n : n + 1;
                    }
                }
                """);
        assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", directory.toString(), source.toString())).isZero();
        type = new ClassParser(directory.resolve("Sample.class").toString()).parse();
    }

    private static ControlFlowGraph graphOf(String name) {
        Method method = Arrays.stream(type.getMethods()).filter(m -> name.equals(m.getName())).findFirst().orElseThrow();
        return new ControlFlowGraphMaker().make(method);
    }

    private static CfgPanel loopPanel() {
        ControlFlowGraph cfg = graphOf("sum");
        ControlFlowGraphGotoReducer.reduce(cfg);
        ControlFlowGraphLoopReducer.reduce(cfg);
        return new CfgPanel(cfg);
    }

    private static List<Node> boxes(List<Node> nodes) {
        List<Node> all = new ArrayList<>(nodes);
        nodes.forEach(node -> all.addAll(boxes(node.children)));
        return all;
    }

    private static void assertApart(CfgPanel panel, List<Node> nodes) {
        for (int i = 0; i < nodes.size(); i++) {
            for (int j = i + 1; j < nodes.size(); j++) {
                assertThat(panel.boundsOf(nodes.get(i)).intersects(panel.boundsOf(nodes.get(j)))).isFalse();
            }
            assertApart(panel, nodes.get(i).children);
        }
    }

    private static void drag(CfgPanel panel, Point from, Point to) {
        for (int[] event : new int[][] {{MouseEvent.MOUSE_PRESSED, from.x, from.y}, {MouseEvent.MOUSE_DRAGGED, to.x, to.y},
                {MouseEvent.MOUSE_RELEASED, to.x, to.y}}) {
            panel.dispatchEvent(new MouseEvent(panel, event[0], 0, InputEvent.BUTTON1_DOWN_MASK, event[1], event[2], 1, false, MouseEvent.BUTTON1));
        }
    }

    @Test
    void theBodyOfALoopIsInsideItsBox() {
        CfgPanel panel = loopPanel();
        Node loop = panel.getGraph().roots.stream().filter(node -> node.title.startsWith("LOOP :")).findFirst().orElseThrow();

        assertThat(loop.children).isNotEmpty()
                .allSatisfy(child -> assertThat(panel.boundsOf(loop).contains(panel.boundsOf(child))).isTrue());
        assertThat(panel.getGraph().edges).isNotEmpty();
    }

    @Test
    void theBoxesOfEveryReductionStepDoNotOverlap() {
        for (String name : new String[] {"sum", "all"}) {
            ControlFlowGraph raw = graphOf(name);
            CfgPanel panel = new CfgPanel(raw);
            assertApart(panel, panel.getGraph().roots);
            for (ControlFlowGraphReducer reducer : ControlFlowGraphReducer.getPreferredReducers()) {
                reducer.reduce(graphOf(name).getMethod());
                CfgPanel reduced = new CfgPanel(reducer.getControlFlowGraph());
                assertApart(reduced, reduced.getGraph().roots);
            }
        }
    }

    @Test
    void aBoxFollowsTheMouseButStaysInside() {
        CfgPanel panel = new CfgPanel(graphOf("sum"));
        Node box = boxes(panel.getGraph().roots).stream().filter(node -> !node.lines.isEmpty()).findFirst().orElseThrow();
        Rectangle before = new Rectangle(box.bounds);
        Point grab = new Point(before.x + 5, before.y + 5);

        drag(panel, grab, new Point(grab.x + 500, grab.y + 40));
        assertThat(box.bounds.getLocation()).isEqualTo(new Point(before.x + 500, before.y + 40));
        assertThat(panel.getPreferredSize().width).isGreaterThanOrEqualTo(box.bounds.x + box.bounds.width);

        drag(panel, new Point(box.bounds.x + 5, box.bounds.y + 5), new Point(-100, -100));
        assertThat(box.bounds.getLocation()).isEqualTo(new Point(0, 0));
    }

    @Test
    void draggingALoopMovesItsBody() {
        CfgPanel panel = loopPanel();
        Node loop = panel.getGraph().roots.stream().filter(node -> !node.children.isEmpty()).findFirst().orElseThrow();
        Rectangle before = new Rectangle(panel.boundsOf(loop));
        Point child = loop.children.get(0).bounds.getLocation();
        Point header = new Point(before.x + 3, before.y + 3);

        drag(panel, header, new Point(header.x + 70, header.y + 20));

        assertThat(panel.boundsOf(loop).getLocation()).isEqualTo(new Point(before.x + 70, before.y + 20));
        assertThat(loop.children.get(0).bounds.getLocation()).isEqualTo(new Point(child.x + 70, child.y + 20));
    }

    @Test
    void theLoopsAroundADraggedBoxStayOnTheCanvas() {
        for (String name : new String[] {"sum", "all"}) {
            ControlFlowGraph cfg = graphOf(name);
            ControlFlowGraphGotoReducer.reduce(cfg);
            ControlFlowGraphLoopReducer.reduce(cfg);
            int count = nested(new CfgPanel(cfg)).size();
            assertThat(count).isPositive();
            for (int i = 0; i < count; i++) {
                CfgPanel panel = new CfgPanel(cfg);
                Node node = nested(panel).get(i);
                Rectangle r = panel.boundsOf(node);

                drag(panel, new Point(r.x + 3, r.y + 3), new Point(-1000, -1000));

                for (Node loop = node.parent; loop != null; loop = loop.parent) {
                    assertThat(panel.boundsOf(loop).x).isNotNegative();
                    assertThat(panel.boundsOf(loop).y).isNotNegative();
                }
            }
        }
    }

    private static List<Node> nested(CfgPanel panel) {
        return boxes(panel.getGraph().roots).stream().filter(node -> node.parent != null).toList();
    }

    @Test
    void inALargeGraphOnlyTheArrowsOfTheDraggedBoxMoveUntilItIsReleased() throws IOException {
        StringBuilder source = new StringBuilder("public class Large { static int g; void f(int n) { switch (n) {");
        for (int i = 0; i < 60; i++) {
            source.append("case ").append(i).append(": g += ").append(i).append("; break;\n");
        }
        Path file = Files.writeString(directory.resolve("Large.java"), source.append("} g++; } }"));
        assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", directory.toString(), file.toString())).isZero();
        Method method = Arrays.stream(new ClassParser(directory.resolve("Large.class").toString()).parse().getMethods())
                .filter(m -> "f".equals(m.getName())).findFirst().orElseThrow();
        CfgPanel panel = new CfgPanel(new ControlFlowGraphMaker().make(method));
        Node box = panel.getGraph().roots.stream().filter(node -> node.title.startsWith("STATEMENTS")).findFirst().orElseThrow();
        Map<List<Node>, CubicCurve2D> settled = new HashMap<>(panel.routes());
        panel.labelAreas();
        assertThat(settled).hasSizeGreaterThan(100);
        Point grab = new Point(box.bounds.x + 5, box.bounds.y + 5);

        move(panel, MouseEvent.MOUSE_PRESSED, grab);
        move(panel, MouseEvent.MOUSE_DRAGGED, new Point(grab.x + 30, grab.y + 200));

        panel.routes().forEach((ends, route) -> {
            if (ends.contains(box)) {
                assertThat(route).isNotSameAs(settled.get(ends));
            } else {
                assertThat(route).isSameAs(settled.get(ends));
            }
        });

        move(panel, MouseEvent.MOUSE_RELEASED, new Point(grab.x + 30, grab.y + 200));
        assertThat(panel.routes()).allSatisfy((ends, route) -> assertThat(route).isNotSameAs(settled.get(ends)));
    }

    private static MouseEvent move(CfgPanel panel, int id, Point to) {
        MouseEvent event = new MouseEvent(panel, id, 0, InputEvent.BUTTON1_DOWN_MASK, to.x, to.y, 1, false, MouseEvent.BUTTON1);
        panel.dispatchEvent(event);
        return event;
    }

    private static boolean isHighlighted(CfgPanel panel) {
        Dimension size = panel.getPreferredSize();
        panel.setSize(size);
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        panel.paint(g);
        g.dispose();
        return Arrays.stream(image.getRGB(0, 0, size.width, size.height, null, 0, size.width))
                .anyMatch(rgb -> rgb == CfgPanel.HIGHLIGHT.getRGB());
    }

    @Test
    void aCatchArrowUnderTheMouseIsHighlightedAndNamesItsExceptions() {
        CfgPanel panel = new CfgPanel(graphOf("all"));
        Edge catchEdge = panel.getGraph().edges.stream().filter(edge -> !edge.caught().isEmpty()).findFirst().orElseThrow();
        assertThat(catchEdge.label()).isEqualTo("catch");
        List<Node> ends = List.of(catchEdge.from(), catchEdge.to());
        Rectangle label = panel.labelAreas().get(ends);
        Point onLabel = new Point((int) label.getCenterX(), (int) label.getCenterY());
        assertThat(isHighlighted(panel)).isFalse();

        MouseEvent event = move(panel, MouseEvent.MOUSE_MOVED, onLabel);

        assertThat(panel.getToolTipText(event))
                .contains("java.lang.IllegalStateException", "java.lang.IllegalArgumentException");
        assertThat(isHighlighted(panel)).isTrue();
        assertThat(panel.createToolTip().getForeground()).isEqualTo(Color.BLACK);
        assertThat(panel.createToolTip().getBackground()).isEqualTo(new Color(0xFFFFE1));

        move(panel, MouseEvent.MOUSE_EXITED, onLabel);
        assertThat(isHighlighted(panel)).isFalse();

        CubicCurve2D route = panel.routes().get(ends);
        assertThat(IntStream.range(1, 20)
                .mapToObj(i -> CfgRouter.pointAt(route, i / 20.0))
                .map(point -> new Point((int) point.getX(), (int) point.getY()))
                .map(panel::catchArrowAt))
                .contains(ends);
        assertThat(panel.getToolTipText(move(panel, MouseEvent.MOUSE_MOVED, new Point(1, 1)))).isNull();
    }

    private static void wheel(CfgPanel panel, int modifiers, int rotation) {
        panel.dispatchEvent(new MouseWheelEvent(panel, MouseEvent.MOUSE_WHEEL, 0, modifiers, 5, 5, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, rotation));
    }

    @Test
    void theWheelZoomsWithinLimitsWhenControlIsDown() {
        CfgPanel panel = loopPanel();
        int width = panel.getPreferredSize().width;

        wheel(panel, InputEvent.CTRL_DOWN_MASK, -1);
        assertThat(panel.getPreferredSize().width).isGreaterThan(width);

        wheel(panel, InputEvent.CTRL_DOWN_MASK, -100);
        assertThat(panel.getZoom()).isEqualTo(3);

        wheel(panel, InputEvent.CTRL_DOWN_MASK, 100);
        assertThat(panel.getZoom()).isEqualTo(0.2);

        wheel(panel, 0, -1);
        assertThat(panel.getZoom()).isEqualTo(0.2);
    }

    @Test
    void draggingTheBackgroundScrollsNoFurtherThanTheEdges() {
        CfgPanel panel = loopPanel();
        JViewport viewport = new JViewport();
        viewport.setView(panel);
        viewport.setSize(200, 200);
        panel.setSize(panel.getPreferredSize());

        drag(panel, new Point(1, 100), new Point(1, 40));
        assertThat(viewport.getViewPosition()).isEqualTo(new Point(0, 60));

        drag(panel, new Point(1, 100), new Point(1, 5_000));
        assertThat(viewport.getViewPosition()).isEqualTo(new Point(0, 0));
    }

    @Test
    void theArrowsFollowABoxWhichIsDragged() {
        CfgPanel panel = new CfgPanel(graphOf("sum"));
        List<Double> before = panel.routes().values().stream().map(route -> route.getX1() + route.getX2()).toList();
        Node box = boxes(panel.getGraph().roots).stream().filter(node -> !node.lines.isEmpty()).findFirst().orElseThrow();
        Point grab = new Point(box.bounds.x + 5, box.bounds.y + 5);

        drag(panel, grab, new Point(grab.x + 300, grab.y));

        assertThat(panel.routes().values().stream().map(route -> route.getX1() + route.getX2()).toList()).isNotEqualTo(before);
    }

    private static void assertLabelsAreClear(CfgPanel panel) {
        List<Rectangle> labels = new ArrayList<>(panel.labelAreas().values());
        assertThat(labels).isNotEmpty();
        List<Node> leaves = boxes(panel.getGraph().roots).stream().filter(node -> node.children.isEmpty()).toList();
        for (int i = 0; i < labels.size(); i++) {
            Rectangle label = labels.get(i);
            assertThat(leaves).noneMatch(node -> node.bounds.intersects(label));
            assertThat(labels.subList(i + 1, labels.size())).noneMatch(label::intersects);
        }
    }

    @Test
    void theLabelsCoverNeitherBoxesNorEachOther() {
        for (String name : new String[] {"sum", "all"}) {
            assertLabelsAreClear(new CfgPanel(graphOf(name)));
            for (ControlFlowGraphReducer reducer : ControlFlowGraphReducer.getPreferredReducers()) {
                reducer.reduce(graphOf(name).getMethod());
                assertLabelsAreClear(new CfgPanel(reducer.getControlFlowGraph()));
            }
        }
        assertLabelsAreClear(loopPanel());
    }

    @Test
    void theGraphIsPainted() throws IOException {
        CfgPanel panel = loopPanel();
        panel.setSize(panel.getPreferredSize());
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.createGraphics());
        String out = System.getProperty("cfg.png");
        if (out != null) {
            ImageIO.write(image, "png", new File(out));
        }

        assertThat(image.getRGB(0, 0)).isEqualTo(panel.getBackground().getRGB());
    }
}
