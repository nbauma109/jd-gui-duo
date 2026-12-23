package org.jd.gui.util.parser.spotbugs;

import edu.umd.cs.findbugs.BugCollectionBugReporter;
import edu.umd.cs.findbugs.BugInstance;
import edu.umd.cs.findbugs.BugRanker;
import edu.umd.cs.findbugs.DetectorFactoryCollection;
import edu.umd.cs.findbugs.FindBugs2;
import edu.umd.cs.findbugs.Priorities;
import edu.umd.cs.findbugs.Project;
import edu.umd.cs.findbugs.SourceLineAnnotation;
import edu.umd.cs.findbugs.config.UserPreferences;
import org.jd.gui.api.model.Container;
import org.objectweb.asm.ClassReader;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/** Runs SpotBugs on bytecode, never on the potentially inaccurate decompiled source. */
public final class SpotBugsAnalyzer {

    private SpotBugsAnalyzer() {
    }

    public record Finding(int sourceLine, int rank, String type, String message) {
    }

    public static List<Finding> analyze(Container.Entry entry) throws IOException, InterruptedException {
        byte[] bytes;
        try (InputStream input = entry.getInputStream()) {
            bytes = input.readAllBytes();
        }
        URI uri = entry.getContainer().getRoot().getParent().getUri();
        return analyze(bytes, auxiliaryPath(uri, new ClassReader(bytes).getClassName()));
    }

    private static Path auxiliaryPath(URI uri, String internalName) {
        if (uri == null || !"file".equals(uri.getScheme()) || uri.getAuthority() != null) {
            return null;
        }
        Path path = Path.of(uri);
        if (Files.isDirectory(path) || Files.isRegularFile(path)
                && (path.toString().endsWith(".jar") || path.toString().endsWith(".zip"))) {
            return path;
        }
        Path classPath = Path.of(internalName + ".class");
        if (path.endsWith(classPath)) {
            for (int i = 0; i < classPath.getNameCount(); i++) {
                path = path.getParent();
            }
            return path;
        }
        return null;
    }

    static List<Finding> analyze(byte[] bytes, Path auxiliaryPath) throws IOException, InterruptedException {
        String internalName = new ClassReader(bytes).getClassName();
        String className = internalName.replace('/', '.');
        // One application class; an enclosing archive is only a dependency lookup path.
        // Using the real class name in a temporary JAR also works for nested/virtual containers.
        Path jar = Files.createTempFile("jd-gui-spotbugs-", ".jar");
        try {
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
                out.putNextEntry(new JarEntry(internalName + ".class"));
                out.write(bytes);
                out.closeEntry();
            }
            try (Project project = new Project(); FindBugs2 engine = new FindBugs2()) {
                project.addFile(jar.toString());
                if (auxiliaryPath != null) {
                    project.addAuxClasspathEntry(auxiliaryPath.toString());
                }
                BugCollectionBugReporter reporter = new BugCollectionBugReporter(project);
                reporter.setPriorityThreshold(Priorities.LOW_PRIORITY);
                reporter.setRankThreshold(BugRanker.VISIBLE_RANK_MAX);
                engine.setProject(project);
                engine.setDetectorFactoryCollection(DetectorFactoryCollection.instance());
                engine.setBugReporter(reporter);
                engine.setUserPreferences(UserPreferences.createDefaultUserPreferences());
                engine.setRankThreshold(BugRanker.VISIBLE_RANK_MAX);
                engine.finishSettings();
                engine.execute();

                List<Finding> findings = new ArrayList<>();
                for (BugInstance bug : reporter.getBugCollection()) {
                    SourceLineAnnotation line = bug.getPrimarySourceLineAnnotation();
                    if (className.equals(line.getClassName()) && line.getStartLine() > 0) {
                        findings.add(new Finding(line.getStartLine(), bug.getBugRank(), bug.getType(), bug.getMessage()));
                    }
                }
                findings.sort(Comparator.comparingInt(Finding::rank));
                return List.copyOf(findings);
            }
        } finally {
            Files.deleteIfExists(jar);
        }
    }
}
