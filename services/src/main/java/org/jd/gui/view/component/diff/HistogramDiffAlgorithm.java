/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */
package org.jd.gui.view.component.diff;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;


/**
 * Clean-room implementation of the Histogram diff algorithm (used by
 * {@code git diff --histogram}). Anchors on the longest matching region
 * containing a lowest-occurrence line from the left range, then recurses on
 * both sides and falls back to {@link MyersDiffAlgorithm} when all common lines
 * exceed the occurrence cap.
 */
public final class HistogramDiffAlgorithm implements DiffAlgorithm {

    private static final int MAX_CHAIN_LENGTH = 64;
    private static final MyersDiffAlgorithm FALLBACK = new MyersDiffAlgorithm();

    @Override
    public List<Difference> compare(List<String> left, List<String> right) {
        checkCancelled();
        List<Difference> changes = new ArrayList<>();
        diffRange(left, 0, left.size(), right, 0, right.size(), changes);
        return List.copyOf(changes);
    }

    private static void diffRange(List<String> left, int startL, int endL,
            List<String> right, int startR, int endR, List<Difference> changes) {
        Deque<Region> stack = new ArrayDeque<>();
        stack.push(new Region(startL, endL, startR, endR));
        long maxWork = 4L * ((long) (endL - startL) + (endR - startR)) + 64L;
        long work = 0;
        while (!stack.isEmpty()) {
            checkCancelled();
            Region range = stack.pop();
            int prefix = commonPrefix(left, range.lStart, range.lEnd, right, range.rStart, range.rEnd);
            int lStart = range.lStart + prefix;
            int rStart = range.rStart + prefix;
            int suffix = commonSuffix(left, lStart, range.lEnd, right, rStart, range.rEnd);
            int lEnd = range.lEnd - suffix;
            int rEnd = range.rEnd - suffix;

            if (lStart == lEnd && rStart == rEnd) {
                continue;
            }
            if (lStart == lEnd || rStart == rEnd) {
                changes.add(new Difference(lStart, lEnd, rStart, rEnd));
                continue;
            }
            work += (long) (lEnd - lStart) + (rEnd - rStart);
            if (work > maxWork) {
                appendFallback(left, lStart, lEnd, right, rStart, rEnd, changes);
                continue;
            }
            Region best = findBestRegion(left, lStart, lEnd, right, rStart, rEnd);
            if (best == null) {
                appendFallback(left, lStart, lEnd, right, rStart, rEnd, changes);
                continue;
            }
            stack.push(new Region(best.lEnd, lEnd, best.rEnd, rEnd));
            stack.push(new Region(lStart, best.lStart, rStart, best.rStart));
        }
    }

    private static Region findBestRegion(List<String> left, int lStart, int lEnd,
            List<String> right, int rStart, int rEnd) {
        Map<String, List<Integer>> index = buildIndex(right, rStart, rEnd);
        Region bounds = new Region(lStart, lEnd, rStart, rEnd);
        Region best = null;
        int bestOccurrence = MAX_CHAIN_LENGTH + 1;

        int i = lStart;
        while (i < lEnd) {
            checkCancelled();
            List<Integer> occurrences = index.get(left.get(i));
            if (occurrences == null || occurrences.size() > MAX_CHAIN_LENGTH) {
                i++;
                continue;
            }
            int nextI = i + 1;
            for (int rPos : occurrences) {
                Region candidate = expandRegion(left, right, bounds, i, rPos);
                if (isBetter(candidate, occurrences.size(), best, bestOccurrence)) {
                    best = candidate;
                    bestOccurrence = occurrences.size();
                }
                if (candidate.lEnd > nextI) {
                    nextI = candidate.lEnd;
                }
            }
            i = nextI;
        }
        return best;
    }

    private static boolean isBetter(Region candidate, int occ, Region best, int bestOcc) {
        if (best == null) {
            return true;
        }
        int candLen = candidate.lEnd - candidate.lStart;
        int bestLen = best.lEnd - best.lStart;
        return candLen > bestLen || (candLen == bestLen && occ < bestOcc);
    }

    private static Region expandRegion(List<String> left, List<String> right,
            Region bounds, int lIdx, int rIdx) {
        int a = lIdx;
        int b = rIdx;
        while (a > bounds.lStart && b > bounds.rStart && left.get(a - 1).equals(right.get(b - 1))) {
            checkCancelled();
            a--;
            b--;
        }
        int c = lIdx + 1;
        int d = rIdx + 1;
        while (c < bounds.lEnd && d < bounds.rEnd && left.get(c).equals(right.get(d))) {
            checkCancelled();
            c++;
            d++;
        }
        return new Region(a, c, b, d);
    }

    private static Map<String, List<Integer>> buildIndex(List<String> lines, int start, int end) {
        Map<String, List<Integer>> map = new HashMap<>();
        for (int i = start; i < end; i++) {
            checkCancelled();
            List<Integer> list = map.computeIfAbsent(lines.get(i), _ -> new ArrayList<>());
            if (list.size() <= MAX_CHAIN_LENGTH) {
                list.add(i);
            }
        }
        return map;
    }

    private static void appendFallback(List<String> left, int lStart, int lEnd,
            List<String> right, int rStart, int rEnd, List<Difference> changes) {
        List<Difference> inner = FALLBACK.compare(left.subList(lStart, lEnd), right.subList(rStart, rEnd));
        for (Difference d : inner) {
            changes.add(new Difference(
                d.getLeftStart() + lStart, d.getLeftEnd() + lStart,
                d.getRightStart() + rStart, d.getRightEnd() + rStart));
        }
    }

    private static int commonPrefix(List<String> left, int lStart, int lEnd,
            List<String> right, int rStart, int rEnd) {
        int limit = Math.min(lEnd - lStart, rEnd - rStart);
        int i = 0;
        while (i < limit && left.get(lStart + i).equals(right.get(rStart + i))) {
            checkCancelled();
            i++;
        }
        return i;
    }

    private static int commonSuffix(List<String> left, int lStart, int lEnd,
            List<String> right, int rStart, int rEnd) {
        int limit = Math.min(lEnd - lStart, rEnd - rStart);
        int i = 0;
        while (i < limit && left.get(lEnd - 1 - i).equals(right.get(rEnd - 1 - i))) {
            checkCancelled();
            i++;
        }
        return i;
    }

    private static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException();
        }
    }

    private record Region(int lStart, int lEnd, int rStart, int rEnd) {}
}
