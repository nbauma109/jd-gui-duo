/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.service.preferencespanel;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_CFR;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_JD_CORE_V0;
import static jd.core.preferences.Preferences.REALIGN_LINE_NUMBERS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.jd.gui.util.decompiler.GuiPreferences.DECOMPILE_ENGINE;
import static org.jd.gui.util.decompiler.GuiPreferences.PATCH_METHODS;

class ClassFileDecompilerPreferencesProviderTest {

    @Test
    void patchesMethodsAndDoesNotRealignUnlessToldOtherwise() {
        ClassFileDecompilerPreferencesProvider panel = new ClassFileDecompilerPreferencesProvider();
        Map<String, String> preferences = new HashMap<>();

        panel.loadPreferences(preferences);
        panel.savePreferences(preferences);

        assertThat(preferences).containsEntry(PATCH_METHODS, "true").containsEntry(REALIGN_LINE_NUMBERS, "false");
        assertThat(panel.patchMethods.getToolTipText()).isNotBlank();
        assertThat(panel.realignLineNumbers.getToolTipText()).isNotBlank();
    }

    @Test
    void keepsTheChoicesAndRestoresTheDefaults() {
        ClassFileDecompilerPreferencesProvider panel = new ClassFileDecompilerPreferencesProvider();
        Map<String, String> preferences = new HashMap<>(Map.of(PATCH_METHODS, "false", REALIGN_LINE_NUMBERS, "true"));

        panel.loadPreferences(preferences);
        panel.savePreferences(preferences);

        assertThat(preferences).containsEntry(PATCH_METHODS, "false").containsEntry(REALIGN_LINE_NUMBERS, "true");

        panel.restoreDefaults();

        assertThat(panel.patchMethods.isSelected()).isTrue();
        assertThat(panel.realignLineNumbers.isSelected()).isFalse();
    }

    @Test
    void offersMethodPatchingForJdCoreOnly() {
        ClassFileDecompilerPreferencesProvider panel = new ClassFileDecompilerPreferencesProvider();

        panel.loadPreferences(new HashMap<>(Map.of(DECOMPILE_ENGINE, ENGINE_CFR)));
        assertThat(panel.patchMethods.isEnabled()).isFalse();
        assertThat(panel.realignLineNumbers.isEnabled()).isTrue();

        panel.decompileEngine.setSelectedItem(ENGINE_JD_CORE_V0);
        assertThat(panel.patchMethods.isEnabled()).isTrue();
    }
}
