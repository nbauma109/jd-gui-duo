/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.service.preferencespanel;

import org.jd.gui.util.parser.spotbugs.SpotBugsPreferences;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.heliosdecompiler.transformerapi.StandardTransformers;
import com.heliosdecompiler.transformerapi.common.Loader;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.tools.ToolProvider;

import javax.swing.JCheckBox;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.jd.gui.util.decompiler.GuiPreferences.SHOW_SPOTBUGS;
import static org.junit.jupiter.api.Assertions.*;

class SpotBugsPreferencesPanelTest {

    @Test
    void enablingSpotBugsSynchronizesTheStoredOptionsAndKeepsThemWhenDisabled() {
        var panel = new ClassFileDecompilerPreferencesProvider();
        Map<String, String> original = Map.of(SHOW_SPOTBUGS, "false",
                SpotBugsPreferences.CFR_TRACK_BYTECODE, "false", SpotBugsPreferences.JADX_DEBUG_INFO, "false");
        panel.loadPreferences(original);
        panel.showSpotBugs.doClick();
        // Changes are staged in the preferences panel until the outer dialog is accepted.
        assertEquals("false", original.get(SpotBugsPreferences.CFR_TRACK_BYTECODE));
        Map<String, String> saved = new HashMap<>();
        panel.savePreferences(saved);
        assertEquals("true", saved.get(SHOW_SPOTBUGS));
        SpotBugsPreferences.requiredOptions(true).forEach((key, value) -> assertEquals(value, saved.get(key), key));

        var reloaded = new ClassFileDecompilerPreferencesProvider();
        reloaded.loadPreferences(saved);
        assertTrue(reloaded.showSpotBugs.isSelected());
        reloaded.showSpotBugs.doClick();
        reloaded.savePreferences(saved);
        assertEquals("false", saved.get(SHOW_SPOTBUGS));
        SpotBugsPreferences.requiredOptions(true).forEach((key, value) -> assertEquals(value, saved.get(key), key));
    }

    @Test
    void metadataControlsAreLockedWhileRequiredAndRestoreDefaultsCannotDisableThem() {
        List<AbstractDecompilerPreferencesProvider> panels = List.of(
                new CFRDecompilerPreferencesProvider(), new FernflowerDecompilerPreferencesProvider(),
                new VineflowerDecompilerPreferencesProvider(), new JadxDecompilerPreferencesProvider());
        for (AbstractDecompilerPreferencesProvider panel : panels) {
            panel.loadPreferences(Map.of());
            panel.setRequiredOptions(SpotBugsPreferences.requiredOptions(true));
            List<JCheckBox> locked = Arrays.stream(panel.getComponents())
                    .filter(JCheckBox.class::isInstance).map(JCheckBox.class::cast)
                    .filter(box -> !box.isEnabled()).toList();
            assertEquals(1, locked.size(), panel.getClass().getSimpleName());
            JCheckBox required = locked.getFirst();
            assertTrue(required.isSelected());
            required.doClick();
            assertTrue(required.isSelected());
            panel.restoreDefaults();
            assertTrue(required.isSelected());
            panel.setRequiredOptions(Map.of());
            assertTrue(required.isEnabled());
            required.doClick();
            assertFalse(required.isSelected());
        }
    }

    @Test
    void savedOptionsAreSufficientForTheMetadataDependentEngines(@TempDir Path directory) throws Exception {
        Path source = directory.resolve("Buggy.java");
        Files.writeString(source, """
                public class Buggy {




                    public static boolean broken(String password) {
                        return password.equals(password);
                    }
                }
                """);
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "--release", "8", "-g", "-d", directory.toString(), source.toString()));
        byte[] bytes = Files.readAllBytes(directory.resolve("Buggy.class"));
        Loader loader = new Loader(name -> name.equals("Buggy") || name.equals("Buggy.class"), name ->
                name.equals("Buggy") || name.equals("Buggy.class") ? bytes : null);
        var panel = new ClassFileDecompilerPreferencesProvider();
        panel.loadPreferences(Map.of());
        panel.showSpotBugs.doClick();
        Map<String, String> saved = new HashMap<>();
        panel.savePreferences(saved);

        for (String engine : List.of(StandardTransformers.Decompilers.ENGINE_CFR,
                StandardTransformers.Decompilers.ENGINE_FERNFLOWER, StandardTransformers.Decompilers.ENGINE_VINEFLOWER,
                StandardTransformers.Decompilers.ENGINE_JADX)) {
            var result = StandardTransformers.decompile(loader, "Buggy", saved, engine);
            List<String> rows = result.getDecompiledOutput().lines().toList();
            assertTrue(result.getLineNumbers().entrySet().stream().anyMatch(entry ->
                    entry.getValue() == 7 && entry.getKey() > 0 && entry.getKey() <= rows.size()
                            && rows.get(entry.getKey() - 1).contains(".equals(")),
                    engine + ": " + result.getLineNumbers());
        }
    }

    @Test
    void synchronizingDisabledSpotBugsDoesNotChangeTheOptions() {
        Map<String, String> preferences = new HashMap<>(Map.of(SHOW_SPOTBUGS, "false",
                SpotBugsPreferences.CFR_TRACK_BYTECODE, "false"));
        Map<String, String> original = Map.copyOf(preferences);
        SpotBugsPreferences.synchronize(preferences);
        assertEquals(original, preferences);
    }
}
