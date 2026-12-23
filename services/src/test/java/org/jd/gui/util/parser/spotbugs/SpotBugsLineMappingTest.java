/*
 * © 2008-2019 Emmanuel Dupuy
 * © 2022-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.parser.spotbugs;

import com.heliosdecompiler.transformerapi.common.Loader;
import jd.core.preferences.Preferences;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rsyntaxtextarea.parser.ParserNotice;
import org.jd.gui.util.decompiler.DisplayDecompilation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.tools.ToolProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SpotBugsLineMappingTest {
    private static final String NAME = "demo/Buggy";
    private static final String SOURCE = """
            package demo;

            public class Buggy {




                public static boolean broken(String password) {
                    return password.equals(password);
                }





                public static int badHash(String value) {
                    return Math.abs(value.hashCode()) % 3;
                }
            }
            """;
    @TempDir
    static Path directory;
    private static byte[] bytes;
    private static List<SpotBugsAnalyzer.Finding> findings;

    @BeforeAll
    static void compile() throws Exception {
        Path file = directory.resolve("Buggy.java");
        Files.writeString(file, SOURCE);
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "--release", "8", "-g", "-d", directory.toString(), file.toString()));
        bytes = Files.readAllBytes(directory.resolve(NAME + ".class"));
        findings = SpotBugsAnalyzer.analyze(bytes, null).stream()
                .filter(f -> f.type().equals("SA_LOCAL_SELF_COMPARISON") || f.type().equals("RV_ABSOLUTE_VALUE_OF_HASHCODE"))
                .toList();
        assertTrue(findings.stream().anyMatch(f -> f.sourceLine() == 9), findings.toString());
        assertTrue(findings.stream().anyMatch(f -> f.sourceLine() == 17), findings.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ENGINE_JD_CORE_V0", "ENGINE_JD_CORE_V1", "ENGINE_CFR", "ENGINE_PROCYON",
            "ENGINE_FERNFLOWER", "ENGINE_VINEFLOWER", "ENGINE_JADX"})
    void realFindingsNavigateToTheCorrectStatementWithAndWithoutRealignment(String field) throws Exception {
        String engine = (String) com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.class.getField(field).get(null);
        for (boolean aligned : List.of(false, true)) {
            Map<String, String> preferences = Map.of(
                    Preferences.REALIGN_LINE_NUMBERS, Boolean.toString(aligned),
                    "StretchLines", Boolean.toString(aligned));
            Loader loader = new Loader(SpotBugsLineMappingTest::isClass, n -> isClass(n) ? bytes : null);
            var result = DisplayDecompilation.decompileForDisplay(loader, NAME, preferences, engine, aligned);
            Map<Integer, Integer> mapping = DisplayDecompilation.isParserRealignmentRequired(engine, aligned)
                    ? SpotBugsLineMapping.realignedLines(result.getDecompiledOutput())
                    : result.getLineNumbers();
            RSyntaxDocument document = new RSyntaxDocument(SyntaxConstants.SYNTAX_STYLE_JAVA);
            document.insertString(0, result.getDecompiledOutput(), null);
            SpotBugsParser parser = new SpotBugsParser(() -> mapping);
            parser.setFindings(findings);
            List<ParserNotice> notices = parser.parse(document, SyntaxConstants.SYNTAX_STYLE_JAVA).getNotices();
            String context = field + " realigned=" + aligned + " " + mapping;
            assertEquals(findings.size(), notices.size(), context);
            for (ParserNotice notice : notices) {
                var finding = ((SpotBugsParser.Notice) notice).finding();
                var row = document.getDefaultRootElement().getElement(notice.getLine() - 1);
                assertEquals(row.getStartOffset(), notice.getOffset(), context);
                String actual = document.getText(row.getStartOffset(), row.getEndOffset() - row.getStartOffset());
                assertTrue(actual.contains(finding.sourceLine() == 9 ? ".equals(" : ".hashCode()"), context + ": " + actual);
            }
        }
    }

    private static boolean isClass(String name) {
        return NAME.equals(name) || (NAME + ".class").equals(name);
    }
}
