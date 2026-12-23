/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.panel;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.HierarchyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.swing.Action;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLayeredPane;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JSplitPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;

/** A resizable, collapsible or floating panel beside a workspace. Content is never recreated when moved. */
public final class DockablePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final int DIVIDER_SIZE = 16;
    private static final int FLAP_LENGTH = 28;
    private static final int COMPACT_EDITOR_EXTENT = 16;
    private static final int EDITOR_MIN_WIDTH = 160;
    private static final int EDITOR_MIN_HEIGHT = 80;
    private static final int SIDEBAR_MIN_WIDTH = 180;
    private static final int SIDEBAR_MIN_HEIGHT = 90;
    private static final String POSITION_SUFFIX = ".dockPosition";
    private static final String WIDTH_SUFFIX = ".dockWidth";
    private static final String HEIGHT_SUFFIX = ".dockHeight";
    private static final String COLLAPSED_SUFFIX = ".collapsed";

    private enum Position {
        LEFT("Dock Left", BorderLayout.WEST, true, true, SwingConstants.WEST, SwingConstants.EAST),
        RIGHT("Dock Right", BorderLayout.EAST, true, false, SwingConstants.EAST, SwingConstants.WEST),
        TOP("Dock Top", BorderLayout.NORTH, false, true, SwingConstants.NORTH, SwingConstants.SOUTH),
        BOTTOM("Dock Bottom", BorderLayout.SOUTH, false, false, SwingConstants.SOUTH, SwingConstants.NORTH);

        private final String label;
        private final String edge;
        private final boolean horizontal;
        private final boolean first;
        private final int hideDirection;
        private final int showDirection;

        Position(String label, String edge, boolean horizontal, boolean first, int hideDirection, int showDirection) {
            this.label = label;
            this.edge = edge;
            this.horizontal = horizontal;
            this.first = first;
            this.hideDirection = hideDirection;
            this.showDirection = showDirection;
        }
    }

    private record Settings(String title, String prefix, Position defaultPosition, int defaultWidth, boolean initiallyExpanded) {
    }

    private static final Settings DEBUG = new Settings("Debug", "UIRemoteDebug", Position.RIGHT, 440, false);
    private static final Settings EXPLORER = new Settings("Project Explorer / Debug", "UIProjectExplorer", Position.LEFT, 250, true);

    private final JPanel workspace = new JPanel(new BorderLayout());
    private final JPanel sidebar = new JPanel(new BorderLayout());
    private final JPanel header = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 2));
    private final JComponent editor;
    private final transient Map<String, String> preferences;
    private transient List<Action> floatingActions;
    private final transient Settings settings;
    private Position position;
    private JSplitPane split;
    private SplitView splitView;
    private JButton flapButton;
    private JDialog floatingWindow;
    private Dimension floatingSize;

    public static DockablePanel forDebugger(JComponent editor, JComponent content, Map<String, String> preferences, List<Action> debugActions) {
        return new DockablePanel(editor, content, preferences, debugActions, DEBUG);
    }

    static DockablePanel forExplorer(JComponent editor, JComponent content, Map<String, String> preferences) {
        return new DockablePanel(editor, content, preferences, List.of(), EXPLORER);
    }

    private DockablePanel(JComponent editor, JComponent content, Map<String, String> preferences, List<Action> floatingActions, Settings settings) {
        super(new BorderLayout());
        this.settings = settings;
        this.preferences = preferences;
        this.editor = editor;
        this.floatingActions = List.copyOf(floatingActions);
        position = savedPosition();
        floatingSize = new Dimension(Math.max(320, settings.defaultWidth()), 420);

        workspace.setMinimumSize(new Dimension(EDITOR_MIN_WIDTH, EDITOR_MIN_HEIGHT));
        workspace.add(editor, BorderLayout.CENTER);
        sidebar.setMinimumSize(new Dimension(SIDEBAR_MIN_WIDTH, SIDEBAR_MIN_HEIGHT));
        sidebar.add(content, BorderLayout.CENTER);

        JButton dockButton = new JButton("Dock...");
        dockButton.setName(settings.prefix() + ".dock");
        dockButton.setToolTipText("Move or detach the " + settings.title() + " panel");
        dockButton.addActionListener(e -> createDockPopup().show(dockButton, 0, dockButton.getHeight()));
        header.add(dockButton);
        sidebar.add(header, BorderLayout.NORTH);

        if (preferences.containsKey(key(COLLAPSED_SUFFIX)) ? !userCollapsed() : settings.initiallyExpanded()) {
            displayDocked();
        } else {
            displayCollapsed();
        }
        // A floating archive sidebar belongs only to its archive. Defer the check until any transient
        // detach/reparent operation (for example changing the other dock's edge) has finished.
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & (HierarchyEvent.SHOWING_CHANGED | HierarchyEvent.DISPLAYABILITY_CHANGED)) != 0) {
                if (floatingWindow != null) {
                    SwingUtilities.invokeLater(this::syncFloatingVisibility);
                } else if (settings == EXPLORER && isShowing()) {
                    SwingUtilities.invokeLater(() -> {
                        if (isShowing()) {
                            restoreDockedLayout();
                        }
                    });
                }
            }
        });
    }

    /** Explicitly showing the panel (from its flap or a menu) overrides a previous collapse. */
    public void showPanel() {
        if (floatingWindow != null) {
            if (isShowing()) {
                floatingWindow.setVisible(true);
                floatingWindow.toFront();
            }
        } else if (split == null) {
            setUserCollapsed(false);
            displayDocked();
        }
    }

    /** An automatic debugger update must not reopen a panel the user explicitly collapsed. */
    public void showUnlessCollapsed() {
        if (split == null && floatingWindow == null && !userCollapsed()) {
            displayDocked();
        }
    }

    /** Adopt the shared explorer preferences when another archive becomes active. */
    void restoreDockedLayout() {
        if (floatingWindow != null) {
            return;
        }
        Position saved = savedPosition();
        boolean changedSide = position != saved;
        position = saved;
        if (userCollapsed()) {
            if (split != null || changedSide) {
                displayCollapsed();
            }
        } else if (split == null || changedSide) {
            displayDocked();
        } else {
            revalidate();
        }
    }

    /** Supplied by the main tabbed panel before an archive is displayed. */
    void setFloatingActions(List<Action> actions) {
        floatingActions = List.copyOf(actions);
    }

    JPopupMenu createDockPopup() {
        JPopupMenu popup = new JPopupMenu();
        populateDockMenu(popup);
        return popup;
    }

    /** The main menu remains accessible even when a tiny viewport clips the sidebar header. */
    public static JMenu createDockMenu(String title, Supplier<DockablePanel> selectedDock) {
        JMenu menu = new JMenu(title);
        menu.addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                menu.removeAll();
                DockablePanel dock = selectedDock.get();
                if (dock != null) {
                    dock.populateDockMenu(menu.getPopupMenu());
                }
            }

            @Override
            public void menuDeselected(MenuEvent e) {
                menu.removeAll(); // Do not retain items referencing a closed archive.
            }

            @Override
            public void menuCanceled(MenuEvent e) {
                menu.removeAll(); // Do not retain items referencing a closed archive.
            }
        });
        return menu;
    }

    private void populateDockMenu(JPopupMenu popup) {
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
    }

    private void dock(Position side) {
        if (split != null && position == side) {
            return;
        }
        disposeFloating();
        position = side;
        preferences.put(key(POSITION_SUFFIX), side.name());
        setUserCollapsed(false);
        displayDocked();
    }

    private void displayDocked() {
        split = null; // Ignore property changes on the previous split during reparenting.
        removeAll();
        splitView = new SplitView();
        split = splitView.pane;
        add(splitView, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    /** A lightweight overlay centers the flap over the real Swing divider without replacing its drag UI. */
    private final class SplitView extends JLayeredPane {
        private static final long serialVersionUID = 1L;
        private final JSplitPane pane;
        private final JButton button;

        private SplitView() {
            pane = new JSplitPane(position.horizontal ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT,
                    position.first ? sidebar : workspace, position.first ? workspace : sidebar) {
                private static final long serialVersionUID = 1L;
                private boolean layingOut;

                @Override
                public void doLayout() {
                    layingOut = true;
                    try {
                        SizeLimits limits = sizeLimits(this);
                        applyMinimums(limits);
                        super.doLayout();
                        if (limits.available() > 0) {
                            int location = dividerLocation(this, limits, savedExtent());
                            if (getDividerLocation() != location || getUI().getDividerLocation(this) != location) {
                                super.setDividerLocation(location);
                                super.doLayout();
                            }
                        }
                        positionFlap();
                    } finally {
                        layingOut = false;
                    }
                }

                @Override
                public void setDividerLocation(int location) {
                    // Swing also writes its divider location while laying out the resized window.
                    // Only an explicit move (including keyboard resizing) changes the preference.
                    if (split == this && !layingOut && location >= 0) {
                        location = rememberRequestedLocation(this, location);
                    }
                    super.setDividerLocation(location);
                }
            };
            pane.setContinuousLayout(true);
            pane.setDividerSize(DIVIDER_SIZE);
            pane.setOneTouchExpandable(false);
            pane.setResizeWeight(position.first ? 0.0 : 1.0);
            button = createFlap(false);
            add(pane, JLayeredPane.DEFAULT_LAYER);
            add(button, JLayeredPane.PALETTE_LAYER);
        }

        @Override
        public Dimension getPreferredSize() {
            return pane.getPreferredSize();
        }

        @Override
        public Dimension getMinimumSize() {
            return pane.getMinimumSize();
        }

        @Override
        public void doLayout() {
            pane.setBounds(0, 0, getWidth(), getHeight());
            pane.doLayout();
        }

        private record SizeLimits(int available, int sidebarMinimum, int workspaceMinimum) {
            int clamp(int requested) {
                return Math.clamp(requested, sidebarMinimum, available - workspaceMinimum);
            }
        }

        private SizeLimits sizeLimits(JSplitPane pane) {
            int available = Math.max(0, availableExtent(pane));
            WorkspaceMinimum nested = workspaceMinimum(position.horizontal);
            int ownSidebar = sidebarMinimum(position.horizontal);
            int ownCompact = compactSidebar(position.horizontal);
            int compactSidebars = ownCompact + nested.compactSidebar();
            int compactWorkspace = nested.chrome() + COMPACT_EDITOR_EXTENT;
            int compactTotal = compactWorkspace + compactSidebars;
            // Keep the full editor target whenever the dock headers fit. At smaller sizes,
            // reduce the editor target too; below the compact budget, share the remaining space.
            int reserved = available < compactTotal ? share(available, compactWorkspace, compactSidebars)
                    : Math.min(nested.chrome() + nested.editor(), available - compactSidebars);
            int remaining = available - reserved;
            int nestedMinimum = remaining < compactSidebars ? share(remaining, nested.compactSidebar(), ownCompact)
                    : nested.compactSidebar() + Math.min(nested.sidebar() - nested.compactSidebar(),
                            share(remaining - compactSidebars, nested.sidebar() - nested.compactSidebar(), ownSidebar - ownCompact));
            int minimum = Math.min(ownSidebar, remaining - nestedMinimum);
            return new SizeLimits(available, minimum, reserved + nestedMinimum);
        }

        private static int share(int budget, int part, int other) {
            return part == 0 ? 0 : (int) ((long) budget * part / (part + other));
        }

        private void applyMinimums(SizeLimits limits) {
            setMinimumIfChanged(sidebar, position.horizontal ? new Dimension(limits.sidebarMinimum(), SIDEBAR_MIN_HEIGHT)
                    : new Dimension(SIDEBAR_MIN_WIDTH, limits.sidebarMinimum()));
            setMinimumIfChanged(workspace, position.horizontal ? new Dimension(limits.workspaceMinimum(), EDITOR_MIN_HEIGHT)
                    : new Dimension(EDITOR_MIN_WIDTH, limits.workspaceMinimum()));
        }

        private static void setMinimumIfChanged(JComponent component, Dimension minimum) {
            if (!component.getMinimumSize().equals(minimum)) {
                component.setMinimumSize(minimum);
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

        private int dividerLocation(JSplitPane pane, SizeLimits limits, int requestedExtent) {
            int extent = limits.clamp(requestedExtent);
            return startInset(pane) + (position.first ? extent : limits.available() - extent);
        }

        private int rememberRequestedLocation(JSplitPane pane, int requestedLocation) {
            SizeLimits limits = sizeLimits(pane);
            if (limits.available() <= 0) {
                return requestedLocation;
            }
            int location = requestedLocation - startInset(pane);
            int extent = limits.clamp(position.first ? location : limits.available() - location);
            int boundedLocation = dividerLocation(pane, limits, extent);
            if (extent > 0 && pane.getUI().getDividerLocation(pane) != boundedLocation) {
                preferences.put(extentKey(), Integer.toString(extent));
            }
            return boundedLocation;
        }

        private String extentKey() {
            return key(position.horizontal ? WIDTH_SUFFIX : HEIGHT_SUFFIX);
        }

        private int savedExtent() {
            int fallback = position.horizontal ? settings.defaultWidth() : 240;
            try {
                int extent = Integer.parseInt(preferences.getOrDefault(extentKey(), Integer.toString(fallback)));
                return extent > 0 ? extent : fallback;
            } catch (NumberFormatException _) {
                return fallback;
            }
        }

        private void positionFlap() {
            // Actual component bounds track continuous divider drags and window resizing even when
            // a look and feel does not update the divider-location property during a resize.
            if (pane == null || button == null) {
                return;
            }
            Component leading = pane.getLeftComponent();
            if (leading == null) {
                return;
            }
            Dimension size = button.getPreferredSize();
            if (pane.getOrientation() == JSplitPane.HORIZONTAL_SPLIT) {
                int x = leading.getX() + leading.getWidth() + (pane.getDividerSize() - size.width) / 2;
                button.setBounds(x, (getHeight() - size.height) / 2, size.width, size.height);
            } else {
                int y = leading.getY() + leading.getHeight() + (pane.getDividerSize() - size.height) / 2;
                button.setBounds((getWidth() - size.width) / 2, y, size.width, size.height);
            }
        }
    }

    JSplitPane getSplitPane() {
        return split;
    }

    private void collapsePanel() {
        setUserCollapsed(true);
        displayCollapsed();
    }

    private void displayCollapsed() {
        split = null;
        splitView = null;
        removeAll();
        add(workspace, BorderLayout.CENTER);
        JPanel strip = new JPanel(new GridBagLayout());
        strip.setPreferredSize(position.horizontal ? new Dimension(DIVIDER_SIZE, 0) : new Dimension(0, DIVIDER_SIZE));
        strip.add(createFlap(true));
        add(strip, position.edge);
        revalidate();
        repaint();
    }

    private JButton createFlap(boolean collapsed) {
        JButton button = new JButton(new TriangleIcon(collapsed ? position.showDirection : position.hideDirection));
        flapButton = button;
        String description = (collapsed ? "Show " : "Hide ") + settings.title() + " panel";
        button.setName(settings.prefix() + ".flap");
        button.setToolTipText(description);
        button.getAccessibleContext().setAccessibleName(description);
        button.setMargin(new Insets(0, 0, 0, 0));
        Dimension size = position.horizontal ? new Dimension(DIVIDER_SIZE, FLAP_LENGTH) : new Dimension(FLAP_LENGTH, DIVIDER_SIZE);
        button.setPreferredSize(size);
        button.setMinimumSize(size);
        button.addActionListener(e -> {
            if (collapsed) {
                showPanel();
            } else {
                collapsePanel();
            }
            // Keep keyboard focus on the replacement flap after its old divider is removed.
            SwingUtilities.invokeLater(() -> {
                if (flapButton != null) {
                    flapButton.requestFocusInWindow();
                }
            });
        });
        return button;
    }

    /** The arrow points toward the location the sidebar moves to, not its current location. */
    record TriangleIcon(int direction) implements Icon {
        private static final int SIZE = 8;

        @Override
        public int getIconWidth() { return SIZE; }

        @Override
        public int getIconHeight() { return SIZE; }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            int[] xs;
            int[] ys;
            switch (direction) {
                case SwingConstants.WEST -> { xs = new int[] {0, 7, 7}; ys = new int[] {4, 0, 7}; }
                case SwingConstants.EAST -> { xs = new int[] {7, 0, 0}; ys = new int[] {4, 0, 7}; }
                case SwingConstants.NORTH -> { xs = new int[] {4, 0, 7}; ys = new int[] {0, 7, 7}; }
                default -> { xs = new int[] {4, 0, 7}; ys = new int[] {7, 0, 0}; }
            }
            Graphics copy = g.create(x, y, SIZE, SIZE);
            copy.setColor(c.getForeground());
            copy.fillPolygon(xs, ys, 3);
            copy.dispose();
        }
    }

    @Override
    public void doLayout() {
        super.doLayout();
        if (splitView != null) {
            splitView.doLayout();
        }
    }

    /** The selected archive contributes its dividers, tab chrome and sidebar to the outer split. */
    private record WorkspaceMinimum(int chrome, int editor, int sidebar, int compactSidebar) {
        WorkspaceMinimum withChrome(int extent) {
            return new WorkspaceMinimum(chrome + extent, editor, sidebar, compactSidebar);
        }

        WorkspaceMinimum withSidebar(int extent, int compact) {
            return new WorkspaceMinimum(chrome, editor, sidebar + extent, compactSidebar + compact);
        }
    }

    private WorkspaceMinimum workspaceMinimum(boolean horizontal) {
        if (editor instanceof DockablePanel dock) {
            return dock.dockMinimum(horizontal);
        }
        if (editor instanceof MainTabbedPanel<?> main && main.getTabbedPane().getSelectedComponent() instanceof TreeTabbedPanel<?> archive) {
            return archive.getExplorerDock().dockMinimum(horizontal).withChrome(main.tabChromeExtent(horizontal));
        }
        return new WorkspaceMinimum(0, horizontal ? EDITOR_MIN_WIDTH : EDITOR_MIN_HEIGHT, 0, 0);
    }

    private WorkspaceMinimum dockMinimum(boolean horizontal) {
        WorkspaceMinimum minimum = workspaceMinimum(horizontal);
        if (floatingWindow != null || position.horizontal != horizontal) {
            return minimum;
        }
        if (split == null) {
            return minimum.withChrome(DIVIDER_SIZE);
        }
        Insets insets = split.getInsets();
        int border = horizontal ? insets.left + insets.right : insets.top + insets.bottom;
        return minimum.withChrome(split.getDividerSize() + border)
                .withSidebar(sidebarMinimum(horizontal), compactSidebar(horizontal));
    }

    private int compactSidebar(boolean horizontal) {
        Dimension size = header.getPreferredSize();
        return Math.min(sidebarMinimum(horizontal), horizontal ? size.width : size.height);
    }

    private static int sidebarMinimum(boolean horizontal) {
        return horizontal ? SIDEBAR_MIN_WIDTH : SIDEBAR_MIN_HEIGHT;
    }

    private String key(String suffix) {
        return settings.prefix() + suffix;
    }

    private Position savedPosition() {
        try {
            return Position.valueOf(preferences.getOrDefault(key(POSITION_SUFFIX), settings.defaultPosition().name()));
        } catch (IllegalArgumentException _) {
            return settings.defaultPosition();
        }
    }

    private boolean userCollapsed() {
        return Boolean.parseBoolean(preferences.get(key(COLLAPSED_SUFFIX)));
    }

    private void setUserCollapsed(boolean collapsed) {
        preferences.put(key(COLLAPSED_SUFFIX), Boolean.toString(collapsed));
    }

    private void floatPanel() {
        if (floatingWindow != null) {
            floatingWindow.toFront();
            return;
        }
        split = null;
        splitView = null;
        flapButton = null;
        removeAll();
        add(workspace, BorderLayout.CENTER);
        revalidate();
        repaint();
        setUserCollapsed(false);

        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), settings.title(), Dialog.ModalityType.MODELESS);
        floatingWindow = dialog;
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                redockFloating(); // Closing is not an explicit change to the shared layout.
            }

            @Override
            public void windowClosed(WindowEvent e) {
                if (floatingWindow == dialog) {
                    redockFloating();
                }
            }
        });
        if (!floatingActions.isEmpty()) {
            // Shared actions keep debugger shortcuts available when this window has focus.
            JMenuBar menuBar = new JMenuBar();
            JMenu debugMenu = new JMenu("Debug");
            floatingActions.forEach(debugMenu::add);
            menuBar.add(debugMenu);
            dialog.setJMenuBar(menuBar);
        }
        dialog.add(sidebar, BorderLayout.CENTER);
        dialog.setMinimumSize(new Dimension(260, 180));
        dialog.setSize(floatingSize);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void redockFloating() {
        disposeFloating();
        // Another archive may have changed the shared edge or collapse state while this one floated.
        position = savedPosition();
        if (userCollapsed()) {
            displayCollapsed();
        } else {
            displayDocked();
        }
    }

    private void disposeFloating() {
        if (floatingWindow != null) {
            JDialog oldWindow = floatingWindow;
            floatingSize = oldWindow.getSize();
            floatingWindow = null;
            oldWindow.remove(sidebar);
            oldWindow.setJMenuBar(null);
            oldWindow.dispose();
        }
    }

    private void syncFloatingVisibility() {
        if (floatingWindow == null) {
            return;
        }
        if (!isDisplayable()) {
            // The archive was closed, or the owner was disposed. Do not retain an orphan window.
            redockFloating();
        } else if (floatingWindow.isVisible() != isShowing()) {
            boolean autoFocus = floatingWindow.isAutoRequestFocus();
            floatingWindow.setAutoRequestFocus(false);
            floatingWindow.setVisible(isShowing());
            floatingWindow.setAutoRequestFocus(autoFocus);
        }
    }
}
