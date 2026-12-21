/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.SearchContext;
import org.fife.ui.rtextarea.SearchEngine;
import org.fife.ui.rtextarea.SearchResult;
import org.jd.gui.view.SearchUIOptions;


/**
 * Find controls for one read-only diff pane. Searches the unmodified source
 * and reuses {@link SearchUIOptions} with the single-editor search bar.
 */
final class DiffSearchBar extends JPanel {

	private final RSyntaxTextArea area;
	private final JTextField query = new JTextField(12);
	private final JLabel result = new JLabel();
	private final transient SearchUIOptions options = new SearchUIOptions(e -> onOptionChanged());


	DiffSearchBar(RSyntaxTextArea area, Runnable close) {
		super(new BorderLayout(0, 2));
		this.area = area;
		options.setWrapButtonSelected(true);
		options.setMarkAllButtonSelected(true);
		JPanel queryRow = new JPanel(new BorderLayout(3, 0));
		JLabel label = new JLabel("Find");
		label.setLabelFor(query);
		queryRow.add(label, BorderLayout.LINE_START);
		queryRow.add(query, BorderLayout.CENTER);
		add(queryRow, BorderLayout.NORTH);
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 1, 0));
		actions.add(result);
		actions.add(button(DiffIcon.FIND_PREVIOUS, "Previous match", () -> find(false)));
		actions.add(button(DiffIcon.FIND_NEXT, "Next match", () -> find(true)));
		options.attachTo(actions);
		actions.add(button(DiffIcon.CLOSE, "Close search", close));
		add(actions, BorderLayout.SOUTH);

		query.addActionListener(e -> find(true));
		options.bindOptionKeyStrokes(query);
		DiffKeyBinding.FIND_NEXT.bind(query, () -> find(true));
		DiffKeyBinding.FIND_PREVIOUS.bind(query, () -> find(false));
		DiffKeyBinding.CLOSE_SEARCH.bind(query, close);
		DiffKeyBinding.CLOSE_SEARCH.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, close);
		DiffKeyBinding.REGEX.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickRegex);
		DiffKeyBinding.MATCH_CASE.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickMatchCase);
		DiffKeyBinding.WHOLE_WORD.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickWholeWord);
		DiffKeyBinding.WRAP.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickWrap);
		DiffKeyBinding.HIGHLIGHT_ALL.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, options::doClickMarkAll);
		query.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				reset();
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				reset();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				reset();
			}
		});
	}


	@Override
	@SuppressWarnings("java:S2589") // JPanel super() calls updateUI() before field initializers run
	public void updateUI() {
		super.updateUI();
		if (query != null) {
			DiffKeyBinding.FIND_NEXT.refresh(query, WHEN_FOCUSED);
			DiffKeyBinding.FIND_PREVIOUS.refresh(query, WHEN_FOCUSED);
			DiffKeyBinding.CLOSE_SEARCH.refresh(query, WHEN_FOCUSED);
			DiffKeyBinding.CLOSE_SEARCH.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
			DiffKeyBinding.REGEX.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
			DiffKeyBinding.MATCH_CASE.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
			DiffKeyBinding.WHOLE_WORD.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
			DiffKeyBinding.WRAP.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
			DiffKeyBinding.HIGHLIGHT_ALL.refresh(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
		}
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


	private static void configure(AbstractButton button, String description) {
		button.setMargin(new Insets(2, 2, 2, 2));
		button.setToolTipText(description);
		button.getAccessibleContext().setAccessibleName(description);
	}


	private static JButton button(DiffIcon icon, String description, Runnable action) {
		JButton button = icon.button(null);
		configure(button, description);
		button.addActionListener(e -> action.run());
		return button;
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
