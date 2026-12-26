package org.jd.gui.util.parser.spotbugs;

import edu.umd.cs.findbugs.BugRankCategory;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.parser.AbstractParser;
import org.fife.ui.rsyntaxtextarea.parser.DefaultParseResult;
import org.fife.ui.rsyntaxtextarea.parser.DefaultParserNotice;
import org.fife.ui.rsyntaxtextarea.parser.ParseResult;
import org.fife.ui.rsyntaxtextarea.parser.ParserNotice.Level;
import org.jd.gui.util.parser.spotbugs.SpotBugsAnalyzer.Finding;

import java.awt.Color;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.function.Supplier;

/** Adapts the cached results to RSyntaxTextArea's right-hand overview gutter. */
public final class SpotBugsParser extends AbstractParser {

    private final Supplier<Map<Integer, Integer>> lineNumbers;
    private List<Finding> findings = List.of();

    public SpotBugsParser(Supplier<Map<Integer, Integer>> lineNumbers) {
        this.lineNumbers = lineNumbers;
    }

    public void setFindings(List<Finding> findings) {
        this.findings = findings.stream().sorted(Comparator.comparingInt(Finding::rank)).toList();
    }

    @Override
    public ParseResult parse(RSyntaxDocument doc, String style) {
        DefaultParseResult result = new DefaultParseResult(this);
        int lineCount = doc.getDefaultRootElement().getElementCount();
        result.setParsedLines(0, lineCount - 1);
        if (findings.isEmpty()) {
            return result;
        }

        // Only use recorded bytecode-to-editor mappings; guessing based on physical
        // line numbers can highlight unrelated code after switching decompilers.
        Map<Integer, Integer> displayLines = new HashMap<>();
        lineNumbers.get().forEach((display, source) -> {
            if (display > 0 && display <= lineCount && source > 0) {
                displayLines.merge(source, display, Math::min);
            }
        });
        for (Finding finding : findings) {
            Integer line = displayLines.get(finding.sourceLine());
            if (line != null) {
                // ErrorStrip positions and groups notices using one-based line numbers.
                // Supply the exact document offset for its click-to-navigate path.
                int offset = doc.getDefaultRootElement().getElement(line - 1).getStartOffset();
                result.addNotice(new Notice(this, finding, line, offset));
            }
        }
        return result;
    }

    static final class Notice extends DefaultParserNotice {
        private final Finding finding;
        private final BugRankCategory severity;

        Notice(SpotBugsParser parser, Finding finding, int line, int offset) {
            super(parser, "SpotBugs [" + finding.type() + ", " + BugRankCategory.getRank(finding.rank())
                    + ", rank " + finding.rank() + "]: " + finding.message(), line, offset, 0);
            this.finding = finding;
            this.severity = BugRankCategory.getRank(finding.rank());
            setLevel(Level.WARNING);
            setColor(color(severity));
            setShowInEditor(false);
        }

        @Override
        public boolean equals(Object other) {
            return this == other || other instanceof Notice notice && super.equals(other) && finding.equals(notice.finding);
        }

        @Override
        public int hashCode() {
            return super.hashCode();
        }

        Finding finding() {
            return finding;
        }

        BugRankCategory severity() {
            return severity;
        }
    }

    static Color color(BugRankCategory severity) {
        return switch (severity) {
            case SCARIEST -> new Color(0xE05252);
            case SCARY -> new Color(0xE89020);
            case TROUBLING -> new Color(0xC6AB27);
            case OF_CONCERN -> new Color(0x3D91D9);
        };
    }
}
