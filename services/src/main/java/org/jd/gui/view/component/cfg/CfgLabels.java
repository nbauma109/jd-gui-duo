/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.cfg;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/** Places the labels of the arrows next to them, clear of the boxes and of each other. */
final class CfgLabels {

    /** Where to try along the arrow, after the preferred place. */
    private static final double[] PLACES = {0.5, 0.4, 0.6, 0.3, 0.7, 0.2, 0.8, 0.1, 0.9};
    /** How far from the arrow to try, nearest first. */
    private static final int[] DISTANCES = {4, 20, 40, 70, 110};

    /** What a label must not cover: boxes and other labels, headers of loops; nor may it straddle the border of a loop. */
    private final List<Rectangle> solid = new ArrayList<>();
    private final List<Rectangle> loops = new ArrayList<>();

    CfgLabels(List<Rectangle> boxes, List<Rectangle> loops) {
        solid.addAll(boxes);
        this.loops.addAll(loops);
    }

    /**
     * The area of a label: the nearest free one to its arrow, or else the one which covers the least. The following
     * labels keep clear of it.
     */
    Rectangle place(CubicCurve2D arrow, Dimension size, double preferred) {
        Rectangle best = null;
        long least = Long.MAX_VALUE;
        for (int d = 0; least > 0 && d < DISTANCES.length; d++) {
            for (int i = -1; least > 0 && i < PLACES.length; i++) {
                Point2D point = CfgRouter.pointAt(arrow, i < 0 ? preferred : PLACES[i]);
                for (Rectangle candidate : around(point, size, DISTANCES[d])) {
                    long covered = covered(candidate);
                    if (covered < least) {
                        best = candidate;
                        least = covered;
                    }
                }
            }
        }
        solid.add(best);
        return best;
    }

    /** To the right, to the left, above and below the point, within the top left corner. */
    private static List<Rectangle> around(Point2D point, Dimension size, int distance) {
        int x = (int) Math.round(point.getX());
        int y = (int) Math.round(point.getY());
        int w = size.width;
        int h = size.height;
        List<Rectangle> candidates = new ArrayList<>();
        candidates.add(new Rectangle(x + distance, y - h / 2, w, h));
        candidates.add(new Rectangle(x - distance - w, y - h / 2, w, h));
        candidates.add(new Rectangle(x - w / 2, y - distance - h, w, h));
        candidates.add(new Rectangle(x - w / 2, y + distance, w, h));
        candidates.forEach(r -> r.setLocation(Math.max(0, r.x), Math.max(0, r.y)));
        return candidates;
    }

    private long covered(Rectangle label) {
        long covered = 0;
        for (Rectangle box : solid) {
            if (label.intersects(box)) {
                covered += area(label.intersection(box));
            }
        }
        for (Rectangle loop : loops) {
            if (label.intersects(loop) && !loop.contains(label)) {
                covered += area(label);
            }
        }
        return covered;
    }

    private static long area(Rectangle r) {
        return r.isEmpty() ? 0 : (long) r.width * r.height;
    }
}
