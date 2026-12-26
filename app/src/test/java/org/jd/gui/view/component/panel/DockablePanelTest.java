/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.panel;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.WindowEvent;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import static org.assertj.core.api.Assertions.assertThat;

class DockablePanelTest {
    private static final String DEBUG_WIDTH = "UIRemoteDebug.dockWidth";
    private static final String DEBUG_POSITION = "UIRemoteDebug.dockPosition";
    private static final String DEBUG_HEIGHT = "UIRemoteDebug.dockHeight";
    private static final String DEBUG_COLLAPSED = "UIRemoteDebug.collapsed";
    private static final String EXPLORER_WIDTH = "UIProjectExplorer.dockWidth";
    private static final String EXPLORER_HEIGHT = "UIProjectExplorer.dockHeight";
    private static final String EXPLORER_POSITION = "UIProjectExplorer.dockPosition";
    private static final String EXPLORER_COLLAPSED = "UIProjectExplorer.collapsed";
    private static final String EXPRESSIONS = "Expressions";
    private static final String FLOATING = "Floating Window";

    @Test
    void menuIconsPaintWithoutAComponent() {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        try {
            for (javax.swing.Icon icon : List.of(new DockablePanel.DockIcon(null), new DockablePanel.GripIcon(),
                    new DockablePanel.TriangleIcon(SwingConstants.WEST))) {
                org.assertj.core.api.Assertions.assertThatCode(() -> icon.paintIcon(null, graphics, 0, 0)).doesNotThrowAnyException();
            }
        } finally {
            graphics.dispose();
        }
    }

    @Test
    void openingThePanelUsesTheRightSideAndUpdatesDoNotResetTheDivider() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Fixture fixture = new Fixture();
            assertThat(fixture.dock.getSplitPane()).isNull();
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
            assertThat(fixture.preferences).containsEntry(DEBUG_WIDTH, Integer.toString(width));
        });
    }

    @Test
    void restoresExplicitDebuggerExpansionWhenSessionStarts() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Fixture expanded = new Fixture(new HashMap<>(Map.of(DEBUG_COLLAPSED, "false")), List.of());
            assertThat(expanded.dock.getSplitPane()).isNull();
            expanded.dock.setSessionActive(true);
            assertThat(expanded.dock.getSplitPane()).isNotNull();
            Fixture collapsed = new Fixture(new HashMap<>(Map.of(DEBUG_COLLAPSED, "true")), List.of());
            collapsed.dock.setSessionActive(true);
            assertThat(collapsed.dock.getSplitPane()).isNull();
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
            assertThat(fixture.preferences).containsEntry(DEBUG_POSITION, "TOP")
                    .containsEntry(DEBUG_HEIGHT, Integer.toString(height));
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
            Map<String, String> preferences = new HashMap<>(Map.of(DEBUG_POSITION, "BOTTOM", DEBUG_HEIGHT, "10000"));
            Fixture fixture = new Fixture(preferences, List.of());
            fixture.dock.showPanel();
            JSplitPane split = fixture.layout();
            assertThat(split.getOrientation()).isEqualTo(JSplitPane.VERTICAL_SPLIT);
            assertThat(split.getLeftComponent().getHeight()).isGreaterThanOrEqualTo(80);
            assertThat(split.getRightComponent().getHeight()).isGreaterThanOrEqualTo(90);
            assertThat(preferences).containsEntry(DEBUG_HEIGHT, "10000");
        });
    }

    @Test
    void invalidPreferencesFallBackToTheDefault() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (String invalid : List.of("not a number", "-1")) {
                Fixture fixture = new Fixture(new HashMap<>(Map.of(DEBUG_POSITION, "UNKNOWN", DEBUG_WIDTH, invalid)), List.of());
                fixture.dock.showPanel();
                assertThat(fixture.layout().getRightComponent().getWidth()).isEqualTo(440);
                assertThat(fixture.menuItem("Dock Right").isSelected()).isTrue();
            }
        });
    }

    @Test
    void centeredFlapsPointTowardTheMoveAndRestoreSizesOnAllFourEdges() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Fixture fixture = new Fixture();
            fixture.dock.showPanel();
            String[] sides = {"Dock Left", "Dock Right", "Dock Top", "Dock Bottom"};
            int[] hideDirections = {SwingConstants.WEST, SwingConstants.EAST, SwingConstants.NORTH, SwingConstants.SOUTH};
            int[] showDirections = {SwingConstants.EAST, SwingConstants.WEST, SwingConstants.SOUTH, SwingConstants.NORTH};
            for (int i = 0; i < sides.length; i++) {
                fixture.choose(sides[i]);
                JSplitPane split = fixture.layout();
                split.setDividerLocation(i < 2 ? 520 : 320);
                split.doLayout();
                int location = split.getDividerLocation();
                fixture.tabs.setSelectedIndex(2);
                fixture.assertDirection(hideDirections[i]);
                fixture.flap().doClick(0);
                assertThat(SwingUtilities.isDescendingFrom(fixture.tabs, fixture.dock)).isFalse();
                fixture.assertDirection(showDirections[i]);
                assertThat(fixture.preferences).containsEntry(DEBUG_COLLAPSED, "true");
                fixture.dock.showUnlessCollapsed();
                assertThat(fixture.dock.getSplitPane()).isNull();
                fixture.flap().doClick(0);
                assertThat(fixture.layout().getDividerLocation()).isEqualTo(location);
                assertThat(fixture.tabs.getSelectedIndex()).isEqualTo(2);
                fixture.assertDirection(hideDirections[i]);
            }
        });
    }

    @Test
    void explorerDefaultsToLeftAndBothPanelsRestoreIndependentPreferences() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Map<String, String> preferences = new HashMap<>();
            Fixture explorer = new Fixture(preferences, List.of(), true);
            assertThat(explorer.layout().getLeftComponent().getWidth()).isEqualTo(250);
            explorer.assertDirection(SwingConstants.WEST);
            explorer.choose("Dock Right");
            explorer.flap().doClick(0);
            Fixture debug = new Fixture(preferences, List.of());
            debug.dock.showUnlessCollapsed();
            debug.choose("Dock Bottom");
            debug.flap().doClick(0);
            assertThat(preferences).containsEntry(EXPLORER_POSITION, "RIGHT").containsEntry(EXPLORER_COLLAPSED, "true")
                    .containsEntry(DEBUG_POSITION, "BOTTOM").containsEntry(DEBUG_COLLAPSED, "true");
            Fixture reopenedExplorer = new Fixture(preferences, List.of(), true);
            reopenedExplorer.assertDirection(SwingConstants.WEST);
            Fixture reopenedDebug = new Fixture(preferences, List.of());
            reopenedDebug.dock.setSessionActive(true);
            reopenedDebug.dock.showUnlessCollapsed();
            reopenedDebug.assertDirection(SwingConstants.NORTH);
            reopenedDebug.dock.showPanel();
            assertThat(reopenedDebug.layout().getOrientation()).isEqualTo(JSplitPane.VERTICAL_SPLIT);
            assertThat(reopenedExplorer.dock.getSplitPane()).isNull();
        });
    }

    @Test
    void nestedDocksProtectTheEditorWhenEitherDividerIsMoved() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean horizontal : List.of(true, false)) {
                NestedFixture fixture = new NestedFixture(horizontal);
                fixture.layout(1000, 700);
                fixture.debug.getSplitPane().setDividerLocation(1);
                fixture.layout(1000, 700);
                assertThat(fixture.editorExtent()).isGreaterThanOrEqualTo(horizontal ? 160 : 80);
                fixture.explorer.getSplitPane().setDividerLocation(10000);
                fixture.layout(1000, 700);
                assertThat(fixture.editorExtent()).isGreaterThanOrEqualTo(horizontal ? 160 : 80);
                assertThat(fixture.explorerExtent()).isGreaterThanOrEqualTo(horizontal ? 180 : 90);
            }
        });
    }

    @Test
    void resizingNestedDocksDoesNotOverwriteExplicitlyRequestedExtents() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean horizontal : List.of(true, false)) {
                NestedFixture fixture = new NestedFixture(horizontal);
                fixture.layout(1000, 700);
                fixture.debug.getSplitPane().setDividerLocation(horizontal ? 600 : 400);
                fixture.explorer.getSplitPane().setDividerLocation(horizontal ? 220 : 160);
                fixture.layout(1000, 700);
                int debugExtent = fixture.debugExtent();
                int explorerExtent = fixture.explorerExtent();
                Map<String, String> saved = Map.copyOf(fixture.preferences);
                fixture.layout(horizontal ? 400 : 1000, horizontal ? 700 : 230);
                assertThat(fixture.editorExtent()).isGreaterThanOrEqualTo(horizontal ? 160 : 80);
                assertThat(fixture.debugExtent()).isPositive().isLessThan(debugExtent);
                assertThat(fixture.explorerExtent()).isPositive().isLessThan(explorerExtent);
                assertThat(fixture.preferences).isEqualTo(saved);
                fixture.layout(1000, 700);
                assertThat(fixture.debugExtent()).isEqualTo(debugExtent);
                assertThat(fixture.explorerExtent()).isEqualTo(explorerExtent);
                assertThat(fixture.preferences).isEqualTo(saved);
            }
        });
    }

    @Test
    void expandedVerticalDocksRemainVisibleInAShortWindow() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NestedFixture fixture = new NestedFixture(false, false);
            fixture.layout(1000, 128);
            fixture.debug.showPanel();
            Map<String, String> saved = Map.copyOf(fixture.preferences);
            for (int height : List.of(128, 96, 160)) {
                fixture.layout(1000, height);
                assertThat(fixture.debugExtent()).isPositive();
                assertThat(fixture.explorerExtent()).isPositive();
                assertThat(fixture.editorExtent()).isPositive();
                assertThat(fixture.preferences).isEqualTo(saved);
            }
            fixture.layout(1000, 700);
            assertThat(fixture.debugExtent()).isEqualTo(240);
            assertThat(fixture.explorerExtent()).isEqualTo(200);
        });
    }

    @Test
    void dockMenuCanMoveAPanelEvenWhenItsHeaderIsClipped() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NestedFixture fixture = new NestedFixture(false);
            fixture.layout(1000, 48);
            JMenu menu = DockablePanel.createDockMenu("Dock Debug Panel", () -> fixture.debug);
            menu.setSelected(true);
            JMenuItem right = Arrays.stream(menu.getMenuComponents()).filter(JMenuItem.class::isInstance)
                    .map(JMenuItem.class::cast).filter(item -> "Dock Right".equals(item.getText())).findFirst().orElseThrow();
            right.doClick(0);
            fixture.layout(1000, 48);
            assertThat(fixture.debug.getSplitPane().getOrientation()).isEqualTo(JSplitPane.HORIZONTAL_SPLIT);
            assertThat(fixture.preferences).containsEntry(DEBUG_POSITION, "RIGHT");
        });
    }

    private static final class NestedFixture {
        private final JPanel editor = new JPanel();
        private final Map<String, String> preferences;
        private final boolean horizontal;
        private final DockablePanel explorer;
        private final DockablePanel debug;

        private NestedFixture(boolean horizontal) {
            this(horizontal, true);
        }

        private NestedFixture(boolean horizontal, boolean expanded) {
            this.horizontal = horizontal;
            preferences = new HashMap<>(Map.of(DEBUG_WIDTH, "440", DEBUG_HEIGHT, "240", EXPLORER_WIDTH, "250",
                    EXPLORER_HEIGHT, "200", DEBUG_POSITION, horizontal ? "RIGHT" : "BOTTOM",
                    EXPLORER_POSITION, horizontal ? "LEFT" : "TOP"));
            explorer = DockablePanel.forExplorer(editor, new JPanel(), preferences);
            debug = DockablePanel.forDebugger(explorer, new JPanel(), preferences, List.of());
            if (expanded) {
                debug.showPanel();
            }
        }

        private void layout(int width, int height) {
            debug.setSize(width, height);
            layoutTree(debug);
            // Swing's split UI may synchronize the location during painting as well as layout.
            Graphics2D graphics = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).createGraphics();
            try {
                debug.paint(graphics);
            } finally {
                graphics.dispose();
            }
        }

        private int extent(Component component) {
            return horizontal ? component.getWidth() : component.getHeight();
        }

        private int editorExtent() {
            return extent(editor);
        }

        private int explorerExtent() {
            return extent(explorer.getSplitPane().getLeftComponent());
        }

        private int debugExtent() {
            return extent(debug.getSplitPane().getRightComponent());
        }
    }

    private static void layoutTree(Container container) {
        container.doLayout();
        for (Component component : container.getComponents()) {
            if (component instanceof Container child) {
                layoutTree(child);
            }
        }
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
                KeyStroke shortcut = KeyStroke.getKeyStroke("F8");
                resume.putValue(Action.ACCELERATOR_KEY, shortcut);
                resume.setEnabled(false);
                assertThat(dialog.getJMenuBar().getMenu(0).getItem(0).getAccelerator()).isEqualTo(shortcut);
                assertThat(dialog.getJMenuBar().getMenu(0).getItem(0).isEnabled()).isFalse();
                assertThat(fixture.dock.getSplitPane()).isNull();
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

    @Test
    @Tag("gui")
    void floatingExplorerFollowsItsArchiveAndIsDisposedWhenTheArchiveCloses() throws Exception {
        AtomicReference<JFrame> frame = new AtomicReference<>();
        AtomicReference<JTabbedPane> archives = new AtomicReference<>();
        AtomicReference<JDialog> floating = new AtomicReference<>();
        try {
            SwingUtilities.invokeAndWait(() -> {
                Fixture explorer = new Fixture(new HashMap<>(), List.of(), true);
                JTabbedPane tabs = new JTabbedPane();
                tabs.addTab("First archive", explorer.dock);
                tabs.addTab("Second archive", new JPanel());
                archives.set(tabs);
                JFrame owner = new JFrame();
                frame.set(owner);
                owner.setContentPane(tabs);
                owner.setSize(800, 500);
                owner.setVisible(true);
                explorer.choose(FLOATING);
                JDialog dialog = (JDialog) SwingUtilities.getWindowAncestor(explorer.tabs);
                floating.set(dialog);
                assertThat(dialog.isShowing()).isTrue();
                tabs.setSelectedIndex(1);
            });
            SwingUtilities.invokeAndWait(() -> {
                assertThat(floating.get().isVisible()).isFalse();
                archives.get().setSelectedIndex(0);
            });
            SwingUtilities.invokeAndWait(() -> {
                assertThat(floating.get().isShowing()).isTrue();
                archives.get().removeTabAt(0);
            });
            SwingUtilities.invokeAndWait(() -> assertThat(floating.get().isDisplayable()).isFalse());
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                if (frame.get() != null) {
                    frame.get().dispose();
                }
            });
        }
    }

    @Test
    @Tag("gui")
    void closingFloatingExplorerPreservesAnotherArchivesDockChoice() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Map<String, String> preferences = new HashMap<>();
            Fixture first = new Fixture(preferences, List.of(), true);
            Fixture second = new Fixture(preferences, List.of(), true);
            JFrame frame = new JFrame();
            try {
                JTabbedPane archives = new JTabbedPane();
                archives.addTab("First", first.dock);
                archives.addTab("Second", second.dock);
                frame.setContentPane(archives);
                frame.setSize(1000, 600);
                frame.setVisible(true);
                first.choose(FLOATING);
                JDialog floating = (JDialog) SwingUtilities.getWindowAncestor(first.tabs);
                archives.setSelectedIndex(1);
                second.choose("Dock Bottom");
                second.flap().doClick(0);
                Map<String, String> saved = Map.copyOf(preferences);
                archives.setSelectedIndex(0);
                floating.dispatchEvent(new WindowEvent(floating, WindowEvent.WINDOW_CLOSING));
                assertThat(floating.isDisplayable()).isFalse();
                assertThat(preferences).isEqualTo(saved);
                assertThat(first.dock.getSplitPane()).isNull();
                first.assertDirection(SwingConstants.NORTH);
                first.flap().doClick(0);
                assertThat(first.layout().getOrientation()).isEqualTo(JSplitPane.VERTICAL_SPLIT);
            } finally {
                frame.dispose();
            }
        });
    }

    @Test
    void dockMenuAndDropZonesCoverAllEdgesAndInactiveDebugStaysHidden() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Map<String, String> preferences = new HashMap<>();
            DockablePanel debug = DockablePanel.forDebugger(new JPanel(), new JPanel(), preferences, List.of());
            debug.setSize(800, 600);
            assertThat(debug.getComponentCount()).isEqualTo(1);
            assertThat(debug.getSplitPane()).isNull();

            debug.showUnlessCollapsed();
            assertThat(debug.getComponentCount()).isEqualTo(1);
            assertThat(debug.getSplitPane()).isNull();

            debug.setSessionActive(true);
            assertThat(debug.getSplitPane()).isNotNull();

            // Menu items carry matching DockIcon instances
            long iconCount = Arrays.stream(debug.createDockPopup().getComponents())
                    .filter(JRadioButtonMenuItem.class::isInstance)
                    .map(JRadioButtonMenuItem.class::cast)
                    .filter(item -> item.getIcon() instanceof DockablePanel.DockIcon)
                    .count();
            assertThat(iconCount).isEqualTo(5);

            // Drop zone geometry covers all four edges and ignores center / outside
            assertThat(debug.dropZoneAt(new Point(40, 300))).isNotNull();
            assertThat(debug.dropZoneAt(new Point(760, 300))).isNotNull();
            assertThat(debug.dropZoneAt(new Point(400, 40))).isNotNull();
            assertThat(debug.dropZoneAt(new Point(400, 560))).isNotNull();
            assertThat(debug.dropZoneAt(new Point(400, 300))).isNull();
            assertThat(debug.dropZoneAt(new Point(-10, 300))).isNull();
            Rectangle leftRect = debug.previewRect(debug.dropZoneAt(new Point(40, 300)), 800, 600);
            assertThat(leftRect).isEqualTo(new Rectangle(0, 0, 200, 600));

            debug.setSessionActive(false);
            assertThat(debug.getComponentCount()).isEqualTo(1);
            assertThat(debug.getSplitPane()).isNull();
        });
    }

    @Test
    @Tag("gui")
    void draggingFloatingGripShowsPreviewAndDocksOnRelease() throws Exception {
        JFrame[] holder = new JFrame[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                Fixture explorer = new Fixture(new HashMap<>(), List.of(), true);
                JFrame frame = new JFrame();
                holder[0] = frame;
                frame.setContentPane(explorer.dock);
                frame.setSize(800, 600);
                frame.setLocation(100, 100);
                frame.setVisible(true);
                explorer.choose(FLOATING);

                JDialog dialog = (JDialog) SwingUtilities.getWindowAncestor(explorer.tabs);
                assertThat(dialog).isNotNull();
                java.awt.Component handle = findNamed(dialog, "UIProjectExplorer.drag");
                assertThat(handle).isNotNull();
                assertThat(handle.isShowing()).isTrue();

                java.awt.Component origGlass = frame.getRootPane().getGlassPane();
                Point handleScreen = handle.getLocationOnScreen();
                java.awt.event.MouseEvent press = new java.awt.event.MouseEvent(
                        handle, java.awt.event.MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                        java.awt.event.InputEvent.BUTTON1_DOWN_MASK, 10, 5,
                        handleScreen.x + 10, handleScreen.y + 5, 1, false, java.awt.event.MouseEvent.BUTTON1);
                handle.dispatchEvent(press);

                // Drag into the right edge drop zone of the main frame
                Point dockOrigin = explorer.dock.getLocationOnScreen();
                int targetScreenX = dockOrigin.x + explorer.dock.getWidth() - 30;
                int targetScreenY = dockOrigin.y + explorer.dock.getHeight() / 2;
                java.awt.event.MouseEvent drag = new java.awt.event.MouseEvent(
                        handle, java.awt.event.MouseEvent.MOUSE_DRAGGED, System.currentTimeMillis(),
                        java.awt.event.InputEvent.BUTTON1_DOWN_MASK, 10, 5,
                        targetScreenX, targetScreenY, 0, false, java.awt.event.MouseEvent.BUTTON1);
                handle.dispatchEvent(drag);

                javax.swing.JWindow previewWin = explorer.dock.getPreviewWindow();
                java.awt.Component overlay = previewWin != null ? previewWin.getContentPane() : frame.getRootPane().getGlassPane();
                if (previewWin != null) {
                    assertThat(previewWin.isVisible()).isTrue();
                    assertThat(previewWin.getWidth()).isGreaterThan(0);
                    assertThat(previewWin.getHeight()).isGreaterThan(0);
                } else {
                    assertThat(overlay).isNotSameAs(origGlass);
                    assertThat(overlay.isVisible()).isTrue();
                    assertThat(overlay.getWidth()).isGreaterThan(0);
                    assertThat(overlay.getHeight()).isGreaterThan(0);
                }

                java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(
                        overlay.getWidth(), overlay.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics2D g2 = img.createGraphics();
                overlay.paint(g2);
                g2.dispose();
                // Right edge zone should contain non-transparent pixels
                int rightPixel = img.getRGB(overlay.getWidth() - 20, overlay.getHeight() / 2);
                assertThat((rightPixel >>> 24)).isGreaterThan(0);

                java.awt.event.MouseEvent release = new java.awt.event.MouseEvent(
                        handle, java.awt.event.MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(),
                        0, 10, 5, targetScreenX, targetScreenY, 1, false, java.awt.event.MouseEvent.BUTTON1);
                handle.dispatchEvent(release);

                assertThat(explorer.dock.getPreviewWindow()).isNull();
                assertThat(frame.getRootPane().getGlassPane()).isSameAs(origGlass);
                assertThat(explorer.dock.getSplitPane()).isNotNull();
                assertThat(explorer.preferences).containsEntry(EXPLORER_POSITION, "RIGHT");
            });
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                if (holder[0] != null) {
                    holder[0].dispose();
                }
            });
        }
    }

    private static java.awt.Component findNamed(Container root, String name) {
        for (java.awt.Component child : root.getComponents()) {
            if (name.equals(child.getName())) {
                return child;
            }
            if (child instanceof Container nested) {
                java.awt.Component found = findNamed(nested, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static final class Fixture {
        private final JPanel editor = new JPanel();
        private final JTabbedPane tabs = new JTabbedPane();
        private final Map<String, String> preferences;
        private final DockablePanel dock;

        private Fixture() {
            this(new HashMap<>(), List.of());
        }

        private Fixture(Map<String, String> preferences, List<Action> actions) {
            this(preferences, actions, false);
        }

        private Fixture(Map<String, String> preferences, List<Action> actions, boolean explorer) {
            this.preferences = preferences;
            tabs.addTab("Variables", new JLabel("Variable"));
            tabs.addTab("Breakpoints", new JLabel("Breakpoint"));
            tabs.addTab(EXPRESSIONS, new JLabel("Expression"));
            dock = explorer ? DockablePanel.forExplorer(editor, tabs, preferences) : DockablePanel.forDebugger(editor, tabs, preferences, actions);
            dock.setSize(1000, 600);
        }

        private JSplitPane layout() {
            dock.doLayout();
            JSplitPane split = dock.getSplitPane();
            split.doLayout();
            return split;
        }

        private JButton flap() {
            dock.doLayout();
            JSplitPane split = dock.getSplitPane();
            Container container = split == null ? (Container) dock.getComponent(1) : split.getParent();
            container.doLayout();
            JButton button = Arrays.stream(container.getComponents()).filter(JButton.class::isInstance)
                    .map(JButton.class::cast).findFirst().orElseThrow();
            // Locate the actual divider center (the layer fills the whole workspace when expanded).
            int x = container.getWidth() / 2;
            int y = container.getHeight() / 2;
            if (split != null) {
                if (split.getOrientation() == JSplitPane.HORIZONTAL_SPLIT) {
                    x = split.getLeftComponent().getX() + split.getLeftComponent().getWidth() + split.getDividerSize() / 2;
                } else {
                    y = split.getLeftComponent().getY() + split.getLeftComponent().getHeight() + split.getDividerSize() / 2;
                }
            }
            assertThat(Math.abs(button.getX() + button.getWidth() / 2 - x)).isLessThanOrEqualTo(1);
            assertThat(Math.abs(button.getY() + button.getHeight() / 2 - y)).isLessThanOrEqualTo(1);
            assertThat(SwingUtilities.getDeepestComponentAt(container, x, y)).isSameAs(button);
            return button;
        }

        private void assertDirection(int direction) {
            assertThat(((DockablePanel.TriangleIcon) flap().getIcon()).direction()).isEqualTo(direction);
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
