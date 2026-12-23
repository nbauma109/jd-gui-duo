/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */
package org.jd.gui.view.component.diff;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;


/**
 * Clean-room implementation of the Hunt–Szymanski (1977) longest common
 * subsequence diff algorithm (the textbook basis for classic Unix {@code diff}
 * and NetBeans' {@code BuiltInDiffProvider}).
 */
public final class HuntSzymanskiDiffAlgorithm implements DiffAlgorithm {

    // The match graph can be quadratic for repeated lines; use Myers instead.
    private static final long MAX_MATCH_PAIRS = 1_000_000;

    @Override
    public List<Difference> compare(List<String> left, List<String> right) {
        checkCancelled();
        int prefix = commonPrefix(left, right);
        int leftEnd = left.size();
        int rightEnd = right.size();
        while (leftEnd > prefix && rightEnd > prefix
                && left.get(leftEnd - 1).equals(right.get(rightEnd - 1))) {
            checkCancelled();
            leftEnd--;
            rightEnd--;
        }
        if (prefix == leftEnd && prefix == rightEnd) {
            return List.of();
        }
        if (prefix == leftEnd || prefix == rightEnd) {
            return List.of(new Difference(prefix, leftEnd, prefix, rightEnd));
        }
        Map<String, List<Integer>> positions = indexDescending(right, prefix, rightEnd);
        if (exceedsMatchBudget(left, prefix, leftEnd, positions)) {
            return new MyersDiffAlgorithm().compare(left, right);
        }
        List<int[]> matches = computeLcs(left, prefix, leftEnd, rightEnd, positions);
        return buildDifferences(matches, prefix, leftEnd, rightEnd);
    }

    private static int commonPrefix(List<String> left, List<String> right) {
        int limit = Math.min(left.size(), right.size());
        int i = 0;
        while (i < limit && left.get(i).equals(right.get(i))) {
            checkCancelled();
            i++;
        }
        return i;
    }

    private static boolean exceedsMatchBudget(List<String> left, int start, int leftEnd,
            Map<String, List<Integer>> positions) {
        long pairs = 0;
        for (int i = start; i < leftEnd; i++) {
            checkCancelled();
            List<Integer> rhs = positions.get(left.get(i));
            if (rhs != null) {
                pairs += rhs.size();
                if (pairs > MAX_MATCH_PAIRS) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<int[]> computeLcs(List<String> left, int start, int leftEnd, int rightEnd,
            Map<String, List<Integer>> positions) {
        int n = leftEnd - start;
        int m = rightEnd - start;
        int[] thresholds = new int[Math.min(n, m) + 1];
        Arrays.fill(thresholds, Integer.MAX_VALUE);
        thresholds[0] = -1;
        Link[] links = new Link[thresholds.length];
        int length = 0;

        for (int i = start; i < leftEnd; i++) {
            checkCancelled();
            List<Integer> rhs = positions.get(left.get(i));
            if (rhs != null) {
                length = updateThresholds(thresholds, links, length, i, rhs);
            }
        }
        return unwind(links[length]);
    }

    private static Map<String, List<Integer>> indexDescending(List<String> right, int start, int end) {
        Map<String, List<Integer>> positions = new HashMap<>();
        // Store occurrences in descending order so each left line updates
        // thresholds without interfering with itself.
        for (int j = end - 1; j >= start; j--) {
            checkCancelled();
            positions.computeIfAbsent(right.get(j), _ -> new ArrayList<>()).add(j);
        }
        return positions;
    }

    private static int updateThresholds(int[] thresholds, Link[] links, int length,
            int leftIndex, List<Integer> rhs) {
        int current = length;
        for (int rightIndex : rhs) {
            checkCancelled();
            int k = lowerBound(thresholds, current, rightIndex);
            if (rightIndex < thresholds[k]) {
                thresholds[k] = rightIndex;
                links[k] = new Link(leftIndex, rightIndex, links[k - 1]);
                if (k > current) {
                    current = k;
                }
            }
        }
        return current;
    }

    private static int lowerBound(int[] thresholds, int high, int target) {
        int low = 1;
        int hi = high + 1;
        while (low < hi) {
            int mid = (low + hi) >>> 1;
            if (thresholds[mid] < target) {
                low = mid + 1;
            } else {
                hi = mid;
            }
        }
        return low;
    }

    private static List<int[]> unwind(Link tail) {
        List<int[]> matches = new ArrayList<>();
        for (Link node = tail; node != null; node = node.prev) {
            matches.add(new int[] {node.leftIndex, node.rightIndex});
        }
        Collections.reverse(matches);
        return matches;
    }

    private static List<Difference> buildDifferences(List<int[]> matches,
            int start, int leftEnd, int rightEnd) {
        List<Difference> result = new ArrayList<>();
        int nextLeft = start;
        int nextRight = start;
        for (int[] match : matches) {
            if (nextLeft < match[0] || nextRight < match[1]) {
                result.add(new Difference(nextLeft, match[0], nextRight, match[1]));
            }
            nextLeft = match[0] + 1;
            nextRight = match[1] + 1;
        }
        if (nextLeft < leftEnd || nextRight < rightEnd) {
            result.add(new Difference(nextLeft, leftEnd, nextRight, rightEnd));
        }
        return List.copyOf(result);
    }

    private static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException();
        }
    }

    private record Link(int leftIndex, int rightIndex, Link prev) {}
}
