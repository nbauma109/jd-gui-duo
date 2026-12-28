package org.jd.gui.util.parser.spotbugs;

import edu.umd.cs.findbugs.BugRankCategory;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.ErrorStrip;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rsyntaxtextarea.parser.ParserNotice;
import org.jd.gui.util.parser.spotbugs.SpotBugsAnalyzer.Finding;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SpotBugsParserTest {

    @Test
    void analyzesActualClassBytecode() throws Exception {
        try (InputStream input = SpotBugsSample.class.getResourceAsStream("SpotBugsSample.class")) {
            assertNotNull(input);
            List<Finding> findings = SpotBugsAnalyzer.analyze(input.readAllBytes(), null);
            assertTrue(findings.stream().anyMatch(f -> f.type().equals("NP_ALWAYS_NULL") && f.sourceLine() == 9),
                    findings.toString());
            assertTrue(findings.stream().anyMatch(f -> f.type().equals("RE_BAD_SYNTAX_FOR_REGULAR_EXPRESSION")),
                    findings.toString());
        }
    }

    @Test
    void mapsOnlyKnownSourceLinesAndDisplaysSeverityColors() throws Exception {
        RSyntaxDocument document = new RSyntaxDocument(SyntaxConstants.SYNTAX_STYLE_JAVA);
        document.insertString(0, "a\nb\nc\nd\ne\n", null);
        SpotBugsParser parser = new SpotBugsParser(() -> Map.of(2, 10, 3, 10, 4, 20, 5, 30, 6, 40, 100, 50, 0, 60, 1, 0));
        parser.setFindings(List.of(
                new Finding(10, 18, "LOW", "Low"),
                new Finding(10, 2, "HIGH", "High"),
                new Finding(20, 7, "SCARY", "Scary"),
                new Finding(30, 11, "TROUBLING", "Troubling"),
                new Finding(40, 16, "CONCERN", "Concern"),
                new Finding(99, 2, "UNKNOWN", "Unknown"),
                new Finding(50, 2, "OUTSIDE", "Outside"),
                new Finding(60, 2, "INVALID_DISPLAY", "Invalid display line"),
                new Finding(0, 2, "INVALID_SOURCE", "Invalid source line")));

        List<ParserNotice> notices = parser.parse(document, SyntaxConstants.SYNTAX_STYLE_JAVA).getNotices();
        assertEquals(5, notices.size());
        assertEquals(List.of(2, 4, 5, 6, 2), notices.stream().map(ParserNotice::getLine).toList());
        assertEquals(List.of(2, 6, 8, 10, 2), notices.stream().map(ParserNotice::getOffset).toList());
        assertEquals(List.of(BugRankCategory.SCARIEST, BugRankCategory.SCARY, BugRankCategory.TROUBLING,
                        BugRankCategory.OF_CONCERN, BugRankCategory.OF_CONCERN).stream()
                .map(SpotBugsParser::color).toList(), notices.stream().map(ParserNotice::getColor).toList());
        assertTrue(notices.stream().noneMatch(ParserNotice::getShowInEditor));
        assertTrue(notices.getFirst().getMessage().contains("HIGH"));
        assertTrue(notices.getFirst().getMessage().contains("rank 2"));

        parser.setFindings(List.of());
        assertTrue(parser.parse(document, SyntaxConstants.SYNTAX_STYLE_JAVA).getNotices().isEmpty());
    }

    @Test
    void noticeIdentityIncludesTheFindingAndTheDisplayedLocation() {
        SpotBugsParser parser = new SpotBugsParser(Map::of);
        Finding finding = new Finding(10, 2, "HIGH", "High");
        var first = new SpotBugsParser.Notice(parser, finding, 2, 2);
        var duplicate = new SpotBugsParser.Notice(parser, new Finding(10, 2, "HIGH", "High"), 2, 2);
        var differentFinding = new SpotBugsParser.Notice(parser, new Finding(20, 2, "HIGH", "High"), 2, 2);
        var differentLocation = new SpotBugsParser.Notice(parser, finding, 3, 4);

        assertTrue(first.equals(first));
        assertEquals(first, duplicate);
        assertEquals(first.hashCode(), duplicate.hashCode());
        assertNotEquals(first, differentFinding);
        assertNotEquals(first, differentLocation);
        assertFalse(first.equals(null));
    }

    @Test
    void nativeErrorStripCombinesWarningsAndClearsMarkers() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RSyntaxTextArea area = new RSyntaxTextArea("a\nb\nc");
            SpotBugsParser parser = new SpotBugsParser(() -> Map.of(2, 10, 3, 20));
            area.addParser(parser);
            ErrorStrip strip = new SpotBugsErrorStrip(area);
            strip.addNotify();
            try {
                parser.setFindings(List.of(new Finding(10, 18, "LOW", "Low"),
                        new Finding(10, 2, "HIGH", "High"), new Finding(20, 7, "SCARY", "Scary")));
                area.forceReparsing(parser);
                assertEquals(2, strip.getComponentCount());
                assertTrue(java.util.Arrays.stream(strip.getComponents())
                        .map(JComponent.class::cast).map(JComponent::getToolTipText)
                        .anyMatch(tooltip -> tooltip.contains("HIGH") && tooltip.contains("LOW")));
                parser.setFindings(List.of());
                area.forceReparsing(parser);
                assertEquals(0, strip.getComponentCount());
            } finally {
                strip.removeNotify();
                area.removeParser(parser);
            }
        });
    }
}
