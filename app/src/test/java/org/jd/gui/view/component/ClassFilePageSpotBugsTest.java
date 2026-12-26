/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component;

import org.fife.ui.rsyntaxtextarea.parser.ParserNotice;
import org.jd.gui.api.model.Container;
import org.jd.gui.util.decompiler.GuiPreferences;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import static org.assertj.core.api.Assertions.assertThat;

/** The SpotBugs warnings of the page of a class file, analyzed in the background while the page is displayed. */
class ClassFilePageSpotBugsTest {

    @TempDir
    static Path directory;

    private static Map<String, byte[]> classes;

    @BeforeAll
    static void compile() throws IOException {
        classes = CompiledEntries.compile(directory, Map.of("demo/Outer.java", """
                package demo;

                public class Outer {
                    static class Inner {
                        static int badHash(String value) {
                            return Math.abs(value.hashCode()) % 3;
                        }
                    }
                }
                """));
    }

    private static Map<String, String> preferences(boolean spotBugs) {
        Map<String, String> preferences = CompiledEntries.preferences();
        preferences.put(GuiPreferences.SHOW_SPOTBUGS, Boolean.toString(spotBugs));
        return preferences;
    }

    private static Container.Entry entry() {
        return CompiledEntries.archive(classes, "demo/Outer.class");
    }

    private static ClassFilePage page(Container.Entry entry) {
        return new ClassFilePage(CompiledEntries.api(preferences(true)), entry);
    }

    /** The messages of the SpotBugs warnings of the page; only for the event dispatch thread. */
    private static List<String> messages(ClassFilePage page) {
        return page.textArea.getParserNotices().stream()
                .map(ParserNotice::getMessage).filter(message -> message.startsWith("SpotBugs")).toList();
    }

    private static List<String> warnings(ClassFilePage page) throws Exception {
        AtomicReference<List<String>> warnings = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> warnings.set(messages(page)));
        return warnings.get();
    }

    /** A window that is never shown still makes its content displayable, with a graphics to draw on. */
    private static void display(ClassFilePage page) {
        JFrame frame = new JFrame();
        frame.add(page);
        frame.pack();
    }

    private static void close(ClassFilePage page) {
        java.awt.Window frame = SwingUtilities.getWindowAncestor(page);
        frame.dispose(); // removes the page from the screen, which cancels its analysis
    }

    /** Checks the condition on the event dispatch thread until it holds. */
    private static void waitUntil(BooleanSupplier condition) throws Exception {
        CompletableFuture<Void> met = new CompletableFuture<>();
        Timer timer = new Timer(50, e -> {
            if (condition.getAsBoolean()) {
                met.complete(null);
            }
        });
        timer.start();
        try {
            met.get(60, TimeUnit.SECONDS);
        } finally {
            timer.stop();
        }
    }

    @Test
    void theWarningsOfNestedClassesFollowThePreference() throws Exception {
        ClassFilePage page = page(entry());
        SwingUtilities.invokeAndWait(() -> display(page));

        waitUntil(() -> !messages(page).isEmpty());
        assertThat(warnings(page)).anyMatch(message -> message.contains("RV_ABSOLUTE_VALUE_OF_HASHCODE"));

        SwingUtilities.invokeAndWait(() -> page.preferencesChanged(preferences(false)));
        waitUntil(() -> messages(page).isEmpty());

        SwingUtilities.invokeAndWait(() -> page.preferencesChanged(preferences(true)));
        waitUntil(() -> !messages(page).isEmpty());
        SwingUtilities.invokeAndWait(() -> close(page));
    }

    @Test
    void aFailedAnalysisShowsNoWarningAndRemovingThePageCancelsOne() throws Exception {
        Container.Entry broken = entry();
        ClassFilePage failing = page(broken);
        CompiledEntries.detachRoot(broken);
        ClassFilePage cancelled = page(entry());
        SwingUtilities.invokeAndWait(() -> {
            display(failing);
            display(cancelled);
            close(cancelled);
        });
        // the analyses share one thread: this one ends after the two others
        ClassFilePage last = page(entry());
        SwingUtilities.invokeAndWait(() -> display(last));
        waitUntil(() -> !messages(last).isEmpty());

        assertThat(warnings(failing)).isEmpty();
        assertThat(warnings(cancelled)).isEmpty();
        SwingUtilities.invokeAndWait(() -> {
            failing.preferencesChanged(preferences(true));
            close(failing);
            close(last);
        });
    }
}
