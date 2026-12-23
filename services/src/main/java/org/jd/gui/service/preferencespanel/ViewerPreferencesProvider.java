/*
 * © 2008-2019 Emmanuel Dupuy
 * © 2022-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.service.preferencespanel;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.jd.core.v1.service.converter.classfiletojavasyntax.util.ExceptionUtil;
import org.jd.gui.spi.PreferencesPanel;
import org.jd.gui.util.ThemeUtil;
import org.jd.gui.view.component.diff.DiffAlgorithmType;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JTree;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_DIFF_ADDED_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_DIFF_ADDED_DARK_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_DIFF_ALGORITHM;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_DIFF_CHANGED_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_DIFF_CHANGED_DARK_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_DIFF_REMOVED_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_DIFF_REMOVED_DARK_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_SELECTED_WORD_HIGHLIGHT_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_SELECTED_WORD_HIGHLIGHT_ENABLED;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_SEARCH_HIGHLIGHT_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DEFAULT_SELECTION_HIGHLIGHT_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DIFF_ADDED_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DIFF_ADDED_DARK_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DIFF_ALGORITHM_KEY;
import static org.jd.gui.util.decompiler.GuiPreferences.DIFF_CHANGED_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DIFF_CHANGED_DARK_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DIFF_REMOVED_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.DIFF_REMOVED_DARK_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.FONT_SIZE_KEY;
import static org.jd.gui.util.decompiler.GuiPreferences.FONT_FAMILY_KEY;
import static org.jd.gui.util.decompiler.GuiPreferences.SEARCH_HIGHLIGHT_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.SELECTION_HIGHLIGHT_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.SELECTED_WORD_HIGHLIGHT_COLOR;
import static org.jd.gui.util.decompiler.GuiPreferences.SELECTED_WORD_HIGHLIGHT_ENABLED;
import static org.jd.gui.util.decompiler.GuiPreferences.TREE_NODE_FONT_SIZE_KEY;

public class ViewerPreferencesProvider extends JPanel implements PreferencesPanel, DocumentListener {

    private static final long serialVersionUID = 1L;
    protected static final int MIN_VALUE = 2;
    protected static final int MAX_VALUE = 40;
    protected static final String DEFAULT_FONT_FAMILY = "Default";

    protected transient PreferencesPanel.PreferencesPanelChangeListener listener;
    protected JTextField fontSizeTextField;
    protected JComboBox<String> fontFamilyComboBox;
    protected JTextField treeNodeFontSizeTextField;
    protected JCheckBox selectedWordHighlightCheckBox;
    protected JButton selectedWordHighlightColorButton;
    protected JPanel selectedWordHighlightColorPreview;
    protected JButton searchHighlightColorButton;
    protected JPanel searchHighlightColorPreview;
    protected JButton selectionHighlightColorButton;
    protected JPanel selectionHighlightColorPreview;
    protected JButton diffAddedColorButton;
    protected JPanel diffAddedColorPreview;
    protected JButton diffRemovedColorButton;
    protected JPanel diffRemovedColorPreview;
    protected JButton diffChangedColorButton;
    protected JPanel diffChangedColorPreview;
    protected JComboBox<DiffAlgorithmType> diffAlgorithmComboBox;
    protected Color errorBackgroundColor = Color.RED;
    protected Color defaultBackgroundColor;
    protected Color selectedWordHighlightColor = Color.decode(DEFAULT_SELECTED_WORD_HIGHLIGHT_COLOR);
    protected Color searchHighlightColor = Color.decode(DEFAULT_SEARCH_HIGHLIGHT_COLOR);
    protected Color selectionHighlightColor = Color.decode(DEFAULT_SELECTION_HIGHLIGHT_COLOR);
    protected Color diffAddedColor = Color.decode(DEFAULT_DIFF_ADDED_COLOR);
    protected Color diffRemovedColor = Color.decode(DEFAULT_DIFF_REMOVED_COLOR);
    protected Color diffChangedColor = Color.decode(DEFAULT_DIFF_CHANGED_COLOR);
    protected Color diffAddedDarkColor = Color.decode(DEFAULT_DIFF_ADDED_DARK_COLOR);
    protected Color diffRemovedDarkColor = Color.decode(DEFAULT_DIFF_REMOVED_DARK_COLOR);
    protected Color diffChangedDarkColor = Color.decode(DEFAULT_DIFF_CHANGED_DARK_COLOR);
    protected boolean darkMode;

    public ViewerPreferencesProvider() {
        super(new GridLayout(11, 2, 6, 4));

        add(new JLabel("Font Family Of Text Area: "));
        fontFamilyComboBox = new JComboBox<>();
        fontFamilyComboBox.addItem(DEFAULT_FONT_FAMILY);
        for (String family : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) {
            fontFamilyComboBox.addItem(family);
        }
        fontFamilyComboBox.addActionListener(_ -> firePreferencesChanged());
        add(fontFamilyComboBox);

        add(new JLabel("Font Size Of Text Area (" + MIN_VALUE + ".." + MAX_VALUE + "): "));

        fontSizeTextField = new JTextField();
        fontSizeTextField.getDocument().addDocumentListener(this);
        add(fontSizeTextField);

        add(new JLabel("Font Size Of Tree Node (" + MIN_VALUE + ".." + MAX_VALUE + "): "));

        treeNodeFontSizeTextField = new JTextField();
        treeNodeFontSizeTextField.getDocument().addDocumentListener(this);
        add(treeNodeFontSizeTextField);

        add(new JLabel("Highlight Selected Word: "));

        selectedWordHighlightCheckBox = new JCheckBox();
        selectedWordHighlightCheckBox.addActionListener(_ -> firePreferencesChanged());
        add(selectedWordHighlightCheckBox);

        add(new JLabel("Highlight Color: "));

        JPanel colorPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        selectedWordHighlightColorPreview = new JPanel();
        selectedWordHighlightColorPreview.setOpaque(true);
        selectedWordHighlightColorPreview.setPreferredSize(new Dimension(18, 18));
        selectedWordHighlightColorPreview.setBorder(BorderFactory.createLineBorder(Color.GRAY));
        colorPanel.add(selectedWordHighlightColorPreview);

        selectedWordHighlightColorButton = new JButton();
        selectedWordHighlightColorButton.addActionListener(_ -> chooseSelectedWordHighlightColor());
        colorPanel.add(selectedWordHighlightColorButton);
        add(colorPanel);

        add(new JLabel("Search Highlight Color: "));
        searchHighlightColorPreview = createColorPreview();
        searchHighlightColorButton = new JButton();
        searchHighlightColorButton.addActionListener(_ -> chooseSearchHighlightColor());
        add(createColorPanel(searchHighlightColorPreview, searchHighlightColorButton));

        add(new JLabel("Selection Highlight Color: "));
        selectionHighlightColorPreview = createColorPreview();
        selectionHighlightColorButton = new JButton();
        selectionHighlightColorButton.addActionListener(_ -> chooseSelectionHighlightColor());
        add(createColorPanel(selectionHighlightColorPreview, selectionHighlightColorButton));

        add(new JLabel("Diff Added Color: "));
        diffAddedColorPreview = createColorPreview();
        diffAddedColorButton = new JButton();
        diffAddedColorButton.addActionListener(_ -> chooseDiffAddedColor());
        add(createColorPanel(diffAddedColorPreview, diffAddedColorButton));

        add(new JLabel("Diff Removed Color: "));
        diffRemovedColorPreview = createColorPreview();
        diffRemovedColorButton = new JButton();
        diffRemovedColorButton.addActionListener(_ -> chooseDiffRemovedColor());
        add(createColorPanel(diffRemovedColorPreview, diffRemovedColorButton));

        add(new JLabel("Diff Changed Color: "));
        diffChangedColorPreview = createColorPreview();
        diffChangedColorButton = new JButton();
        diffChangedColorButton.addActionListener(_ -> chooseDiffChangedColor());
        add(createColorPanel(diffChangedColorPreview, diffChangedColorButton));

        add(new JLabel("Diff Algorithm: "));
        diffAlgorithmComboBox = new JComboBox<>(DiffAlgorithmType.values());
        diffAlgorithmComboBox.addActionListener(_ -> firePreferencesChanged());
        add(diffAlgorithmComboBox);

        defaultBackgroundColor = fontSizeTextField.getBackground();
        updateColorPreviews();
    }

    // --- PreferencesPanel --- //
    @Override
    public String getPreferencesGroupTitle() { return "Viewer"; }
    @Override
    public String getPreferencesPanelTitle() { return "Appearance"; }

    @Override
    public void init(Color errorBackgroundColor) {
        this.errorBackgroundColor = errorBackgroundColor;
    }

    @Override
    public void loadPreferences(Map<String, String> preferences) {
        String fontFamily = preferences.get(FONT_FAMILY_KEY);
        if (fontFamily != null && !fontFamily.isBlank()) {
            boolean found = false;
            for (int i = 1; i < fontFamilyComboBox.getItemCount(); i++) {
                if (fontFamily.equals(fontFamilyComboBox.getItemAt(i))) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                fontFamilyComboBox.addItem(fontFamily);
            }
            fontFamilyComboBox.setSelectedItem(fontFamily);
        } else {
            fontFamilyComboBox.setSelectedIndex(0);
        }
        String fontSize = preferences.get(FONT_SIZE_KEY);
        String treeNodeFontSize = preferences.get(TREE_NODE_FONT_SIZE_KEY);

        if (fontSize == null) {
            // Search default value for the current platform
            RSyntaxTextArea textArea = ThemeUtil.applyTheme(preferences, new RSyntaxTextArea());

            fontSize = String.valueOf(textArea.getFont().getSize());
        }
        if (treeNodeFontSize == null) {
            treeNodeFontSize = String.valueOf(new JTree().getFont().getSize());
        }

        fontSizeTextField.setText(fontSize);
        fontSizeTextField.setCaretPosition(fontSizeTextField.getText().length());
        treeNodeFontSizeTextField.setText(treeNodeFontSize);
        treeNodeFontSizeTextField.setCaretPosition(treeNodeFontSizeTextField.getText().length());
        selectedWordHighlightCheckBox.setSelected(Boolean.parseBoolean(
            preferences.getOrDefault(SELECTED_WORD_HIGHLIGHT_ENABLED, DEFAULT_SELECTED_WORD_HIGHLIGHT_ENABLED)
        ));
        selectedWordHighlightColor = decodeColor(
            preferences.get(SELECTED_WORD_HIGHLIGHT_COLOR),
            Color.decode(DEFAULT_SELECTED_WORD_HIGHLIGHT_COLOR)
        );
        searchHighlightColor = decodeColor(
            preferences.get(SEARCH_HIGHLIGHT_COLOR),
            Color.decode(DEFAULT_SEARCH_HIGHLIGHT_COLOR)
        );
        selectionHighlightColor = decodeColor(
            preferences.get(SELECTION_HIGHLIGHT_COLOR),
            Color.decode(DEFAULT_SELECTION_HIGHLIGHT_COLOR)
        );
        darkMode = Boolean.parseBoolean(preferences.getOrDefault("UIMainWindowPreferencesProvider.darkMode", "false"));
        diffAddedColor = decodeColor(
            preferences.get(DIFF_ADDED_COLOR),
            Color.decode(DEFAULT_DIFF_ADDED_COLOR)
        );
        diffRemovedColor = decodeColor(
            preferences.get(DIFF_REMOVED_COLOR),
            Color.decode(DEFAULT_DIFF_REMOVED_COLOR)
        );
        diffChangedColor = decodeColor(
            preferences.get(DIFF_CHANGED_COLOR),
            Color.decode(DEFAULT_DIFF_CHANGED_COLOR)
        );
        diffAddedDarkColor = decodeColor(
            preferences.get(DIFF_ADDED_DARK_COLOR),
            Color.decode(DEFAULT_DIFF_ADDED_DARK_COLOR)
        );
        diffRemovedDarkColor = decodeColor(
            preferences.get(DIFF_REMOVED_DARK_COLOR),
            Color.decode(DEFAULT_DIFF_REMOVED_DARK_COLOR)
        );
        diffChangedDarkColor = decodeColor(
            preferences.get(DIFF_CHANGED_DARK_COLOR),
            Color.decode(DEFAULT_DIFF_CHANGED_DARK_COLOR)
        );
        diffAlgorithmComboBox.setSelectedItem(DiffAlgorithmType.fromPreference(preferences.get(DIFF_ALGORITHM_KEY)));
        updateColorPreviews();
    }

    @Override
    public void savePreferences(Map<String, String> preferences) {
        if (fontFamilyComboBox.getSelectedIndex() == 0) {
            preferences.remove(FONT_FAMILY_KEY);
        } else {
            preferences.put(FONT_FAMILY_KEY, (String) fontFamilyComboBox.getSelectedItem());
        }
        preferences.put(FONT_SIZE_KEY, fontSizeTextField.getText());
        preferences.put(TREE_NODE_FONT_SIZE_KEY, treeNodeFontSizeTextField.getText());
        preferences.put(SELECTED_WORD_HIGHLIGHT_ENABLED, Boolean.toString(selectedWordHighlightCheckBox.isSelected()));
        preferences.put(SELECTED_WORD_HIGHLIGHT_COLOR, encodeColor(selectedWordHighlightColor));
        preferences.put(SEARCH_HIGHLIGHT_COLOR, encodeColor(searchHighlightColor));
        preferences.put(SELECTION_HIGHLIGHT_COLOR, encodeColor(selectionHighlightColor));
        preferences.put(DIFF_ADDED_COLOR, encodeColor(diffAddedColor));
        preferences.put(DIFF_REMOVED_COLOR, encodeColor(diffRemovedColor));
        preferences.put(DIFF_CHANGED_COLOR, encodeColor(diffChangedColor));
        preferences.put(DIFF_ADDED_DARK_COLOR, encodeColor(diffAddedDarkColor));
        preferences.put(DIFF_REMOVED_DARK_COLOR, encodeColor(diffRemovedDarkColor));
        preferences.put(DIFF_CHANGED_DARK_COLOR, encodeColor(diffChangedDarkColor));
        DiffAlgorithmType algorithm = (DiffAlgorithmType) diffAlgorithmComboBox.getSelectedItem();
        preferences.put(DIFF_ALGORITHM_KEY, algorithm != null ? algorithm.name() : DEFAULT_DIFF_ALGORITHM);
    }

    @Override
    public boolean arePreferencesValid() {
        return isValidFontSize(fontSizeTextField.getText()) && isValidFontSize(treeNodeFontSizeTextField.getText());
    }

    protected boolean isValidFontSize(String fontSize) {
        try {
            if (fontSize != null && fontSize.matches("\\d+")) {
                int i = Integer.parseInt(fontSize);
                return i >= MIN_VALUE && i <= MAX_VALUE;
            }
        } catch (NumberFormatException e) {
            assert ExceptionUtil.printStackTrace(e);
        }
        return false;
    }

    @Override
    public void addPreferencesChangeListener(PreferencesPanel.PreferencesPanelChangeListener listener) {
        this.listener = listener;
    }

    // --- DocumentListener --- //
    @Override
    public void insertUpdate(DocumentEvent e) { onTextChange(); }
    @Override
    public void removeUpdate(DocumentEvent e) { onTextChange(); }
    @Override
    public void changedUpdate(DocumentEvent e) { onTextChange(); }

    public void onTextChange() {
        fontSizeTextField.setBackground(isValidFontSize(fontSizeTextField.getText()) ? defaultBackgroundColor : errorBackgroundColor);
        treeNodeFontSizeTextField.setBackground(isValidFontSize(treeNodeFontSizeTextField.getText()) ? defaultBackgroundColor : errorBackgroundColor);

        firePreferencesChanged();
    }

    protected void firePreferencesChanged() {
        if (listener != null) {
            listener.preferencesPanelChanged(this);
        }
    }

    @Override
    public void restoreDefaults() {
        fontFamilyComboBox.setSelectedIndex(0);
        fontSizeTextField.setText("12");
        treeNodeFontSizeTextField.setText(String.valueOf(new JTree().getFont().getSize()));
        selectedWordHighlightCheckBox.setSelected(Boolean.parseBoolean(DEFAULT_SELECTED_WORD_HIGHLIGHT_ENABLED));
        selectedWordHighlightColor = Color.decode(DEFAULT_SELECTED_WORD_HIGHLIGHT_COLOR);
        searchHighlightColor = Color.decode(DEFAULT_SEARCH_HIGHLIGHT_COLOR);
        selectionHighlightColor = Color.decode(DEFAULT_SELECTION_HIGHLIGHT_COLOR);
        diffAddedColor = Color.decode(DEFAULT_DIFF_ADDED_COLOR);
        diffRemovedColor = Color.decode(DEFAULT_DIFF_REMOVED_COLOR);
        diffChangedColor = Color.decode(DEFAULT_DIFF_CHANGED_COLOR);
        diffAddedDarkColor = Color.decode(DEFAULT_DIFF_ADDED_DARK_COLOR);
        diffRemovedDarkColor = Color.decode(DEFAULT_DIFF_REMOVED_DARK_COLOR);
        diffChangedDarkColor = Color.decode(DEFAULT_DIFF_CHANGED_DARK_COLOR);
        diffAlgorithmComboBox.setSelectedItem(DiffAlgorithmType.fromPreference(DEFAULT_DIFF_ALGORITHM));
        updateColorPreviews();
        firePreferencesChanged();
    }

    @Override
    public boolean useCompactDisplay() {
        return true;
    }

    protected void chooseSelectedWordHighlightColor() {
        Color color = JColorChooser.showDialog(this, "Selected Word Highlight Color", selectedWordHighlightColor);

        if (color != null) {
            selectedWordHighlightColor = color;
            updateColorPreviews();
            firePreferencesChanged();
        }
    }

    protected void chooseSearchHighlightColor() {
        Color color = JColorChooser.showDialog(this, "Search Highlight Color", searchHighlightColor);

        if (color != null) {
            searchHighlightColor = color;
            updateColorPreviews();
            firePreferencesChanged();
        }
    }

    protected void chooseSelectionHighlightColor() {
        Color color = JColorChooser.showDialog(this, "Selection Highlight Color", selectionHighlightColor);

        if (color != null) {
            selectionHighlightColor = color;
            updateColorPreviews();
            firePreferencesChanged();
        }
    }

    protected void chooseDiffAddedColor() {
        Color current = darkMode ? diffAddedDarkColor : diffAddedColor;
        Color color = JColorChooser.showDialog(this, "Diff Added Color", current);
        if (color != null) {
            if (darkMode) {
                diffAddedDarkColor = color;
            } else {
                diffAddedColor = color;
            }
            updateColorPreviews();
            firePreferencesChanged();
        }
    }

    protected void chooseDiffRemovedColor() {
        Color current = darkMode ? diffRemovedDarkColor : diffRemovedColor;
        Color color = JColorChooser.showDialog(this, "Diff Removed Color", current);
        if (color != null) {
            if (darkMode) {
                diffRemovedDarkColor = color;
            } else {
                diffRemovedColor = color;
            }
            updateColorPreviews();
            firePreferencesChanged();
        }
    }

    protected void chooseDiffChangedColor() {
        Color current = darkMode ? diffChangedDarkColor : diffChangedColor;
        Color color = JColorChooser.showDialog(this, "Diff Changed Color", current);
        if (color != null) {
            if (darkMode) {
                diffChangedDarkColor = color;
            } else {
                diffChangedColor = color;
            }
            updateColorPreviews();
            firePreferencesChanged();
        }
    }

    protected void updateColorPreviews() {
        selectedWordHighlightColorPreview.setBackground(selectedWordHighlightColor);
        selectedWordHighlightColorButton.setText(encodeColor(selectedWordHighlightColor));
        searchHighlightColorPreview.setBackground(searchHighlightColor);
        searchHighlightColorButton.setText(encodeColor(searchHighlightColor));
        selectionHighlightColorPreview.setBackground(selectionHighlightColor);
        selectionHighlightColorButton.setText(encodeColor(selectionHighlightColor));
        Color activeAdded = darkMode ? diffAddedDarkColor : diffAddedColor;
        Color activeRemoved = darkMode ? diffRemovedDarkColor : diffRemovedColor;
        Color activeChanged = darkMode ? diffChangedDarkColor : diffChangedColor;
        diffAddedColorPreview.setBackground(activeAdded);
        diffAddedColorButton.setText(encodeColor(activeAdded));
        diffRemovedColorPreview.setBackground(activeRemoved);
        diffRemovedColorButton.setText(encodeColor(activeRemoved));
        diffChangedColorPreview.setBackground(activeChanged);
        diffChangedColorButton.setText(encodeColor(activeChanged));
    }

    protected JPanel createColorPreview() {
        JPanel preview = new JPanel();
        preview.setOpaque(true);
        preview.setPreferredSize(new Dimension(18, 18));
        preview.setBorder(BorderFactory.createLineBorder(Color.GRAY));
        return preview;
    }

    protected JPanel createColorPanel(JPanel preview, JButton button) {
        JPanel colorPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        colorPanel.add(preview);
        colorPanel.add(button);
        return colorPanel;
    }

    protected static String encodeColor(Color color) {
        return String.format("0x%06X", color.getRGB() & 0xFFFFFF);
    }

    protected static Color decodeColor(String value, Color fallbackColor) {
        if (value == null || value.isBlank()) {
            return fallbackColor;
        }

        try {
            return Color.decode(value);
        } catch (NumberFormatException e) {
            assert ExceptionUtil.printStackTrace(e);
            return fallbackColor;
        }
    }
}
