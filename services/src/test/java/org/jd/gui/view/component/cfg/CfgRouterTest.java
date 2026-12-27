/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view.component.cfg;

import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.awt.geom.CubicCurve2D;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The way of an arrow between two boxes, one above the other. */
class CfgRouterTest {

    private static final Rectangle TOP = new Rectangle(300, 0, 100, 50);
    private static final Rectangle BOTTOM = new Rectangle(300, 400, 100, 50);
    private static final Rectangle BETWEEN = new Rectangle(250, 175, 200, 100);

    @Test
    void anArrowWithNothingInTheWayIsStraight() {
        CubicCurve2D route = CfgRouter.route(TOP, BOTTOM, List.of(new Rectangle(500, 200, 50, 50)), 0);

        assertThat(route.getFlatness()).isZero();
        assertThat(route.getY1()).isEqualTo(50);
        assertThat(route.getY2()).isEqualTo(400);
    }

    @Test
    void anArrowBendsAroundABoxInItsWay() {
        CubicCurve2D route = CfgRouter.route(TOP, BOTTOM, List.of(BETWEEN), 0);

        assertThat(route.getFlatness()).isPositive();
        assertThat(CfgRouter.crossings(route, List.of(BETWEEN))).isZero();
    }

    @Test
    void anArrowDoesNotBendBeyondTheLeftEdge() {
        Rectangle top = new Rectangle(0, 0, 100, 50);
        Rectangle bottom = new Rectangle(0, 400, 100, 50);

        CubicCurve2D route = CfgRouter.route(top, bottom, List.of(new Rectangle(0, 175, 200, 100)), 0);

        assertThat(CfgRouter.extent(route).getX()).isNotNegative();
        assertThat(CfgRouter.extent(route).getMaxX()).isGreaterThan(200);
    }
}
