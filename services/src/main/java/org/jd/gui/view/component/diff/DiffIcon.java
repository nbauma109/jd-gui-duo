/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.jd.gui.view.component.diff;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JToggleButton;
import javax.swing.UIManager;


/**
 * Scalable defaults for the diff viewer. Each button resolves its icon
 * when created and whenever Swing installs a new UI.
 */
public enum DiffIcon implements Icon {

	PREVIOUS("previous"),
	NEXT("next"),
	FIND_PREVIOUS("findPrevious"),
	FIND_NEXT("findNext"),
	REGEX("regex"),
	MATCH_CASE("matchCase"),
	WHOLE_WORD("wholeWord"),
	WRAP("wrap"),
	HIGHLIGHT_ALL("highlightAll"),
	CLOSE("close");

	private final String key;


	DiffIcon(String name) {
		key = "DiffPanel." + name + "Icon";
	}


	private Icon resolve() {
		Icon custom = UIManager.getIcon(key);
		return custom != null ? custom : this;
	}


	public JButton button(String label) {
		return new JButton(label) {
			@Override
			public void updateUI() {
				super.updateUI();
				setIcon(resolve());
			}
		};
	}


	public JToggleButton toggle() {
		return new JToggleButton() {
			@Override
			public void updateUI() {
				super.updateUI();
				setIcon(resolve());
			}
		};
	}


	@Override
	public int getIconWidth() {
		return 16;
	}


	@Override
	public int getIconHeight() {
		return 16;
	}


	@Override
	public void paintIcon(Component c, Graphics graphics, int x, int y) {
		Graphics2D g = (Graphics2D)graphics.create(x, y, 16, 16);
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(c.getForeground());
			switch (this) {
				case PREVIOUS:
				case NEXT:
					paintArrow(g, c.isEnabled());
					break;
				case FIND_PREVIOUS:
				case FIND_NEXT:
					if (this == FIND_NEXT) {
						g.rotate(Math.PI, 8, 8);
					}
					g.drawLine(3, 10, 8, 5);
					g.drawLine(8, 5, 13, 10);
					break;
				case MATCH_CASE:
				case WHOLE_WORD:
					g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
					g.drawString(this == MATCH_CASE ? "Aa" : "ab", 1, 11);
					if (this == WHOLE_WORD) {
						g.drawPolyline(new int[] {1, 1, 15, 15}, new int[] {12, 14, 14, 12}, 4);
					}
					break;
				case REGEX:
					g.fillOval(1, 11, 3, 3);
					for (int i = 0; i < 3; i++) {
						g.drawLine(10, 2, 10, 12);
						g.rotate(Math.PI / 3, 10, 7);
					}
					break;
				case WRAP:
					g.drawLine(2, 4, 10, 4);
					g.drawArc(6, 4, 8, 8, -90, 180);
					g.drawLine(10, 12, 2, 12);
					g.drawLine(2, 12, 5, 9);
					g.drawLine(2, 12, 5, 15);
					break;
				case HIGHLIGHT_ALL:
					g.drawPolygon(new int[] {3, 4, 11, 14, 7}, new int[] {12, 8, 1, 4, 11}, 5);
					g.drawLine(2, 14, 14, 14);
					break;
				case CLOSE:
					g.drawLine(3, 3, 13, 13);
					g.drawLine(3, 13, 13, 3);
					break;
			}
		} finally {
			g.dispose();
		}
	}


	private void paintArrow(Graphics2D g, boolean enabled) {
		if (this == NEXT) {
			g.rotate(Math.PI, 8, 8);
		}
		Path2D arrow = new Path2D.Float();
		arrow.moveTo(8, 1);
		arrow.lineTo(15, 9);
		arrow.lineTo(10, 9);
		arrow.lineTo(10, 15);
		arrow.lineTo(6, 15);
		arrow.lineTo(6, 9);
		arrow.lineTo(1, 9);
		arrow.closePath();
		g.setColor(enabled ? new Color(0xffcc45) : Color.LIGHT_GRAY);
		g.fill(arrow);
		g.setColor(enabled ? new Color(0x966000) : Color.GRAY);
		g.setStroke(new BasicStroke(1));
		g.draw(arrow);
	}
}
