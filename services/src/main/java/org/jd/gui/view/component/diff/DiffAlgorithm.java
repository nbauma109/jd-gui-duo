/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.util.List;


/**
 * Finds changed line ranges. Implementations used by {@link DiffPanel} run
 * off the event dispatch thread and may be called concurrently on refresh.
 */
@FunctionalInterface
public interface DiffAlgorithm {

	/**
	 * Compares two sequences without modifying them. Return ordered,
	 * non-overlapping changes. Every gap, including the prefix and suffix,
	 * must contain the same number of corresponding matching lines on each side.
	 * The panel normalizes CRLF and CR to LF and preserves a final empty
	 * line after a terminator. Empty text has zero lines. With the panel's
	 * default Ignore whitespace option enabled, each line has its whitespace
	 * removed before comparison. Direct calls receive the supplied lines.
	 *
	 * @param left Original lines without terminators.
	 * @param right Revised lines without terminators.
	 * @return Changes in document order, empty for equivalent inputs.
	 */
	List<Difference> compare(List<String> left, List<String> right);

}
