/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.stream.IntStream;


/**
 * Computes a shortest insertion/deletion script with Myers' bidirectional
 * search. Uses linear space, including the mapping back to original lines.
 */
public final class MyersDiffAlgorithm implements DiffAlgorithm {

	@Override
	public List<Difference> compare(List<String> left, List<String> right) {
		checkCancelled();
		return new Search(List.copyOf(left), List.copyOf(right)).run();
	}


	private static void checkCancelled() {
		if (Thread.currentThread().isInterrupted()) {
			throw new CancellationException();
		}
	}


	private static final class Search {

		private final List<String> left;
		private final List<String> right;
		private final int[] a;
		private final int[] b;
		private final int[] forward;
		private final int[] backward;
		private final List<Difference> changes = new ArrayList<>();
		private int nextLeft;
		private int nextRight;


		Search(List<String> left, List<String> right) {
			this.left = left;
			this.right = right;
			a = candidates(left, right);
			b = candidates(right, left);
			forward = new int[a.length + b.length + 4];
			backward = new int[forward.length];
		}


		List<Difference> run() {
			match(0, a.length, 0, b.length);
			accept(left.size(), right.size());
			return List.copyOf(changes);
		}


		// Emit gaps between consecutive matches, including filtered lines.
		private void accept(int x, int y) {
			if (nextLeft < x || nextRight < y) {
				changes.add(new Difference(nextLeft, x, nextRight, y));
			}
			nextLeft = x + 1;
			nextRight = y + 1;
		}


		// Omit lines that cannot match anywhere, especially for unrelated files.
		private static int[] candidates(List<String> lines, List<String> other) {
			Set<String> possible = new HashSet<>();
			for (String line : other) {
				checkCancelled();
				possible.add(line);
			}
			return IntStream.range(0, lines.size()).filter(i -> {
				checkCancelled();
				return possible.contains(lines.get(i));
			}).toArray();
		}


		private boolean matches(int x, int y) {
			checkCancelled();
			return left.get(a[x]).equals(right.get(b[y]));
		}


		private void match(int x, int endX, int y, int endY) {
			while (x < endX && y < endY && matches(x, y)) {
				accept(a[x++], b[y++]);
			}
			int suffix = 0;
			while (x < endX && y < endY && matches(endX - 1, endY - 1)) {
				endX--;
				endY--;
				suffix++;
			}
			if (x < endX && y < endY) {
				int[] middle = bisect(x, endX, y, endY);
				match(x, middle[0], y, middle[1]);
				match(middle[0], endX, middle[1], endY);
			}
			for (int i = 0; i < suffix; i++) {
				checkCancelled();
				accept(a[endX + i], b[endY + i]);
			}
		}


		private record Span(int x, int endX, int y, int endY, int width, int height, int offset) {}


		// Search from both corners. Each frontier stores the furthest x
		// distance reached along diagonal k = x - y from its own corner.
		private int[] bisect(int x, int endX, int y, int endY) {
			int width = endX - x;
			int height = endY - y;
			int limit = (width + height + 1) / 2;
			int offset = limit + 1;
			Span span = new Span(x, endX, y, endY, width, height, offset);
			Arrays.fill(forward, 0, 2 * offset + 1, -1);
			Arrays.fill(backward, 0, 2 * offset + 1, -1);
			forward[offset + 1] = 0;
			backward[offset + 1] = 0;
			for (int d = 0; d <= limit; d++) {
				checkCancelled();
				int[] meeting = bisectPass(span, d, false);
				if (meeting.length > 0) {
					return meeting;
				}
				meeting = bisectPass(span, d, true);
				if (meeting.length > 0) {
					return meeting;
				}
			}
			throw new AssertionError("Search frontiers failed to meet");
		}


		private int[] bisectPass(Span span, int d, boolean reverse) {
			int[] current = reverse ? backward : forward;
			int[] other = reverse ? forward : backward;
			// At most width deletions and height insertions are possible.
			int first = Math.max(-d, d - 2 * span.height());
			int last = Math.min(d, 2 * span.width() - d);
			int expectedParity = reverse ? 0 : 1;
			int depth = reverse ? d : d - 1;
			for (int k = first; k <= last; k += 2) {
				int i = span.offset() + k;
				int u = pickStart(current, i, k, d);
				int v = u - k;
				while (u < span.width() && v < span.height() && matchesDirection(span, u, v, reverse)) {
					u++;
					v++;
				}
				current[i] = u;
				// Odd length scripts meet on the forward pass, even on the return.
				if (frontiersMeet(span, k, u, other, expectedParity, depth)) {
					return reverse ? new int[] {span.endX() - u, span.endY() - v} : new int[] {span.x() + u, span.y() + v};
				}
			}
			return new int[0];
		}


		private static int pickStart(int[] current, int i, int k, int d) {
			if (k == -d || (k != d && current[i - 1] < current[i + 1])) {
				return current[i + 1];
			}
			return current[i - 1] + 1;
		}


		private boolean matchesDirection(Span span, int u, int v, boolean reverse) {
			return reverse ? matches(span.endX() - u - 1, span.endY() - v - 1) : matches(span.x() + u, span.y() + v);
		}


		private static boolean frontiersMeet(Span span, int k, int u,
				int[] other, int expectedParity, int depth) {
			int opposite = span.width() - span.height() - k;
			return (span.width() + span.height()) % 2 == expectedParity
					&& Math.abs(opposite) <= depth
					&& depth + opposite <= 2 * span.width()
					&& depth - opposite <= 2 * span.height()
					&& u + other[span.offset() + opposite] >= span.width();
		}
	}

}
