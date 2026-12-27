/*
 * © 2008-2019 Emmanuel Dupuy
 * © 2022-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.decompiler;

import com.heliosdecompiler.transformerapi.StandardTransformers;
import com.heliosdecompiler.transformerapi.common.Loader;
import com.heliosdecompiler.transformerapi.decompilers.Decompiler;
import com.heliosdecompiler.transformerapi.decompilers.cfr.CFRSettings;
import com.heliosdecompiler.transformerapi.decompilers.fernflower.FernflowerSettings;
import com.heliosdecompiler.transformerapi.decompilers.jadx.MapJadxArgs;
import com.heliosdecompiler.transformerapi.decompilers.jd.JDSettings;
import com.heliosdecompiler.transformerapi.decompilers.procyon.MapDecompilerSettings;
import com.heliosdecompiler.transformerapi.decompilers.vineflower.VineflowerSettings;
import jd.core.DecompilationResult;
import org.jd.core.v1.parser.ParseException;
import org.jd.core.v1.util.MethodPatcher;
import org.jd.core.v1.util.ParserRealigner;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;
import java.util.Map;

import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_CFR;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_FERNFLOWER;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_JADX;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_JD_CORE;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_JD_CORE_V0;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_JD_CORE_V1;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_PROCYON;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_VINEFLOWER;

/** Common decompilation and optional parser-based realignment for the editor. */
public final class DisplayDecompilation {
    private DisplayDecompilation() {
    }

    public static boolean isParserRealignmentRequired(String engineName, boolean realignmentLineNumbers) {
        Decompiler<?> decompiler = StandardTransformers.Decompilers.valueOf(engineName);
        return realignmentLineNumbers && !decompiler.supportsRealignment();
    }

    public static DecompilationResult decompileForDisplay(Loader apiLoader, String entryInternalName, Map<String, String> preferences,
            String engineName, boolean realignmentLineNumbers) throws IOException, IllegalAccessException, InvocationTargetException, ParseException {
        boolean parserRealignmentRequired = isParserRealignmentRequired(engineName, realignmentLineNumbers);
        Map<String, String> decompilePreferences = parserRealignmentRequired ? withLineNumberSettings(preferences, engineName) : preferences;
        DecompilationResult result = decompile(apiLoader, entryInternalName, decompilePreferences, engineName);

        if (parserRealignmentRequired && !result.getDecompiledOutput().contains(MethodPatcher.DECOMPILATION_FAILED_AT_LINE)) {
            result.setDecompiledOutput(new ParserRealigner().realign(result.getDecompiledOutput()));
        }

        return result;
    }

    /** Decompiles, filling in the methods which the engine failed on, unless "Method Patching" is switched off. */
    public static DecompilationResult decompile(Loader apiLoader, String entryInternalName, Map<String, String> preferences,
            String engineName) throws IOException, IllegalAccessException, InvocationTargetException {
        if (Boolean.parseBoolean(preferences.getOrDefault(GuiPreferences.PATCH_METHODS, Boolean.TRUE.toString()))) {
            return StandardTransformers.decompileAndPatch(apiLoader, entryInternalName, preferences, engineName);
        }
        return StandardTransformers.decompile(apiLoader, entryInternalName, preferences, engineName);
    }

    private static Map<String, String> withLineNumberSettings(Map<String, String> preferences, String engineName) {
        Map<String, String> result = new HashMap<>(preferences);
        result.putAll(lineNumbersFor(engineName));
        return result;
    }

    private static Map<String, String> lineNumbersFor(String engineName) {
        return switch (engineName) {
            case ENGINE_JD_CORE_V0, ENGINE_JD_CORE_V1, ENGINE_JD_CORE -> JDSettings.lineNumbers();
            case ENGINE_CFR -> CFRSettings.lineNumbers();
            case ENGINE_PROCYON -> MapDecompilerSettings.lineNumbers();
            case ENGINE_FERNFLOWER -> FernflowerSettings.lineNumbers();
            case ENGINE_VINEFLOWER -> VineflowerSettings.lineNumbers();
            case ENGINE_JADX -> MapJadxArgs.lineNumbers();
            default -> Map.of();
        };
    }

}
