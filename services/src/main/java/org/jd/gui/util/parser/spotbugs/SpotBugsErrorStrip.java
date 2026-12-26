package org.jd.gui.util.parser.spotbugs;

import org.fife.ui.rsyntaxtextarea.ErrorStrip;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.parser.ParserNotice;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** An RSTA overview strip with severity-colored bugs beside the usual compiler rectangles. */
public final class SpotBugsErrorStrip extends ErrorStrip {

    private static final long serialVersionUID = 1L;
    private static final int MARKER_HEIGHT = 15;
    private static final int BUG_WIDTH = 14;
    private static final int COMPILER_WIDTH = 10;
    private static final int COMPILER_HEIGHT = 5;
    private static final int GAP = 2;
    private static final int MARKER_WIDTH = BUG_WIDTH + GAP + COMPILER_WIDTH;
    private static final int STRIP_WIDTH = MARKER_WIDTH + 4;

    private final RSyntaxTextArea area;
    private final transient Map<Integer, SpotBugsParser.Notice> bugsByLine = new HashMap<>();
    private final transient Map<Integer, ParserNotice> compilerByLine = new HashMap<>();

    public SpotBugsErrorStrip(RSyntaxTextArea area) {
        super(area);
        this.area = area;
        setMarkerToolTipProvider(SpotBugsErrorStrip::markerTooltip);
    }

    @Override
    public Dimension getPreferredSize() {
        Dimension size = super.getPreferredSize();
        if (area != null && area.getParserNotices().stream().anyMatch(SpotBugsParser.Notice.class::isInstance)) {
            size.width = STRIP_WIDTH;
        }
        return size;
    }

    @Override
    public void doLayout() {
        super.doLayout();
        bugsByLine.clear();
        compilerByLine.clear();
        collectNotices();

        // RSTA 4.1's marker painting hook is public API; its native marker children
        // are normally 10x5. Give them space for the bug glyph, leaving the native
        // layout, hover handling, grouping and navigation intact.
        for (Component marker : getComponents()) {
            if (bugsByLine.isEmpty()) {
                marker.setSize(COMPILER_WIDTH, COMPILER_HEIGHT);
            } else {
                int y = Math.clamp(marker.getY() - (MARKER_HEIGHT - COMPILER_HEIGHT) / 2L,
                        0, Math.max(0, getHeight() - MARKER_HEIGHT));
                marker.setBounds(marker.getX(), y, MARKER_WIDTH, MARKER_HEIGHT);
            }
        }
    }

    private void collectNotices() {
        for (ParserNotice notice : area.getParserNotices()) {
            if (notice instanceof SpotBugsParser.Notice bug) {
                bugsByLine.merge(bug.getLine(), bug,
                        (first, second) -> first.finding().rank() <= second.finding().rank() ? first : second);
            } else if (notice.getLevel().isEqualToOrWorseThan(getLevelThreshold())) {
                compilerByLine.merge(notice.getLine(), notice, (first, second) ->
                        first.getLevel().getNumericValue() <= second.getLevel().getNumericValue() ? first : second);
            }
        }
    }

    @Override
    protected void paintParserNoticeMarker(Graphics2D graphics, ParserNotice notice, int width, int height) {
        if (width < MARKER_WIDTH) {
            super.paintParserNoticeMarker(graphics, notice, width, height);
            return;
        }

        SpotBugsParser.Notice bug = bugsByLine.get(notice.getLine());
        if (bug != null) {
            paintBug(graphics, bug.getColor(), getBackground(), 0, (height - BUG_WIDTH) / 2);
        }

        // The native strip chooses one notice per line. Preserve both kinds when
        // a compiler error/warning and a SpotBugs finding occupy that same line.
        ParserNotice compiler = notice instanceof SpotBugsParser.Notice
                ? compilerByLine.get(notice.getLine()) : notice;
        if (compiler != null) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.translate(BUG_WIDTH + GAP, (height - COMPILER_HEIGHT) / 2);
                super.paintParserNoticeMarker(g, compiler, COMPILER_WIDTH, COMPILER_HEIGHT);
            } finally {
                g.dispose();
            }
        }
    }

    private static void paintBug(Graphics2D graphics, Color color, Color background, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);
            g.setStroke(new BasicStroke(1.35f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

            Path2D legs = new Path2D.Float();
            legs.moveTo(5, 5); legs.lineTo(1.5, 3.5);
            legs.moveTo(4, 7.5); legs.lineTo(0.9, 7.5);
            legs.moveTo(5, 10); legs.lineTo(1.5, 12);
            legs.moveTo(9, 5); legs.lineTo(12.5, 3.5);
            legs.moveTo(10, 7.5); legs.lineTo(13.1, 7.5);
            legs.moveTo(9, 10); legs.lineTo(12.5, 12);
            legs.moveTo(5.8, 3); legs.lineTo(4.5, 0.9);
            legs.moveTo(8.2, 3); legs.lineTo(9.5, 0.9);
            g.draw(legs);
            g.fill(new Ellipse2D.Float(4.6f, 2.2f, 4.8f, 4.2f));
            g.fill(new Ellipse2D.Float(3.2f, 4.6f, 7.6f, 8.3f));
            g.setColor(background);
            g.setStroke(new BasicStroke(0.85f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawLine(7, 6, 7, 11);
        } finally {
            g.dispose();
        }
    }

    static String markerTooltip(List<ParserNotice> notices) {
        StringBuilder html = new StringBuilder("<html>");
        boolean first = true;
        for (ParserNotice notice : notices) {
            if (!first) {
                html.append("<br>");
            }
            first = false;
            if (notice instanceof SpotBugsParser.Notice bug) {
                SpotBugsAnalyzer.Finding finding = bug.finding();
                html.append("<b>SpotBugs — ").append(escapeHtml(finding.type())).append("</b><br>")
                        .append("Severity: ").append(escapeHtml(bug.severity().toString()))
                        .append(" (rank ").append(finding.rank()).append(")<br>")
                        .append("<div style='width: 350px'>")
                        .append(escapeHtml(finding.message())).append("</div>");
            } else {
                html.append(escapeHtml(notice.getMessage()));
            }
        }
        return html.append("</html>").toString();
    }

    private static String escapeHtml(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
