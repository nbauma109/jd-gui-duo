/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CancellationException;
import javax.swing.text.Segment;

import org.fife.ui.rsyntaxtextarea.Token;
import org.fife.ui.rsyntaxtextarea.TokenTypes;
import org.fife.ui.rsyntaxtextarea.modes.XMLTokenMaker;


/**
 * Breaks ties between equivalent Myers edits in XML documents.
 */
final class XmlDiffAlignment {

	private XmlDiffAlignment() {
	}


	static List<Difference> align(List<String> left, List<String> right, List<Difference> changes) {
		List<Difference> result = new ArrayList<>(changes);
		int[][] ends = new int[2][];
		for (int i = 0; i < changes.size(); i++) {
			Difference aligned = alignChange(left, right, changes, result, i, ends);
			if (aligned != null) {
				result.set(i, aligned);
			}
		}
		return List.copyOf(result);
	}


	private static Difference alignChange(List<String> left, List<String> right,
			List<Difference> changes, List<Difference> result, int i, int[][] ends) {
		Difference d = changes.get(i);
		boolean insert = d.getLeftStart() == d.getLeftEnd();
		if (!insert && d.getRightStart() != d.getRightEnd()) {
			return null;
		}
		List<String> lines = insert ? right : left;
		int start = insert ? d.getRightStart() : d.getLeftStart();
		int end = insert ? d.getRightEnd() : d.getLeftEnd();
		if (end - start < 2) {
			return null;
		}
		int min = boundaryMin(result, i, insert);
		int max = boundaryMax(changes, i, insert, lines.size());
		// Avoid lexing the document when neither boundary can move.
		if (!canShift(lines, start, end, min, max)) {
			return null;
		}
		int side = insert ? 1 : 0;
		if (ends[side] == null) {
			ends[side] = elementEnds(lines);
		}
		int shift = findShift(lines, ends[side], start, end, min, max);
		if (shift == 0) {
			return null;
		}
		return new Difference(d.getLeftStart() + shift, d.getLeftEnd() + shift,
			d.getRightStart() + shift, d.getRightEnd() + shift);
	}


	private static int boundaryMin(List<Difference> result, int i, boolean insert) {
		if (i == 0) {
			return 0;
		}
		Difference before = result.get(i - 1);
		return insert ? before.getRightEnd() : before.getLeftEnd();
	}


	private static int boundaryMax(List<Difference> changes, int i, boolean insert, int size) {
		if (i + 1 == changes.size()) {
			return size;
		}
		Difference after = changes.get(i + 1);
		return insert ? after.getRightStart() : after.getLeftStart();
	}


	private static boolean canShift(List<String> lines, int start, int end, int min, int max) {
		boolean shiftBack = start > min && lines.get(start - 1).equals(lines.get(end - 1));
		boolean shiftForward = end < max && lines.get(start).equals(lines.get(end));
		return shiftBack || shiftForward;
	}


	// Crossing one matching line is legal only if the opposite edge of the
	// inserted/deleted block supplies exactly the same line in its place.
	private static int findShift(List<String> lines, int[] ends, int start, int end, int min, int max) {
		if (ends[start] != end) {
			for (int i = 1; start - i >= min && lines.get(start - i).equals(lines.get(end - i)); i++) {
				if (ends[start - i] == end - i) {
					return -i;
				}
			}
			for (int i = 1; end + i <= max && lines.get(start + i - 1).equals(lines.get(end + i - 1)); i++) {
				if (ends[start + i] == end + i) {
					return i;
				}
			}
		}
		return 0;
	}


	// Replay the editor's XML lexer on the worker's immutable snapshot. The
	// lexer carries comment, CDATA and attribute state across line breaks.
	private static int[] elementEnds(List<String> lines) {
		int[] ends = new int[lines.size()];
		XMLTokenMaker lexer = new XMLTokenMaker();
		Deque<Opening> stack = new ArrayDeque<>();
		int state = TokenTypes.NULL;
		for (int i = 0; i < lines.size(); i++) {
			if (Thread.currentThread().isInterrupted()) {
				throw new CancellationException();
			}
			state = processLine(lexer, stack, ends, lines.get(i), i, state);
		}
		return ends;
	}


	private static int processLine(XMLTokenMaker lexer, Deque<Opening> stack,
			int[] ends, String line, int lineIndex, int state) {
		int first = firstNonWhitespace(line);
		Segment segment = new Segment(line.toCharArray(), 0, line.length());
		for (Token t = lexer.getTokenList(segment, state, 0); t != null; t = t.getNextToken()) {
			state = t.getType();
			if (state == TokenTypes.MARKUP_TAG_DELIMITER) {
				handleDelimiter(t, stack, ends, line, lineIndex, first);
			}
		}
		return state;
	}


	private static int firstNonWhitespace(String line) {
		int first = 0;
		while (first < line.length() && Character.isWhitespace(line.charAt(first))) {
			first++;
		}
		return first;
	}


	private static void handleDelimiter(Token t, Deque<Opening> stack,
			int[] ends, String line, int lineIndex, int first) {
		String delimiter = t.getLexeme();
		if ("/>".equals(delimiter)) {
			closeSelfClosing(stack, ends, line, lineIndex, t.getEndOffset());
			return;
		}
		Token name = t.getNextToken();
		if (name == null || name.getType() != TokenTypes.MARKUP_TAG_NAME) {
			return;
		}
		if ("<".equals(delimiter)) {
			stack.push(new Opening(name.getLexeme(), first == t.getOffset() ? lineIndex : -1));
		}
		else if ("</".equals(delimiter)) {
			closeMatchingTag(stack, ends, line, lineIndex, name);
		}
	}


	private static void closeSelfClosing(Deque<Opening> stack, int[] ends,
			String line, int lineIndex, int endOffset) {
		if (!stack.isEmpty()) {
			Opening open = stack.pop();
			if (open.line >= 0 && open.line < lineIndex && line.substring(endOffset).isBlank()) {
				ends[open.line] = lineIndex + 1;
			}
		}
	}


	private static void closeMatchingTag(Deque<Opening> stack, int[] ends,
			String line, int lineIndex, Token name) {
		if (!stack.isEmpty()) {
			Opening open = stack.pop();
			if (open.line >= 0 && open.line < lineIndex && open.name.equals(name.getLexeme()) &&
					line.substring(name.getEndOffset()).strip().equals(">")) {
				ends[open.line] = lineIndex + 1;
			}
		}
	}


	private static final class Opening {

		private final String name;
		private final int line;

		Opening(String name, int line) {
			this.name = name;
			this.line = line;
		}
	}

}
