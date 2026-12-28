package org.jd.gui.util.parser.spotbugs;

import edu.umd.cs.findbugs.BugRankCategory;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.parser.AbstractParser;
import org.fife.ui.rsyntaxtextarea.parser.DefaultParseResult;
import org.fife.ui.rsyntaxtextarea.parser.DefaultParserNotice;
import org.fife.ui.rsyntaxtextarea.parser.ParseResult;
import org.fife.ui.rsyntaxtextarea.parser.ParserNotice;
import org.jd.gui.util.parser.spotbugs.SpotBugsAnalyzer.Finding;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SpotBugsErrorStripTest {

    @Test
    void paintsBothKindsOfMarkerAndShowsEscapedDescriptionsOnSharedLine() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RSyntaxTextArea area = new RSyntaxTextArea("one\ntwo\nthree\nfour\nfive");
            area.setSize(300, 200);
            SpotBugsParser bugs = new SpotBugsParser(() -> Map.of(2, 20, 3, 30));
            bugs.setFindings(List.of(
                    new Finding(20, 17, "LOW", "Lower priority bug"),
                    new Finding(20, 2, "HIGH", "Bad value <null> & invalid state"),
                    new Finding(30, 7, "SCARY", "Another defect")));
            Color compilerColor = Color.MAGENTA;
            AbstractParser compiler = new AbstractParser() {
                @Override
                public ParseResult parse(RSyntaxDocument document, String style) {
                    DefaultParseResult result = new DefaultParseResult(this);
                    for (int line : List.of(2, 4)) {
                        DefaultParserNotice notice = new DefaultParserNotice(this, "Compiler error", line);
                        notice.setLevel(ParserNotice.Level.ERROR);
                        notice.setColor(compilerColor);
                        notice.setShowInEditor(false);
                        result.addNotice(notice);
                    }
                    DefaultParserNotice warning = new DefaultParserNotice(this, "Compiler warning", 2);
                    warning.setLevel(ParserNotice.Level.WARNING);
                    warning.setColor(compilerColor);
                    warning.setShowInEditor(false);
                    result.addNotice(warning);
                    return result;
                }
            };
            area.addParser(compiler);
            area.addParser(bugs);
            SpotBugsErrorStrip strip = new SpotBugsErrorStrip(area);
            strip.addNotify();
            try {
                area.forceReparsing(compiler);
                area.forceReparsing(bugs);
                strip.setSize(strip.getPreferredSize().width, 200);
                strip.doLayout();

                assertEquals(3, strip.getComponentCount());
                JComponent mixed = markerContaining(strip, "HIGH");
                assertTrue(mixed.getToolTipText().contains("Lower priority bug"));
                assertTrue(mixed.getToolTipText().contains("Bad value &lt;null&gt; &amp; invalid state"));
                assertTrue(mixed.getToolTipText().contains("rank 2"));
                assertTrue(mixed.getToolTipText().contains("Compiler error"));
                assertTrue(mixed.getToolTipText().contains("Compiler warning"));
                BufferedImage mixedImage = paint(mixed);
                Color severe = SpotBugsParser.color(BugRankCategory.SCARIEST);
                assertTrue(containsColor(mixedImage, severe, 0, 14), "bug must occupy the bug lane");
                assertTrue(containsColor(mixedImage, compilerColor, 16, 26), "compiler rectangle must remain");
                assertFalse(containsColor(mixedImage, SpotBugsParser.color(BugRankCategory.OF_CONCERN), 0, 14));

                JComponent onlyBug = markerContaining(strip, "Another defect");
                BufferedImage bugImage = paint(onlyBug);
                assertTrue(containsColor(bugImage, SpotBugsParser.color(BugRankCategory.SCARY), 0, 14));
                assertFalse(containsColor(bugImage, compilerColor, 16, 26));

                JComponent onlyCompiler = Arrays.stream(strip.getComponents()).map(JComponent.class::cast)
                        .filter(marker -> !marker.getToolTipText().contains("SpotBugs"))
                        .findFirst().orElseThrow();
                assertTrue(containsColor(paint(onlyCompiler), compilerColor, 16, 26));

                // A bug-only marker uses the true document offset, not the next/previous line.
                onlyBug.dispatchEvent(new MouseEvent(onlyBug, MouseEvent.MOUSE_CLICKED, 0, 0,
                        5, 5, 5, 5, 1, false, MouseEvent.BUTTON1));
                assertEquals(8, area.getCaretPosition());

                bugs.setFindings(List.of());
                area.forceReparsing(bugs);
                strip.setSize(strip.getPreferredSize().width, 200);
                strip.doLayout();
                assertEquals(2, strip.getComponentCount());
                assertEquals(14, strip.getPreferredSize().width);
                assertEquals(5, strip.getComponent(0).getHeight());
            } finally {
                strip.removeNotify();
                area.removeParser(compiler);
                area.removeParser(bugs);
            }
        });
    }

    private static JComponent markerContaining(SpotBugsErrorStrip strip, String text) {
        return Arrays.stream(strip.getComponents()).map(JComponent.class::cast)
                .filter(marker -> marker.getToolTipText().contains(text)).findFirst().orElseThrow();
    }

    private static BufferedImage paint(JComponent marker) {
        BufferedImage image = new BufferedImage(marker.getWidth(), marker.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            marker.paint(g);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static boolean containsColor(BufferedImage image, Color color, int startX, int endX) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = startX; x < endX; x++) {
                if (image.getRGB(x, y) == color.getRGB()) {
                    return true;
                }
            }
        }
        return false;
    }
}
