/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */
package org.jd.gui.view.component.diff;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;


/**
 * Clean-room implementation of Bram Cohen's Patience diff algorithm (used by
 * {@code git diff --patience}). Matches lines that are unique in both inputs
 * first via longest increasing subsequence, then recurses into each gap and
 * falls back to {@link MyersDiffAlgorithm} when no unique anchors exist.
 */
public final class PatienceDiffAlgorithm implements DiffAlgorithm {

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
        Deque<int[]> stack = new ArrayDeque<>();
        stack.push(new int[] {startL, endL, startR, endR});
        while (!stack.isEmpty()) {
            checkCancelled();
            int[] range = stack.pop();
            int lStart = range[0];
            int lEnd = range[1];
            int rStart = range[2];
            int rEnd = range[3];
            int prefix = commonPrefix(left, lStart, lEnd, right, rStart, rEnd);
            lStart += prefix;
            rStart += prefix;
            int suffix = commonSuffix(left, lStart, lEnd, right, rStart, rEnd);
            lEnd -= suffix;
            rEnd -= suffix;

            if (lStart == lEnd && rStart == rEnd) {
                continue;
            }
            if (lStart == lEnd || rStart == rEnd) {
                changes.add(new Difference(lStart, lEnd, rStart, rEnd));
            } else {
                List<int[]> anchors = uniqueLisAnchors(left, lStart, lEnd, right, rStart, rEnd);
                if (anchors.isEmpty()) {
                    appendFallback(left, lStart, lEnd, right, rStart, rEnd, changes);
                } else {
                    pushGaps(stack, anchors, lStart, lEnd, rStart, rEnd);
                }
            }
        }
    }

    private static void pushGaps(Deque<int[]> stack, List<int[]> anchors, int lStart, int lEnd, int rStart, int rEnd) {
        // Push gaps in reverse order so differences are emitted in forward order.
        int[] last = anchors.get(anchors.size() - 1);
        stack.push(new int[] {last[0] + 1, lEnd, last[1] + 1, rEnd});
        for (int i = anchors.size() - 1; i > 0; i--) {
            int[] prevAnchor = anchors.get(i - 1);
            int[] anchor = anchors.get(i);
            stack.push(new int[] {prevAnchor[0] + 1, anchor[0], prevAnchor[1] + 1, anchor[1]});
        }
        int[] first = anchors.get(0);
        stack.push(new int[] {lStart, first[0], rStart, first[1]});
    }

    private static List<int[]> uniqueLisAnchors(List<String> left, int lStart, int lEnd,
            List<String> right, int rStart, int rEnd) {
        Map<String, Integer> leftUnique = uniquePositions(left, lStart, lEnd);
        Map<String, Integer> rightUnique = uniquePositions(right, rStart, rEnd);
        List<int[]> pairs = new ArrayList<>();
        for (int i = lStart; i < lEnd; i++) {
            checkCancelled();
            String line = left.get(i);
            Integer lPos = leftUnique.get(line);
            Integer rPos = rightUnique.get(line);
            if (lPos != null && lPos >= 0 && rPos != null && rPos >= 0) {
                pairs.add(new int[] {i, rPos});
            }
        }
        return longestIncreasingByRight(pairs);
    }

    private static Map<String, Integer> uniquePositions(List<String> lines, int start, int end) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = start; i < end; i++) {
            checkCancelled();
            String line = lines.get(i);
            Integer existing = map.get(line);
            if (existing == null) {
                map.put(line, i);
            } else if (existing >= 0) {
                map.put(line, -1);
            }
        }
        return map;
    }

    private static List<int[]> longestIncreasingByRight(List<int[]> pairs) {
        if (pairs.isEmpty()) {
            return List.of();
        }
        int n = pairs.size();
        int[] tails = new int[n];
        int[] tailIndices = new int[n];
        int[] prev = new int[n];
        int size = 0;

        for (int i = 0; i < n; i++) {
            checkCancelled();
            int val = pairs.get(i)[1];
            int pos = lowerBound(tails, size, val);
            tails[pos] = val;
            tailIndices[pos] = i;
            prev[i] = pos > 0 ? tailIndices[pos - 1] : -1;
            if (pos == size) {
                size++;
            }
        }
        List<int[]> result = new ArrayList<>(size);
        for (int idx = tailIndices[size - 1]; idx >= 0; idx = prev[idx]) {
            result.add(pairs.get(idx));
        }
        Collections.reverse(result);
        return result;
    }

    private static int lowerBound(int[] arr, int size, int target) {
        int lo = 0;
        int hi = size;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (arr[mid] < target) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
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
}
