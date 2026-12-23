/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */
package org.jd.gui.view.component.diff;

import java.util.ArrayList;
import java.util.AbstractList;
import java.util.List;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


class DiffAlgorithmsTest {

    private static List<String> apply(List<String> left, List<String> right, List<Difference> diffs) {
        List<String> out = new ArrayList<>();
        int l = 0;
        int r = 0;
        for (Difference d : diffs) {
            assertTrue(d.getLeftStart() >= l && d.getRightStart() >= r);
            assertEquals(d.getLeftStart() - l, d.getRightStart() - r);
            out.addAll(left.subList(l, d.getLeftStart()));
            out.addAll(right.subList(d.getRightStart(), d.getRightEnd()));
            l = d.getLeftEnd();
            r = d.getRightEnd();
        }
        assertEquals(left.size() - l, right.size() - r);
        out.addAll(left.subList(l, left.size()));
        return out;
    }

    @ParameterizedTest
    @EnumSource(DiffAlgorithmType.class)
    void reconstructsTargetAcrossRepresentativeCases(DiffAlgorithmType type) {
        DiffAlgorithm alg = type.create();

        assertTrue(alg.compare(List.of(), List.of()).isEmpty());
        assertTrue(alg.compare(List.of("a", "b"), List.of("a", "b")).isEmpty());

        List<List<String>> pairs = List.of(
            List.of(), List.of("x", "y"),
            List.of("x", "y"), List.of(),
            List.of("a", "b", "c"), List.of("a", "X", "c"),
            List.of("if (a) {", "    x();", "} else {", "    y();", "}"),
            List.of("if (a)", "{", "    x();", "}", "else", "{", "    y();", "}"),
            List.of("{", "a", "}", "{", "b", "}", "c"),
            List.of("{", "b", "}", "{", "a", "}", "c"),
            List.of("x", "x", "x", "a", "x", "x"),
            List.of("x", "a", "x", "x", "x", "x")
        );
        for (int i = 0; i < pairs.size(); i += 2) {
            List<String> left = pairs.get(i);
            List<String> right = pairs.get(i + 1);
            List<Difference> diffs = alg.compare(left, right);
            assertEquals(right, apply(left, right, diffs), type + " failed on pair " + (i / 2));
        }
    }

    @ParameterizedTest
    @EnumSource(DiffAlgorithmType.class)
    void respectsCancellation(DiffAlgorithmType type) {
        DiffAlgorithm alg = type.create();
        List<String> single = List.of("a");
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> alg.compare(single, single));
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void huntSzymanskiHonorsCancellationDuringSuffixTrimming() {
        List<String> left = new AbstractList<>() {
            @Override
            public String get(int index) {
                if (index == 3) {
                    Thread.currentThread().interrupt();
                } else if (index == 2) {
                    throw new AssertionError("Continued scanning the suffix after cancellation");
                }
                return index == 0 ? "old" : "same";
            }

            @Override
            public int size() {
                return 4;
            }
        };
        DiffAlgorithm algorithm = new HuntSzymanskiDiffAlgorithm();
        List<String> right = List.of("new", "same", "same", "same");
        try {
            assertThrows(CancellationException.class, () -> algorithm.compare(left, right));
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void huntSzymanskiHandlesDenseRepeatedMatches() {
        List<String> left = java.util.Collections.nCopies(10_000, List.of("a", "b"))
                .stream().flatMap(List::stream).toList();
        List<String> right = java.util.Collections.nCopies(10_000, List.of("b", "a"))
                .stream().flatMap(List::stream).toList();
        List<Difference> changes = org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(
                java.time.Duration.ofSeconds(5), () -> new HuntSzymanskiDiffAlgorithm().compare(left, right));
        assertEquals(right, apply(left, right, changes));
    }

    @Test
    void fromPreferenceDefaultsToMyers() {
        assertSame(DiffAlgorithmType.MYERS, DiffAlgorithmType.fromPreference(null));
        assertSame(DiffAlgorithmType.MYERS, DiffAlgorithmType.fromPreference(""));
        assertSame(DiffAlgorithmType.MYERS, DiffAlgorithmType.fromPreference("unknown"));
        assertSame(DiffAlgorithmType.HUNT_SZYMANSKI, DiffAlgorithmType.fromPreference("HUNT_SZYMANSKI"));
        assertSame(DiffAlgorithmType.PATIENCE, DiffAlgorithmType.fromPreference("patience"));
        assertSame(DiffAlgorithmType.HISTOGRAM, DiffAlgorithmType.fromPreference("Histogram"));
    }
}
