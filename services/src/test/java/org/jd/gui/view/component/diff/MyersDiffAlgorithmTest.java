/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;


/**
 * Tests reconstruction and optimality independently of tie breaking.
 */
class MyersDiffAlgorithmTest {

	private final DiffAlgorithm algorithm = new MyersDiffAlgorithm();


	@Test
	void matchesDynamicProgrammingOracle() {
		Random random = new Random(7331);
		for (int i = 0; i < 5000; i++) {
			int alphabet = 1 + random.nextInt(16);
			List<String> a = lines(random, alphabet);
			List<String> b = lines(random, alphabet);
			assertEquals(distance(a, b), checkScript(a, b));
		}
	}


	private int checkScript(List<String> a, List<String> b) {
		int x = 0;
		int y = 0;
		int edits = 0;
		for (Difference d : algorithm.compare(a, b)) {
			assertEquals(a.subList(x, d.getLeftStart()), b.subList(y, d.getRightStart()));
			x = d.getLeftEnd();
			y = d.getRightEnd();
			edits += x - d.getLeftStart() + y - d.getRightStart();
		}
		assertEquals(a.subList(x, a.size()), b.subList(y, b.size()));
		return edits;
	}


	private static List<String> lines(Random random, int alphabet) {
		List<String> result = new ArrayList<>();
		int count = random.nextInt(45);
		for (int i = 0; i < count; i++) {
			result.add("line " + random.nextInt(alphabet));
		}
		return result;
	}


	private static int distance(List<String> a, List<String> b) {
		int[][] costs = new int[a.size() + 1][b.size() + 1];
		for (int i = 0; i <= a.size(); i++) {
			for (int j = 0; j <= b.size(); j++) {
				if (i == 0 || j == 0) {
					costs[i][j] = i + j;
				}
				else if (a.get(i - 1).equals(b.get(j - 1))) {
					costs[i][j] = costs[i - 1][j - 1];
				}
				else {
					costs[i][j] = 1 + Math.min(costs[i - 1][j], costs[i][j - 1]);
				}
			}
		}
		return costs[a.size()][b.size()];
	}


	@Test
	void coalescesUnrelatedFiles() {
		List<Difference> changes = algorithm.compare(Collections.nCopies(100000, "a"),
			Collections.nCopies(100000, "b"));
		assertEquals(1, changes.size());
		Difference d = changes.get(0);
		assertEquals(0, d.getLeftStart());
		assertEquals(0, d.getRightStart());
		assertEquals(100000, d.getLeftEnd());
		assertEquals(100000, d.getRightEnd());
	}


	@Test
	void handlesVeryUnequalRuns() {
		List<String> a = new ArrayList<>(Collections.nCopies(100000, "a"));
		a.add("b");
		List<String> b = List.of("b", "a");
		// The opposite ordering permits exactly one shared line.
		assertEquals(a.size() + b.size() - 2, checkScript(a, b));
		assertEquals(a.size() + b.size() - 2, checkScript(b, a));
	}


	@Test
	void respectsCancellationOnMatchingInputs() {
		List<String> single = List.of("a");
		Thread.currentThread().interrupt();
		try {
			assertThrows(CancellationException.class, () -> algorithm.compare(single, single));
		} finally {
			Thread.interrupted();
		}
	}


	@Test
	void rejectsInvalidRanges() {
		assertThrows(IllegalArgumentException.class, () -> new Difference(0, 0, 0, 0));
		assertThrows(IllegalArgumentException.class, () -> new Difference(1, 0, 1, 2));
		assertThrows(IllegalArgumentException.class, () -> new Difference(-1, 1, 1, 2));
	}

}
