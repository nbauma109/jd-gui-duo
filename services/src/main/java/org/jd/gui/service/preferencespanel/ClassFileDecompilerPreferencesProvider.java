/*
 * © 2008-2019 Emmanuel Dupuy
 * © 2022-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.service.preferencespanel;

import org.jd.gui.spi.PreferencesPanel;
import org.jd.gui.util.ImageUtil;
import org.jd.gui.util.parser.spotbugs.SpotBugsPreferences;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.HashMap;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;

import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_CFR;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_FERNFLOWER;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_VINEFLOWER;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_JADX;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_JD_CORE_V0;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_JD_CORE_V1;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_PROCYON;
import static jd.core.preferences.Preferences.REALIGN_LINE_NUMBERS;
import static org.jd.gui.util.decompiler.GuiPreferences.DECOMPILE_ENGINE;
import static org.jd.gui.util.decompiler.GuiPreferences.PATCH_METHODS;
import static org.jd.gui.util.decompiler.GuiPreferences.SHOW_SPOTBUGS;

public class ClassFileDecompilerPreferencesProvider extends JPanel implements PreferencesPanel {

    private static final long serialVersionUID = 1L;

    protected JComboBox<String> decompileEngine;
    protected JButton configureDecompiler;
    protected JCheckBox showSpotBugs = new JCheckBox("Show SpotBugs warnings");
    // These two apply on top of the engine, whichever it is: they are not options of one of them.
    protected JCheckBox realignLineNumbers = new JCheckBox("Line Number Realignment");
    protected JCheckBox patchMethods = new JCheckBox("Method Patching");

    private static final String[] DECOMPILERS = { ENGINE_JD_CORE_V1, ENGINE_JD_CORE_V0, ENGINE_CFR, ENGINE_PROCYON, ENGINE_FERNFLOWER, ENGINE_VINEFLOWER, ENGINE_JADX };

    private final transient Map<String, PreferencesPanel> decompilerPreferencesProviders = new HashMap<>();

    public ClassFileDecompilerPreferencesProvider() {
        super(new GridLayout(0, 2));

        decompileEngine = new JComboBox<>(DECOMPILERS);
        configureDecompiler = new JButton("Configure", new ImageIcon(ImageUtil.getImage("/org/jd/gui/images/preferences.png")));
        configureDecompiler.addActionListener(e -> configureDecompiler());

        add(decompileEngine);
        add(configureDecompiler);
        realignLineNumbers.setToolTipText("<html>Lays the source out so that each statement is on the line it had when the class was compiled,<br>"
                + "so that line numbers match stack traces and breakpoints.<br>Needs the line numbers of the class file.</html>");
        add(realignLineNumbers);
        patchMethods.setToolTipText("<html>When one version of JD-Core fails to decompile a method, takes it from the other version<br>"
                + "and marks it with a \"Patched from\" comment.<br>Only applies to the JD-Core engines.</html>");
        add(patchMethods);
        showSpotBugs.setToolTipText("Requires bytecode/source mapping in CFR, Fernflower and Vineflower, and debug info in JADX.");
        add(showSpotBugs);

        JDCoreDecompilerPreferencesProvider jdCoreDecompilerPreferencesProvider = new JDCoreDecompilerPreferencesProvider(decompileEngine);
        decompilerPreferencesProviders.put(ENGINE_JD_CORE_V0, jdCoreDecompilerPreferencesProvider);
        decompilerPreferencesProviders.put(ENGINE_JD_CORE_V1, jdCoreDecompilerPreferencesProvider);
        decompilerPreferencesProviders.put(ENGINE_CFR, new CFRDecompilerPreferencesProvider());
        decompilerPreferencesProviders.put(ENGINE_PROCYON, new ProcyonDecompilerPreferencesProvider());
        decompilerPreferencesProviders.put(ENGINE_FERNFLOWER, new FernflowerDecompilerPreferencesProvider());
        decompilerPreferencesProviders.put(ENGINE_VINEFLOWER, new VineflowerDecompilerPreferencesProvider());
        decompilerPreferencesProviders.put(ENGINE_JADX, new JadxDecompilerPreferencesProvider());

        decompileEngine.addActionListener(e -> {
            jdCoreDecompilerPreferencesProvider.toggleOldOptions();
            togglePatchMethods();
        });
        showSpotBugs.addActionListener(e -> synchronizeRequiredOptions());
   }

    private void togglePatchMethods() {
        Object engine = decompileEngine.getSelectedItem();
        patchMethods.setEnabled(ENGINE_JD_CORE_V1.equals(engine) || ENGINE_JD_CORE_V0.equals(engine));
    }

    private void synchronizeRequiredOptions() {
        Map<String, String> required = SpotBugsPreferences.requiredOptions(showSpotBugs.isSelected());
        for (PreferencesPanel panel : decompilerPreferencesProviders.values()) {
            if (panel instanceof AbstractDecompilerPreferencesProvider options) {
                options.setRequiredOptions(required);
            }
        }
    }

    public void configureDecompiler() {
        String selectedDecompiler = decompileEngine.getSelectedItem().toString();
        JDialog optionDialog = new JDialog((JDialog) SwingUtilities.getWindowAncestor(this), selectedDecompiler + " Settings", true);
        optionDialog.setLayout(new BorderLayout());
        JPanel dialogPanel = (JPanel) optionDialog.getContentPane();
        dialogPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JPanel preferencesPanels = (JPanel) decompilerPreferencesProviders.get(selectedDecompiler);
        JScrollPane preferencesScrollPane = new JScrollPane(preferencesPanels);
        preferencesScrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        preferencesScrollPane.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        optionDialog.getContentPane().add(preferencesScrollPane, BorderLayout.CENTER);
        Box vbox = Box.createVerticalBox();
        optionDialog.getContentPane().add(vbox, BorderLayout.SOUTH);
        vbox.add(Box.createVerticalStrut(15));
        Box hbox = Box.createHorizontalBox();
        hbox.add(Box.createHorizontalGlue());
        JButton defaultsButton = new JButton("Restore Defaults");
        defaultsButton.addActionListener(e -> ((PreferencesPanel) preferencesPanels).restoreDefaults());
        hbox.add(defaultsButton);
        hbox.add(Box.createHorizontalStrut(5));
        JButton okButton = new JButton("OK");
        okButton.addActionListener(e -> optionDialog.dispose());
        hbox.add(okButton);
        hbox.add(Box.createHorizontalGlue());
        vbox.add(hbox);
        optionDialog.setLocationRelativeTo(this);
        optionDialog.pack();
        optionDialog.setVisible(true);
    }

    // --- PreferencesPanel --- //
    @Override
    public String getPreferencesGroupTitle() {
        return "Decompiler";
    }

    @Override
    public String getPreferencesPanelTitle() {
        return "Class file";
    }

    @Override
    public void loadPreferences(Map<String, String> preferences) {
        decompileEngine.setSelectedItem(preferences.getOrDefault(DECOMPILE_ENGINE, ENGINE_JD_CORE_V1));
        showSpotBugs.setSelected(Boolean.parseBoolean(preferences.get(SHOW_SPOTBUGS)));
        realignLineNumbers.setSelected(Boolean.parseBoolean(preferences.get(REALIGN_LINE_NUMBERS)));
        patchMethods.setSelected(Boolean.parseBoolean(preferences.getOrDefault(PATCH_METHODS, Boolean.TRUE.toString())));
        togglePatchMethods();
        // Release previously locked controls before loading a different configuration.
        synchronizeRequiredOptions();
        for (PreferencesPanel preferencesPanel : decompilerPreferencesProviders.values()) {
            preferencesPanel.loadPreferences(preferences);
        }
    }

    @Override
    public void savePreferences(Map<String, String> preferences) {
        preferences.put(DECOMPILE_ENGINE, decompileEngine.getSelectedItem().toString());
        preferences.put(SHOW_SPOTBUGS, Boolean.toString(showSpotBugs.isSelected()));
        preferences.put(REALIGN_LINE_NUMBERS, Boolean.toString(realignLineNumbers.isSelected()));
        preferences.put(PATCH_METHODS, Boolean.toString(patchMethods.isSelected()));
        synchronizeRequiredOptions();
        for (PreferencesPanel preferencesPanel : decompilerPreferencesProviders.values()) {
            preferencesPanel.savePreferences(preferences);
        }
        SpotBugsPreferences.synchronize(preferences);
    }

    @Override
    public boolean arePreferencesValid() {
        return true;
    }

    @Override
    public void addPreferencesChangeListener(PreferencesPanel.PreferencesPanelChangeListener listener) {
        if (listener != null) {
            showSpotBugs.addActionListener(e -> listener.preferencesPanelChanged(this));
        }
    }

    @Override
    public void restoreDefaults() {
        decompileEngine.setSelectedItem(ENGINE_JD_CORE_V1);
        showSpotBugs.setSelected(false);
        realignLineNumbers.setSelected(false);
        patchMethods.setSelected(true);
        synchronizeRequiredOptions();
    }

    @Override
    public boolean useCompactDisplay() {
        return true;
    }
}
