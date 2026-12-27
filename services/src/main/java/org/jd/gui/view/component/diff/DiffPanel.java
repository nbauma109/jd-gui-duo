/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.function.Predicate;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JViewport;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rsyntaxtextarea.Theme;
import org.fife.ui.rtextarea.RTextScrollPane;


/**
 * Read-only, side-by-side syntax comparison. Construct and use on the Swing
 * event dispatch thread. Listen for changes to the "comparing" property
 * to read results or a failure after background computation.
 */
public class DiffPanel extends JPanel {

	private static final long serialVersionUID = 1L;
    private static final DiffAlgorithm DEFAULT_ALGORITHM = new MyersDiffAlgorithm();
	private static final String COMPARING_PROPERTY = "comparing";
	private static final Color INSERTED_LIGHT = new Color(229, 242, 229);
	private static final Color DELETED_LIGHT = new Color(255, 229, 229);
	private static final Color CHANGED_LIGHT = new Color(229, 242, 255);
	private static final Color INSERTED_DARK = new Color(40, 80, 40);
	private static final Color DELETED_DARK = new Color(80, 40, 40);
	private static final Color CHANGED_DARK = new Color(40, 70, 100);
	private static final Color INSERTED_EDGE = new Color(0x269453);
	private static final Color DELETED_EDGE = new Color(0xd34754);
	private static final Color CHANGED_EDGE = new Color(0x3984d8);

	private transient Map<String, String> preferences = Map.of();
	private final Side left = new Side();
	private final Side right = new Side();
	private final Comparison split = new Comparison();
	private final Overview overview = new Overview();
	private final JButton previous = DiffIcon.PREVIOUS.button("Previous");
	private final JButton next = DiffIcon.NEXT.button("Next");
	private final JCheckBox ignoreWhitespace = new JCheckBox("Ignore whitespace", true);
	private final JComboBox<DiffAlgorithmType> algorithmSelector = new JComboBox<>(DiffAlgorithmType.values());
	private final JLabel status = new JLabel("Select two texts");
	private boolean updatingAlgorithmSelector;
	private static final int MAX_INLINE_DIFF_CHARS = 2000;
	private static final int MAX_INLINE_DIFF_TOKENS = 400;
	private static final int MAX_INLINE_WORK_PER_REFRESH = 1_000_000;
	private transient DiffAlgorithm algorithm = DEFAULT_ALGORITHM;
	private transient SwingWorker<ComparisonResult, Void> worker;
	private transient List<Difference> differences = List.of();
	private transient List<Difference> allDifferences = List.of();

	private record ComparisonResult(List<Difference> all, List<Difference> visible) {}
	private int current = -1;
	private boolean syncing;
	private Side lastScrolled = left;
	private Throwable failure;
	private int pendingRestoreScrollY = -1;
	private Color addedFill;
	private Color removedFill;
	private Color changedFill;


	/**
	 * Creates an empty comparison using {@link MyersDiffAlgorithm}.
	 * When both panes use XML syntax, the default comparison prefers
	 * whole elements for otherwise equivalent insertions and deletions.
	 */
	public DiffPanel() {
		super(new BorderLayout());
		JPanel navigation = new JPanel(new FlowLayout(FlowLayout.LEADING));
		previous.addActionListener(e -> selectDifference(current - 1));
		next.addActionListener(e -> selectDifference(current + 1));
		previous.setEnabled(false);
		next.setEnabled(false);
		navigation.add(previous);
		navigation.add(next);
		navigation.add(status);
		JCheckBox whitespace = new JCheckBox("Show whitespace");
		whitespace.addItemListener(e -> {
			left.showWhitespace(whitespace.isSelected());
			right.showWhitespace(whitespace.isSelected());
		});
		navigation.add(whitespace);
		ignoreWhitespace.addItemListener(e -> {
			pendingRestoreScrollY = left.scroll.getVerticalScrollBar().getValue();
			refresh();
		});
		navigation.add(ignoreWhitespace);
		algorithmSelector.setToolTipText("Diff algorithm (temporary for this window)");
		algorithmSelector.getAccessibleContext().setAccessibleName("Diff algorithm");
		algorithmSelector.addActionListener(e -> {
			if (updatingAlgorithmSelector) {
				return;
			}
			DiffAlgorithmType selected = (DiffAlgorithmType) algorithmSelector.getSelectedItem();
			if (selected != null) {
				pendingRestoreScrollY = left.scroll.getVerticalScrollBar().getValue();
				algorithm = selected.create();
				refresh();
			}
		});
		navigation.add(algorithmSelector);
		add(navigation, BorderLayout.NORTH);
		add(split);
		add(overview, BorderLayout.LINE_END);
		left.scroll.getVerticalScrollBar().addAdjustmentListener(e -> sync(left, right));
		right.scroll.getVerticalScrollBar().addAdjustmentListener(e -> sync(right, left));
		DiffKeyBinding.PREVIOUS_DIFFERENCE.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, () -> {
			if (current > 0) {
				selectDifference(current - 1);
			}
		});
		DiffKeyBinding.NEXT_DIFFERENCE.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, () -> {
			if (current + 1 < differences.size()) {
				selectDifference(current + 1);
			}
		});
	}


	@Override
	@SuppressWarnings("java:S2589") // JPanel super() calls updateUI() before field initializers run
	public void updateUI() {
		super.updateUI();
		if (left != null) {
			DiffKeyBinding.PREVIOUS_DIFFERENCE.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
			DiffKeyBinding.NEXT_DIFFERENCE.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
			left.refreshShortcuts();
			right.refreshShortcuts();
		}
	}


	public void setPreferences(Map<String, String> preferences) {
		this.preferences = Map.copyOf(preferences);
		left.refreshShortcuts();
		right.refreshShortcuts();
	}


	/**
	 * Applies an {@link RSyntaxTextArea} {@link Theme} to both diff panes.
	 * The caller owns theme selection (for example, switching between light
	 * and dark themes).
	 *
	 * @param theme The theme to apply.
	 */
	public void applyTheme(Theme theme) {
		Objects.requireNonNull(theme);
		theme.apply(left.area);
		theme.apply(right.area);
		left.area.setHighlightCurrentLine(false);
		right.area.setHighlightCurrentLine(false);
		refreshAppearance();
	}


	/**
	 * Sets the font used by both diff editor panes and refreshes line
	 * highlights and connectors.
	 *
	 * @param font The editor font to apply.
	 */
	public void setEditorFont(Font font) {
		Objects.requireNonNull(font);
		applyEditorFont(left, font);
		applyEditorFont(right, font);
		refreshAppearance();
	}


	/**
	 * Applies editor highlight colors (selected word, search mark-all, and
	 * text selection) to both diff panes.
	 */
	public void setHighlightColors(boolean markOccurrences, Color markOccurrencesColor,
			Color searchHighlightColor, Color selectionColor) {
		for (Side side : List.of(left, right)) {
			side.area.setMarkOccurrences(markOccurrences);
			if (markOccurrencesColor != null) {
				side.area.setMarkOccurrencesColor(markOccurrencesColor);
			}
			if (searchHighlightColor != null) {
				side.area.setMarkAllHighlightColor(searchHighlightColor);
			}
			if (selectionColor != null) {
				side.area.setSelectionColor(selectionColor);
			}
		}
	}


	/**
	 * Sets custom background fill colors for added, removed, and changed diff
	 * sections. Passing {@code null} restores the theme-aware defaults.
	 */
	public void setDiffColors(Color added, Color removed, Color changed) {
		this.addedFill = added;
		this.removedFill = removed;
		this.changedFill = changed;
		refreshAppearance();
	}


	private static void applyEditorFont(Side side, Font font) {
		side.area.setFont(font);
		if (!font.isBold()) {
			var scheme = side.area.getSyntaxScheme();
			for (int i = 0; i < scheme.getStyleCount(); i++) {
				var style = scheme.getStyle(i);
				if (style != null && style.font != null && style.font.isBold()) {
					style.font = style.font.deriveFont(style.font.getStyle() & ~Font.BOLD);
				}
			}
		}
		side.scroll.getGutter().setLineNumberFont(font);
	}


	private void refreshAppearance() {
		left.paintedEnd = 0;
		right.paintedEnd = 0;
		left.updateHighlights();
		right.updateHighlights();
		split.repaint();
		overview.repaint();
	}


	private boolean isDarkEditorBackground() {
		Color bg = left.area.getBackground();
		if (bg == null) {
			return false;
		}
		double luminance = 0.2126 * bg.getRed() + 0.7152 * bg.getGreen() + 0.0722 * bg.getBlue();
		return luminance < 128;
	}


	/**
	 * Replaces the comparison strategy and recomputes any current comparison.
	 * The panel displays the supplied strategy's ranges without adjustment.
	 *
	 * @param algorithm Line comparison strategy.
	 */
	public static DiffAlgorithm defaultAlgorithm() {
		return DEFAULT_ALGORITHM;
	}


	public void setDiffAlgorithm(DiffAlgorithm algorithm) {
		this.algorithm = Objects.requireNonNull(algorithm);
		syncAlgorithmSelector(algorithm);
		refresh();
	}


	private void syncAlgorithmSelector(DiffAlgorithm algorithm) {
		DiffAlgorithmType type = switch (algorithm) {
			case MyersDiffAlgorithm _ -> DiffAlgorithmType.MYERS;
			case HuntSzymanskiDiffAlgorithm _ -> DiffAlgorithmType.HUNT_SZYMANSKI;
			case PatienceDiffAlgorithm _ -> DiffAlgorithmType.PATIENCE;
			case HistogramDiffAlgorithm _ -> DiffAlgorithmType.HISTOGRAM;
			default -> null;
		};
		if (type != null && algorithmSelector.getSelectedItem() != type) {
			updatingAlgorithmSelector = true;
			try {
				algorithmSelector.setSelectedItem(type);
			} finally {
				updatingAlgorithmSelector = false;
			}
		}
	}


	/**
	 * Sets both inputs and compares them in a single update.
	 *
	 * @param original Original text.
	 * @param originalStyle Original syntax style.
	 * @param originalTitle Original heading.
	 * @param revised Revised text.
	 * @param revisedStyle Revised syntax style.
	 * @param revisedTitle Revised heading.
	 */
	public void setLeftAndRight(String original, String originalStyle, String originalTitle,
			String revised, String revisedStyle, String revisedTitle) {
		Objects.requireNonNull(original, "original");
		Objects.requireNonNull(revised, "revised");
		pendingRestoreScrollY = -1;
		left.setContent(original, originalStyle, originalTitle);
		right.setContent(revised, revisedStyle, revisedTitle);
		refresh();
	}


	/**
	 * Replaces the original text and compares if both sides are available.
	 *
	 * @param text Original text.
	 * @param style Syntax style.
	 * @param title Heading.
	 */
	public void setLeft(String text, String style, String title) {
		pendingRestoreScrollY = -1;
		left.setContent(text, style, title);
		refresh();
	}


	/**
	 * Replaces the revised text and compares if both sides are available.
	 *
	 * @param text Revised text.
	 * @param style Syntax style.
	 * @param title Heading.
	 */
	public void setRight(String text, String style, String title) {
		pendingRestoreScrollY = -1;
		right.setContent(text, style, title);
		refresh();
	}


	/**
	 * Returns whether a comparison is pending.
	 *
	 * @return Whether the panel is comparing.
	 */
	public boolean isComparing() {
		return worker != null;
	}


	/**
	 * Returns the last failure, cleared when starting a comparison.
	 *
	 * @return The failure or null.
	 */
	public Throwable getFailure() {
		return failure;
	}


	/**
	 * Returns the most recent changes, empty while computing.
	 *
	 * @return Immutable list of changes.
	 */
	public List<Difference> getDifferences() {
		return differences;
	}


	/**
	 * Navigates to a change in both panes.
	 *
	 * @param index Zero-based index in the current result.
	 */
	public void selectDifference(int index) {
		Difference change = differences.get(index);
		current = index;
		previous.setEnabled(index > 0);
		next.setEnabled(index + 1 < differences.size());
		status.setText((index + 1) + " / " + differences.size());
		syncing = true;
		try {
			int[] columns = isSingleLineReplacement(change) ?
				prefixEnds(left.lines.get(change.getLeftStart()), right.lines.get(change.getRightStart())) :
				new int[2];
			left.reveal(change.getLeftStart(), change.getLeftEnd(), columns[0]);
			right.reveal(change.getRightStart(), change.getRightEnd(), columns[1]);
			split.repaint();
			overview.repaint();
		} finally {
			syncing = false;
		}
	}


	/** Cancels outstanding comparison work when the viewer is closed. */
	public void cancelComparison() {
		SwingWorker<?, ?> old = worker;
		if (old != null) {
			worker = null;
			old.cancel(true);
			status.setText("Comparison cancelled");
			firePropertyChange(COMPARING_PROPERTY, true, false);
		}
	}


	@Override
	public void removeNotify() {
		cancelComparison();
		super.removeNotify();
	}


	private void refresh() {
		boolean pending = isComparing();
		SwingWorker<?, ?> old = worker;
		worker = null;
		if (old != null) {
			old.cancel(true);
		}
		failure = null;
		differences = List.of();
		allDifferences = List.of();
		current = -1;
		previous.setEnabled(false);
		next.setEnabled(false);
		left.pendingStart = -1;
		right.pendingStart = -1;
		left.clearHighlights();
		right.clearHighlights();
		split.repaint();
		overview.repaint();
		List<String> a = left.lines;
		List<String> b = right.lines;
		if (a == null || b == null) {
			return;
		}
		boolean ignore = ignoreWhitespace.isSelected();
		DiffAlgorithm strategy = algorithm;
		boolean alignXml = strategy == DEFAULT_ALGORITHM &&
			SyntaxConstants.SYNTAX_STYLE_XML.equals(left.area.getSyntaxEditingStyle()) &&
			SyntaxConstants.SYNTAX_STYLE_XML.equals(right.area.getSyntaxEditingStyle());
		status.setText("Comparing…");
		worker = createWorker(a, b, ignore, strategy, alignXml);
		worker.execute();
		firePropertyChange(COMPARING_PROPERTY, pending, true);
	}


	private SwingWorker<ComparisonResult, Void> createWorker(List<String> a, List<String> b,
			boolean ignore, DiffAlgorithm strategy, boolean alignXml) {
		return new SwingWorker<>() {
			@Override
			protected ComparisonResult doInBackground() {
				List<String> original = ignore ? withoutWhitespace(a) : a;
				List<String> revised = ignore ? withoutWhitespace(b) : b;
				List<Difference> all = List.copyOf(strategy.compare(original, revised));
				if (alignXml) {
					all = XmlDiffAlignment.align(a, b, all);
				}
				else if (ignore) {
					all = coalesceReflowEdits(original, revised, all);
				}
				validateRanges(all, a.size(), b.size());
				List<Difference> visible = ignore ? dropWhitespaceOnly(original, revised, all) : all;
				return new ComparisonResult(all, visible);
			}

			@Override
			protected void done() {
				finishComparison(this);
			}
		};
	}


	private void finishComparison(SwingWorker<ComparisonResult, Void> source) {
		if (worker != source) {
			return;
		}
		try {
			ComparisonResult result = source.get();
			allDifferences = result.all();
			display(result.visible());
		} catch (ExecutionException e) {
			failure = e.getCause();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			failure = e;
		}
		if (failure != null) {
			status.setText("Comparison failed");
			pendingRestoreScrollY = -1;
		}
		worker = null;
		if (pendingRestoreScrollY >= 0) {
			restoreScrollPosition();
		}
		else if (differences.isEmpty()) {
			sync(lastScrolled, lastScrolled == left ? right : left);
		}
		firePropertyChange(COMPARING_PROPERTY, true, false);
	}


	private void restoreScrollPosition() {
		int savedY = pendingRestoreScrollY;
		pendingRestoreScrollY = -1;
		syncing = true;
		try {
			left.scroll.getVerticalScrollBar().setValue(savedY);
		} finally {
			syncing = false;
		}
		sync(left, right);
		split.repaint();
		overview.repaint();
	}


	// Keep one comparison key per source line so providers return original coordinates.
	private static List<String> withoutWhitespace(List<String> lines) {
		List<String> keys = new ArrayList<>(lines.size());
		for (String line : lines) {
			if (Thread.currentThread().isInterrupted()) {
				throw new CancellationException();
			}
			StringBuilder key = new StringBuilder(line.length());
			for (int i = 0; i < line.length(); i++) {
				char ch = line.charAt(i);
				if (!Character.isWhitespace(ch)) {
					key.append(ch);
				}
			}
			keys.add(key.length() == line.length() ? line : key.toString());
		}
		return List.copyOf(keys);
	}


	// Merge a pure deletion/insertion with a nearby edit when the combined
	// whitespace-normalized range matches across line breaks (e.g. wrapped
	// signatures, chained calls, or brace placement differences).
	private static List<Difference> coalesceReflowEdits(List<String> original, List<String> revised,
			List<Difference> changes) {
		if (changes.size() < 2) {
			return changes;
		}
		List<Difference> result = new ArrayList<>(changes.size());
		int i = 0;
		while (i < changes.size()) {
			Difference curr = changes.get(i);
			if (i + 1 < changes.size()) {
				Difference merged = tryCoalesceReflowEdit(original, revised, curr, changes.get(i + 1));
				if (merged != null) {
					result.add(merged);
					i += 2;
					continue;
				}
			}
			result.add(curr);
			i++;
		}
		return result.size() == changes.size() ? changes : List.copyOf(result);
	}


	private static Difference tryCoalesceReflowEdit(List<String> original, List<String> revised,
			Difference first, Difference second) {
		int gap = second.getLeftStart() - first.getLeftEnd();
		if (gap <= 0 || gap > 2) {
			return null;
		}
		boolean canMerge = (isPureDelete(first) && !isPureDelete(second))
			|| (isPureInsert(first) && !isPureInsert(second));
		if (!canMerge) {
			return null;
		}
		Difference merged = new Difference(first.getLeftStart(), second.getLeftEnd(),
			first.getRightStart(), second.getRightEnd());
		Difference trimmed = trimWhitespaceEdges(original, revised, merged);
		return trimmed == merged ? null : merged;
	}


	private static boolean isPureDelete(Difference d) {
		return d.getRightStart() == d.getRightEnd();
	}


	private static boolean isPureInsert(Difference d) {
		return d.getLeftStart() == d.getLeftEnd();
	}


	// Trim leading and trailing line groups whose joined non-whitespace text
	// matches across line breaks. If the entire hunk matches, drop it completely.
	private static List<Difference> dropWhitespaceOnly(List<String> original, List<String> revised,
			List<Difference> changes) {
		List<Difference> filtered = new ArrayList<>(changes.size());
		for (Difference d : changes) {
			Difference trimmed = trimWhitespaceEdges(original, revised, d);
			if (trimmed != null) {
				filtered.add(trimmed);
			}
		}
		return filtered.equals(changes) ? changes : List.copyOf(filtered);
	}


	private static Difference trimWhitespaceEdges(List<String> original, List<String> revised, Difference d) {
		int le = d.getLeftEnd();
		int re = d.getRightEnd();

		int[] start = trimLeadingGroups(original, d.getLeftStart(), le, revised, d.getRightStart(), re);
		int ls = start[0];
		int rs = start[1];
		int[] end = trimTrailingGroups(original, ls, le, revised, rs, re);
		le = end[0];
		re = end[1];

		// Trim blank lines left at the edges of a replacement hunk.
		if (ls < le && rs < re) {
			int[] leftRange = trimBlankEdges(original, ls, le);
			int[] rightRange = trimBlankEdges(revised, rs, re);
			ls = leftRange[0];
			le = leftRange[1];
			rs = rightRange[0];
			re = rightRange[1];
		}
		if (ls == le && rs == re) {
			return null;
		}
		if (ls == d.getLeftStart() && le == d.getLeftEnd() && rs == d.getRightStart() && re == d.getRightEnd()) {
			return d;
		}
		return new Difference(ls, le, rs, re);
	}


	private static int[] trimLeadingGroups(List<String> original, int ls, int le,
			List<String> revised, int rs, int re) {
		while (ls < le && rs < re) {
			int[] next = matchLeadingLineGroup(original, ls, le, revised, rs, re);
			if (next.length == 0) {
				break;
			}
			ls = next[0];
			rs = next[1];
		}
		return new int[] {ls, rs};
	}


	private static int[] trimTrailingGroups(List<String> original, int ls, int le,
			List<String> revised, int rs, int re) {
		while (ls < le && rs < re) {
			int[] prev = matchTrailingLineGroup(original, ls, le, revised, rs, re);
			if (prev.length == 0) {
				break;
			}
			le = prev[0];
			re = prev[1];
		}
		return new int[] {le, re};
	}


	private static int[] trimBlankEdges(List<String> lines, int start, int end) {
		while (start < end && lines.get(start).isEmpty()) {
			start++;
		}
		while (start < end && lines.get(end - 1).isEmpty()) {
			end--;
		}
		return new int[] {start, end};
	}


	private static int[] matchLeadingLineGroup(List<String> original, int ls, int le,
			List<String> revised, int rs, int re) {
		StringBuilder leftBuf = new StringBuilder(original.get(ls));
		StringBuilder rightBuf = new StringBuilder(revised.get(rs));
		int i = ls + 1;
		int j = rs + 1;
		while (true) {
			int cmp = compareBuffers(leftBuf, rightBuf);
			if (cmp == 0) {
				return new int[] {i, j};
			}
			if (cmp == Integer.MAX_VALUE) {
				return new int[0];
			}
			if (cmp < 0 && i < le) {
				leftBuf.append(original.get(i++));
			}
			else if (cmp > 0 && j < re) {
				rightBuf.append(revised.get(j++));
			}
			else {
				return new int[0];
			}
		}
	}


	private static int[] matchTrailingLineGroup(List<String> original, int ls, int le,
			List<String> revised, int rs, int re) {
		StringBuilder leftAcc = new StringBuilder(original.get(le - 1));
		StringBuilder rightAcc = new StringBuilder(revised.get(re - 1));
		int i = le - 1;
		int j = re - 1;
		while (true) {
			if (leftAcc.compareTo(rightAcc) == 0) {
				return new int[] {i, j};
			}
			if (leftAcc.length() < rightAcc.length() && endsWith(rightAcc, leftAcc) && i > ls) {
				leftAcc.insert(0, original.get(--i));
			}
			else if (rightAcc.length() < leftAcc.length() && endsWith(leftAcc, rightAcc) && j > rs) {
				rightAcc.insert(0, revised.get(--j));
			}
			else {
				return new int[0];
			}
		}
	}


	private static boolean endsWith(CharSequence text, CharSequence suffix) {
		int offset = text.length() - suffix.length();
		if (offset < 0) {
			return false;
		}
		for (int k = 0; k < suffix.length(); k++) {
			if (text.charAt(offset + k) != suffix.charAt(k)) {
				return false;
			}
		}
		return true;
	}


	private static int compareBuffers(CharSequence a, CharSequence b) {
		int min = Math.min(a.length(), b.length());
		for (int k = 0; k < min; k++) {
			if (a.charAt(k) != b.charAt(k)) {
				return Integer.MAX_VALUE;
			}
		}
		if (a.length() == b.length()) {
			return 0;
		}
		return a.length() < b.length() ? -1 : 1;
	}


	private static void validateRanges(List<Difference> result, int a, int b) {
		int x = 0;
		int y = 0;
		for (Difference d : result) {
			if (d.getLeftStart() < x || d.getLeftStart() - x != d.getRightStart() - y ||
					d.getLeftEnd() > a || d.getRightEnd() > b) {
				throw new IllegalArgumentException("Invalid difference sequence");
			}
			x = d.getLeftEnd();
			y = d.getRightEnd();
		}
		if (a - x != b - y) {
			throw new IllegalArgumentException("Unpaired trailing lines");
		}
	}


	private void display(List<Difference> result) {
		differences = result;
		left.updateHighlights();
		right.updateHighlights();
		if (result.isEmpty()) {
			status.setText("No differences");
		}
		else if (pendingRestoreScrollY >= 0) {
			int topLine = pendingRestoreScrollY / Math.max(1, left.area.getLineHeight());
			current = Math.min(firstMatching(d -> d.getLeftEnd() > topLine), result.size() - 1);
			previous.setEnabled(current > 0);
			next.setEnabled(current + 1 < result.size());
			status.setText((current + 1) + " / " + result.size());
		}
		else {
			selectDifference(0);
		}
	}


	private static boolean isSingleLineReplacement(Difference d) {
		return d.getLeftEnd() - d.getLeftStart() == 1 && d.getRightEnd() - d.getRightStart() == 1;
	}


	private static boolean isEqualSizeReplacement(Difference d) {
		int leftCount = d.getLeftEnd() - d.getLeftStart();
		return leftCount > 0 && leftCount == d.getRightEnd() - d.getRightStart();
	}


	// Ignored indentation can give the same prefix two different source offsets.
	private int[] prefixEnds(String a, String b) {
		int x = 0;
		int y = 0;
		while (true) {
			if (ignoreWhitespace.isSelected()) {
				while (x < a.length() && Character.isWhitespace(a.charAt(x))) {
					x++;
				}
				while (y < b.length() && Character.isWhitespace(b.charAt(y))) {
					y++;
				}
			}
			if (x == a.length() || y == b.length() || a.codePointAt(x) != b.codePointAt(y)) {
				return new int[] {x, y};
			}
			int length = Character.charCount(a.codePointAt(x));
			x += length;
			y += length;
		}
	}


	private static List<String> sliceTokens(String line, List<int[]> spans) {
		List<String> tokens = new ArrayList<>(spans.size());
		for (int[] span : spans) {
			tokens.add(line.substring(span[0], span[1]));
		}
		return tokens;
	}


	private void sync(Side source, Side target) {
		if (syncing) {
			return;
		}
		lastScrolled = source;
		if (isComparing()) {
			return;
		}
		syncing = true;
		try {
			double line = source.scroll.getVerticalScrollBar().getValue() / (double)source.area.getLineHeight();
			double mapped = mapLine(line, source == left);
			target.scroll.getVerticalScrollBar().setValue((int)Math.round(mapped * target.area.getLineHeight()));
		} finally {
			syncing = false;
		}
	}


	// Interpolate inside replacements and preserve the offset in unchanged runs.
	double mapLine(double line, boolean fromLeft) {
		List<Difference> mapping = allDifferences.isEmpty() ? differences : allDifferences;
		if (mapping.isEmpty()) {
			return line;
		}
		int index = firstMatching(mapping, d -> (fromLeft ? d.getLeftEnd() : d.getRightEnd()) > line);
		if (index == mapping.size()) {
			return line + (fromLeft ? 1 : -1) * (right.lines.size() - left.lines.size());
		}
		Difference d = mapping.get(index);
		int start = fromLeft ? d.getLeftStart() : d.getRightStart();
		int otherStart = fromLeft ? d.getRightStart() : d.getLeftStart();
		if (line < start) {
			return line + otherStart - start;
		}
		int end = fromLeft ? d.getLeftEnd() : d.getRightEnd();
		int otherEnd = fromLeft ? d.getRightEnd() : d.getLeftEnd();
		return otherStart + (line - start) * (otherEnd - otherStart) / (end - start);
	}


	// Both sets of coordinates are monotonic, including empty ranges.
	private int firstMatching(Predicate<Difference> condition) {
		return firstMatching(differences, condition);
	}


	private static int firstMatching(List<Difference> list, Predicate<Difference> condition) {
		int low = 0;
		int high = list.size();
		while (low < high) {
			int mid = (low + high) >>> 1;
			if (condition.test(list.get(mid))) {
				high = mid;
			}
			else {
				low = mid + 1;
			}
		}
		return low;
	}


	private static Color colorFor(Difference d) {
		if (d.getLeftStart() == d.getLeftEnd()) {
			return INSERTED_EDGE;
		}
		return d.getRightStart() == d.getRightEnd() ? DELETED_EDGE : CHANGED_EDGE;
	}


	private Color fillColorFor(Difference d) {
		boolean dark = isDarkEditorBackground();
		if (d.getLeftStart() == d.getLeftEnd()) {
			if (addedFill != null) {
				return addedFill;
			}
			return dark ? INSERTED_DARK : INSERTED_LIGHT;
		}
		if (d.getRightStart() == d.getRightEnd()) {
			if (removedFill != null) {
				return removedFill;
			}
			return dark ? DELETED_DARK : DELETED_LIGHT;
		}
		if (changedFill != null) {
			return changedFill;
		}
		return dark ? CHANGED_DARK : CHANGED_LIGHT;
	}


	// Draw over the native divider so it remains draggable under any look and feel.
	private final class Comparison extends JSplitPane {

		private static final long serialVersionUID = 1L;


        Comparison() {
			super(HORIZONTAL_SPLIT, left, right);
			setResizeWeight(0.5);
			setDividerSize(32);
		}


		@Override
		protected boolean isPaintingOrigin() {
			return true;
		}


		@Override
		protected void paintChildren(Graphics graphics) {
			super.paintChildren(graphics);
			Graphics2D g = (Graphics2D)graphics.create();
			Graphics original = graphics.create();
			Graphics revised = graphics.create();
			try {
				Rectangle a = left.boundsIn(this);
				Rectangle b = right.boundsIn(this);
				int x = left.getX() + left.getWidth();
				int width = right.getX() - x;
				original.clipRect(a.x, a.y, a.width, a.height);
				revised.clipRect(b.x, b.y, b.width, b.height);
				int top = Math.max(a.y, b.y);
				int bottom = Math.max(a.y + a.height, b.y + b.height);
				int edge = a.x + a.width;
				g.clipRect(edge, top, b.x - edge, Math.min(a.y + a.height, b.y + b.height) - top);
				g.setColor(getBackground());
				g.fillRect(x, top, width, bottom - top);
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				int first = firstMatching(d -> a.y + left.y(d.getLeftEnd()) >= top ||
					b.y + right.y(d.getRightEnd()) >= top);
				for (int i = first; i < differences.size(); i++) {
					Difference d = differences.get(i);
					int y1 = a.y + left.y(d.getLeftStart());
					int y2 = a.y + left.y(d.getLeftEnd());
					int y3 = b.y + right.y(d.getRightStart());
					int y4 = b.y + right.y(d.getRightEnd());
					if (Math.min(y1, y3) > bottom) {
						break;
					}
					Color color = colorFor(d);
					Color fill = DiffPanel.this.fillColorFor(d);
					Path2D band = new Path2D.Double();
					double midX = x + width / 2.0;
					double rightX = (double) x + width;
					band.moveTo(x, y1);
					band.curveTo(midX, y1, midX, y3, rightX, y3);
					band.lineTo(rightX, y4);
					band.curveTo(midX, y4, midX, y2, x, y2);
					band.closePath();
					g.setColor(fill);
					g.fill(band);
					Color selectedEdge = isDarkEditorBackground() ? color.brighter() : color.darker();
					g.setColor(i == current ? selectedEdge : color);
					g.setStroke(new BasicStroke(i == current ? 2.0f : 1.0f));
					g.draw(band);
					g.drawLine(edge, y1, x, y1);
					g.drawLine(edge, y2, x, y2);
					g.drawLine(x + width, y3, b.x, y3);
					g.drawLine(x + width, y4, b.x, y4);
					paintEdges(original, a, y1, y2, g.getColor(), i == current);
					paintEdges(revised, b, y3, y4, g.getColor(), i == current);
				}
			} finally {
				original.dispose();
				revised.dispose();
				g.dispose();
			}
		}


		// Draw on row boundaries. An empty range is a single insertion point,
		// including at the first or last pixel of the viewport.
		private void paintEdges(Graphics g, Rectangle view, int start, int end, Color color, boolean selected) {
			g.setColor(color);
			int thickness = selected ? 2 : 1;
			if (start == end) {
				if (start >= view.y && start <= view.y + view.height) {
					int y = Math.min(start, view.y + view.height - thickness);
					g.fillRect(view.x, y, view.width, thickness);
				}
				return;
			}
			g.fillRect(view.x, start, view.width, thickness);
			g.fillRect(view.x, end - thickness, view.width, thickness);
		}
	}


	// The right margin maps the entire revised document, including zero-length deletions.
	private final class Overview extends JComponent {

		private static final long serialVersionUID = 1L;


        Overview() {
			setPreferredSize(new Dimension(13, 0));
			setToolTipText("Jump to a difference");
			addMouseListener(new MouseAdapter() {
				@Override
				public void mousePressed(MouseEvent e) {
					Rectangle bounds = right.boundsIn(Overview.this);
					int first = firstMatching(d -> marker(bounds, d).getMaxY() > e.getY());
					int nextIndex = Math.max(first, current + 1);
					if (nextIndex < differences.size() && marker(bounds, differences.get(nextIndex)).contains(e.getPoint())) {
						selectDifference(nextIndex);
					}
					else if (first < differences.size() &&
							marker(bounds, differences.get(first)).contains(e.getPoint())) {
						selectDifference(first);
					}
				}
			});
			addMouseMotionListener(new MouseAdapter() {
				@Override
				public void mouseMoved(MouseEvent e) {
					Rectangle bounds = right.boundsIn(Overview.this);
					int first = firstMatching(d -> marker(bounds, d).getMaxY() > e.getY());
					boolean hit = first < differences.size()
						&& marker(bounds, differences.get(first)).contains(e.getPoint());
					setCursor(hit ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
				}
			});
		}


		private Rectangle marker(Rectangle bounds, Difference d) {
			double scale = bounds.height / (double)right.area.getLineCount();
			int y = Math.min(bounds.height - 4, (int)(d.getRightStart() * scale));
			int end = Math.max(y + 4, (int)(d.getRightEnd() * scale));
			return new Rectangle(1, bounds.y + y, getWidth() - 2, end - y);
		}


		@Override
		protected void paintComponent(Graphics g) {
			Rectangle bounds = right.boundsIn(this);
			Rectangle clip = g.getClipBounds();
			int i = firstMatching(d -> marker(bounds, d).getMaxY() > clip.y);
			while (i < differences.size()) {
				Rectangle r = marker(bounds, differences.get(i));
				if (r.y >= clip.getMaxY()) {
					break;
				}
				// Changes starting on the same pixel overpaint each other. Only
				// the last can be seen, but the mouse still cycles through all.
				int nextIndex = i + 1;
				if (nextIndex < differences.size() && marker(bounds, differences.get(nextIndex)).y == r.y) {
					nextIndex = firstMatching(d -> marker(bounds, d).y > r.y);
				}
				Difference visible = differences.get(nextIndex - 1);
				Color color = colorFor(visible);
				int height = marker(bounds, visible).height;
				boolean selected = current >= i && current < nextIndex;
				g.setColor(fillColorFor(visible));
				g.fillRect(r.x, r.y, r.width, height);
				Color edgeColor = isDarkEditorBackground() ? color.brighter() : color.darker();
				g.setColor(selected ? edgeColor : color);
				g.drawRect(r.x, r.y, r.width - 1, height - 1);
				i = nextIndex;
			}
			if (current >= 0) {
				Rectangle r = marker(bounds, differences.get(current));
				Color color = colorFor(differences.get(current));
				g.setColor(isDarkEditorBackground() ? color.brighter() : color.darker());
				g.drawRect(r.x - 1, r.y - 1, r.width + 1, r.height + 1);
			}
		}
	}


	private final class Side extends JPanel {

		private static final long serialVersionUID = 1L;
        private final JLabel heading = new JLabel("", SwingConstants.CENTER);
		private final RSyntaxTextArea area = new RSyntaxTextArea();
		private DiffSearchBar search;
		private final List<Object> inlineHighlights = new ArrayList<>();
		private final RTextScrollPane scroll = new RTextScrollPane(area) {
			@Override
			public void doLayout() {
				boolean wasSyncing = syncing;
				syncing = true;
				try {
					super.doLayout();
					// Face the two line-number gutters toward the divider without
					// reversing the text direction or horizontal scrolling.
					if (Side.this == left && getComponentOrientation().isLeftToRight()) {
						Rectangle gutter = getRowHeader().getBounds();
						Rectangle view = getViewport().getBounds();
						Rectangle bar = getVerticalScrollBar().getBounds();
						int x = gutter.x + bar.width;
						getVerticalScrollBar().setLocation(gutter.x, bar.y);
						getViewport().setLocation(x, view.y);
						getRowHeader().setLocation(x + view.width, gutter.y);
						getHorizontalScrollBar().setLocation(x, getHorizontalScrollBar().getY());
					}
					if (pendingStart >= 0) {
						reveal(pendingStart, pendingEnd, pendingColumn);
					}
				} finally {
					syncing = wasSyncing;
				}
			}
		};
		private List<String> lines;
		private int pendingStart = -1;
		private int pendingEnd;
		private int pendingColumn;
		private int paintedStart;
		private int paintedEnd;
		private int inlineWorkRemaining;


		Side() {
			super(new BorderLayout());
			area.setEditable(false);
			area.setHighlightCurrentLine(false);
			heading.putClientProperty("html.disable", Boolean.TRUE);
			heading.setLabelFor(area);
			scroll.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
			scroll.getViewport().addChangeListener(e -> {
				updateHighlights();
				split.repaint();
			});
			add(heading, BorderLayout.NORTH);
			add(scroll);
			DiffSearchBar.installShortcut(area, this::openSearch);
		}


		void refreshShortcuts() {
			DiffKeyBinding.FIND.refresh(area, WHEN_FOCUSED, preferences);
			if (search != null) {
				search.setPreferences(preferences);
			}
		}


		private void openSearch() {
			if (search == null) {
				search = new DiffSearchBar(area, this::closeSearch, preferences);
				add(search, BorderLayout.SOUTH);
				revalidate();
				repaint();
			}
			search.focusQuery();
		}


		private void closeSearch() {
			area.clearMarkAllHighlights();
			remove(search);
			search = null;
			revalidate();
			repaint();
			area.requestFocusInWindow();
		}


		void setContent(String text, String style, String title) {
			String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
			lines = null;
			if (search != null) {
				search.clear();
			}
			heading.setText(title);
			area.setSyntaxEditingStyle(style);
			area.setText(normalized);
			area.discardAllEdits();
			area.setCaretPosition(0);
			lines = normalized.isEmpty() ? List.of() : List.of(normalized.split("\n", -1));
		}


		// Keep just the visible rows plus a screen of slack in each direction.
		private void updateHighlights() {
			if (lines == null || differences.isEmpty()) {
				return;
			}
			Rectangle view = scroll.getViewport().getViewRect();
			int height = area.getLineHeight();
			int first = Math.max(0, (view.y - area.getInsets().top) / height);
			int rows = view.height / height + 2;
			int last = Math.min(lines.size(), first + rows);
			if (view.height <= 0 || (first >= paintedStart && last <= paintedEnd)) {
				return;
			}
			clearHighlights();
			inlineWorkRemaining = MAX_INLINE_WORK_PER_REFRESH;
			paintedStart = Math.max(0, first - rows);
			paintedEnd = Math.min(lines.size(), last + rows);
			boolean original = this == left;
			int index = firstMatching(d -> (original ? d.getLeftEnd() : d.getRightEnd()) > paintedStart);
			for (; index < differences.size(); index++) {
				Difference d = differences.get(index);
				int start = original ? d.getLeftStart() : d.getRightStart();
				if (start >= paintedEnd) {
					break;
				}
				highlightDifference(d, original);
			}
		}


		private void highlightDifference(Difference d, boolean original) {
			int start = original ? d.getLeftStart() : d.getRightStart();
			int end = original ? d.getLeftEnd() : d.getRightEnd();
			if (!isEqualSizeReplacement(d)) {
				highlight(Math.max(start, paintedStart), Math.min(end, paintedEnd), DiffPanel.this.fillColorFor(d));
				return;
			}
			int firstLine = Math.max(start, paintedStart);
			int lastLine = Math.min(end, paintedEnd);
			int delta = original ? d.getRightStart() - d.getLeftStart() : d.getLeftStart() - d.getRightStart();
			for (int line = firstLine; line < lastLine; line++) {
				int leftLine = original ? line : line + delta;
				int rightLine = original ? line + delta : line;
				highlightReplacement(leftLine, rightLine);
			}
		}


		// Emphasize differing tokens inside a paired replacement line using the
		// same Myers diff algorithm, matching insertion/deletion/update colors.
		private void highlightReplacement(int x, int y) {
			String a = left.lines.get(x);
			String b = right.lines.get(y);
			int lineIndex = this == left ? x : y;
			if (a.length() > MAX_INLINE_DIFF_CHARS || b.length() > MAX_INLINE_DIFF_CHARS
					|| a.length() + b.length() >= inlineWorkRemaining) {
				highlight(lineIndex, lineIndex + 1, fillColorFor(CHANGED_LIGHT, CHANGED_DARK));
				return;
			}
			inlineWorkRemaining -= a.length() + b.length();
			List<int[]> spansA = tokenizeLine(a);
			List<int[]> spansB = tokenizeLine(b);
			int tokens = spansA.size() + spansB.size();
			// Myers has quadratic worst-case work; cap the total spent on the EDT.
			int cost = tokens * tokens;
			if (spansA.size() > MAX_INLINE_DIFF_TOKENS || spansB.size() > MAX_INLINE_DIFF_TOKENS
					|| cost > inlineWorkRemaining) {
				highlight(lineIndex, lineIndex + 1, fillColorFor(CHANGED_LIGHT, CHANGED_DARK));
				return;
			}
			inlineWorkRemaining -= cost;
			List<Difference> inline = DEFAULT_ALGORITHM.compare(sliceTokens(a, spansA), sliceTokens(b, spansB));
			for (Difference d : inline) {
				Color fill = DiffPanel.this.fillColorFor(d);
				if (this == left && d.getLeftStart() < d.getLeftEnd()) {
					left.emphasize(x, spansA.get(d.getLeftStart())[0], spansA.get(d.getLeftEnd() - 1)[1], fill);
				}
				else if (this == right && d.getRightStart() < d.getRightEnd()) {
					right.emphasize(y, spansB.get(d.getRightStart())[0], spansB.get(d.getRightEnd() - 1)[1], fill);
				}
			}
		}


		private Color fillColorFor(Color light, Color dark) {
			if (changedFill != null) {
				return changedFill;
			}
			return isDarkEditorBackground() ? dark : light;
		}


		// Tokenize a line into words, whitespace runs (when not ignored), and single
		// punctuation chars so Myers diff can align shared tokens inside modified lines.
		private List<int[]> tokenizeLine(String line) {
			boolean skipWhitespace = ignoreWhitespace.isSelected();
			List<int[]> spans = new ArrayList<>();
			int i = 0;
			while (i < line.length()) {
				int cp = line.codePointAt(i);
				int len = Character.charCount(cp);
				if (isWordChar(cp)) {
					int end = consumeWordEnd(line, i + len);
					spans.add(new int[] {i, end});
					i = end;
				}
				else if (Character.isWhitespace(cp)) {
					int end = consumeWhitespaceEnd(line, i + len);
					if (!skipWhitespace) {
						spans.add(new int[] {i, end});
					}
					i = end;
				}
				else {
					spans.add(new int[] {i, i + len});
					i += len;
				}
			}
			return spans;
		}


		private static boolean isWordChar(int cp) {
			return Character.isLetterOrDigit(cp) || cp == '_';
		}


		private static int consumeWordEnd(String line, int start) {
			int i = start;
			while (i < line.length()) {
				int cp = line.codePointAt(i);
				if (!isWordChar(cp)) {
					break;
				}
				i += Character.charCount(cp);
			}
			return i;
		}


		private static int consumeWhitespaceEnd(String line, int start) {
			int i = start;
			while (i < line.length()) {
				int cp = line.codePointAt(i);
				if (!Character.isWhitespace(cp)) {
					break;
				}
				i += Character.charCount(cp);
			}
			return i;
		}


		void highlight(int start, int end, Color color) {
			try {
				for (int i = start; i < end; i++) {
					area.addLineHighlight(i, color);
				}
			} catch (BadLocationException e) {
				throw new IllegalStateException(e);
			}
		}


		void emphasize(int line, int start, int end, Color color) {
			if (start < end) {
				try {
					int base = area.getLineStartOffset(line);
					inlineHighlights.add(area.getHighlighter().addHighlight(base + start, base + end,
						new DefaultHighlighter.DefaultHighlightPainter(color)));
				} catch (BadLocationException e) {
					throw new IllegalStateException(e);
				}
			}
		}


		void clearHighlights() {
			// A viewport refresh must leave search marks and selections intact.
			inlineHighlights.forEach(area.getHighlighter()::removeHighlight);
			inlineHighlights.clear();
			area.removeAllLineHighlights();
			paintedEnd = 0;
		}


		void showWhitespace(boolean visible) {
			area.setWhitespaceVisible(visible);
			area.setEOLMarkersVisible(visible);
		}


		Rectangle boundsIn(JComponent target) {
			JViewport viewport = scroll.getViewport();
			return SwingUtilities.convertRectangle(scroll, viewport.getBounds(), target);
		}


		int y(int line) {
			int top = area.getInsets().top + line * area.getLineHeight();
			return Math.min(top, area.getHeight() - 1) - scroll.getViewport().getViewPosition().y;
		}


		void reveal(int start, int end, int column) {
			JViewport viewport = scroll.getViewport();
			int extent = viewport.getHeight();
			if (extent <= 0) {
				// A worker can finish before the panel has been laid out.
				pendingStart = start;
				pendingEnd = end;
				pendingColumn = column;
				return;
			}
			pendingStart = -1;
			viewport.doLayout();
			int height = area.getLineHeight();
			int block = Math.max(1, end - start) * height;
			int context = Math.max(0, (extent - block) / 2);
			int top = area.getInsets().top + start * height - context;
			scroll.getVerticalScrollBar().setValue(Math.max(0, top));
			int horizontal = 0;
			if (column > 0 && area.getWidth() > viewport.getWidth()) {
				try {
					int offset = area.getLineStartOffset(start) + column;
					var location = area.modelToView2D(offset);
					if (location != null && location.getX() + area.getLineHeight() >= viewport.getWidth()) {
						horizontal = (int)location.getX() - viewport.getWidth() / 3;
					}
				} catch (BadLocationException e) {
					throw new IllegalStateException(e);
				}
			}
			scroll.getHorizontalScrollBar().setValue(horizontal);
		}
	}

}
