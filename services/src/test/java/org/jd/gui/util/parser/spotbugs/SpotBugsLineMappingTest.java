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
import org.junit.jupiter.api.Test;
import jd.core.DecompilationResult;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.tools.ToolProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.HashMap;
import org.jd.gui.util.decompiler.GuiPreferences;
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
            Map<String, String> preferences = new HashMap<>(Map.of(
                    Preferences.REALIGN_LINE_NUMBERS, Boolean.toString(aligned),
                    "StretchLines", Boolean.toString(aligned),
                    GuiPreferences.SHOW_SPOTBUGS, "true"));
            SpotBugsPreferences.synchronize(preferences);
            Loader loader = new Loader(SpotBugsLineMappingTest::isClass, n -> isClass(n) ? bytes : null);
            var result = DisplayDecompilation.decompileForDisplay(loader, NAME, preferences, engine, aligned);
            Map<Integer, Integer> mapping = DisplayDecompilation.isParserRealignmentRequired(engine, aligned)
                    ? SpotBugsLineMapping.realignedLines(result.getDecompiledOutput())
                    : SpotBugsLineMapping.recordedLines(result);
            RSyntaxDocument document = new RSyntaxDocument(SyntaxConstants.SYNTAX_STYLE_JAVA);
            // RSyntaxTextArea's tokenizer rejects the carriage returns that some engines emit on Windows.
            document.insertString(0, result.getDecompiledOutput().replace("\r\n", "\n"), null);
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

    @Test
    void findingsOfNestedClassesAreReported() throws Exception {
        Path file = directory.resolve("Outer.java");
        Files.writeString(file, """
                public class Outer {
                    static class Inner {
                        static int badHash(String value) {
                            return Math.abs(value.hashCode()) % 3;
                        }
                    }
                }
                """);
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "--release", "8", "-g", "-d", directory.toString(), file.toString()));

        List<SpotBugsAnalyzer.Finding> nested = SpotBugsAnalyzer.analyze(Files.readAllBytes(directory.resolve("Outer.class")),
                List.of(Files.readAllBytes(directory.resolve("Outer$Inner.class"))), null);

        assertTrue(nested.stream().anyMatch(f -> f.type().equals("RV_ABSOLUTE_VALUE_OF_HASHCODE") && f.sourceLine() == 4),
                nested.toString());
    }

    @Test
    void theClassPathOfAClassIsItsArchiveOrItsRootDirectory() throws Exception {
        Path archive = Files.createFile(directory.resolve("classpath.jar"));
        Path exploded = directory.resolve("demo/Buggy.class");

        assertEquals(directory, SpotBugsAnalyzer.auxiliaryPath(directory.toUri(), "demo/Buggy"));
        assertEquals(archive, SpotBugsAnalyzer.auxiliaryPath(archive.toUri(), "demo/Buggy"));
        assertEquals(directory, SpotBugsAnalyzer.auxiliaryPath(exploded.toUri(), "demo/Buggy"));
        assertNull(SpotBugsAnalyzer.auxiliaryPath(directory.resolve("Other.class").toUri(), "demo/Buggy"));
        assertNull(SpotBugsAnalyzer.auxiliaryPath(java.net.URI.create("http://host/a.jar"), "demo/Buggy"));
        assertNull(SpotBugsAnalyzer.auxiliaryPath(null, "demo/Buggy"));
    }

    @Test
    void rejectsSyntheticIdentityMapsButKeepsExplicitAlignedRows() {
        DecompilationResult result = new DecompilationResult();
        result.setDecompiledOutput("class Buggy {\n    void run() {}\n}\n");
        for (int line = 1; line <= 4; line++) {
            result.putLineNumber(line, line);
        }
        assertTrue(SpotBugsLineMapping.recordedLines(result).isEmpty());

        DecompilationResult sparse = new DecompilationResult();
        sparse.setDecompiledOutput(result.getDecompiledOutput());
        sparse.putLineNumber(2, 2);
        assertEquals(Map.of(2, 2), SpotBugsLineMapping.recordedLines(sparse));
    }

    @Test
    void cfrDoesNotInventLocationsForStrippedBytecode() throws Exception {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        new org.objectweb.asm.ClassReader(bytes).accept(writer, org.objectweb.asm.ClassReader.SKIP_DEBUG);
        byte[] stripped = writer.toByteArray();
        String engine = com.heliosdecompiler.transformerapi.StandardTransformers.Decompilers.ENGINE_CFR;
        Loader loader = new Loader(SpotBugsLineMappingTest::isClass, n -> isClass(n) ? stripped : null);
        Map<String, String> preferences = new HashMap<>(Map.of(GuiPreferences.SHOW_SPOTBUGS, "true"));
        SpotBugsPreferences.synchronize(preferences);
        preferences.put(GuiPreferences.PATCH_METHODS, "false");
        var unpatched = DisplayDecompilation.decompileForDisplay(loader, NAME, preferences, engine, false);
        preferences.remove(GuiPreferences.PATCH_METHODS);
        var result = DisplayDecompilation.decompileForDisplay(loader, NAME, preferences, engine, false);
        // nothing to patch here, whether "Method Patching" is on or off
        assertEquals(unpatched.getDecompiledOutput(), result.getDecompiledOutput());
        assertTrue(SpotBugsLineMapping.recordedLines(result).isEmpty());
    }

    private static boolean isClass(String name) {
        return NAME.equals(name) || (NAME + ".class").equals(name);
    }
}
