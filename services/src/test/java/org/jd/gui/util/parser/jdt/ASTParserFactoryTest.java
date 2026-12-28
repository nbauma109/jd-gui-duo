/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.parser.jdt;

import org.eclipse.jdt.core.compiler.IProblem;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.TypeDeclaration;
import org.jd.gui.api.API;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ASTParserFactoryTest {

    @TempDir
    Path tempDir;

    @Test
    void resolvesJdkBindingsWithoutJna() {
        assertNull(ASTParserFactory.class.getClassLoader().getResource("com/sun/jna/Native.class"),
                "Standalone JDT must not pull in JNA");
        API api = (API) Proxy.newProxyInstance(API.class.getClassLoader(), new Class<?>[] {API.class},
                (proxy, method, args) -> "getPreferences".equals(method.getName()) ? Map.of() : null);
        var parser = ASTParserFactory.getInstanceWithBindings().newASTParser(api,
                "class Probe { int length(String value) { return value.length(); } }".toCharArray(),
                "Probe.java", tempDir.toUri());
        var unit = (CompilationUnit) parser.createAST(null);
        assertFalse(Arrays.stream(unit.getProblems()).anyMatch(IProblem::isError),
                () -> Arrays.toString(unit.getProblems()));
        var type = (TypeDeclaration) unit.types().getFirst();
        var binding = type.getMethods()[0].resolveBinding();
        assertNotNull(binding);
        assertEquals("java.lang.String", binding.getParameterTypes()[0].getQualifiedName());
    }

    @Test
    void getJDKClasspath_normalizesChildDirectorySelectionToJavaHome() throws Exception {
        Path javaHome = Files.createDirectories(tempDir.resolve("jdk-21"));
        Path libDirectory = Files.createDirectories(javaHome.resolve("lib"));
        Path jrtFsJar = Files.writeString(libDirectory.resolve("jrt-fs.jar"), "", StandardCharsets.UTF_8);
        Files.writeString(javaHome.resolve("release"), "JAVA_VERSION=\"21.0.2\"\n", StandardCharsets.UTF_8);

        List<String> classpath = ASTParserFactory.getJDKClasspath(libDirectory.toString());

        assertEquals(List.of(jrtFsJar.toString()), classpath);
    }
}
