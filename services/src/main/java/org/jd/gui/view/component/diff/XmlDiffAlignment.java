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
import org.fife.ui.rsyntaxtextarea.modes.XMLTokenMaker;


/**
 * Breaks ties between equivalent Myers edits in XML documents.
 */
final class XmlDiffAlignment {

	private XmlDiffAlignment() {
	}


	static List<Difference> align(List<String> left, List<String> right, List<Difference> changes) {
		List<Difference> result = new ArrayList<>(changes);
		int[] leftEnds = null;
		int[] rightEnds = null;
		for (int i = 0; i < changes.size(); i++) {
			Difference d = changes.get(i);
			boolean insert = d.getLeftStart() == d.getLeftEnd();
			if (!insert && d.getRightStart() != d.getRightEnd()) {
				continue;
			}
			List<String> lines = insert ? right : left;
			int start = insert ? d.getRightStart() : d.getLeftStart();
			int end = insert ? d.getRightEnd() : d.getLeftEnd();
			if (end - start < 2) {
				continue;
			}
			Difference before = i == 0 ? null : result.get(i - 1);
			Difference after = i + 1 == changes.size() ? null : changes.get(i + 1);
			int min = before == null ? 0 : (insert ? before.getRightEnd() : before.getLeftEnd());
			int max = after == null ? lines.size() : (insert ? after.getRightStart() : after.getLeftStart());
			// Avoid lexing the document when neither boundary can move.
			if ((start == min || !lines.get(start - 1).equals(lines.get(end - 1))) &&
					(end == max || !lines.get(start).equals(lines.get(end)))) {
				continue;
			}
			if (insert && rightEnds == null) {
				rightEnds = elementEnds(right);
			}
			if (!insert && leftEnds == null) {
				leftEnds = elementEnds(left);
			}
			int shift = findShift(lines, insert ? rightEnds : leftEnds, start, end, min, max);
			if (shift != 0) {
				result.set(i, new Difference(d.getLeftStart() + shift, d.getLeftEnd() + shift,
					d.getRightStart() + shift, d.getRightEnd() + shift));
			}
		}
		return List.copyOf(result);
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
		int state = Token.NULL;
		for (int i = 0; i < lines.size(); i++) {
			if (Thread.currentThread().isInterrupted()) {
				throw new CancellationException();
			}
			String line = lines.get(i);
			int first = 0;
			while (first < line.length() && Character.isWhitespace(line.charAt(first))) {
				first++;
			}
			Segment segment = new Segment(line.toCharArray(), 0, line.length());
			for (Token t = lexer.getTokenList(segment, state, 0); t != null; t = t.getNextToken()) {
				state = t.getType();
				if (state != Token.MARKUP_TAG_DELIMITER) {
					continue;
				}
				String delimiter = t.getLexeme();
				Token name = t.getNextToken();
				if ("/>".equals(delimiter) && !stack.isEmpty()) {
					Opening open = stack.pop();
					if (open.line >= 0 && open.line < i && line.substring(t.getEndOffset()).isBlank()) {
						ends[open.line] = i + 1;
					}
				}
				else if (name != null && name.getType() == Token.MARKUP_TAG_NAME) {
					if ("<".equals(delimiter)) {
						stack.push(new Opening(name.getLexeme(), first == t.getOffset() ? i : -1));
					}
					else if ("</".equals(delimiter) && !stack.isEmpty()) {
						Opening open = stack.pop();
						if (open.line >= 0 && open.line < i && open.name.equals(name.getLexeme()) &&
								line.substring(name.getEndOffset()).strip().equals(">")) {
							ends[open.line] = i + 1;
						}
					}
				}
			}
		}
		return ends;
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
