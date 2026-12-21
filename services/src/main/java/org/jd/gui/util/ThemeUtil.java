/*
 * © 2025-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */
package org.jd.gui.util;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.Theme;
import org.jd.core.v1.service.converter.classfiletojavasyntax.util.ExceptionUtil;
import org.jd.gui.api.API;
import org.jd.gui.util.KeyBindings.Binding;
import org.jd.gui.util.decompiler.GuiPreferences;
import org.jd.gui.view.component.diff.DiffAlgorithmType;
import org.jd.gui.view.component.diff.DiffPanel;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.font.TextAttribute;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;

public class ThemeUtil {

    private static final String DEFAULT_FONT_PROPERTY = "jd.defaultFont";

    private ThemeUtil() {
    }

    public static RSyntaxTextArea applyTheme(API api, RSyntaxTextArea rSyntaxTextArea) {
        return applyTheme(api.getPreferences(), rSyntaxTextArea);
    }

    public static RSyntaxTextArea applyTheme(Map<String, String> preferences, RSyntaxTextArea rSyntaxTextArea) {
        String themeResource;
        if (Boolean.parseBoolean(preferences.getOrDefault("UIMainWindowPreferencesProvider.darkMode", "false"))) {
            themeResource = "rsyntaxtextarea/themes/dark.xml";
        } else {
            themeResource = "rsyntaxtextarea/themes/eclipse.xml";
        }
        try (InputStream resourceAsStream = RSyntaxTextArea.class.getClassLoader().getResourceAsStream(themeResource)) {
            Theme theme = Theme.load(resourceAsStream);
            theme.apply(rSyntaxTextArea);
        } catch (IOException e) {
            ExceptionUtil.printStackTrace(e);
        }
        rSyntaxTextArea.putClientProperty(DEFAULT_FONT_PROPERTY, rSyntaxTextArea.getFont());
        applyFontPreferences(preferences, rSyntaxTextArea);
        releaseDebugShortcuts(preferences, rSyntaxTextArea);
        return rSyntaxTextArea;
    }

    public static void registerDiffIcons() {
        registerDiffIcon("DiffPanel.previousIcon", "/org/jd/gui/images/prev_nav.png");
        registerDiffIcon("DiffPanel.nextIcon", "/org/jd/gui/images/next_nav.png");
    }

    private static void registerDiffIcon(String uiKey, String resourcePath) {
        var url = ThemeUtil.class.getResource(resourcePath);
        if (url != null) {
            UIManager.put(uiKey, new ImageIcon(url));
        }
    }

    public static DiffPanel applyTheme(Map<String, String> preferences, DiffPanel diffPanel) {
        String themeResource = Boolean.parseBoolean(preferences.getOrDefault("UIMainWindowPreferencesProvider.darkMode", "false"))
            ? "rsyntaxtextarea/themes/dark.xml"
            : "rsyntaxtextarea/themes/eclipse.xml";
        try (InputStream resourceAsStream = RSyntaxTextArea.class.getClassLoader().getResourceAsStream(themeResource)) {
            if (resourceAsStream != null) {
                Theme theme = Theme.load(resourceAsStream);
                diffPanel.applyTheme(theme);
            }
        } catch (IOException e) {
            ExceptionUtil.printStackTrace(e);
        }
        String family = preferences.get(GuiPreferences.FONT_FAMILY_KEY);
        String fontSize = preferences.get(GuiPreferences.FONT_SIZE_KEY);
        float size = 12f;
        if (fontSize != null && !fontSize.isBlank()) {
            try {
                float parsed = Float.parseFloat(fontSize);
                if (Float.isFinite(parsed) && parsed > 0f) {
                    size = parsed;
                }
            } catch (NumberFormatException _) {
                // Keep default font size.
            }
        }
        String resolvedFamily = (family == null || family.isBlank()) ? Font.MONOSPACED : family;
        diffPanel.setEditorFont(new Font(resolvedFamily, Font.PLAIN, 12).deriveFont(size));
        applyHighlightColors(preferences, diffPanel);
        applyDiffColors(preferences, diffPanel);
        diffPanel.setDiffAlgorithm(DiffAlgorithmType.fromPreference(preferences.get(GuiPreferences.DIFF_ALGORITHM_KEY)).create());
        return diffPanel;
    }

    private static void applyHighlightColors(Map<String, String> preferences, DiffPanel diffPanel) {
        boolean markOccurrences = Boolean.parseBoolean(preferences.getOrDefault(
            GuiPreferences.SELECTED_WORD_HIGHLIGHT_ENABLED,
            GuiPreferences.DEFAULT_SELECTED_WORD_HIGHLIGHT_ENABLED));
        Color markColor = decodeColor(preferences.get(GuiPreferences.SELECTED_WORD_HIGHLIGHT_COLOR),
            Color.decode(GuiPreferences.DEFAULT_SELECTED_WORD_HIGHLIGHT_COLOR));
        Color searchColor = decodeColor(preferences.get(GuiPreferences.SEARCH_HIGHLIGHT_COLOR),
            Color.decode(GuiPreferences.DEFAULT_SEARCH_HIGHLIGHT_COLOR));
        Color selectionColor = decodeColor(preferences.get(GuiPreferences.SELECTION_HIGHLIGHT_COLOR),
            Color.decode(GuiPreferences.DEFAULT_SELECTION_HIGHLIGHT_COLOR));
        diffPanel.setHighlightColors(markOccurrences, markColor, searchColor, selectionColor);
    }

    private static void applyDiffColors(Map<String, String> preferences, DiffPanel diffPanel) {
        boolean darkMode = Boolean.parseBoolean(preferences.getOrDefault("UIMainWindowPreferencesProvider.darkMode", "false"));
        Color added = darkMode
            ? decodeColor(preferences.get(GuiPreferences.DIFF_ADDED_DARK_COLOR), null)
            : decodeColor(preferences.get(GuiPreferences.DIFF_ADDED_COLOR), null);
        Color removed = darkMode
            ? decodeColor(preferences.get(GuiPreferences.DIFF_REMOVED_DARK_COLOR), null)
            : decodeColor(preferences.get(GuiPreferences.DIFF_REMOVED_COLOR), null);
        Color changed = darkMode
            ? decodeColor(preferences.get(GuiPreferences.DIFF_CHANGED_DARK_COLOR), null)
            : decodeColor(preferences.get(GuiPreferences.DIFF_CHANGED_COLOR), null);
        diffPanel.setDiffColors(added, removed, changed);
    }

    private static Color decodeColor(String value, Color fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Color.decode(value);
        } catch (NumberFormatException _) {
            return fallback;
        }
    }

    public static void applyFontPreferences(Map<String, String> preferences, RSyntaxTextArea rSyntaxTextArea) {
        String family = preferences.get(GuiPreferences.FONT_FAMILY_KEY);
        Font font = rSyntaxTextArea.getFont();
        if (family == null || family.isBlank()) {
            if (rSyntaxTextArea.getClientProperty(DEFAULT_FONT_PROPERTY) instanceof Font defaultFont) {
                font = defaultFont.deriveFont(font.getSize2D());
            }
        } else {
            Map<TextAttribute, Object> attributes = new HashMap<>(font.getAttributes());
            attributes.put(TextAttribute.FAMILY, family);
            font = new Font(attributes);
        }
        String fontSize = preferences.get(GuiPreferences.FONT_SIZE_KEY);
        if (fontSize != null) {
            try {
                font = font.deriveFont(Float.parseFloat(fontSize));
            } catch (Exception e) {
                ExceptionUtil.printStackTrace(e);
            }
        }
        rSyntaxTextArea.setFont(font);
    }

    private static final Binding[] DEBUG_BINDINGS = {
        Binding.REMOTE_DEBUG, Binding.DISCONNECT, Binding.RESUME, Binding.STEP_INTO, Binding.STEP_OVER,
        Binding.STEP_RETURN, Binding.DROP_TO_FRAME, Binding.RUN_TO_LINE, Binding.TOGGLE_BREAKPOINT, Binding.INSPECT
    };

    /**
     * The editor binds some keys itself (e.g. Ctrl+F2 toggles a bookmark). Component bindings win over menu
     * accelerators, so shadow the ones that collide with a debug shortcut to let the shortcut reach the menu.
     */
    private static void releaseDebugShortcuts(Map<String, String> preferences, RSyntaxTextArea textArea) {
        refreshDebugShortcuts(preferences, textArea);
    }

    private static final String SHADOWED_KEYS = "jd.debugShadowedKeys";

    /**
     * Shadows the editor bindings that collide with the configured debug shortcuts. Called again when the key bindings
     * change: the editor's own binding comes back for a key that no longer collides.
     */
    public static void refreshDebugShortcuts(Map<String, String> preferences, RSyntaxTextArea textArea) {
        InputMap inputMap = textArea.getInputMap(JComponent.WHEN_FOCUSED);
        if (textArea.getClientProperty(SHADOWED_KEYS) instanceof Map<?, ?> previous) {
            // put back what the shadow replaced: the editor's own local entry, or nothing (the inherited binding shows again)
            for (Map.Entry<?, ?> entry : previous.entrySet()) {
                if (entry.getValue() == null) {
                    inputMap.remove((KeyStroke) entry.getKey());
                } else {
                    inputMap.put((KeyStroke) entry.getKey(), entry.getValue());
                }
            }
        }
        Map<KeyStroke, Object> shadowed = new java.util.HashMap<>();
        java.util.Set<KeyStroke> localKeys = inputMap.keys() == null ? java.util.Set.of() : new java.util.HashSet<>(java.util.Arrays.asList(inputMap.keys()));
        for (Binding binding : DEBUG_BINDINGS) {
            KeyStroke keyStroke = KeyBindings.getConfiguredKeyStroke(preferences, binding);
            if (keyStroke != null && inputMap.get(keyStroke) != null && !shadowed.containsKey(keyStroke)) {
                shadowed.put(keyStroke, localKeys.contains(keyStroke) ? inputMap.get(keyStroke) : null);
                inputMap.put(keyStroke, "none");
            }
        }
        textArea.putClientProperty(SHADOWED_KEYS, shadowed);
    }

    private static final int JAVA_MAJOR_VERSION = Runtime.version().feature();

    private static final Icon ZERO_WIDTH_ICON = new Icon() {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            // zero-width spacer — nothing to paint
        }

        @Override
        public int getIconWidth() {
            return 0;
        }

        @Override
        public int getIconHeight() {
            return 0;
        }
    };

    public static String getDefaultLookAndFeel() {
        return Optional.ofNullable(System.getProperty("swing.defaultlaf")).orElseGet(UIManager::getSystemLookAndFeelClassName);
    }

    /**
     * Workaround for JDK-8370945: Windows LAF in Java 24+ lets the check-icon factory reserve
     * non-zero column space for regular JMenuItems, causing unwanted left padding in menus that
     * contain no checkboxes or radio buttons.

     * Fix: after the LAF is installed, replace the "MenuItem.checkIconFactory" UIManager key with
     * null (so the factory's instanceof-guard in BasicMenuItemUI fails) and set "MenuItem.checkIcon"
     * to a zero-width placeholder.  JCheckBoxMenuItem and JRadioButtonMenuItem are unaffected
     * because they read "CheckBoxMenuItem.*" / "RadioButtonMenuItem.*" keys, not "MenuItem.*".

     * Remove once OpenJDK PR #29730 ships in a released JDK.
     */
    public static void applyMenuItemPaddingFix() {
        if (JAVA_MAJOR_VERSION < 24) {
            return;
        }
        LookAndFeel laf = UIManager.getLookAndFeel();
        if (laf == null || !"Windows".equals(laf.getID())) {
            return;
        }
        // "MenuItem" covers JMenuItem; "Menu" covers JMenu (submenu items in a popup).
        // Both prefixes must be patched because popup column width is the max across all items,
        // and a single JMenu entry (e.g. "Recent Files") would otherwise inflate the whole column.
        UIManager.put("MenuItem.checkIconFactory", null);
        UIManager.put("MenuItem.checkIcon", ZERO_WIDTH_ICON);
        UIManager.put("Menu.checkIconFactory", null);
        UIManager.put("Menu.checkIcon", ZERO_WIDTH_ICON);
    }

}
