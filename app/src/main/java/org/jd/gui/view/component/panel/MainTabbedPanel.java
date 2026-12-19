/*
 * © 2008-2019 Emmanuel Dupuy
 * © 2021-2025 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.panel;

import org.jd.gui.api.API;
import org.jd.gui.api.feature.PageChangeListener;
import org.jd.gui.api.feature.PageChangeable;
import org.jd.gui.api.feature.PreferencesChangeListener;
import org.jd.gui.api.feature.UriGettable;
import org.jd.gui.api.feature.UriOpenable;

import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Insets;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

import de.cismet.custom.visualdiff.PlatformService;

@SuppressWarnings("unchecked")
public class MainTabbedPanel<T extends JComponent & UriGettable> extends TabbedPanel<T> implements UriOpenable, PageChangeListener {

    private static final long serialVersionUID = 1L;
    private final transient List<Action> floatingDebugActions;
    private final transient List<PageChangeListener> pageChangedListeners = new ArrayList<>();
    // Flag to prevent the event cascades
    private boolean pageChangedListenersEnabled = true;

    public MainTabbedPanel(API api) {
        this(api, List.of());
    }

    public MainTabbedPanel(API api, List<Action> floatingDebugActions) {
        super(api);
        this.floatingDebugActions = List.copyOf(floatingDebugActions);
    }

    @Override
    public void create() {
        cardLayout = new CardLayout();
        setLayout(cardLayout);

        Color bg = darker(getBackground());

        if (PlatformService.getInstance().isWindows()) {
            setBackground(bg);
        }

        // panel //
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        panel.setBackground(bg);

        Color fontColor = panel.getBackground().darker();

        panel.add(Box.createHorizontalGlue());

        JPanel box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBackground(panel.getBackground());
        box.add(Box.createVerticalGlue());

        JLabel title = newLabel("No files are open", fontColor);
        title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize()+8F));

        box.add(title);
        box.add(newLabel("Open a file with menu \"File > Open File...\"", fontColor));
        box.add(newLabel("Open recent files with menu \"File > Recent Files\"", fontColor));
        box.add(newLabel("Drag and drop files from " + getFileManagerLabel(), fontColor));
        box.add(Box.createVerticalGlue());

        panel.add(box);
        panel.add(Box.createHorizontalGlue());
        add("panel", panel);

        // tabs //
        tabbedPane = createTabPanel();
        tabbedPane.addChangeListener(e -> {
            if (pageChangedListenersEnabled) {
                JComponent subPage = (JComponent)tabbedPane.getSelectedComponent();

                if (subPage == null) {
                    // Fire page changed event
                    for (PageChangeListener listener : pageChangedListeners) {
                        listener.pageChanged(null);
                    }
                } else {
                    T page = (T)subPage.getClientProperty("currentPage");

                    if (page == null) {
                        page = (T)tabbedPane.getSelectedComponent();
                    }
                    // Fire page changed event
                    for (PageChangeListener listener : pageChangedListeners) {
                        listener.pageChanged(page);
                    }
                    // Update current sub-page preferences
                    if (subPage instanceof PreferencesChangeListener pcl) {
                        pcl.preferencesChanged(preferences);
                    }
                }
            }
        });
        add("tabs", tabbedPane);

        setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, darker(darker(bg))));
    }

    protected String getFileManagerLabel() {
        return switch (PlatformService.getInstance().getOs()) {
            case LINUX   -> "your file manager";
            case MAC_OSX -> "the Finder";
            default      -> "Explorer";
        };
    }

    protected JLabel newLabel(String text, Color fontColor) {
        JLabel label = new JLabel(text);
        label.setForeground(fontColor);
        return label;
    }

    @Override
    public void addPage(String title, Supplier<Icon> iconSupplier, String tip, T page) {
        if (page instanceof TreeTabbedPanel<?> archive) {
            archive.getExplorerDock().setFloatingActions(floatingDebugActions);
        }
        super.addPage(title, iconSupplier, tip, page);
        if (page instanceof PageChangeable pc) {
            pc.addPageChangeListener(this);
        }
    }

    /** Space occupied by the archive tab strip rather than the selected archive's editor. */
    int tabChromeExtent(boolean horizontal) {
        Insets outer = getInsets();
        Insets tabs = tabbedPane.getInsets();
        Insets content = UIManager.getInsets("TabbedPane.contentBorderInsets");
        if (content == null) {
            content = new Insets(0, 0, 0, 0);
        }
        Component page = tabbedPane.getSelectedComponent();
        if (horizontal) {
            int padding = tabs.left + tabs.right + content.left + content.right;
            if (page != null && page.getWidth() > 0) {
                padding = Math.max(padding, tabbedPane.getWidth() - page.getWidth());
            }
            return outer.left + outer.right + padding;
        }
        int selected = tabbedPane.getSelectedIndex();
        Component tab = selected < 0 ? null : tabbedPane.getTabComponentAt(selected);
        int tabHeight = tab == null ? tabbedPane.getFontMetrics(tabbedPane.getFont()).getHeight() + 8
                : tab.getPreferredSize().height + 8;
        for (int i = 0; i < tabbedPane.getTabCount(); i++) {
            java.awt.Rectangle bounds = tabbedPane.getBoundsAt(i);
            if (bounds != null) {
                tabHeight = Math.max(tabHeight, bounds.y + bounds.height);
            }
        }
        int padding = tabs.top + tabs.bottom + content.top + content.bottom + tabHeight;
        if (page != null && page.getHeight() > 0) {
            padding = Math.max(padding, tabbedPane.getHeight() - page.getHeight());
        }
        return outer.top + outer.bottom + padding;
    }

    public List<T> getPages() {
        int i = tabbedPane.getTabCount();
        List<T> pages = new ArrayList<>(i);
        while (i-- > 0) {
            pages.add((T)tabbedPane.getComponentAt(i));
        }
        return pages;
    }

    public List<PageChangeListener> getPageChangedListeners() {
        return pageChangedListeners;
    }

    // --- URIOpener --- //
    @Override
    public boolean openUri(URI uri) {
        try {
            // Disable page changed event
            pageChangedListenersEnabled = false;
            // Search & display main tab
            T page = showPage(uri);

            if (page != null) {
                if (page instanceof UriOpenable uo) {
                    // Enable page changed event
                    pageChangedListenersEnabled = true;
                    // Search & display sub tab
                    return uo.openUri(uri);
                }
                return true;
            }
        } finally {
            // Enable page changed event
            pageChangedListenersEnabled = true;
        }

        return false;
    }

    // --- PageChangedListener --- //
    @Override
    public <U extends JComponent & UriGettable> void pageChanged(U page) {
        // Store active page for current sub tabbed pane
        Component subPage = tabbedPane.getSelectedComponent();

        if (subPage != null) {
            ((JComponent)subPage).putClientProperty("currentPage", page);
        }

        if (page == null) {
            page = (U)subPage;
        }

        // Forward event
        for (PageChangeListener listener : pageChangedListeners) {
            listener.pageChanged(page);
        }
    }

    // --- PreferencesChangeListener --- //
    @Override
    public void preferencesChanged(Map<String, String> preferences) {
        super.preferencesChanged(preferences);

        // Update current sub-page preferences
        Component subPage = tabbedPane.getSelectedComponent();
        if (subPage instanceof PreferencesChangeListener pcl) {
            pcl.preferencesChanged(preferences);
        }
    }
}
