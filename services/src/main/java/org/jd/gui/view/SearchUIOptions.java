/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view;

import static org.jd.gui.util.KeyBindings.Binding.FIND_HIGHLIGHT;
import static org.jd.gui.util.KeyBindings.Binding.FIND_MATCH_CASE;
import static org.jd.gui.util.KeyBindings.Binding.FIND_NEXT;
import static org.jd.gui.util.KeyBindings.Binding.FIND_PREVIOUS;
import static org.jd.gui.util.KeyBindings.Binding.FIND_REGEX;
import static org.jd.gui.util.KeyBindings.Binding.FIND_WHOLE_WORD;
import static org.jd.gui.util.KeyBindings.Binding.FIND_WRAP_AROUND;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.Insets;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.ActionMap;
import javax.swing.Box;
import javax.swing.InputMap;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

import org.jd.gui.util.KeyBindings;
import org.jd.gui.util.KeyBindings.Binding;
import org.jd.gui.view.component.diff.DiffIcon;

public final class SearchUIOptions {
    private static final String DEFAULT_INCREMENTAL_SEARCH_TOOLTIP = "Search Text";
    private static final String DEFAULT_SELECT_ALL_TOOLTIP = "Place a selection around all occurrences in the editor";

    private final JToggleButton matchCaseButton;
    private final JToggleButton wholeWordButton;
    private final JToggleButton regexButton;
    private final JToggleButton markAllButton;
    private final JToggleButton wrapButton;
    private Map<String, String> preferences;

    public SearchUIOptions(ActionListener findWithOptionsActionListener) {
        this(Map.of(), findWithOptionsActionListener);
    }

    public SearchUIOptions(Map<String, String> preferences, ActionListener findWithOptionsActionListener) {
        this.preferences = preferences != null ? preferences : Map.of();
        this.matchCaseButton = createToggleIconButton(DiffIcon.MATCH_CASE, "Match case");
        this.wholeWordButton = createToggleIconButton(DiffIcon.WHOLE_WORD, "Match whole word");
        this.regexButton = createToggleIconButton(DiffIcon.REGEX, "Regular expression");
        this.markAllButton = createToggleIconButton(DiffIcon.HIGHLIGHT_ALL, "Highlight all");
        this.wrapButton = createToggleIconButton(DiffIcon.WRAP, "Wrap around");
        refreshTooltips(this.preferences);
        addOptionsChangeListener(findWithOptionsActionListener);
    }

    public SearchUIOptions() {
        this(Map.of(), null);
    }

    private JToggleButton createToggleIconButton(DiffIcon icon, String tooltip) {
        JToggleButton button = icon.toggle();
        button.setFocusPainted(false);
        button.setMargin(new Insets(2, 2, 2, 2));
        button.setAlignmentY(Component.CENTER_ALIGNMENT);
        button.putClientProperty("FlatLaf.style", "focusWidth: 0");
        button.setToolTipText(tooltip);
        button.getAccessibleContext().setAccessibleName(tooltip);
        return button;
    }

    public void attachTo(Container container) {
        container.add(Box.createHorizontalStrut(2));
        container.add(matchCaseButton);
        container.add(Box.createHorizontalStrut(2));
        container.add(wholeWordButton);
        container.add(Box.createHorizontalStrut(2));
        container.add(regexButton);
        container.add(Box.createHorizontalStrut(2));
        container.add(markAllButton);
        container.add(Box.createHorizontalStrut(2));
        container.add(wrapButton);
    }

    public void addOptionsChangeListener(ActionListener listener) {
        if (listener == null) {
            return;
        }

        matchCaseButton.addActionListener(listener);
        wholeWordButton.addActionListener(listener);
        regexButton.addActionListener(listener);
        markAllButton.addActionListener(listener);
        wrapButton.addActionListener(listener);
    }

    public void bindOptionKeyStrokes(JTextComponent searchField) {
        bindOptionKeyStrokes(searchField, preferences);
    }

    public void bindOptionKeyStrokes(JTextComponent searchField, Map<String, String> preferences) {
        bindOptionKeyStroke(searchField, "matchcasekey", FIND_MATCH_CASE, preferences, matchCaseButton);
        bindOptionKeyStroke(searchField, "wholewordkey", FIND_WHOLE_WORD, preferences, wholeWordButton);
        bindOptionKeyStroke(searchField, "regexpkey", FIND_REGEX, preferences, regexButton);
        bindOptionKeyStroke(searchField, "highlightkey", FIND_HIGHLIGHT, preferences, markAllButton);
        bindOptionKeyStroke(searchField, "wraparoundkey", FIND_WRAP_AROUND, preferences, wrapButton);
    }

    private void bindOptionKeyStroke(JTextComponent searchField, String actionKey, Binding binding, Map<String, String> preferences, AbstractButton button) {
        InputMap inputMap = searchField.getInputMap();
        ActionMap actionMap = searchField.getActionMap();

        clearInputMapAction(inputMap, actionKey);

        KeyStroke keyStroke = KeyBindings.getConfiguredKeyStroke(preferences, binding);
        if (keyStroke != null) {
            inputMap.put(keyStroke, actionKey);
        }
        actionMap.put(actionKey, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                button.doClick(0);
            }
        });
    }

    public static void configureIncrementalSearchField(JTextComponent searchField) {
        configureIncrementalSearchField(searchField, Map.of());
    }

    public static void configureIncrementalSearchField(JTextComponent searchField, Map<String, String> preferences) {
        searchField.setToolTipText(getIncrementalSearchTooltip(preferences));
    }

    public static void configureFindButton(AbstractButton button) {
        configureFindButton(button, Map.of());
    }

    public static void configureFindButton(AbstractButton button, Map<String, String> preferences) {
        button.setToolTipText(getIncrementalSearchTooltip(preferences));
    }

    public static void configureSelectAllButton(AbstractButton button) {
        button.setToolTipText(getSelectAllTooltip());
    }

    public static void installCriteriaListener(JTextComponent searchField, Runnable callback) {
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                callback.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                callback.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                callback.run();
            }
        });
    }

    @SuppressWarnings("java:S3400")
    public static String getFindNextLabel() {
        return "Next";
    }

    @SuppressWarnings("java:S3400")
    public static String getFindPreviousLabel() {
        return "Previous";
    }

    public static String getIncrementalSearchTooltip() {
        return getIncrementalSearchTooltip(Map.of());
    }

    public static String getIncrementalSearchTooltip(Map<String, String> preferences) {
        String tooltip = DEFAULT_INCREMENTAL_SEARCH_TOOLTIP;
        KeyStroke next = KeyBindings.getConfiguredKeyStroke(preferences, FIND_NEXT);
        KeyStroke previous = KeyBindings.getConfiguredKeyStroke(preferences, FIND_PREVIOUS);
        String suffix = formatSearchNavigationText(next, previous);

        return suffix.isEmpty() ? tooltip : tooltip + " (" + suffix + ")";
    }

    public static String getSelectAllTooltip() {
        return DEFAULT_SELECT_ALL_TOOLTIP;
    }

    public void refreshTooltips(Map<String, String> preferences) {
        this.preferences = preferences != null ? preferences : Map.of();
        matchCaseButton.setToolTipText(buildOptionTooltip("Match case", FIND_MATCH_CASE));
        wholeWordButton.setToolTipText(buildOptionTooltip("Match whole word", FIND_WHOLE_WORD));
        regexButton.setToolTipText(buildOptionTooltip("Regular expression", FIND_REGEX));
        markAllButton.setToolTipText(buildOptionTooltip("Highlight all", FIND_HIGHLIGHT));
        wrapButton.setToolTipText(buildOptionTooltip("Wrap around", FIND_WRAP_AROUND));
    }

    public static void bindSearchNavigationKeyStrokes(
        JTextComponent searchField,
        Map<String, String> preferences,
        Runnable nextAction,
        Runnable previousAction
    ) {
        bindSearchNavigationKeyStroke(searchField, "searchForward", FIND_NEXT, preferences, nextAction);
        bindSearchNavigationKeyStroke(searchField, "searchBackward", FIND_PREVIOUS, preferences, previousAction);
    }

    private static void bindSearchNavigationKeyStroke(
        JTextComponent searchField,
        String actionKey,
        Binding binding,
        Map<String, String> preferences,
        Runnable action
    ) {
        InputMap inputMap = searchField.getInputMap();
        ActionMap actionMap = searchField.getActionMap();

        clearInputMapAction(inputMap, actionKey);

        KeyStroke keyStroke = KeyBindings.getConfiguredKeyStroke(preferences, binding);
        if (keyStroke != null) {
            inputMap.put(keyStroke, actionKey);
        }
        actionMap.put(actionKey, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private String buildOptionTooltip(String fallbackLabel, Binding binding) {
        String label = stripShortcutSuffix(fallbackLabel);
        KeyStroke keyStroke = KeyBindings.getConfiguredKeyStroke(preferences, binding);
        return keyStroke == null ? label : label + " (" + KeyBindings.toDisplayText(keyStroke) + ")";
    }

    static String stripShortcutSuffix(String tooltip) {
        if (tooltip == null) {
            return "";
        }

        int start = tooltip.lastIndexOf(" (");
        return (start == -1) || !tooltip.endsWith(")") ? tooltip : tooltip.substring(0, start);
    }

    private static String formatSearchNavigationText(KeyStroke next, KeyStroke previous) {
        if ((next == null) && (previous == null)) {
            return "";
        }
        if (next == null) {
            return KeyBindings.toDisplayText(previous) + " - " + getFindPreviousLabel();
        }
        if (previous == null) {
            return KeyBindings.toDisplayText(next) + " - " + getFindNextLabel();
        }

        return KeyBindings.toDisplayText(next) + " - " + getFindNextLabel()
            + ", " + KeyBindings.toDisplayText(previous) + " - " + getFindPreviousLabel();
    }

    private static void clearInputMapAction(InputMap inputMap, String actionKey) {
        KeyStroke[] keys = inputMap.allKeys();

        if (keys == null) {
            return;
        }

        for (KeyStroke key : keys) {
            Object value = inputMap.get(key);
            if (actionKey.equals(value)) {
                inputMap.remove(key);
            }
        }
    }

    public boolean isMatchCaseButtonSelected() {
        return matchCaseButton.isSelected();
    }

    public boolean isWholeWordButtonSelected() {
        return wholeWordButton.isSelected();
    }

    public boolean isRegexButtonSelected() {
        return regexButton.isSelected();
    }

    public boolean isMarkAllButtonSelected() {
        return markAllButton.isSelected();
    }

    public boolean isWrapButtonSelected() {
        return wrapButton.isSelected();
    }

    public void setMarkAllButtonSelected(boolean selected) {
        markAllButton.setSelected(selected);
    }

    public void setWrapButtonSelected(boolean selected) {
        wrapButton.setSelected(selected);
    }

    public void doClickRegex() {
        regexButton.doClick(0);
    }

    public void doClickMatchCase() {
        matchCaseButton.doClick(0);
    }

    public void doClickWholeWord() {
        wholeWordButton.doClick(0);
    }

    public void doClickWrap() {
        wrapButton.doClick(0);
    }

    public void doClickMarkAll() {
        markAllButton.doClick(0);
    }
}
