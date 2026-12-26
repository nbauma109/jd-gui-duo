/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.gui;

import org.junit.jupiter.api.Test;
import org.assertj.swing.edt.GuiActionRunner;
import org.jd.gui.view.component.panel.DockablePanel;

import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JSplitPane;
import java.awt.Container;

import java.awt.event.KeyEvent;

import static org.assertj.core.api.Assertions.assertThat;

class MainWindowGuiTest extends GuiTestBase {

    @Test
    void startsWithWelcomeScreenAndMainMenus() {
        window.requireVisible();
        assertThat(window.target().getTitle()).isEqualTo("Java Decompiler");
        window.label(org.assertj.swing.core.matcher.JLabelMatcher.withText("No files are open")).requireVisible();
        for (String menu : new String[] {"File", "Edit", "Navigation", "Search", "Debug", "Help"}) {
            mainMenuItem(menu).requireVisible();
        }
    }

    @Test
    void actionsThatNeedAnOpenFileAreDisabledOnStartup() {
        assertThat(isMenuEnabled("File", "Open File...")).isTrue();
        assertThat(isMenuEnabled("File", "Close")).isFalse();
        assertThat(isMenuEnabled("File", "Save")).isFalse();
        assertThat(isMenuEnabled("File", "Save All Sources")).isFalse();
        assertThat(isMenuEnabled("Edit", "Find...")).isFalse();
        assertThat(isMenuEnabled("Navigation", "Open Type...")).isFalse();
        assertThat(isMenuEnabled("Navigation", "Go to Line...")).isFalse();
        assertThat(isMenuEnabled("Search", "Search...")).isFalse();
    }

    @Test
    void dockDebugPanelMainMenuRemainsUsableInAClippedLayout() {
        DockablePanel dock = findAll(DockablePanel.class, candidate -> candidate.isShowing()).getFirst();
        GuiActionRunner.execute(() -> {
            JFrame frame = (JFrame) window.target();
            JMenu menu = (JMenu) menuItem(frame.getJMenuBar(), "Debug", "Dock Debug Panel");
            assertThat(menu.isEnabled()).isTrue();
            java.awt.Dimension size = dock.getSize();
            boolean initiallyHidden = dock.getComponentCount() == 1 && !(dock.getComponent(0) instanceof javax.swing.JLayeredPane);
            boolean initiallyCollapsed = dock.getComponentCount() == 2;
            try {
                chooseDockFromMainMenu(frame, menu, "Dock Bottom");
                dock.setSize(1000, 48);
                layoutTree(dock);
                chooseDockFromMainMenu(frame, menu, "Dock Right");
                layoutTree(dock);
                JSplitPane split = java.util.Arrays.stream(((Container) dock.getComponent(0)).getComponents())
                        .filter(JSplitPane.class::isInstance).map(JSplitPane.class::cast).findFirst().orElseThrow();
                assertThat(split.getOrientation()).isEqualTo(JSplitPane.HORIZONTAL_SPLIT);
            } finally {
                chooseDockFromMainMenu(frame, menu, "Dock Right");
                if (initiallyHidden) {
                    dock.setSessionActive(true); // only an active-to-inactive change hides the panel
                    dock.setSessionActive(false);
                } else if (initiallyCollapsed) {
                    java.util.Arrays.stream(((Container) dock.getComponent(0)).getComponents())
                            .filter(javax.swing.JButton.class::isInstance).map(javax.swing.JButton.class::cast)
                            .filter(button -> "UIRemoteDebug.flap".equals(button.getName())).findFirst().orElseThrow().doClick(0);
                }
                dock.setSize(size);
                frame.validate();
            }
        });
    }

    private static void chooseDockFromMainMenu(JFrame frame, JMenu menu, String side) {
        menu.setSelected(true);
        try {
            menuItem(frame.getJMenuBar(), "Debug", "Dock Debug Panel", side).doClick(0);
        } finally {
            menu.setSelected(false);
        }
    }

    private static void layoutTree(Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                layoutTree(nested);
            }
        }
    }

    @Test
    void aboutDialogListsTheDecompilersAndClosesWithOk() {
        clickMenu("Help", "About...");
        org.assertj.swing.fixture.DialogFixture about = dialog("About Java Decompiler");
        about.label(org.assertj.swing.core.matcher.JLabelMatcher.withText("JD-GUI-DUO")).requireVisible();
        about.label(org.assertj.swing.core.matcher.JLabelMatcher.withText("Transformer API")).requireVisible();
        about.label(org.assertj.swing.core.matcher.JLabelMatcher.withText("CFR")).requireVisible();
        button(about, "Ok").click();
        waitUntil("the About dialog is closed", () -> !isDialogShowing("About Java Decompiler"));
        assertThat(isDialogShowing("About Java Decompiler")).isFalse();
    }

    @Test
    void aboutDialogOpensWithItsKeyboardShortcut() {
        pressKey(KeyEvent.VK_F1);
        dialog("About Java Decompiler").requireVisible();
        assertThat(isDialogShowing("About Java Decompiler")).isTrue();
    }

    @Test
    void toggleHighlightCheckboxMenuItemCanBeSwitchedOffAndOn() {
        org.assertj.swing.fixture.JMenuItemFixture item = mainMenuItem("Search", "Toggle Highlight");
        boolean initial = item.target().isSelected();
        item.click();
        waitUntil("the check box item flips", () -> item.target().isSelected() != initial);
        mainMenuItem("Search", "Toggle Highlight").click();
        waitUntil("the check box item flips back", () -> item.target().isSelected() == initial);
        assertThat(item.target().isSelected()).isEqualTo(initial);
    }
}
