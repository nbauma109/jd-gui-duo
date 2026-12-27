/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.cfg;

import java.awt.Rectangle;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/** The way of an arrow from one box to another: straight, or curved where a straight arrow would cross other boxes. */
final class CfgRouter {

    private static final int BEND_STEP = 40;
    private static final int MAX_BEND = 1200;
    private static final int SEGMENTS = 32;
    private static final int CLEARANCE = 6;

    private CfgRouter() {
    }

    /**
     * The curve from the border of a box to the border of another which crosses the fewest of the obstacles, bending
     * as little as possible. A straight arrow is a curve whose control points are on the segment.
     *
     * @param shift how far to the side the arrow is drawn, to keep it apart from the arrow in the opposite direction
     */
    static CubicCurve2D route(Rectangle from, Rectangle to, List<Rectangle> obstacles, int shift) {
        CubicCurve2D best = curve(from, to, 0, shift);
        int fewest = crossings(best, obstacles);
        for (int bend = BEND_STEP; fewest > 0 && bend <= MAX_BEND; bend += BEND_STEP) {
            for (int side : new int[] {bend, -bend}) {
                CubicCurve2D candidate = curve(from, to, side, shift);
                Rectangle2D extent = extent(candidate);
                // nothing beyond the top left corner, which the scroll bars cannot reach
                if (extent.getX() >= 0 && extent.getY() >= 0) {
                    int crossed = crossings(candidate, obstacles, fewest);
                    if (crossed < fewest) {
                        best = candidate;
                        fewest = crossed;
                    }
                }
            }
        }
        return best;
    }

    /** The area which the curve itself covers, without its control points. */
    static Rectangle2D extent(CubicCurve2D curve) {
        return new Path2D.Double(curve).getBounds2D();
    }

    static Point2D pointAt(CubicCurve2D c, double t) {
        double u = 1 - t;
        double a = u * u * u;
        double b = 3 * u * u * t;
        double d = 3 * u * t * t;
        double e = t * t * t;
        return new Point2D.Double(a * c.getX1() + b * c.getCtrlX1() + d * c.getCtrlX2() + e * c.getX2(),
                a * c.getY1() + b * c.getCtrlY1() + d * c.getCtrlY2() + e * c.getY2());
    }

    static int crossings(CubicCurve2D curve, List<Rectangle> obstacles) {
        return crossings(curve, obstacles, Integer.MAX_VALUE);
    }

    /** The number of obstacles crossed by the curve, no longer counted beyond the limit. */
    private static int crossings(CubicCurve2D curve, List<Rectangle> obstacles, int limit) {
        Point2D[] points = new Point2D[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            points[i] = pointAt(curve, (double) i / SEGMENTS);
        }
        // the curve is within its control points: most obstacles are away from them
        Rectangle area = curve.getBounds();
        area.grow(CLEARANCE + 1, CLEARANCE + 1);
        int crossed = 0;
        for (int i = 0; crossed < limit && i < obstacles.size(); i++) {
            Rectangle obstacle = obstacles.get(i);
            if (area.intersects(obstacle) && crosses(points, obstacle)) {
                crossed++;
            }
        }
        return crossed;
    }

    private static boolean crosses(Point2D[] points, Rectangle obstacle) {
        Rectangle grown = new Rectangle(obstacle);
        grown.grow(CLEARANCE, CLEARANCE);
        for (int i = 0; i < SEGMENTS; i++) {
            if (grown.intersectsLine(points[i].getX(), points[i].getY(), points[i + 1].getX(), points[i + 1].getY())) {
                return true;
            }
        }
        return false;
    }

    /** The curve which bulges to one side of the straight arrow by three quarters of the bend. */
    private static CubicCurve2D curve(Rectangle from, Rectangle to, int bend, int shift) {
        double dx = to.getCenterX() - from.getCenterX();
        double dy = to.getCenterY() - from.getCenterY();
        double length = Math.max(1, Math.hypot(dx, dy));
        double nx = -dy / length;
        double ny = dx / length;
        // a straight arrow has its control points at thirds, a curved one near its ends so that it leaves them sideways
        double along = bend == 0 ? 1.0 / 3 : 0.05;
        Point2D start = borderPoint(from, from.getCenterX() + dx * along + nx * bend, from.getCenterY() + dy * along + ny * bend);
        Point2D end = borderPoint(to, to.getCenterX() - dx * along + nx * bend, to.getCenterY() - dy * along + ny * bend);
        double sx = start.getX() + nx * shift;
        double sy = start.getY() + ny * shift;
        double ex = end.getX() + nx * shift;
        double ey = end.getY() + ny * shift;
        double vx = (ex - sx) * along;
        double vy = (ey - sy) * along;
        return new CubicCurve2D.Double(sx, sy, sx + vx + nx * bend, sy + vy + ny * bend,
                ex - vx + nx * bend, ey - vy + ny * bend, ex, ey);
    }

    /** Where the segment from the center of a box towards a point leaves the box. */
    private static Point2D borderPoint(Rectangle r, double x, double y) {
        double dx = x - r.getCenterX();
        double dy = y - r.getCenterY();
        double scale = 1 / Math.max(1e-9, Math.max(Math.abs(dx) * 2 / r.width, Math.abs(dy) * 2 / r.height));
        return new Point2D.Double(r.getCenterX() + dx * scale, r.getCenterY() + dy * scale);
    }
}
