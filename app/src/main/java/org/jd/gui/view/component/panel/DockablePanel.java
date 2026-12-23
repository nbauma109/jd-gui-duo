/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.panel;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JRootPane;
import javax.swing.JSplitPane;
import javax.swing.JWindow;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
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
    private final JPanel header = new JPanel(new BorderLayout(4, 0));
    private final JButton dockButton = new JButton();
    private final JLabel dragHandle = new JLabel();
    private final JComponent editor;
    private final transient Map<String, String> preferences;
    private transient List<Action> floatingActions;
    private final transient Settings settings;
    private Position position;
    private boolean sessionActive;
    private JSplitPane split;
    private SplitView splitView;
    private JButton flapButton;
    private JDialog floatingWindow;
    private Dimension floatingSize;
    private JComponent previewOverlay;
    private JWindow previewWindow;
    private Component previousGlassPane;
    private boolean previousGlassVisible;
    private Position previewZone;
    private Timer dropCommitTimer;
    private boolean draggingByHandle;
    private boolean floatingReady;

    public static DockablePanel forDebugger(JComponent editor, JComponent content, Map<String, String> preferences, List<Action> debugActions) {
        return new DockablePanel(editor, content, preferences, debugActions, DEBUG, false);
    }

    static DockablePanel forExplorer(JComponent editor, JComponent content, Map<String, String> preferences) {
        return new DockablePanel(editor, content, preferences, List.of(), EXPLORER, true);
    }

    private DockablePanel(JComponent editor, JComponent content, Map<String, String> preferences,
            List<Action> floatingActions, Settings settings, boolean initiallyActive) {
        super(new BorderLayout());
        this.settings = settings;
        this.preferences = preferences;
        this.editor = editor;
        this.floatingActions = List.copyOf(floatingActions);
        this.sessionActive = initiallyActive;
        position = savedPosition();
        floatingSize = new Dimension(Math.max(320, settings.defaultWidth()), 420);

        workspace.setMinimumSize(new Dimension(EDITOR_MIN_WIDTH, EDITOR_MIN_HEIGHT));
        workspace.add(editor, BorderLayout.CENTER);
        sidebar.setMinimumSize(new Dimension(SIDEBAR_MIN_WIDTH, SIDEBAR_MIN_HEIGHT));
        sidebar.add(content, BorderLayout.CENTER);

        dockButton.setName(settings.prefix() + ".dock");
        dockButton.setToolTipText("Move or detach the " + settings.title() + " panel");
        dockButton.getAccessibleContext().setAccessibleName("Dock " + settings.title() + " panel");
        dockButton.setMargin(new Insets(2, 2, 2, 2));
        dockButton.addActionListener(e -> createDockPopup().show(dockButton, 0, dockButton.getHeight()));
        updateDockButtonIcon();

        dragHandle.setName(settings.prefix() + ".drag");
        dragHandle.setIcon(new GripIcon());
        dragHandle.setText("Drag to dock");
        dragHandle.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        dragHandle.setToolTipText("Drag to an edge of the main window to re-attach");
        dragHandle.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 4));
        dragHandle.setVisible(false);
        installDragToDock(dragHandle);
        installDragToDock(header);

        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 2));
        rightControls.add(dockButton);
        header.add(dragHandle, BorderLayout.CENTER);
        header.add(rightControls, BorderLayout.EAST);
        sidebar.add(header, BorderLayout.NORTH);

        if (!sessionActive) {
            displayHidden();
        } else if (preferences.containsKey(key(COLLAPSED_SUFFIX)) ? !userCollapsed() : settings.initiallyExpanded()) {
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

    /** Show or hide a session-scoped panel (such as the debugger) as a session starts or stops. */
    public void setSessionActive(boolean active) {
        if (sessionActive == active) {
            return;
        }
        sessionActive = active;
        if (active) {
            position = savedPosition();
            if (userCollapsed()) {
                displayCollapsed();
            } else {
                displayDocked();
            }
        } else {
            disposeFloating();
            displayHidden();
        }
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

    /** An automatic debugger update must not reopen a panel the user explicitly collapsed or when inactive. */
    public void showUnlessCollapsed() {
        if (sessionActive && split == null && floatingWindow == null && !userCollapsed()) {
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
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(side.label, new DockIcon(side), floatingWindow == null && position == side);
            item.addActionListener(e -> dock(side));
            group.add(item);
            popup.add(item);
        }
        popup.addSeparator();
        JRadioButtonMenuItem floating = new JRadioButtonMenuItem("Floating Window", new DockIcon(null), floatingWindow != null);
        floating.addActionListener(e -> floatPanel());
        group.add(floating);
        popup.add(floating);
    }

    private void updateDockButtonIcon() {
        dockButton.setIcon(new DockIcon(floatingWindow != null ? null : position));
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

    private void displayHidden() {
        split = null;
        splitView = null;
        flapButton = null;
        dragHandle.setVisible(false);
        updateDockButtonIcon();
        removeAll();
        add(workspace, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private void displayDocked() {
        split = null; // Ignore property changes on the previous split during reparenting.
        dragHandle.setVisible(false);
        updateDockButtonIcon();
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
        dragHandle.setVisible(false);
        updateDockButtonIcon();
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

    /** A small vector icon showing a docked sidebar edge, or a detached floating window when {@code side} is null. */
    record DockIcon(Position side) implements Icon {
        private static final int SIZE = 14;

        @Override
        public int getIconWidth() { return SIZE; }

        @Override
        public int getIconHeight() { return SIZE; }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create(x, y, SIZE, SIZE);
            g2.setColor(c.getForeground());
            if (side == null) {
                g2.drawRect(1, 3, 9, 8);
                g2.fillRect(5, 1, 8, 2);
                g2.drawRect(5, 1, 7, 7);
            } else {
                g2.drawRect(1, 1, 11, 11);
                switch (side) {
                    case LEFT -> g2.fillRect(2, 2, 4, 10);
                    case RIGHT -> g2.fillRect(8, 2, 4, 10);
                    case TOP -> g2.fillRect(2, 2, 10, 4);
                    case BOTTOM -> g2.fillRect(2, 8, 10, 4);
                }
            }
            g2.dispose();
        }
    }

    /** A subtle 2x3 grip indicator for dragging a floating panel back to a dock edge. */
    record GripIcon() implements Icon {
        private static final int WIDTH = 8;
        private static final int HEIGHT = 12;

        @Override
        public int getIconWidth() { return WIDTH; }

        @Override
        public int getIconHeight() { return HEIGHT; }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create(x, y, WIDTH, HEIGHT);
            g2.setColor(c.getForeground());
            for (int row = 0; row < 3; row++) {
                int dy = 1 + row * 4;
                g2.fillRect(1, dy, 2, 2);
                g2.fillRect(5, dy, 2, 2);
            }
            g2.dispose();
        }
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
        if (floatingWindow != null || position.horizontal != horizontal || (split == null && flapButton == null)) {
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
        floatingReady = false;
        dialog.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentMoved(ComponentEvent e) {
                if (floatingWindow == dialog && floatingReady && !draggingByHandle) {
                    onTitleBarDrag(dialog);
                }
            }
        });
        dragHandle.setVisible(true);
        updateDockButtonIcon();
        dialog.setVisible(true);
        SwingUtilities.invokeLater(() -> {
            if (floatingWindow == dialog) {
                floatingReady = true;
            }
        });
    }

    private void onTitleBarDrag(JDialog dialog) {
        PointerInfo pointer = MouseInfo.getPointerInfo();
        Point screen = pointer != null ? pointer.getLocation()
                : new Point(dialog.getX() + dialog.getWidth() / 2, dialog.getY() + 12);
        updateDropPreview(screen);
        Position target = previewZone;
        if (target == null) {
            stopDropCommitTimer();
            return;
        }
        if (dropCommitTimer == null) {
            dropCommitTimer = new Timer(650, e -> {
                Position zone = previewZone;
                stopDropCommitTimer();
                hideDropPreview();
                if (floatingWindow != null && zone != null) {
                    dock(zone);
                }
            });
            dropCommitTimer.setRepeats(false);
        }
        dropCommitTimer.restart();
    }

    private void stopDropCommitTimer() {
        if (dropCommitTimer != null) {
            dropCommitTimer.stop();
        }
    }

    private void redockFloating() {
        stopDropCommitTimer();
        hideDropPreview();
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
        stopDropCommitTimer();
        dropCommitTimer = null;
        hideDropPreview();
        floatingReady = false;
        draggingByHandle = false;
        if (floatingWindow != null) {
            JDialog oldWindow = floatingWindow;
            floatingSize = oldWindow.getSize();
            floatingWindow = null;
            dragHandle.setVisible(false);
            updateDockButtonIcon();
            oldWindow.remove(sidebar);
            oldWindow.setJMenuBar(null);
            oldWindow.dispose();
        }
    }

    private void installDragToDock(Component handle) {
        MouseAdapter adapter = new MouseAdapter() {
            private Point grabOffset;

            @Override
            public void mousePressed(MouseEvent e) {
                if (floatingWindow != null && SwingUtilities.isLeftMouseButton(e)) {
                    stopDropCommitTimer();
                    draggingByHandle = true;
                    Point screen = e.getLocationOnScreen();
                    Point windowLoc = floatingWindow.getLocation();
                    grabOffset = new Point(screen.x - windowLoc.x, screen.y - windowLoc.y);
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (floatingWindow == null || grabOffset == null) {
                    return;
                }
                Point screen = e.getLocationOnScreen();
                floatingWindow.setLocation(screen.x - grabOffset.x, screen.y - grabOffset.y);
                updateDropPreview(screen);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (grabOffset == null) {
                    return;
                }
                grabOffset = null;
                draggingByHandle = false;
                Position target = previewZone;
                stopDropCommitTimer();
                hideDropPreview();
                if (floatingWindow != null && target != null) {
                    dock(target);
                }
            }
        };
        handle.addMouseListener(adapter);
        handle.addMouseMotionListener(adapter);
    }

    /** Returns the dock edge corresponding to a point inside this panel, or {@code null} outside drop zones. */
    Position dropZoneAt(Point point) {
        int w = getWidth();
        int h = getHeight();
        if (point == null || w <= 0 || h <= 0 || point.x < 0 || point.y < 0 || point.x > w || point.y > h) {
            return null;
        }
        double rx = point.x / (double) w;
        double ry = point.y / (double) h;
        double left = rx;
        double right = 1.0 - rx;
        double top = ry;
        double bottom = 1.0 - ry;
        double min = Math.min(Math.min(left, right), Math.min(top, bottom));
        if (min > 0.25) {
            return null;
        }
        if (min == left) {
            return Position.LEFT;
        }
        if (min == right) {
            return Position.RIGHT;
        }
        return min == top ? Position.TOP : Position.BOTTOM;
    }

    Rectangle previewRect(Position zone, int width, int height) {
        int edgeW = Math.max(40, width / 4);
        int edgeH = Math.max(40, height / 4);
        return switch (zone) {
            case LEFT -> new Rectangle(0, 0, edgeW, height);
            case RIGHT -> new Rectangle(width - edgeW, 0, edgeW, height);
            case TOP -> new Rectangle(0, 0, width, edgeH);
            case BOTTOM -> new Rectangle(0, height - edgeH, width, edgeH);
        };
    }

    private void updateDropPreview(Point screenPoint) {
        if (!isShowing()) {
            hideDropPreview();
            return;
        }
        Point local = new Point(screenPoint);
        SwingUtilities.convertPointFromScreen(local, this);
        Position zone = dropZoneAt(local);
        if (zone == null) {
            hideDropPreview();
            return;
        }
        previewZone = zone;
        Rectangle rect = previewRect(zone, getWidth(), getHeight());
        Point screenOrigin = getLocationOnScreen();
        rect.translate(screenOrigin.x, screenOrigin.y);
        if (supportsTranslucentWindow() && floatingWindow != null) {
            showPreviewWindow(rect);
            return;
        }
        JRootPane root = SwingUtilities.getRootPane(this);
        if (root == null) {
            return;
        }
        if (previewOverlay == null) {
            previousGlassPane = root.getGlassPane();
            previousGlassVisible = previousGlassPane.isVisible();
            previewOverlay = new DropPreviewOverlay();
            root.setGlassPane(previewOverlay);
            previewOverlay.setBounds(0, 0, root.getWidth(), root.getHeight());
            root.revalidate();
        }
        previewOverlay.setBounds(0, 0, root.getWidth(), root.getHeight());
        previewOverlay.setVisible(true);
        previewOverlay.repaint();
    }

    private static boolean supportsTranslucentWindow() {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        return !ge.isHeadlessInstance() && ge.getDefaultScreenDevice()
                .isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
    }

    private void showPreviewWindow(Rectangle screenRect) {
        if (previewWindow == null) {
            previewWindow = new JWindow(floatingWindow);
            previewWindow.setFocusableWindowState(false);
            previewWindow.setBackground(new Color(0, 0, 0, 0));
            previewWindow.setContentPane(new DropPreviewOverlay());
        }
        previewWindow.setBounds(screenRect);
        if (!previewWindow.isVisible()) {
            previewWindow.setVisible(true);
        }
        previewWindow.repaint();
    }

    private void hideDropPreview() {
        previewZone = null;
        if (previewWindow != null) {
            previewWindow.setVisible(false);
            previewWindow.dispose();
            previewWindow = null;
        }
        if (previewOverlay != null) {
            previewOverlay.setVisible(false);
            JRootPane root = SwingUtilities.getRootPane(this);
            if (root != null && previousGlassPane != null) {
                root.setGlassPane(previousGlassPane);
                previousGlassPane.setVisible(previousGlassVisible);
            }
            previewOverlay = null;
            previousGlassPane = null;
        }
    }

    JWindow getPreviewWindow() {
        return previewWindow;
    }

    private final class DropPreviewOverlay extends JComponent {
        private static final long serialVersionUID = 1L;
        private static final Color FILL = new Color(53, 132, 228, 90);
        private static final Color BORDER = new Color(53, 132, 228, 235);
        private static final Color PILL = new Color(33, 93, 173, 240);

        private DropPreviewOverlay() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Position zone = previewZone;
            if (zone == null) {
                return;
            }
            Rectangle rect;
            if (previewWindow != null && this == previewWindow.getContentPane()) {
                rect = new Rectangle(0, 0, getWidth(), getHeight());
            } else {
                Point origin = SwingUtilities.convertPoint(DockablePanel.this, 0, 0, this);
                rect = previewRect(zone, DockablePanel.this.getWidth(), DockablePanel.this.getHeight());
                rect.translate(origin.x, origin.y);
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(FILL);
            g2.fillRect(rect.x, rect.y, rect.width, rect.height);
            g2.setColor(BORDER);
            g2.setStroke(new BasicStroke(2f));
            g2.drawRect(rect.x + 1, rect.y + 1, Math.max(0, rect.width - 2), Math.max(0, rect.height - 2));
            String label = zone.label;
            Font baseFont = getFont() != null ? getFont() : g2.getFont();
            g2.setFont(baseFont.deriveFont(Font.BOLD, 12f));
            FontMetrics fm = g2.getFontMetrics();
            int pillW = fm.stringWidth(label) + 20;
            int pillH = fm.getHeight() + 8;
            int pillX = rect.x + (rect.width - pillW) / 2;
            int pillY = rect.y + (rect.height - pillH) / 2;
            g2.setColor(PILL);
            g2.fillRoundRect(pillX, pillY, pillW, pillH, 10, 10);
            g2.setColor(Color.WHITE);
            g2.drawString(label, pillX + 10, pillY + fm.getAscent() + 4);
            g2.dispose();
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
