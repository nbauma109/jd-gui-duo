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
import org.jd.gui.util.TempFile;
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

    private static final String CLASS_EXTENSION = ".class";

    private SpotBugsAnalyzer() {
    }

    public record Finding(int sourceLine, int rank, String type, String message) {
    }

    public static List<Finding> analyze(Container.Entry entry) throws IOException, InterruptedException {
        byte[] bytes = read(entry);
        URI uri = entry.getContainer().getRoot().getParent().getUri();
        return analyze(bytes, nestedClasses(entry), auxiliaryPath(uri, new ClassReader(bytes).getClassName()));
    }

    private static byte[] read(Container.Entry entry) throws IOException {
        try (InputStream input = entry.getInputStream()) {
            return input.readAllBytes();
        }
    }

    /** The editor shows nested, local and anonymous classes inside their outer class, so they are analyzed too. */
    private static List<byte[]> nestedClasses(Container.Entry entry) throws IOException {
        Container.Entry parent = entry.getParent();
        List<byte[]> classes = new ArrayList<>();
        if (parent != null) {
            String prefix = entry.getPath().substring(0, entry.getPath().length() - CLASS_EXTENSION.length()) + '$';
            for (Container.Entry sibling : parent.getChildren().values()) {
                if (sibling.getPath().startsWith(prefix) && sibling.getPath().endsWith(CLASS_EXTENSION)) {
                    classes.add(read(sibling));
                }
            }
        }
        return classes;
    }

    static Path auxiliaryPath(URI uri, String internalName) {
        if (uri == null || !"file".equals(uri.getScheme()) || uri.getAuthority() != null) {
            return null;
        }
        Path path = Path.of(uri);
        if (Files.isDirectory(path) || Files.isRegularFile(path)
                && (path.toString().endsWith(".jar") || path.toString().endsWith(".zip"))) {
            return path;
        }
        Path classPath = Path.of(internalName + CLASS_EXTENSION);
        if (path.endsWith(classPath)) {
            for (int i = 0; i < classPath.getNameCount(); i++) {
                path = path.getParent();
            }
            return path;
        }
        return null;
    }

    static List<Finding> analyze(byte[] bytes, Path auxiliaryPath) throws IOException, InterruptedException {
        return analyze(bytes, List.of(), auxiliaryPath);
    }

    static List<Finding> analyze(byte[] bytes, List<byte[]> nestedClasses, Path auxiliaryPath)
            throws IOException, InterruptedException {
        String internalName = new ClassReader(bytes).getClassName();
        String className = internalName.replace('/', '.');
        // One top-level class and its nested classes; an enclosing archive is only a dependency lookup path.
        // Using the real class name in a temporary JAR also works for nested/virtual containers.
        // TempFile is in a directory that only its owner can access.
        try (TempFile temporary = new TempFile("spotbugs.jar")) {
            Path jar = temporary.toPath();
            try {
                try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
                    write(out, internalName, bytes);
                    for (byte[] nested : nestedClasses) {
                        write(out, new ClassReader(nested).getClassName(), nested);
                    }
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
                        String found = line.getClassName();
                        if ((className.equals(found) || found.startsWith(className + '$')) && line.getStartLine() > 0) {
                            findings.add(new Finding(line.getStartLine(), bug.getBugRank(), bug.getType(), bug.getMessage()));
                        }
                    }
                    findings.sort(Comparator.comparingInt(Finding::rank));
                    return List.copyOf(findings);
                }
            } finally {
                Files.deleteIfExists(jar);
                Files.deleteIfExists(jar.getParent());
            }
        }
    }

    private static void write(JarOutputStream out, String internalName, byte[] bytes) throws IOException {
        out.putNextEntry(new JarEntry(internalName + CLASS_EXTENSION));
        out.write(bytes);
        out.closeEntry();
    }
}
