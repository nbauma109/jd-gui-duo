/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.awt.BorderLayout;
import java.awt.event.KeyEvent;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.SearchContext;
import org.fife.ui.rtextarea.SearchEngine;
import org.fife.ui.rtextarea.SearchResult;
import org.jd.gui.view.SearchBar;
import org.jd.gui.view.SearchUIOptions;


/**
 * Find controls for one read-only diff pane. Searches the unmodified source
 * and reuses the shared single-row {@link SearchBar} component.
 */
final class DiffSearchBar extends JPanel {

	private static final long serialVersionUID = 1L;
    private final RSyntaxTextArea area;
	private final transient SearchBar bar;
	private final JTextField query;
	private final JLabel result;
	private final transient SearchUIOptions options;
	private transient Map<String, String> preferences;


	DiffSearchBar(RSyntaxTextArea area, Runnable close, Map<String, String> preferences) {
		super(new BorderLayout());
		this.area = area;
		this.preferences = preferences;
		bar = new SearchBar(preferences, () -> find(true), () -> find(false), this::onOptionChanged, close);
		query = bar.getEditor();
		result = bar.getResultLabel();
		options = bar.getOptions();
		options.setWrapButtonSelected(true);
		options.setMarkAllButtonSelected(true);
		add(bar, BorderLayout.CENTER);

		query.addActionListener(e -> {
			if (KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0).equals(DiffKeyBinding.FIND_NEXT.resolve(this.preferences))) {
				find(true);
			}
		});
		DiffKeyBinding.FIND_NEXT.bind(query, () -> find(true));
		DiffKeyBinding.FIND_PREVIOUS.bind(query, () -> find(false));
		DiffKeyBinding.CLOSE_SEARCH.bind(query, close);
		DiffKeyBinding.CLOSE_SEARCH.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, close);
		DiffKeyBinding.REGEX.bind(query, options::doClickRegex);
		DiffKeyBinding.MATCH_CASE.bind(query, options::doClickMatchCase);
		DiffKeyBinding.WHOLE_WORD.bind(query, options::doClickWholeWord);
		DiffKeyBinding.WRAP.bind(query, options::doClickWrap);
		DiffKeyBinding.HIGHLIGHT_ALL.bind(query, options::doClickMarkAll);
		DiffKeyBinding.REGEX.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickRegex);
		DiffKeyBinding.MATCH_CASE.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickMatchCase);
		DiffKeyBinding.WHOLE_WORD.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickWholeWord);
		DiffKeyBinding.WRAP.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickWrap);
		DiffKeyBinding.HIGHLIGHT_ALL.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickMarkAll);
		refreshShortcuts();
		query.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				onOptionChanged();
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				onOptionChanged();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				onOptionChanged();
			}
		});
	}


	@Override
	@SuppressWarnings("java:S2589") // JPanel super() calls updateUI() before field initializers run
	public void updateUI() {
		super.updateUI();
		if (query != null) {
			refreshShortcuts();
		}
	}


	void setPreferences(Map<String, String> preferences) {
		this.preferences = preferences;
		bar.refreshBindings(preferences);
		refreshShortcuts();
	}


	private void refreshShortcuts() {
		DiffKeyBinding.FIND_NEXT.refresh(query, WHEN_FOCUSED, preferences);
		DiffKeyBinding.FIND_PREVIOUS.refresh(query, WHEN_FOCUSED, preferences);
		DiffKeyBinding.CLOSE_SEARCH.refresh(query, WHEN_FOCUSED, preferences);
		DiffKeyBinding.CLOSE_SEARCH.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, preferences);
		DiffKeyBinding.REGEX.refresh(query, WHEN_FOCUSED, preferences);
		DiffKeyBinding.MATCH_CASE.refresh(query, WHEN_FOCUSED, preferences);
		DiffKeyBinding.WHOLE_WORD.refresh(query, WHEN_FOCUSED, preferences);
		DiffKeyBinding.WRAP.refresh(query, WHEN_FOCUSED, preferences);
		DiffKeyBinding.HIGHLIGHT_ALL.refresh(query, WHEN_FOCUSED, preferences);
		DiffKeyBinding.REGEX.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, preferences);
		DiffKeyBinding.MATCH_CASE.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, preferences);
		DiffKeyBinding.WHOLE_WORD.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, preferences);
		DiffKeyBinding.WRAP.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, preferences);
		DiffKeyBinding.HIGHLIGHT_ALL.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, preferences);
		refreshTooltips();
	}


	private void refreshTooltips() {
		bar.refreshTooltips(
			DiffKeyBinding.FIND_NEXT.resolve(preferences),
			DiffKeyBinding.FIND_PREVIOUS.resolve(preferences),
			DiffKeyBinding.CLOSE_SEARCH.resolve(preferences)
		);
		java.util.Map<String, String> prefs = new java.util.HashMap<>();
		putIfBound(prefs, org.jd.gui.util.KeyBindings.Binding.FIND_MATCH_CASE, DiffKeyBinding.MATCH_CASE);
		putIfBound(prefs, org.jd.gui.util.KeyBindings.Binding.FIND_WHOLE_WORD, DiffKeyBinding.WHOLE_WORD);
		putIfBound(prefs, org.jd.gui.util.KeyBindings.Binding.FIND_REGEX, DiffKeyBinding.REGEX);
		putIfBound(prefs, org.jd.gui.util.KeyBindings.Binding.FIND_HIGHLIGHT, DiffKeyBinding.HIGHLIGHT_ALL);
		putIfBound(prefs, org.jd.gui.util.KeyBindings.Binding.FIND_WRAP_AROUND, DiffKeyBinding.WRAP);
		options.refreshTooltips(prefs);
	}


	private void putIfBound(java.util.Map<String, String> prefs,
			org.jd.gui.util.KeyBindings.Binding target, DiffKeyBinding source) {
		javax.swing.KeyStroke stroke = source.resolve(preferences);
		prefs.put(target.getPreferenceKey(), org.jd.gui.util.KeyBindings.toPreferenceValue(stroke));
	}


	static void installShortcut(RSyntaxTextArea area, Runnable open) {
		DiffKeyBinding.FIND.bind(area, open);
	}


	void focusQuery() {
		String selection = area.getSelectedText();
		if (selection != null && selection.indexOf('\n') < 0 && query.getText().isEmpty()) {
			query.setText(selection);
		}
		query.requestFocusInWindow();
		query.selectAll();
	}


	private void onOptionChanged() {
		reset();
		SearchContext context = context();
		if (context != null && context.getMarkAll()) {
			result.setText(Integer.toString(SearchEngine.markAll(area, context).getMarkedCount()));
		}
	}


	void clear() {
		query.setText("");
	}


	private void reset() {
		area.clearMarkAllHighlights();
		result.setText("");
	}


	private SearchContext context() {
		String text = query.getText();
		if (text.isEmpty()) {
			return null;
		}
		if (options.isRegexButtonSelected()) {
			try {
				Pattern.compile(text);
			} catch (PatternSyntaxException _) {
				result.setText("Invalid regex");
				return null;
			}
		}
		SearchContext context = new SearchContext(text, options.isMatchCaseButtonSelected());
		context.setRegularExpression(options.isRegexButtonSelected());
		context.setWholeWord(options.isWholeWordButtonSelected());
		context.setSearchWrap(options.isWrapButtonSelected());
		context.setMarkAll(options.isMarkAllButtonSelected());
		return context;
	}


	private void find(boolean forward) {
		SearchContext context = context();
		if (context == null) {
			return;
		}
		bar.addHistoryItem(context.getSearchFor());
		context.setSearchForward(forward);
		SearchResult match = SearchEngine.find(area, context);
		if (!match.wasFound()) {
			result.setText(match.getMarkedCount() > 0 ? "No more" : "No match");
		}
		else {
			result.setText(context.getMarkAll() ? Integer.toString(match.getMarkedCount()) : "");
		}
	}
}
