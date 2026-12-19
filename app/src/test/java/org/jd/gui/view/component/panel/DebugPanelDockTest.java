/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.panel;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.WindowEvent;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

import static org.assertj.core.api.Assertions.assertThat;

class DebugPanelDockTest {
    private static final String EXPRESSIONS = "Expressions";
    private static final String FLOATING = "Floating Window";

    @Test
    void openingThePanelUsesTheRightSideAndUpdatesDoNotResetTheDivider() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Fixture fixture = new Fixture();
            assertThat(fixture.dock.getComponent(0)).isNotInstanceOf(JSplitPane.class);
            assertThat(SwingUtilities.isDescendingFrom(fixture.editor, fixture.dock)).isTrue();
            fixture.dock.showPanel();
            JSplitPane split = fixture.layout();
            assertThat(split.getOrientation()).isEqualTo(JSplitPane.HORIZONTAL_SPLIT);
            assertThat(split.isContinuousLayout()).isTrue();
            assertThat(split.getResizeWeight()).isEqualTo(1.0);
            assertThat(split.getRightComponent().getWidth()).isEqualTo(440);
            assertThat(SwingUtilities.isDescendingFrom(fixture.tabs, split.getRightComponent())).isTrue();
            assertThat(fixture.menuItem("Dock Right").isSelected()).isTrue();

            split.setDividerLocation(570);
            split.doLayout();
            int width = split.getRightComponent().getWidth();
            fixture.dock.showPanel();
            assertThat(fixture.layout()).isSameAs(split);
            assertThat(split.getRightComponent().getWidth()).isEqualTo(width);
            assertThat(fixture.preferences).containsEntry(DebugPanelDock.WIDTH_KEY, Integer.toString(width));
        });
    }

    @Test
    void movingThePanelKeepsTheSameTabsAndIndependentHorizontalAndVerticalSizes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Fixture fixture = new Fixture();
            fixture.dock.showPanel();
            JSplitPane split = fixture.layout();
            split.setDividerLocation(600);
            split.doLayout();
            int width = split.getRightComponent().getWidth();
            fixture.tabs.setSelectedIndex(2);

            fixture.choose("Dock Left");
            split = fixture.layout();
            assertThat(split.getLeftComponent().getWidth()).isEqualTo(width);
            assertThat(split.getResizeWeight()).isZero();
            assertThat(SwingUtilities.isDescendingFrom(fixture.tabs, split.getLeftComponent())).isTrue();
            assertThat(fixture.tabs.getSelectedIndex()).isEqualTo(2);

            fixture.choose("Dock Bottom");
            split = fixture.layout();
            assertThat(split.getOrientation()).isEqualTo(JSplitPane.VERTICAL_SPLIT);
            assertThat(split.getRightComponent().getHeight()).isEqualTo(240);
            assertThat(SwingUtilities.isDescendingFrom(fixture.tabs, split.getRightComponent())).isTrue();
            split.setDividerLocation(410);
            split.doLayout();
            int height = split.getRightComponent().getHeight();

            fixture.choose("Dock Top");
            split = fixture.layout();
            assertThat(split.getLeftComponent().getHeight()).isEqualTo(height);
            assertThat(SwingUtilities.isDescendingFrom(fixture.tabs, split.getLeftComponent())).isTrue();
            assertThat(fixture.preferences).containsEntry(DebugPanelDock.POSITION_KEY, "TOP")
                    .containsEntry(DebugPanelDock.HEIGHT_KEY, Integer.toString(height));
            assertThat(fixture.menuItem("Dock Top").isSelected()).isTrue();

            fixture.choose("Dock Right");
            split = fixture.layout();
            assertThat(split.getRightComponent().getWidth()).isEqualTo(width);
            assertThat(fixture.tabs.getTitleAt(fixture.tabs.getSelectedIndex())).isEqualTo(EXPRESSIONS);
            assertThat(SwingUtilities.isDescendingFrom(fixture.editor, split.getLeftComponent())).isTrue();
        });
    }

    @Test
    void savedSideAndSizeAreRestoredAndClampedWithoutConsumingTheEditor() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Map<String, String> preferences = new HashMap<>(Map.of(DebugPanelDock.POSITION_KEY, "BOTTOM", DebugPanelDock.HEIGHT_KEY, "10000"));
            Fixture fixture = new Fixture(preferences, List.of());
            fixture.dock.showPanel();
            JSplitPane split = fixture.layout();
            assertThat(split.getOrientation()).isEqualTo(JSplitPane.VERTICAL_SPLIT);
            assertThat(split.getLeftComponent().getHeight()).isGreaterThanOrEqualTo(80);
            assertThat(split.getRightComponent().getHeight()).isGreaterThanOrEqualTo(90);
            assertThat(preferences).containsEntry(DebugPanelDock.HEIGHT_KEY, "10000");
        });
    }

    @Test
    void invalidPreferencesFallBackToTheDefault() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (String invalid : List.of("not a number", "-1")) {
                Fixture fixture = new Fixture(new HashMap<>(Map.of(DebugPanelDock.POSITION_KEY, "UNKNOWN", DebugPanelDock.WIDTH_KEY, invalid)), List.of());
                fixture.dock.showPanel();
                assertThat(fixture.layout().getRightComponent().getWidth()).isEqualTo(440);
                assertThat(fixture.menuItem("Dock Right").isSelected()).isTrue();
            }
        });
    }

    @Test
    @Tag("gui")
    void floatingKeepsLiveTabsAndSharedActionsAndClosingRedocks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Action resume = new AbstractAction("Resume") {
                @Override
                public void actionPerformed(ActionEvent e) {
                    // The shared action's identity is checked below.
                }
            };
            Fixture fixture = new Fixture(new HashMap<>(), List.of(resume));
            JFrame frame = new JFrame();
            try {
                frame.setContentPane(fixture.dock);
                frame.setSize(800, 500);
                frame.setVisible(true);
                fixture.dock.showPanel();
                fixture.choose("Dock Bottom");
                fixture.tabs.setSelectedIndex(2);
                fixture.choose(FLOATING);
                JDialog dialog = (JDialog) SwingUtilities.getWindowAncestor(fixture.tabs);
                assertThat(dialog.isShowing()).isTrue();
                assertThat(dialog.isModal()).isFalse();
                assertThat(dialog.getOwner()).isSameAs(frame);
                assertThat(dialog.getJMenuBar().getMenu(0).getItem(0).getAction()).isSameAs(resume);
                assertThat(fixture.dock.getComponent(0)).isNotInstanceOf(JSplitPane.class);
                assertThat(fixture.menuItem(FLOATING).isSelected()).isTrue();

                fixture.dock.showPanel();
                assertThat(SwingUtilities.getWindowAncestor(fixture.tabs)).isSameAs(dialog);
                assertThat(fixture.tabs.getSelectedIndex()).isEqualTo(2);
                dialog.setSize(new Dimension(560, 350));
                dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING));
                assertThat(dialog.isDisplayable()).isFalse();
                assertThat(SwingUtilities.getWindowAncestor(fixture.tabs)).isSameAs(frame);
                assertThat(fixture.menuItem("Dock Bottom").isSelected()).isTrue();
                assertThat(fixture.tabs.getSelectedIndex()).isEqualTo(2);

                fixture.choose(FLOATING);
                JDialog reopened = (JDialog) SwingUtilities.getWindowAncestor(fixture.tabs);
                assertThat(reopened.getSize()).isEqualTo(new Dimension(560, 350));
                fixture.choose("Dock Left");
                assertThat(reopened.isDisplayable()).isFalse();
                assertThat(SwingUtilities.getWindowAncestor(fixture.tabs)).isSameAs(frame);
                assertThat(fixture.menuItem("Dock Left").isSelected()).isTrue();
            } finally {
                frame.dispose();
            }
        });
    }

    private static final class Fixture {
        private final JPanel editor = new JPanel();
        private final JTabbedPane tabs = new JTabbedPane();
        private final Map<String, String> preferences;
        private final DebugPanelDock dock;

        private Fixture() {
            this(new HashMap<>(), List.of());
        }

        private Fixture(Map<String, String> preferences, List<Action> actions) {
            this.preferences = preferences;
            tabs.addTab("Variables", new JLabel("Variable"));
            tabs.addTab("Breakpoints", new JLabel("Breakpoint"));
            tabs.addTab(EXPRESSIONS, new JLabel("Expression"));
            dock = new DebugPanelDock(editor, tabs, preferences, actions);
            dock.setSize(1000, 600);
        }

        private JSplitPane layout() {
            dock.doLayout();
            JSplitPane split = (JSplitPane) dock.getComponent(0);
            split.doLayout();
            return split;
        }

        private JRadioButtonMenuItem menuItem(String label) {
            return Arrays.stream(dock.createDockPopup().getComponents())
                    .filter(JRadioButtonMenuItem.class::isInstance)
                    .map(JRadioButtonMenuItem.class::cast)
                    .filter(item -> label.equals(item.getText()))
                    .findFirst().orElseThrow();
        }

        private void choose(String label) {
            menuItem(label).doClick(0);
        }
    }
}
