/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

/**
 * One contiguous edit in zero-based, half-open line coordinates.
 * An empty left range denotes insertion, an empty right range deletion.
 */
@SuppressWarnings("java:S6206") // Preserve JavaBean getter API
public final class Difference {

	private final int leftStart;
	private final int leftEnd;
	private final int rightStart;
	private final int rightEnd;


	/**
	 * Creates a change with at least one nonempty range.
	 *
	 * @param leftStart First original line.
	 * @param leftEnd Exclusive original end.
	 * @param rightStart First revised line.
	 * @param rightEnd Exclusive revised end.
	 */
	public Difference(int leftStart, int leftEnd, int rightStart, int rightEnd) {
		if (leftStart < 0 || rightStart < 0 || leftStart > leftEnd || rightStart > rightEnd ||
				(leftStart == leftEnd && rightStart == rightEnd)) {
			throw new IllegalArgumentException("Invalid change ranges");
		}
		this.leftStart = leftStart;
		this.leftEnd = leftEnd;
		this.rightStart = rightStart;
		this.rightEnd = rightEnd;
	}


	/**
	 * Returns the original start.
	 *
	 * @return First original line.
	 */
	public int getLeftStart() {
		return leftStart;
	}


	/**
	 * Returns the exclusive original end.
	 *
	 * @return Original end.
	 */
	public int getLeftEnd() {
		return leftEnd;
	}


	/**
	 * Returns the revised start.
	 *
	 * @return First revised line.
	 */
	public int getRightStart() {
		return rightStart;
	}


	/**
	 * Returns the exclusive revised end.
	 *
	 * @return Revised end.
	 */
	public int getRightEnd() {
		return rightEnd;
	}

}
