/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.panel;

import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Map;

import javax.swing.Action;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/** Hosts the same debugger tabs in a split pane or an owned, modeless window. All operations run on the EDT. */
public final class DebugPanelDock extends JPanel {
    private static final long serialVersionUID = 1L;
    static final String POSITION_KEY = "UIRemoteDebug.dockPosition";
    static final String WIDTH_KEY = "UIRemoteDebug.dockWidth";
    static final String HEIGHT_KEY = "UIRemoteDebug.dockHeight";
    private static final int DEFAULT_WIDTH = 440;
    private static final int DEFAULT_HEIGHT = 240;

    private enum Position {
        LEFT("Dock Left", true, true), RIGHT("Dock Right", true, false),
        TOP("Dock Top", false, true), BOTTOM("Dock Bottom", false, false);

        private final String label;
        private final boolean horizontal;
        private final boolean first;

        Position(String label, boolean horizontal, boolean first) {
            this.label = label;
            this.horizontal = horizontal;
            this.first = first;
        }

        private String extentKey() {
            return horizontal ? WIDTH_KEY : HEIGHT_KEY;
        }
    }

    private final JPanel workspace = new JPanel(new BorderLayout());
    private final JPanel debugger = new JPanel(new BorderLayout());
    private final transient Map<String, String> preferences;
    private final transient List<Action> debugActions;
    private Position position;
    private JSplitPane split;
    private boolean initialDivider;
    private JDialog floatingWindow;
    private Dimension floatingSize = new Dimension(DEFAULT_WIDTH, 420);

    public DebugPanelDock(JComponent editor, JComponent debugContent, Map<String, String> preferences, List<Action> debugActions) {
        super(new BorderLayout());
        this.preferences = preferences;
        this.debugActions = List.copyOf(debugActions);
        position = savedPosition(preferences);

        workspace.setMinimumSize(new Dimension(160, 80));
        workspace.add(editor, BorderLayout.CENTER);
        debugger.setMinimumSize(new Dimension(180, 90));
        debugger.add(debugContent, BorderLayout.CENTER);

        JButton dockButton = new JButton("Dock...");
        dockButton.setToolTipText("Move or detach the debug panel");
        dockButton.addActionListener(e -> createDockPopup().show(dockButton, 0, dockButton.getHeight()));
        JPanel header = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 2));
        header.add(dockButton);
        debugger.add(header, BorderLayout.NORTH);
        add(workspace, BorderLayout.CENTER); // No empty split or divider before the debugger is shown.
    }

    /** Debugger updates must not reset a chosen position, divider location, or floating window. */
    public void showPanel() {
        if (split == null && floatingWindow == null) {
            dock(position);
        }
    }

    JPopupMenu createDockPopup() {
        JPopupMenu popup = new JPopupMenu();
        ButtonGroup group = new ButtonGroup();
        for (Position side : Position.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(side.label, floatingWindow == null && position == side);
            item.addActionListener(e -> dock(side));
            group.add(item);
            popup.add(item);
        }
        popup.addSeparator();
        JRadioButtonMenuItem floating = new JRadioButtonMenuItem("Floating Window", floatingWindow != null);
        floating.addActionListener(e -> floatPanel());
        group.add(floating);
        popup.add(floating);
        return popup;
    }

    private void dock(Position side) {
        if (split != null && position == side) {
            return;
        }
        if (floatingWindow != null) {
            JDialog oldWindow = floatingWindow;
            floatingSize = oldWindow.getSize();
            floatingWindow = null;
            oldWindow.remove(debugger);
            oldWindow.dispose();
        }
        position = side;
        preferences.put(POSITION_KEY, side.name());
        removeAll();
        split = new JSplitPane(side.horizontal ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT,
                side.first ? debugger : workspace, side.first ? workspace : debugger);
        split.setContinuousLayout(true);
        // Window resizing gives the extra space to the editor, whichever side it occupies.
        split.setResizeWeight(side.first ? 0.0 : 1.0);
        initialDivider = true;
        split.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, e -> rememberDivider((JSplitPane) e.getSource()));
        add(split, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    @Override
    public void doLayout() {
        super.doLayout();
        if (split != null && initialDivider) {
            int available = availableExtent(split);
            if (available > 0) {
                // On small windows leave room for both panels, even with an oversized saved preference.
                int minimum = Math.min(available / 2, position.horizontal ? debugger.getMinimumSize().width : debugger.getMinimumSize().height);
                int editorMinimum = Math.min(available / 2, position.horizontal ? workspace.getMinimumSize().width : workspace.getMinimumSize().height);
                int extent = Math.clamp(savedExtent(), minimum, available - editorMinimum);
                split.setDividerLocation(startInset(split) + (position.first ? extent : available - extent));
                initialDivider = false;
            }
        }
    }

    private int availableExtent(JSplitPane pane) {
        Insets insets = pane.getInsets();
        return position.horizontal ? pane.getWidth() - insets.left - insets.right - pane.getDividerSize()
                : pane.getHeight() - insets.top - insets.bottom - pane.getDividerSize();
    }

    private int startInset(JSplitPane pane) {
        return position.horizontal ? pane.getInsets().left : pane.getInsets().top;
    }

    private void rememberDivider(JSplitPane pane) {
        if (pane != split || initialDivider) {
            return;
        }
        int location = pane.getDividerLocation() - startInset(pane);
        int extent = position.first ? location : availableExtent(pane) - location;
        if (location >= 0 && extent > 0 && extent <= availableExtent(pane)) {
            preferences.put(position.extentKey(), Integer.toString(extent));
        }
    }

    private int savedExtent() {
        int fallback = position.horizontal ? DEFAULT_WIDTH : DEFAULT_HEIGHT;
        try {
            int extent = Integer.parseInt(preferences.getOrDefault(position.extentKey(), Integer.toString(fallback)));
            return extent > 0 ? extent : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static Position savedPosition(Map<String, String> preferences) {
        try {
            return Position.valueOf(preferences.getOrDefault(POSITION_KEY, Position.RIGHT.name()));
        } catch (IllegalArgumentException e) {
            return Position.RIGHT;
        }
    }

    private void floatPanel() {
        if (floatingWindow != null) {
            floatingWindow.toFront();
            return;
        }
        removeAll();
        split = null;
        add(workspace, BorderLayout.CENTER);
        revalidate();
        repaint();

        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Debug", Dialog.ModalityType.MODELESS);
        floatingWindow = dialog;
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                dock(position); // Closing the window re-docks it, rather than losing the debugger tabs.
            }

            @Override
            public void windowClosed(WindowEvent e) {
                if (floatingWindow == dialog && isShowing()) {
                    dock(position);
                }
            }
        });
        // The shared actions keep the debugger shortcuts available when this window has focus.
        JMenuBar menuBar = new JMenuBar();
        JMenu debugMenu = new JMenu("Debug");
        debugActions.forEach(debugMenu::add);
        menuBar.add(debugMenu);
        dialog.setJMenuBar(menuBar);
        dialog.add(debugger, BorderLayout.CENTER);
        dialog.setMinimumSize(new Dimension(260, 180));
        dialog.setSize(floatingSize);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }
}
