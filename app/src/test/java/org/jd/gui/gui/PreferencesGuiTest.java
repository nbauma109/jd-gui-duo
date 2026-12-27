/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.gui;
import org.assertj.swing.core.GenericTypeMatcher;
import org.assertj.swing.edt.GuiActionRunner;
import org.assertj.swing.fixture.DialogFixture;
import org.assertj.swing.fixture.JTextComponentFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.awt.Container;
import java.awt.event.KeyEvent;
import java.util.List;

import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JTextField;

import static org.assertj.core.api.Assertions.assertThat;

class PreferencesGuiTest extends GuiTestBase {

    @Test
    void preferencesDialogOpensWithTheMenuAndWithItsShortcut() {
        clickMenu("Help", "Preferences...");
        DialogFixture dialog = dialog("Preferences");
        button(dialog, "Ok").requireVisible();
        button(dialog, "Cancel").requireVisible().click();
        waitUntil("the dialog is closed", () -> !isDialogShowing("Preferences"));

        pressShortcut(KeyEvent.VK_P, KeyEvent.VK_SHIFT);
        dialog("Preferences").requireVisible();
        assertThat(isDialogShowing("Preferences")).isTrue();
    }

    @Test
    void preferencesShowTheDecompilerAndViewerSettings() {
        clickMenu("Help", "Preferences...");
        DialogFixture dialog = dialog("Preferences");

        dialog.label(org.assertj.swing.core.matcher.JLabelMatcher.withText("Font Size Of Text Area (2..40): ")).requireVisible();
        dialog.checkBox(new GenericTypeMatcher<JCheckBox>(JCheckBox.class) {
            @Override
            protected boolean isMatching(JCheckBox box) {
                return box.isShowing() && "Dark Mode (needs restart)".equals(box.getText());
            }
        }).requireVisible();
    }

    @ParameterizedTest(name = "\"{0}\" is {1}")
    @CsvSource({"2, valid", "15, valid", "40, valid", "1, refused", "41, refused", "99, refused", "abc, refused", "-1, refused", "1.5, refused"})
    void fontSizeMustBeAnIntegerFromTwoToForty(String value, String verdict) {
        clickMenu("Help", "Preferences...");
        DialogFixture dialog = dialog("Preferences");
        try {
            typeText(fontSizeField(dialog), value);

            assertThat(button(dialog, "Ok").target().isEnabled()).isEqualTo("valid".equals(verdict));
        } finally {
            button(dialog, "Cancel").click();
            waitUntil("the dialog is closed", () -> !isDialogShowing("Preferences"));
        }
    }

    @Test
    void emptyFontSizeIsRefused() {
        clickMenu("Help", "Preferences...");
        DialogFixture dialog = dialog("Preferences");
        try {
            fontSizeField(dialog).setText("");

            assertThat(button(dialog, "Ok").target().isEnabled()).isFalse();
        } finally {
            button(dialog, "Cancel").click();
            waitUntil("the dialog is closed", () -> !isDialogShowing("Preferences"));
        }
    }

    @Test
    void changedPreferenceIsDiscardedWhenCancelled() {
        clickMenu("Help", "Preferences...");
        DialogFixture dialog = dialog("Preferences");
        String original = fontSizeField(dialog).text();
        typeText(fontSizeField(dialog), "17");
        button(dialog, "Cancel").click();
        waitUntil("the dialog is closed", () -> !isDialogShowing("Preferences"));

        clickMenu("Help", "Preferences...");
        DialogFixture reopened = dialog("Preferences");
        assertThat(fontSizeField(reopened).text()).isEqualTo(original);
        button(reopened, "Cancel").click();
    }

    @Test
    void fontSizePreferenceIsAppliedToTheSourceView() {
        openFixtureJar();
        openType("Greeter");
        int original = GuiActionRunner.execute(() -> sourceArea().getFont().getSize());

        clickMenu("Help", "Preferences...");
        DialogFixture dialog = dialog("Preferences");
        typeText(field(dialog, String.valueOf(original)), "20");
        button(dialog, "Ok").click();
        waitUntil("the dialog is closed", () -> !isDialogShowing("Preferences"));

        waitUntil("the font size is applied", () -> sourceArea().getFont().getSize() == 20);

        clickMenu("Help", "Preferences...");
        dialog = dialog("Preferences");
        typeText(field(dialog, "20"), String.valueOf(original));
        button(dialog, "Ok").click();
        waitUntil("the font size is restored", () -> sourceArea().getFont().getSize() == original);
        assertThat(GuiActionRunner.execute(() -> sourceArea().getFont().getSize())).isEqualTo(original);
    }

    @Test
    void keyBindingsDialogListsTheShortcuts() {
        clickMenu("Help", "Key Bindings...");
        DialogFixture dialog = dialog("Key Bindings");

        JTable table = dialog.table().target();
        String content = GuiActionRunner.execute(() -> {
            StringBuilder sb = new StringBuilder();
            for (int r = 0; r < table.getRowCount(); r++) {
                for (int c = 0; c < table.getColumnCount(); c++) {
                    sb.append(table.getValueAt(r, c)).append('|');
                }
                sb.append('\n');
            }
            return sb.toString();
        });
        assertThat(content).contains("Open File...").contains("Quick Outline...").contains("Find Next");
        button(dialog, "Restore Defaults").requireEnabled();
        button(dialog, "Cancel").click();
        waitUntil("the dialog is closed", () -> !isDialogShowing("Key Bindings"));
    }

    @Test
    void securedAndEclipsePreferencesDialogsOpenAndCanBeCancelled() {
        for (String title : new String[] {"Secured Preferences", "Eclipse Preferences"}) {
            clickMenu("Help", title + "...");
            DialogFixture dialog = dialog(title);
            button(dialog, "Cancel").click();
            waitUntil("the " + title + " dialog is closed", () -> !isDialogShowing(title));
            assertThat(isDialogShowing(title)).isFalse();
        }
    }

    /** The field of the font size of the text area: the one after its label. */
    private static JTextComponentFixture fontSizeField(DialogFixture dialog) {
        JLabel label = robot.finder().find(dialog.target(), new GenericTypeMatcher<JLabel>(JLabel.class) {
            @Override
            protected boolean isMatching(JLabel candidate) {
                return candidate.isShowing() && candidate.getText() != null && candidate.getText().startsWith("Font Size Of Text Area");
            }
        });
        JTextField field = GuiActionRunner.execute(() -> {
            Container panel = label.getParent();
            return (JTextField) panel.getComponent(List.of(panel.getComponents()).indexOf(label) + 1);
        });
        return new JTextComponentFixture(robot, field);
    }

    /** The text field of the dialog showing the given value. */
    private static JTextComponentFixture field(DialogFixture dialog, String value) {
        // several fields can show the same value (the font sizes): the first one is the first in the panel
        JTextField first = robot.finder().findAll(dialog.target(), new GenericTypeMatcher<JTextField>(JTextField.class) {
            @Override
            protected boolean isMatching(JTextField field) {
                return field.isShowing() && value.equals(field.getText());
            }
        }).stream().map(JTextField.class::cast).findFirst().orElseThrow(() -> new AssertionError("No field showing " + value));
        return new JTextComponentFixture(robot, first);
    }
}
