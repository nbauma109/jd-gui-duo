/*
 * © 2008-2019 Emmanuel Dupuy
 * © 2022-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.parser.spotbugs;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Maps original lines after the editor's parser-based realignment. */
public final class SpotBugsLineMapping {

    private SpotBugsLineMapping() {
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
