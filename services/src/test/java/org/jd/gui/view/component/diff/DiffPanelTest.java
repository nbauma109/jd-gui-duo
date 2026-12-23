/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.AbstractButton;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rsyntaxtextarea.Theme;
import org.fife.ui.rtextarea.RTextAreaHighlighter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;


/**
 * Tests the asynchronous panel on the Swing event dispatch thread.
 */
class DiffPanelTest {

	private static final String JAVA = SyntaxConstants.SYNTAX_STYLE_JAVA;
	private DiffPanel panel;


	@BeforeEach
	void createPanel() throws Exception {
		SwingUtilities.invokeAndWait(() -> panel = new DiffPanel());
	}


	private void compare(Runnable setup) throws Exception {
		CountDownLatch ready = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> {
			panel.addPropertyChangeListener("comparing", e -> {
				if (!panel.isComparing()) {
					ready.countDown();
				}
			});
			setup.run();
			assertTrue(panel.isComparing());
		});
		assertTrue(ready.await(10, TimeUnit.SECONDS));
	}


	@Test
	@org.junit.jupiter.api.Disabled("Requires SearchEngine backward-wrap fix from RSyntaxTextArea PR #6")
	void searchesEachOriginalDocumentIndependently() throws Exception {
		compare(() -> panel.setLeftAndRight("red apple\nred apple", JAVA, "Original",
			"blue berry\nblue berry", JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			List<RSyntaxTextArea> areas = layoutPanel();
			List<Difference> changes = panel.getDifferences();
			RSyntaxTextArea left = areas.get(0);
			RSyntaxTextArea right = areas.get(1);
			assertNull(searchBar(left));
			assertNull(searchBar(right));
			openSearch(left);
			assertNull(searchBar(right));
			openSearch(right);
			JTextField a = findField(left);
			openSearch(left);
			assertSame(a, findField(left));
			JTextField b = findField(right);
			a.setText("red apple");
			a.postActionEvent();
			assertEquals("red apple", left.getSelectedText());
			assertNull(right.getSelectedText());
			b.setText("BLUE BERRY");
			b.postActionEvent();
			assertEquals("blue berry", right.getSelectedText());
			assertEquals(2, ((RTextAreaHighlighter)right.getHighlighter()).getMarkAllHighlightCount());
			press(a, KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK);
			assertEquals(10, left.getSelectionStart());
			assertEquals(0, right.getSelectionStart());
			a.postActionEvent();
			assertEquals(0, left.getSelectionStart());
			press(a, KeyEvent.VK_ESCAPE, 0);
			assertNull(searchBar(left));
			assertEquals(0, ((RTextAreaHighlighter)left.getHighlighter()).getMarkAllHighlightCount());
			assertEquals("BLUE BERRY", b.getText());
			assertSame(changes, panel.getDifferences());
		});
	}


	@Test
	void keepsSearchMatchesWhenDiffHighlightsRefresh() throws Exception {
		String before = "match\n" + "shared\n".repeat(150) + "match";
		compare(() -> panel.setLeftAndRight(before, JAVA, "Original",
			before.replace("match", "changed"), JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			RSyntaxTextArea area = layoutPanel().get(0);
			area.select(0, 5);
			press(area, KeyEvent.VK_F, RSyntaxTextArea.isOSX() ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK);
			JTextField query = findField(area);
			assertEquals("match", query.getText());
			assertEquals(2, ((RTextAreaHighlighter)area.getHighlighter()).getMarkAllHighlightCount());
			query.postActionEvent();
			assertEquals(before.length(), area.getSelectionEnd());
			assertEquals("match", area.getSelectedText());
			assertTrue(((JViewport)area.getParent()).getViewPosition().y > 0);
			assertEquals(2, ((RTextAreaHighlighter)area.getHighlighter()).getMarkAllHighlightCount());
			assertTrue(Arrays.stream(area.getHighlighter().getHighlights())
				.anyMatch(h -> h.getStartOffset() == before.length() - 5));
			query.setText("absent");
			assertEquals(0, ((RTextAreaHighlighter)area.getHighlighter()).getMarkAllHighlightCount());
		});
		compare(() -> panel.setLeft("updated", JAVA, "Original"));
		SwingUtilities.invokeAndWait(() -> assertTrue(findField(layoutPanel().get(0)).getText().isEmpty()));
	}


	@Test
	@org.junit.jupiter.api.Disabled("Requires SearchEngine whole-word regex fix from RSyntaxTextArea PR #6")
	void preservesRegexEndOfInputAndWholeWordAlternatives() throws Exception {
		compare(() -> panel.setLeftAndRight("Cat. cat. catapult dog hotdog", JAVA, "Original",
			"dog", JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			RSyntaxTextArea area = layoutPanel().get(0);
			openSearch(area);
			control(area, "Regular expression").doClick(0);
			JTextField query = findField(area);
			RTextAreaHighlighter marks = (RTextAreaHighlighter)area.getHighlighter();
			query.setText("\\Qcat.");
			query.postActionEvent();
			assertEquals("Cat.", area.getSelectedText());
			assertEquals(2, marks.getMarkAllHighlightCount());

			control(area, "Match case").doClick(0);
			query.setText("(?x)cat\\. # literal dot");
			query.postActionEvent();
			assertEquals("cat.", area.getSelectedText());
			assertEquals(1, marks.getMarkAllHighlightCount());

			control(area, "Match whole word").doClick(0);
			query.setText("\\Qcat");
			query.postActionEvent();
			assertEquals(1, marks.getMarkAllHighlightCount());
			query.setText("(?x)dog # standalone");
			query.postActionEvent();
			assertEquals(1, marks.getMarkAllHighlightCount());
			query.setText("cat|dog");
			query.postActionEvent();
			assertEquals(2, marks.getMarkAllHighlightCount());
		});
	}


	@Test
	@org.junit.jupiter.api.Disabled("Requires SearchEngine case-insensitive regex mark-all fix from RSyntaxTextArea PR #6")
	void togglesSearchOptionsAndDisposesTheBar() throws Exception {
		compare(() -> panel.setLeftAndRight("cat Cat scatter CAT", JAVA, "Original", "cat", JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			RSyntaxTextArea area = layoutPanel().get(0);
			openSearch(area);
			JTextField query = findField(area);
			RTextAreaHighlighter marks = (RTextAreaHighlighter)area.getHighlighter();
			query.setText("cat");
			query.postActionEvent();
			assertEquals(4, marks.getMarkAllHighlightCount());
			control(area, "Match whole word").doClick(0);
			assertEquals(3, marks.getMarkAllHighlightCount());
			control(area, "Match case").doClick(0);
			assertEquals(1, marks.getMarkAllHighlightCount());
			control(area, "Regular expression").doClick(0);
			query.setText("[");
			query.postActionEvent();
			assertEquals(0, marks.getMarkAllHighlightCount());
			query.setText("C[Aa][Tt]");
			query.postActionEvent();
			assertEquals("Cat", area.getSelectedText());
			assertEquals(2, marks.getMarkAllHighlightCount());
			control(area, "Highlight all").doClick(0);
			assertEquals(0, marks.getMarkAllHighlightCount());
			control(area, "Wrap around").doClick(0);
			control(area, "Next match").doClick(0);
			assertEquals("CAT", area.getSelectedText());
			query.postActionEvent();
			assertEquals("CAT", area.getSelectedText());
			control(area, "Wrap around").doClick(0);
			query.postActionEvent();
			assertEquals("Cat", area.getSelectedText());
			control(area, "Previous match").doClick(0);
			assertEquals("CAT", area.getSelectedText());
			control(area, "Close search").doClick(0);
			assertNull(searchBar(area));
			openSearch(area);
			assertNotSame(query, findField(area));
		});
	}


	@Test
	void reloadsUiManagerIconsForNavigationAndSearch() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			RSyntaxTextArea area = layoutPanel().get(0);
			openSearch(area);
			JPanel nav = (JPanel)((BorderLayout)panel.getLayout()).getLayoutComponent(BorderLayout.NORTH);
			Map<String, AbstractButton> buttons = Map.of(
				"previous", (JButton)nav.getComponent(0), "next", (JButton)nav.getComponent(1),
				"findPrevious", control(area, "Previous match"), "findNext", control(area, "Next match"),
				"regex", control(area, "Regular expression"), "matchCase", control(area, "Match case"),
				"wholeWord", control(area, "Match whole word"), "wrap", control(area, "Wrap around"),
				"highlightAll", control(area, "Highlight all"), "close", control(area, "Close search"));
			ImageIcon custom = new ImageIcon(new BufferedImage(12, 12, BufferedImage.TYPE_INT_ARGB));
			buttons.forEach((name, button) -> {
				String key = "DiffPanel." + name + "Icon";
				assertNotNull(button.getIcon());
				Object old = UIManager.put(key, custom);
				try {
					button.updateUI();
					assertSame(custom, button.getIcon(), key);
				} finally {
					UIManager.put(key, old);
					button.updateUI();
				}
				assertNotSame(custom, button.getIcon());
			});
		});
	}


	@Test
	void defaultSearchOptionShortcutsMatchTooltips() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			RSyntaxTextArea area = layoutPanel().get(0);
			openSearch(area);
			JTextField query = findField(area);
			Map<org.jd.gui.util.KeyBindings.Binding, String> options = Map.of(
				org.jd.gui.util.KeyBindings.Binding.FIND_REGEX, "Regular expression",
				org.jd.gui.util.KeyBindings.Binding.FIND_MATCH_CASE, "Match case",
				org.jd.gui.util.KeyBindings.Binding.FIND_WHOLE_WORD, "Match whole word",
				org.jd.gui.util.KeyBindings.Binding.FIND_WRAP_AROUND, "Wrap around",
				org.jd.gui.util.KeyBindings.Binding.FIND_HIGHLIGHT, "Highlight all");
			options.forEach((binding, name) -> {
				KeyStroke stroke = binding.getDefaultKeyStroke();
				AbstractButton toggle = control(area, name);
				assertTrue(toggle.getToolTipText().contains(org.jd.gui.util.KeyBindings.toDisplayText(stroke)));
				boolean before = toggle.isSelected();
				Object actionKey = query.getInputMap().get(stroke);
				assertNotNull(actionKey);
				query.getActionMap().get(actionKey).actionPerformed(new ActionEvent(query, 0, ""));
				assertNotEquals(before, toggle.isSelected());
			});
		});
	}

	@Test
	void publishedDifferencesAreImmutableEvenForMutableCustomResults() throws Exception {
		List<Difference> mutable = new ArrayList<>(List.of(new Difference(0, 1, 0, 1)));
		compare(() -> {
			panel.setDiffAlgorithm((a, b) -> mutable);
			panel.setLeftAndRight("old", JAVA, "a", "new", JAVA, "b");
		});
		SwingUtilities.invokeAndWait(() -> {
			mutable.clear();
			List<Difference> published = panel.getDifferences();
			assertEquals(1, published.size());
			assertThrows(UnsupportedOperationException.class, published::clear);
		});
	}

	@Test
	void honorsSavedSearchShortcuts() throws Exception {
		compare(() -> panel.setLeftAndRight("alpha", JAVA, "a", "beta", JAVA, "b"));
		SwingUtilities.invokeAndWait(() -> {
			panel.setPreferences(Map.of(
				org.jd.gui.util.KeyBindings.Binding.FIND.getPreferenceKey(), "ctrl K",
				org.jd.gui.util.KeyBindings.Binding.FIND_NEXT.getPreferenceKey(), "F3",
				org.jd.gui.util.KeyBindings.Binding.FIND_PREVIOUS.getPreferenceKey(), ""));
			RSyntaxTextArea area = layoutPanel().get(0);
			press(area, KeyEvent.VK_K, InputEvent.CTRL_DOWN_MASK);
			JTextField query = findField(area);
			assertEquals("diffPanel.findNext", query.getInputMap().get(KeyStroke.getKeyStroke("F3")));
			assertNotEquals("diffPanel.findPrevious", query.getInputMap().get(KeyStroke.getKeyStroke("shift ENTER")));
			assertNotEquals("diffPanel.findNext", query.getInputMap().get(KeyStroke.getKeyStroke("ENTER")));
		});
	}

	@Test
	void supportsUIManagerKeyBindings() throws Exception {
		compare(() -> panel.setLeftAndRight("alpha\nkeep\nbeta\n", JAVA, "a", "ALPHA\nkeep\ngamma\n", JAVA, "b"));
		String[] keys = {
			"DiffPanel.findKeyStroke",
			"DiffPanel.findNextKeyStroke",
			"DiffPanel.findPreviousKeyStroke",
			"DiffPanel.closeSearchKeyStroke",
			"DiffPanel.regexKeyStroke",
			"DiffPanel.matchCaseKeyStroke",
			"DiffPanel.wholeWordKeyStroke",
			"DiffPanel.wrapKeyStroke",
			"DiffPanel.highlightAllKeyStroke",
			"DiffPanel.previousDifferenceKeyStroke",
			"DiffPanel.nextDifferenceKeyStroke"
		};
		Map<String, Object> saved = new HashMap<>();
		for (String key : keys) {
			saved.put(key, UIManager.get(key));
		}
		try {
			KeyStroke customFind = KeyStroke.getKeyStroke(KeyEvent.VK_K, InputEvent.CTRL_DOWN_MASK);
			KeyStroke customNextDiff = KeyStroke.getKeyStroke(KeyEvent.VK_F7, 0);
			KeyStroke customPrevDiff = KeyStroke.getKeyStroke("shift F7");
			UIManager.put("DiffPanel.findKeyStroke", customFind);
			UIManager.put("DiffPanel.findNextKeyStroke", "F3");
			UIManager.put("DiffPanel.findPreviousKeyStroke", "shift F3");
			UIManager.put("DiffPanel.closeSearchKeyStroke", "not a keystroke");
			UIManager.put("DiffPanel.regexKeyStroke", "alt R");
			UIManager.put("DiffPanel.matchCaseKeyStroke", "alt C");
			UIManager.put("DiffPanel.wholeWordKeyStroke", "alt W");
			UIManager.put("DiffPanel.wrapKeyStroke", "alt P");
			UIManager.put("DiffPanel.highlightAllKeyStroke", "alt H");
			UIManager.put("DiffPanel.nextDifferenceKeyStroke", customNextDiff);
			UIManager.put("DiffPanel.previousDifferenceKeyStroke", "shift F7");

			SwingUtilities.invokeAndWait(() -> {
				SwingUtilities.updateComponentTreeUI(panel);
				List<RSyntaxTextArea> areas = layoutPanel();
				RSyntaxTextArea area = areas.get(0);

				KeyStroke defaultFind = KeyStroke.getKeyStroke(KeyEvent.VK_F,
					RSyntaxTextArea.isOSX() ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK);
				assertNotEquals("diffPanel.find", area.getInputMap().get(defaultFind));
				Object findAction = area.getInputMap().get(customFind);
				assertEquals("diffPanel.find", findAction);
				area.getActionMap().get(findAction).actionPerformed(new ActionEvent(area, 0, ""));

				JPanel bar = searchBar(area);
				assertNotNull(bar);
				JTextField query = findField(area);
				assertEquals("diffPanel.findNext", query.getInputMap().get(KeyStroke.getKeyStroke("F3")));
				assertEquals("diffPanel.findPrevious", query.getInputMap().get(KeyStroke.getKeyStroke("shift F3")));
				// Invalid string falls back to Escape.
				assertEquals("diffPanel.closeSearch",
					query.getInputMap().get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0)));
				assertEquals("diffPanel.closeSearch",
					bar.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
						.get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0)));

				Map<String, String[]> toggles = Map.of(
					"alt R", new String[] { "diffPanel.regex", "Regular expression" },
					"alt C", new String[] { "diffPanel.matchCase", "Match case" },
					"alt W", new String[] { "diffPanel.wholeWord", "Match whole word" },
					"alt P", new String[] { "diffPanel.wrap", "Wrap around" },
					"alt H", new String[] { "diffPanel.highlightAll", "Highlight all" });
				toggles.forEach((stroke, spec) -> {
					Object actionKey = bar.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
						.get(KeyStroke.getKeyStroke(stroke));
					assertEquals(spec[0], actionKey);
					AbstractButton toggle = control(area, spec[1]);
					boolean before = toggle.isSelected();
					bar.getActionMap().get(actionKey).actionPerformed(new ActionEvent(bar, 0, ""));
					assertNotEquals(before, toggle.isSelected(), spec[1]);
					bar.getActionMap().get(actionKey).actionPerformed(new ActionEvent(bar, 0, ""));
					assertEquals(before, toggle.isSelected(), spec[1]);
				});

				query.setText("a");
				query.getActionMap().get("diffPanel.findNext").actionPerformed(new ActionEvent(query, 0, ""));
				assertEquals("a", area.getSelectedText());
				assertEquals(0, area.getSelectionStart());
				query.getActionMap().get("diffPanel.findPrevious").actionPerformed(new ActionEvent(query, 0, ""));
				assertEquals("a", area.getSelectedText());
				assertEquals(14, area.getSelectionStart());
				query.getActionMap().get("diffPanel.closeSearch").actionPerformed(new ActionEvent(query, 0, ""));
				assertNull(searchBar(area));

				JPanel nav = (JPanel)((BorderLayout)panel.getLayout()).getLayoutComponent(BorderLayout.NORTH);
				JLabel status = (JLabel)nav.getComponent(2);
				assertEquals("1 / 2", status.getText());
				Object prevDiff = panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(customPrevDiff);
				assertEquals("diffPanel.previousDifference", prevDiff);
				panel.getActionMap().get(prevDiff).actionPerformed(new ActionEvent(panel, 0, ""));
				assertEquals("1 / 2", status.getText());
				Object nextDiff = panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(customNextDiff);
				assertEquals("diffPanel.nextDifference", nextDiff);
				panel.getActionMap().get(nextDiff).actionPerformed(new ActionEvent(panel, 0, ""));
				assertEquals("2 / 2", status.getText());
				panel.getActionMap().get(nextDiff).actionPerformed(new ActionEvent(panel, 0, ""));
				assertEquals("2 / 2", status.getText());
				panel.getActionMap().get(prevDiff).actionPerformed(new ActionEvent(panel, 0, ""));
				assertEquals("1 / 2", status.getText());
			});
		} finally {
			saved.forEach(UIManager::put);
			SwingUtilities.invokeAndWait(() -> SwingUtilities.updateComponentTreeUI(panel));
		}
	}


	@Test
	void appliesExternalThemeToBothPanes() throws Exception {
		compare(() -> panel.setLeftAndRight("a\nb\n", JAVA, "left", "a\nc\nd\n", JAVA, "right"));
		Theme dark;
		Theme light;
		try (var in = DiffPanelTest.class.getResourceAsStream("/org/fife/ui/rsyntaxtextarea/themes/dark.xml")) {
			dark = Theme.load(in);
		}
		try (var in = DiffPanelTest.class.getResourceAsStream("/org/fife/ui/rsyntaxtextarea/themes/default.xml")) {
			light = Theme.load(in);
		}
		SwingUtilities.invokeAndWait(() -> {
			panel.applyTheme(dark);
			for (RSyntaxTextArea area : layoutPanel()) {
				Color bg = area.getBackground();
				assertTrue(bg.getRed() < 128 && bg.getGreen() < 128 && bg.getBlue() < 128,
					"Expected dark editor background, got " + bg);
				assertFalse(area.getHighlightCurrentLine());
			}
			panel.applyTheme(light);
			Font customFont = new Font(Font.MONOSPACED, Font.PLAIN, 16);
			panel.setEditorFont(customFont);
			for (RSyntaxTextArea area : layoutPanel()) {
				Color bg = area.getBackground();
				assertTrue(bg.getRed() > 128 && bg.getGreen() > 128 && bg.getBlue() > 128,
					"Expected light editor background, got " + bg);
				assertEquals(customFont, area.getFont());
				assertFalse(area.getHighlightCurrentLine());
			}
		});
	}


	private static AbstractButton control(RSyntaxTextArea area, String description) {
		return findButton(searchBar(area), description);
	}


	private static AbstractButton findButton(java.awt.Container container, String description) {
		for (var component : container.getComponents()) {
			if (component instanceof AbstractButton button &&
					description.equals(button.getAccessibleContext().getAccessibleName())) {
				return button;
			}
			if (component instanceof java.awt.Container child) {
				AbstractButton found = findButton(child, description);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}


	private static void openSearch(RSyntaxTextArea area) {
		press(area, KeyEvent.VK_F, RSyntaxTextArea.isOSX() ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK);
	}


	private static JPanel searchBar(RSyntaxTextArea area) {
		JPanel side = (JPanel)SwingUtilities.getAncestorOfClass(JPanel.class, area);
		return (JPanel)((BorderLayout)side.getLayout()).getLayoutComponent(BorderLayout.SOUTH);
	}


	private static JTextField findField(RSyntaxTextArea area) {
		JPanel bar = searchBar(area);
		org.jd.gui.view.SearchBar shared = (org.jd.gui.view.SearchBar)((BorderLayout)bar.getLayout()).getLayoutComponent(BorderLayout.CENTER);
		return shared.getEditor();
	}


	private static void press(JComponent component, int key, int modifiers) {
		Object action = component.getInputMap().get(KeyStroke.getKeyStroke(key, modifiers));
		component.getActionMap().get(action).actionPerformed(new ActionEvent(component, 0, ""));
	}


	@Test
	void treatsTitlesAsPlainText() throws Exception {
		String title = "<html><b>original</b></html>";
		compare(() -> panel.setLeftAndRight("a", JAVA, title, "b", JAVA, title));
		SwingUtilities.invokeAndWait(() -> {
			List<RSyntaxTextArea> areas = layoutPanel();
			for (RSyntaxTextArea area : areas) {
				JPanel side = (JPanel)SwingUtilities.getAncestorOfClass(JPanel.class, area);
				JLabel label = (JLabel)((BorderLayout)side.getLayout()).getLayoutComponent(BorderLayout.NORTH);
				assertEquals(title, label.getText());
				assertNull(label.getClientProperty("html"));
			}
		});
	}


	@Test
	void resynchronizesAfterScrollingDuringAnEmptyComparison() throws Exception {
		String lines = "unchanged\n".repeat(300);
		compare(() -> panel.setLeftAndRight(lines, JAVA, "Before", lines, JAVA, "After"));
		compare(() -> {
			List<RSyntaxTextArea> areas = layoutPanel();
			panel.setDiffAlgorithm(new MyersDiffAlgorithm());
			JViewport viewport = (JViewport)areas.get(1).getParent();
			viewport.setViewPosition(new Point(0, 900));
			assertEquals(0, ((JViewport)areas.get(0).getParent()).getViewPosition().y);
		});
		SwingUtilities.invokeAndWait(() -> {
			assertNull(panel.getFailure());
			for (RSyntaxTextArea area : layoutPanel()) {
				assertEquals(900, ((JViewport)area.getParent()).getViewPosition().y);
			}
		});
	}


	@Test
	void cyclesThroughCoincidentDeletionMarkers() throws Exception {
		compare(() -> {
			panel.setDiffAlgorithm((a, b) -> List.of(new Difference(0, 1, 0, 0), new Difference(1, 2, 0, 0)));
			panel.setLeftAndRight("a\nb\nc", JAVA, "Before", "c", JAVA, "After");
		});
		SwingUtilities.invokeAndWait(() -> {
			JViewport viewport = (JViewport)layoutPanel().get(1).getParent();
			BorderLayout layout = (BorderLayout)panel.getLayout();
			Component strip = layout.getLayoutComponent(BorderLayout.LINE_END);
			JPanel bar = (JPanel)layout.getLayoutComponent(BorderLayout.NORTH);
			JButton next = (JButton)bar.getComponent(1);
			int y = SwingUtilities.convertPoint(viewport, 0, 1, strip).y;
			assertTrue(next.isEnabled());
			for (boolean enabled : List.of(false, true)) {
				strip.dispatchEvent(new MouseEvent(strip, MouseEvent.MOUSE_PRESSED, 0, 0, 5, y, 1, false));
				assertEquals(enabled, next.isEnabled());
			}
		});
	}


	@Test
	void limitsInlineHighlightsToTheViewportAndItsBuffer() throws Exception {
		compare(() -> panel.setLeftAndRight("old\nsame\n".repeat(2000), JAVA, "Before",
			"new\nsame\n".repeat(2000), JAVA, "After"));
		SwingUtilities.invokeAndWait(() -> {
			assertEquals(2000, panel.getDifferences().size());
			List<RSyntaxTextArea> areas = layoutPanel();
			panel.selectDifference(1999);
			for (RSyntaxTextArea area : areas) {
				var highlights = area.getHighlighter().getHighlights();
				assertTrue(highlights.length < 100);
				assertTrue(Arrays.stream(highlights).anyMatch(h -> h.getStartOffset() == 1999 * 9));
			}
		});
	}


	private List<RSyntaxTextArea> layoutPanel() {
		panel.setSize(800, 360);
		List<RSyntaxTextArea> areas = new ArrayList<>();
		layoutAndCollect(panel, areas);
		assertEquals(2, areas.size());
		return areas;
	}


	@Test
	void alignsMultilineEmptyElementsAndTheirParents() {
		List<String> before = List.of("<root>", "<item", "  id='a'/>", "</root>");
		List<String> after = List.of("<root>", "<item", "  id='b'/>", "<item", "  id='a'/>", "</root>");
		checkXmlEdit(before, after, 1, 1, 3);
		checkXmlEdit(after, before, 1, 3, 1);
		before = List.of("<root>", "<item>", "<child/>", "a", "</item>", "</root>");
		after = List.of("<root>", "<item>", "<child/>", "b", "</item>",
			"<item>", "<child/>", "a", "</item>", "</root>");
		checkXmlEdit(before, after, 1, 1, 5);
		checkXmlEdit(after, before, 1, 5, 1);
	}


	@Test
	void buttonsRevealChangesEvenWhenComparisonFinishesBeforeLayout() throws Exception {
		String prefix = "first\n".repeat(90);
		String middle = "middle\n".repeat(100);
		String suffix = "last\n".repeat(80);
		String before = prefix + "old\n" + middle + suffix + "removed\n";
		String after = prefix + "new\n" + middle + "inserted\n".repeat(7) + suffix;
		compare(() -> panel.setLeftAndRight(before, JAVA, "Original", after, JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			assertEquals(3, panel.getDifferences().size());
			panel.setSize(800, 360);
			List<RSyntaxTextArea> areas = new ArrayList<>();
			layoutAndCollect(panel, areas);
			JPanel bar = (JPanel)((BorderLayout)panel.getLayout()).getLayoutComponent(BorderLayout.NORTH);
			JButton previous = (JButton)bar.getComponent(0);
			JButton next = (JButton)bar.getComponent(1);
			assertEquals(16, previous.getIcon().getIconWidth());
			assertEquals(16, next.getIcon().getIconWidth());
			assertFalse(previous.isEnabled());
			assertTrue(next.isEnabled());
			assertVisible(areas, panel.getDifferences().get(0));
			next.doClick(0);
			assertVisible(areas, panel.getDifferences().get(1));
			next.doClick(0);
			assertVisible(areas, panel.getDifferences().get(2));
			assertFalse(next.isEnabled());
			previous.doClick(0);
			assertVisible(areas, panel.getDifferences().get(1));
			previous.doClick(0);
			assertVisible(areas, panel.getDifferences().get(0));
			assertFalse(previous.isEnabled());

			// A deletion at EOF must still have a clickable marker.
			Component strip = ((BorderLayout)panel.getLayout()).getLayoutComponent(BorderLayout.LINE_END);
			JViewport viewport = (JViewport)areas.get(1).getParent();
			int y = SwingUtilities.convertPoint(viewport, 0, viewport.getHeight() - 2, strip).y;
			strip.dispatchEvent(new MouseEvent(strip, MouseEvent.MOUSE_PRESSED, 0, 0, 5, y, 1, false));
			assertFalse(next.isEnabled());
			assertVisible(areas, panel.getDifferences().get(2));
		});
	}


	@Test
	void revealsInlineEditsBeyondRightEdge() throws Exception {
		String prefix = "longIdentifier".repeat(30);
		compare(() -> panel.setLeftAndRight(prefix + "A", JAVA, "Original", prefix + "B", JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			panel.setSize(800, 360);
			List<RSyntaxTextArea> areas = new ArrayList<>();
			layoutAndCollect(panel, areas);
			assertEquals(2, areas.size());
			for (RSyntaxTextArea area : areas) {
				JViewport viewport = (JViewport)area.getParent();
				assertDoesNotThrow(() -> {
					double start = area.modelToView2D(prefix.length()).getX();
					double end = area.modelToView2D(prefix.length() + 1).getX();
					assertTrue(start >= viewport.getViewRect().getMinX());
					assertTrue(end <= viewport.getViewRect().getMaxX());
				});
			}
		});
	}


	private static void assertVisible(List<RSyntaxTextArea> areas, Difference d) {
		assertEquals(2, areas.size());
		for (int i = 0; i < areas.size(); i++) {
			RSyntaxTextArea area = areas.get(i);
			JViewport viewport = (JViewport)area.getParent();
			int start = i == 0 ? d.getLeftStart() : d.getRightStart();
			int end = i == 0 ? d.getLeftEnd() : d.getRightEnd();
			int top = viewport.getViewPosition().y;
			int bottom = top + viewport.getHeight();
			assertTrue(top <= area.getInsets().top + start * area.getLineHeight(), "Start above viewport");
			assertTrue(bottom >= area.getInsets().top + end * area.getLineHeight(), "End below viewport");
		}
	}


	@Test
	void coalescesDeleteAndChangeWhenIgnoringWhitespaceReflow() throws Exception {
		String left = "return foo(\n    bar,\n    baz);\n\nint x = (a + b);";
		String right = "return foo(bar, baz);\nint x = a + b;";
		compare(() -> panel.setLeftAndRight(left, JAVA, "Original", right, JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			assertNull(panel.getFailure());
			assertEquals(1, panel.getDifferences().size());
			Difference d = panel.getDifferences().get(0);
			assertEquals(4, d.getLeftStart());
			assertEquals(5, d.getLeftEnd());
			assertEquals(1, d.getRightStart());
			assertEquals(2, d.getRightEnd());
		});
	}


	@Test
	void ignoresWhitespaceIndependentlyOfMarkerVisibility() throws Exception {
		String a = "a b\nanchor\n  int x = 1; ";
		String b = "a\tb\nanchor\nint x=2;";
		compare(() -> panel.setLeftAndRight(a, JAVA, "Original", b, JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			assertTrue(checkbox("Ignore whitespace").isSelected());
			assertFalse(checkbox("Show whitespace").isSelected());
			checkbox("Show whitespace").doClick(0);
			assertNull(panel.getFailure());
			assertEquals(1, panel.getDifferences().size());
			assertEquals(2, panel.getDifferences().get(0).getLeftStart());
			List<RSyntaxTextArea> areas = layoutPanel();
			assertEquals(a, areas.get(0).getText());
			assertEquals(b, areas.get(1).getText());
			for (RSyntaxTextArea area : areas) {
				assertTrue(area.isWhitespaceVisible());
				var marks = area.getHighlighter().getHighlights();
				assertEquals(1, marks.length);
				assertEquals(area.getText().length() - (area == areas.get(0) ? 3 : 2), marks[0].getStartOffset());
				assertEquals(1, marks[0].getEndOffset() - marks[0].getStartOffset());
			}
			checkbox("Show whitespace").doClick(0);
			assertFalse(panel.isComparing());
			assertTrue(checkbox("Ignore whitespace").isSelected());
		});
		compare(() -> checkbox("Ignore whitespace").doClick(0));
		SwingUtilities.invokeAndWait(() -> assertEquals(2, panel.getDifferences().size()));
	}


	@Test
	void ignoresBracePlacementAcrossAllAlgorithmsWhenIgnoringWhitespace() throws Exception {
		String kr = "if (a) {\n    x();\n} else {\n    y();\n}";
		String allman = "if (a)\n{\n    x();\n}\nelse\n{\n    y();\n}";
		for (DiffAlgorithmType type : DiffAlgorithmType.values()) {
			compare(() -> {
				panel.setDiffAlgorithm(type.create());
				panel.setLeftAndRight(kr, JAVA, "K&R", allman, JAVA, "Allman");
			});
			SwingUtilities.invokeAndWait(() -> {
				assertNull(panel.getFailure());
				assertTrue(panel.getDifferences().isEmpty(), type + " should ignore brace placement");
			});
		}
		compare(() -> checkbox("Ignore whitespace").doClick(0));
		SwingUtilities.invokeAndWait(() -> assertFalse(panel.getDifferences().isEmpty()));
	}


	@Test
	void trimsOpeningBracePlacementAdjacentToRealDiff() throws Exception {
		String left = "if (a) {\n    return ((x + y));\n}";
		String right = "if (a)\n{\n    return (x + y);\n}";
		compare(() -> panel.setLeftAndRight(left, JAVA, "V0", right, JAVA, "V1"));
		SwingUtilities.invokeAndWait(() -> {
			assertNull(panel.getFailure());
			assertEquals(1, panel.getDifferences().size());
			Difference d = panel.getDifferences().get(0);
			assertEquals(1, d.getLeftStart());
			assertEquals(2, d.getLeftEnd());
			assertEquals(2, d.getRightStart());
			assertEquals(3, d.getRightEnd());
		});
	}


	@Test
	void trimsReflowedTrailingGroupsAdjacentToRealDiff() throws Exception {
		String before = "old\nhead;\ntail;";
		String after = "new\nhead; tail;";
		for (boolean reversed : List.of(false, true)) {
			compare(() -> {
				panel.setDiffAlgorithm((a, b) -> List.of(new Difference(0, a.size(), 0, b.size())));
				panel.setLeftAndRight(reversed ? after : before, JAVA, "Original",
					reversed ? before : after, JAVA, "Revised");
			});
			SwingUtilities.invokeAndWait(() -> {
				assertNull(panel.getFailure());
				assertEquals(1, panel.getDifferences().size());
				Difference d = panel.getDifferences().get(0);
				assertEquals(0, d.getLeftStart());
				assertEquals(1, d.getLeftEnd());
				assertEquals(0, d.getRightStart());
				assertEquals(1, d.getRightEnd());
			});
		}
	}


	@Test
	void ignoringSpacesPreservesLineBreaks() throws Exception {
		compare(() -> panel.setLeftAndRight("  a b ", JAVA, "Original", "ab", JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			assertNull(panel.getFailure());
			assertTrue(panel.getDifferences().isEmpty());
		});
		compare(() -> panel.setRight("ab\n", JAVA, "Revised"));
		SwingUtilities.invokeAndWait(this::assertInsertionAtEnd);
	}


	private void assertInsertionAtEnd() {
		assertEquals(1, panel.getDifferences().size());
		Difference d = panel.getDifferences().get(0);
		assertEquals(1, d.getLeftStart());
		assertEquals(1, d.getLeftEnd());
		assertEquals(1, d.getRightStart());
		assertEquals(2, d.getRightEnd());
	}


	private JCheckBox checkbox(String label) {
		BorderLayout layout = (BorderLayout)panel.getLayout();
		JPanel navigation = (JPanel)layout.getLayoutComponent(BorderLayout.NORTH);
		return Arrays.stream(navigation.getComponents())
			.filter(JCheckBox.class::isInstance).map(JCheckBox.class::cast)
			.filter(box -> label.equals(box.getText())).findFirst().orElseThrow();
	}


	@Test
	void paintsFullWidthEdgesOnBothSidesOfInsertionsAndDeletions() throws Exception {
		compare(() -> panel.setLeftAndRight("a\nb\nremoved\nc", JAVA, "Before", "a\nadded\nb\nc", JAVA, "After"));
		SwingUtilities.invokeAndWait(() -> {
			List<RSyntaxTextArea> areas = layoutPanel();
			BufferedImage image = renderPanel();
			assertEquals(2, panel.getDifferences().size());
			for (int i = 0; i < areas.size(); i++) {
				RSyntaxTextArea area = areas.get(i);
				JViewport view = (JViewport)area.getParent();
				Point origin = SwingUtilities.convertPoint(view, 0, 0, panel);
				int height = area.getLineHeight();
				int top = origin.y + area.getInsets().top;
				// Green at the first gap, red at the second, even on the empty side.
				assertEdge(image, origin.x, view.getWidth(), top + height, new Color(0x269453).darker());
				assertEdge(image, origin.x, view.getWidth(), top + (i == 0 ? 2 : 3) * height, new Color(0xd34754));
				if (i == 0) {
					assertEdge(image, origin.x, view.getWidth(), top + 3 * height - 1, new Color(0xd34754));
				}
				else {
					assertEdge(image, origin.x, view.getWidth(), top + 2 * height - 1, new Color(0x269453).darker());
				}
			}
		});
	}


	private static void assertEdge(BufferedImage image, int x, int width, int y, Color expected) {
		for (int i = x; i < x + width; i++) {
			assertEquals(expected.getRGB(), image.getRGB(i, y));
		}
	}


	@Test
	void togglesWhitespaceInBothPanesWithoutRecomparing() throws Exception {
		compare(() -> panel.setLeftAndRight("a b", JAVA, "Before", "a\tc", JAVA, "After"));
		SwingUtilities.invokeAndWait(() -> {
			List<Difference> changes = panel.getDifferences();
			assertEquals(1, changes.size());
			JCheckBox toggle = checkbox("Show whitespace");
			List<RSyntaxTextArea> areas = new ArrayList<>();
			layoutAndCollect(panel, areas);
			assertEquals(2, areas.size());
			assertFalse(toggle.isSelected());
			areas.forEach(area -> assertFalse(area.isWhitespaceVisible()));
			areas.forEach(area -> assertFalse(area.getEOLMarkersVisible()));
			toggle.doClick(0);
			areas.forEach(area -> assertTrue(area.isWhitespaceVisible()));
			areas.forEach(area -> assertTrue(area.getEOLMarkersVisible()));
			toggle.doClick(0);
			areas.forEach(area -> assertFalse(area.isWhitespaceVisible()));
			areas.forEach(area -> assertFalse(area.getEOLMarkersVisible()));
			assertFalse(panel.isComparing());
			assertSame(changes, panel.getDifferences());
		});
	}


	@Test
	void alignsXmlUsingCurrentStylesAndHonorsCustomStrategies() throws Exception {
		String xml = SyntaxConstants.SYNTAX_STYLE_XML;
		String before = "<root>\n<item>\nold\n</item>\n</root>";
		String after = before.replace("old", "new\n</item>\n<item>\nold");
		compare(() -> panel.setLeftAndRight(before, JAVA, "a.xml", after, xml, "b.xml"));
		assertInsertion(2);
		compare(() -> panel.setLeft(before, xml, "Original"));
		assertInsertion(1);
		compare(() -> panel.setDiffAlgorithm(new MyersDiffAlgorithm()));
		assertInsertion(2);
	}


	private void assertInsertion(int start) throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			assertNull(panel.getFailure());
			assertEquals(1, panel.getDifferences().size());
			Difference d = panel.getDifferences().get(0);
			assertEquals(start, d.getLeftStart());
			assertEquals(start, d.getLeftEnd());
			assertEquals(start, d.getRightStart());
			assertEquals(start + 3, d.getRightEnd());
		});
	}


	@Test
	void keepsDependencyInsertionsAndDeletionsWhole() {
		for (String indent : List.of("", "    ")) {
			List<String> before = List.of("<project>", "<dependencies>", "<dependency>",
				indent + "<groupId>example</groupId>", indent + "<artifactId>a</artifactId>",
				indent + "<version>1</version>", "</dependency>", "<dependency>",
				indent + "<groupId>example</groupId>", indent + "<artifactId>c</artifactId>",
				indent + "<version>1</version>", "</dependency>", "</dependencies>", "</project>");
			for (int start : List.of(2, 7, 12)) {
				List<String> after = new ArrayList<>(before);
				after.addAll(start, List.of("<dependency>", indent + "<groupId>example</groupId>",
					indent + "<artifactId>b</artifactId>", indent + "<version>1</version>", "</dependency>"));
				checkXmlEdit(before, after, start, start, start + 5);
				checkXmlEdit(after, before, start, start + 5, start);
			}
		}
	}


	@Test
	void ignoresApparentElementsInsideCommentsAndCdata() {
		for (String marker : List.of("<!--", "<![CDATA[")) {
			String close = "<!--".equals(marker) ? "-->" : "]]>";
			List<String> before = List.of(marker, "<item>", "a", "</item>", close);
			List<String> after = List.of(marker, "<item>", "b", "</item>", "<item>", "a", "</item>", close);
			checkXmlEdit(before, after, 2, 2, 5);
		}
	}


	@Test
	void preservesUnchangedGapsBetweenXmlEdits() {
		List<String> left = List.of("<root>", "<item>", "a", "</item>", "<other/>",
			"<item>", "c", "</item>", "</root>");
		List<String> right = List.of("<root>", "<item>", "b", "</item>", "<item>", "a", "</item>",
			"<other/>", "<item>", "d", "</item>", "<item>", "c", "</item>", "</root>");
		List<Difference> changes = XmlDiffAlignment.align(left, right, new MyersDiffAlgorithm().compare(left, right));
		assertEquals(2, changes.size());
		assertEquals(1, changes.get(0).getLeftStart());
		assertEquals(1, changes.get(0).getLeftEnd());
		assertEquals(1, changes.get(0).getRightStart());
		assertEquals(4, changes.get(0).getRightEnd());
		assertEquals(5, changes.get(1).getLeftStart());
		assertEquals(5, changes.get(1).getLeftEnd());
		assertEquals(8, changes.get(1).getRightStart());
		assertEquals(11, changes.get(1).getRightEnd());
		int lx = 0;
		int rx = 0;
		for (Difference d : changes) {
			assertEquals(left.subList(lx, d.getLeftStart()), right.subList(rx, d.getRightStart()));
			lx = d.getLeftEnd();
			rx = d.getRightEnd();
		}
		assertEquals(left.subList(lx, left.size()), right.subList(rx, right.size()));
	}


	private static void checkXmlEdit(List<String> left, List<String> right, int start, int leftEnd, int rightEnd) {
		List<Difference> raw = new MyersDiffAlgorithm().compare(left, right);
		List<Difference> aligned = XmlDiffAlignment.align(left, right, raw);
		assertEquals(1, aligned.size());
		Difference d = aligned.get(0);
		assertEquals(start, d.getLeftStart());
		assertEquals(start, d.getRightStart());
		assertEquals(leftEnd, d.getLeftEnd());
		assertEquals(rightEnd, d.getRightEnd());
		assertEquals(left.subList(leftEnd, left.size()), right.subList(rightEnd, right.size()));
	}


	@Test
	void navigatesChangesInOriginalCoordinates() throws Exception {
		compare(() -> {
			panel.setLeft("a\r\nb\rc", JAVA, "Original");
			assertFalse(panel.isComparing());
			panel.setRight("a\nx\ny\nb\nd", JAVA, "Revised");
		});
		SwingUtilities.invokeAndWait(() -> {
			assertNull(panel.getFailure());
			assertEquals(2, panel.getDifferences().size());
			assertEquals(3, panel.mapLine(1, true));
			assertEquals(1, panel.mapLine(2, false));
			assertEquals(2, panel.mapLine(4, false));
			panel.selectDifference(1);
			assertThrows(IndexOutOfBoundsException.class, () -> panel.selectDifference(2));
		});
	}


	@Test
	void cancelsOutstandingComparison() throws Exception {
		var started = new java.util.concurrent.CountDownLatch(1);
		var interrupted = new java.util.concurrent.CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> {
			panel.setDiffAlgorithm((a, b) -> {
				started.countDown();
				try {
					new java.util.concurrent.CountDownLatch(1).await();
				} catch (InterruptedException _) {
					interrupted.countDown();
					Thread.currentThread().interrupt();
				}
				return List.of(new Difference(0, 1, 0, 1));
			});
			panel.setLeftAndRight("old", JAVA, "a", "new", JAVA, "b");
		});
		try {
			assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS));
		} finally {
			SwingUtilities.invokeAndWait(panel::cancelComparison);
		}
		assertTrue(interrupted.await(5, java.util.concurrent.TimeUnit.SECONDS));
		SwingUtilities.invokeAndWait(() -> {
			assertFalse(panel.isComparing());
			assertTrue(panel.getDifferences().isEmpty());
			assertNull(panel.getFailure());
		});
	}

	@Test
	void switchesStrategyAndDiscardsSupersededWork() throws Exception {
		compare(() -> {
			panel.setLeftAndRight("A", JAVA, "Before", "a", JAVA, "After");
			panel.setDiffAlgorithm((a, b) -> {
				assertFalse(SwingUtilities.isEventDispatchThread());
				assertEquals(List.of("A"), a);
				assertEquals(List.of("a"), b);
				return List.of();
			});
		});
		SwingUtilities.invokeAndWait(() -> {
			assertNull(panel.getFailure());
			assertTrue(panel.getDifferences().isEmpty());
		});
		compare(() -> panel.setDiffAlgorithm(new MyersDiffAlgorithm()));
		SwingUtilities.invokeAndWait(() -> assertEquals(1, panel.getDifferences().size()));
	}


	@Test
	void paintsBothSourcesAndMarksWholeCodePoints() throws Exception {
		compare(() -> panel.setLeftAndRight("a😀z", JAVA, "Original", "a😁z", JAVA, "Revised"));
		SwingUtilities.invokeAndWait(() -> {
			panel.setSize(800, 400);
			List<RSyntaxTextArea> areas = new ArrayList<>();
			layoutAndCollect(panel, areas);
			assertEquals(2, areas.size());
			for (RSyntaxTextArea area : areas) {
				assertFalse(area.isEditable());
				assertEquals(JAVA, area.getSyntaxEditingStyle());
				assertTrue(area.getWidth() > 0);
				var highlights = area.getHighlighter().getHighlights();
				assertEquals(1, highlights.length);
				assertEquals(1, highlights[0].getStartOffset());
				assertEquals(3, highlights[0].getEndOffset());
			}
			renderPanel();
		});
	}


	private BufferedImage renderPanel() {
		BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
		// RSyntaxTextArea requests graphics from its parent to initialize font metrics.
		JPanel host = new JPanel() {
			@Override
			public Graphics getGraphics() {
				return image.createGraphics();
			}
		};
		host.setSize(panel.getWidth(), panel.getHeight());
		host.add(panel);
		host.addNotify();
		Graphics2D g = image.createGraphics();
		try {
			panel.paint(g);
		} finally {
			g.dispose();
			host.removeNotify();
		}
		return image;
	}


	private static void layoutAndCollect(Container container, List<RSyntaxTextArea> areas) {
		container.doLayout();
		for (Component child : container.getComponents()) {
			if (child instanceof RSyntaxTextArea area) {
				areas.add(area);
			}
			else if (child instanceof Container nested) {
				layoutAndCollect(nested, areas);
			}
		}
	}


	@Test
	void switchesAlgorithmViaComboBoxWithoutPersisting() throws Exception {
		java.util.Map<String, String> prefs = new java.util.HashMap<>();
		prefs.put(org.jd.gui.util.decompiler.GuiPreferences.DIFF_ALGORITHM_KEY, DiffAlgorithmType.MYERS.name());
		compare(() -> {
			panel.setPreferences(prefs);
			panel.setLeftAndRight("a\nb\nc", JAVA, "Original", "a\nX\nc", JAVA, "Revised");
		});
		compare(() -> {
			javax.swing.JComboBox<?> combo = algorithmComboBox();
			assertEquals(DiffAlgorithmType.values().length, combo.getItemCount());
			assertEquals(DiffAlgorithmType.MYERS, combo.getSelectedItem());
			combo.setSelectedItem(DiffAlgorithmType.PATIENCE);
		});
		SwingUtilities.invokeAndWait(() -> {
			assertNull(panel.getFailure());
			assertEquals(1, panel.getDifferences().size());
			assertEquals(DiffAlgorithmType.PATIENCE, algorithmComboBox().getSelectedItem());
			assertEquals(DiffAlgorithmType.MYERS.name(),
				prefs.get(org.jd.gui.util.decompiler.GuiPreferences.DIFF_ALGORITHM_KEY));
		});
		compare(() -> panel.setDiffAlgorithm(new HistogramDiffAlgorithm()));
		SwingUtilities.invokeAndWait(() ->
			assertEquals(DiffAlgorithmType.HISTOGRAM, algorithmComboBox().getSelectedItem()));
	}


	private javax.swing.JComboBox<?> algorithmComboBox() {
		BorderLayout layout = (BorderLayout)panel.getLayout();
		JPanel navigation = (JPanel)layout.getLayoutComponent(BorderLayout.NORTH);
		return Arrays.stream(navigation.getComponents())
			.filter(javax.swing.JComboBox.class::isInstance)
			.map(javax.swing.JComboBox.class::cast)
			.findFirst()
			.orElseThrow();
	}


	@Test
	void reportsBadProviderAndRecovers() throws Exception {
		compare(() -> {
			panel.setDiffAlgorithm((a, b) -> List.of(new Difference(0, 0, 0, 3)));
			panel.setLeftAndRight("", JAVA, "Before", " \n", JAVA, "After");
		});
		SwingUtilities.invokeAndWait(() -> assertInstanceOf(IllegalArgumentException.class, panel.getFailure()));
		compare(() -> panel.setDiffAlgorithm(new MyersDiffAlgorithm()));
		SwingUtilities.invokeAndWait(() -> {
			assertNull(panel.getFailure());
			assertEquals(2, panel.getDifferences().get(0).getRightEnd());
		});
	}

}
