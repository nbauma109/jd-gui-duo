/*
 * © 2008-2019 Emmanuel Dupuy
 * © 2022-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.parser.spotbugs;

import com.heliosdecompiler.transformerapi.StandardTransformers;
import com.heliosdecompiler.transformerapi.common.Loader;
import jd.core.DecompilationResult;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_CFR;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_FERNFLOWER;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_JADX;
import static com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_VINEFLOWER;

/** Requests actual source-line metadata rather than the adapters' fallback editor line numbers. */
public final class SpotBugsLineMapping {

    private SpotBugsLineMapping() {
    }

    public static Map<String, String> preferences(Map<String, String> preferences, String engine) {
        Map<String, String> result = new HashMap<>(preferences);
        switch (engine) {
            case ENGINE_FERNFLOWER -> result.put(org.jetbrains.java.decompiler.main.extern.IFernflowerPreferences.BYTECODE_SOURCE_MAPPING, "1");
            case ENGINE_VINEFLOWER -> result.put(org.vineflower.java.decompiler.main.extern.IFernflowerPreferences.BYTECODE_SOURCE_MAPPING, "1");
            case ENGINE_JADX -> result.put("DebugInfo", "true");
            default -> { }
        }
        return result;
    }

    public static Map<Integer, Integer> recordedLines(DecompilationResult result) {
        Map<Integer, Integer> lines = result.getLineNumbers();
        // Transformer API uses a dense 1:1 mapping when it has no source information.
        // An actual mapping can be sparse and still contain correctly aligned lines.
        if (lines.size() >= result.getDecompiledOutput().lines().count()
                && lines.entrySet().stream().allMatch(e -> e.getKey().equals(e.getValue()))) {
            return Map.of();
        }
        return lines;
    }

    /** ParserRealigner writes the original line in a leading comment on each mapped row. */
    public static Map<Integer, Integer> realignedLines(String source) {
        Pattern prefix = Pattern.compile("^/\\*\\s*(\\d+)\\s*\\*/");
        Map<Integer, Integer> lines = new HashMap<>();
        int display = 0;
        for (String line : source.lines().toList()) {
            display++;
            var match = prefix.matcher(line);
            if (match.find()) {
                lines.put(display, Integer.parseInt(match.group(1)));
            }
        }
        return lines;
    }

    public static Map<Integer, Integer> forDisplay(Loader loader, String name, Map<String, String> preferences,
            String engine, DecompilationResult displayed) throws IOException, IllegalAccessException, InvocationTargetException {
        Map<Integer, Integer> lines = recordedLines(displayed);
        if (!lines.isEmpty() || !ENGINE_CFR.equals(engine)) {
            return lines;
        }

        // CFR couples bytecode tracking with visible line-number comments. Obtain its
        // mapping separately, without changing the displayed text or hyperlink offsets.
        Map<String, String> tracked = new HashMap<>(preferences);
        tracked.put("trackbytecodeloc", "true");
        DecompilationResult annotated = StandardTransformers.decompile(loader, name, tracked, engine);
        Map<Integer, Integer> mapped = recordedLines(annotated);
        if (mapped.isEmpty()) {
            return Map.of();
        }
        int width = Math.max(2, String.valueOf(annotated.getMaxLineNumber()).length()) + 7;
        String[] original = displayed.getDecompiledOutput().lines().toArray(String[]::new);
        String[] numbered = annotated.getDecompiledOutput().lines().toArray(String[]::new);
        if (original.length != numbered.length) {
            return Map.of();
        }
        for (int i = 0; i < original.length; i++) {
            if (numbered[i].length() < width || !original[i].equals(numbered[i].substring(width))) {
                return Map.of();
            }
        }
        return mapped;
    }
}
