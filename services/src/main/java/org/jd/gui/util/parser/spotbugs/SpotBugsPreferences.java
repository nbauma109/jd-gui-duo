/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.parser.spotbugs;

import java.util.Map;

import static org.jd.gui.util.decompiler.GuiPreferences.SHOW_SPOTBUGS;

/** The native metadata options needed to associate a SpotBugs finding with a source line. */
public final class SpotBugsPreferences {

    public static final String CFR_TRACK_BYTECODE = "trackbytecodeloc";
    public static final String FERNFLOWER_SOURCE_MAPPING =
            org.jetbrains.java.decompiler.main.extern.IFernflowerPreferences.BYTECODE_SOURCE_MAPPING;
    public static final String VINEFLOWER_SOURCE_MAPPING =
            org.vineflower.java.decompiler.main.extern.IFernflowerPreferences.BYTECODE_SOURCE_MAPPING;
    public static final String JADX_DEBUG_INFO = "DebugInfo";

    private static final Map<String, String> REQUIRED_OPTIONS = Map.of(
            CFR_TRACK_BYTECODE, "true",
            FERNFLOWER_SOURCE_MAPPING, "1",
            VINEFLOWER_SOURCE_MAPPING, "1",
            JADX_DEBUG_INFO, "true");

    private SpotBugsPreferences() {
    }

    /** All four keys are distinct; enabling them also covers subsequent engine switches. */
    public static Map<String, String> requiredOptions(boolean enabled) {
        return enabled ? REQUIRED_OPTIONS : Map.of();
    }

    /** Synchronizes the actual preference store, not a private decompilation-only copy. */
    public static void synchronize(Map<String, String> preferences) {
        preferences.putAll(requiredOptions(Boolean.parseBoolean(preferences.get(SHOW_SPOTBUGS))));
    }
}
