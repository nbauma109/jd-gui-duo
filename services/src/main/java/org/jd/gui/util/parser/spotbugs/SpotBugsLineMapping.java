/*
 * © 2008-2019 Emmanuel Dupuy
 * © 2022-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.parser.spotbugs;

import jd.core.DecompilationResult;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Adapts the decompiler's source metadata to the displayed lines. */
public final class SpotBugsLineMapping {

    private SpotBugsLineMapping() {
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
}
