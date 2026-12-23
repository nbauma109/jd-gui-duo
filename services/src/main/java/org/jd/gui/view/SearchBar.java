/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */
package org.jd.gui.view;

import java.awt.Component;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;

import org.jd.gui.util.KeyBindings;
import org.jd.gui.util.KeyBindings.Binding;
import org.jd.gui.util.PlatformService;
import org.jd.gui.view.component.diff.DiffIcon;


/**
 * Single-row incremental search bar shared by the main editor view and the
 * side-by-side diff viewer.
 */
public final class SearchBar extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final KeyStroke ESCAPE_KEY_STROKE = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);

    private final JComboBox<String> findComboBox = new JComboBox<>();
    private final JLabel resultLabel = new JLabel();
    private final JButton nextButton;
    private final JButton previousButton;
    private final JButton closeButton;
    private final transient SearchUIOptions options;

    public SearchBar(
            Map<String, String> preferences,
            Runnable onNext,
            Runnable onPrevious,
            Runnable onOptionChanged,
            Runnable onClose) {
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        Map<String, String> prefs = preferences != null ? preferences : Map.of();

        JLabel label = new JLabel("Find: ");
        label.setAlignmentY(Component.CENTER_ALIGNMENT);
        findComboBox.setEditable(true);
        findComboBox.setAlignmentY(Component.CENTER_ALIGNMENT);
        JTextField editor = getEditor();
        editor.setColumns(14);
        findComboBox.setMaximumSize(findComboBox.getPreferredSize());
        label.setLabelFor(editor);
        editor.setOpaque(true);
        resultLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        add(label);
        add(findComboBox);
        add(Box.createHorizontalStrut(5));
        add(resultLabel);

        JPanel buttons = new JPanel();
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.setOpaque(false);
        buttons.setAlignmentY(Component.CENTER_ALIGNMENT);

        nextButton = createIconButton(DiffIcon.FIND_NEXT, "Next match", onNext);
        previousButton = createIconButton(DiffIcon.FIND_PREVIOUS, "Previous match", onPrevious);
        buttons.add(nextButton);
        buttons.add(Box.createHorizontalStrut(2));
        buttons.add(previousButton);

        options = new SearchUIOptions(prefs, e -> {
            if (onOptionChanged != null) {
                onOptionChanged.run();
            }
        });
        options.attachTo(buttons, 2);
        add(buttons);

        add(Box.createHorizontalGlue());

        closeButton = createIconButton(DiffIcon.CLOSE, "Close search", onClose);
        closeButton.setAlignmentY(Component.CENTER_ALIGNMENT);
        add(closeButton);

        if (PlatformService.getInstance().isMac()) {
            setBorder(BorderFactory.createEmptyBorder(2, 10, 4, 10));
        } else {
            setBorder(BorderFactory.createEmptyBorder(2, 10, 2, 2));
        }

        refreshBindings(prefs);
    }

    private static JButton createIconButton(DiffIcon icon, String accessibleName, Runnable action) {
        JButton button = icon.button(null);
        button.setFocusPainted(false);
        button.setMargin(new Insets(2, 2, 2, 2));
        button.setAlignmentY(Component.CENTER_ALIGNMENT);
        button.putClientProperty("FlatLaf.style", "focusWidth: 0");
        button.getAccessibleContext().setAccessibleName(accessibleName);
        if (action != null) {
            button.addActionListener(e -> action.run());
        }
        return button;
    }

    public static String formatTooltip(String label, KeyStroke keyStroke) {
        return keyStroke == null ? label : label + " (" + KeyBindings.toDisplayText(keyStroke) + ")";
    }

    public void refreshTooltips(KeyStroke next, KeyStroke previous, KeyStroke close) {
        nextButton.setToolTipText(formatTooltip(SearchUIOptions.getFindNextLabel(), next));
        previousButton.setToolTipText(formatTooltip(SearchUIOptions.getFindPreviousLabel(), previous));
        closeButton.setToolTipText(formatTooltip("Close", close));
    }

    public void refreshBindings(Map<String, String> preferences) {
        Map<String, String> prefs = preferences != null ? preferences : Map.of();
        JTextField editor = getEditor();
        SearchUIOptions.configureIncrementalSearchField(editor, prefs);
        options.refreshTooltips(prefs);
        KeyStroke next = KeyBindings.getConfiguredKeyStroke(prefs, Binding.FIND_NEXT);
        KeyStroke previous = KeyBindings.getConfiguredKeyStroke(prefs, Binding.FIND_PREVIOUS);
        refreshTooltips(next, previous, ESCAPE_KEY_STROKE);
    }

    public void addHistoryItem(String text) {
        if (text == null || text.length() <= 1) {
            return;
        }
        DefaultComboBoxModel<String> model = (DefaultComboBoxModel<String>) findComboBox.getModel();
        int index = model.getIndexOf(text);
        if (index != -1) {
            findComboBox.removeItemAt(index);
        }
        findComboBox.insertItemAt(text, 0);
        findComboBox.setSelectedIndex(0);
    }

    public JComboBox<String> getComboBox() {
        return findComboBox;
    }

    public JTextField getEditor() {
        return (JTextField) findComboBox.getEditor().getEditorComponent();
    }

    public String getText() {
        Document doc = getEditor().getDocument();
        try {
            return doc.getText(0, doc.getLength());
        } catch (BadLocationException _) {
            return "";
        }
    }

    public JLabel getResultLabel() {
        return resultLabel;
    }

    public SearchUIOptions getOptions() {
        return options;
    }

    public AbstractButton getNextButton() {
        return nextButton;
    }

    public AbstractButton getPreviousButton() {
        return previousButton;
    }

    public AbstractButton getCloseButton() {
        return closeButton;
    }
}
