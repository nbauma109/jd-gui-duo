/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.view;

import org.junit.jupiter.api.Test;

import java.awt.Rectangle;

import static org.assertj.core.api.Assertions.assertThat;

/** A preferences dialog taller than the screen keeps its buttons clear of the task bar. */
class PreferencesViewTest {

    /** A screen of 1024x768 with a task bar of 48 pixels at its bottom. */
    private static final Rectangle USABLE = new Rectangle(0, 0, 1024, 720);

    @Test
    void aDialogWhichFitsKeepsItsBounds() {
        Rectangle dialog = new Rectangle(100, 50, 500, 600);

        assertThat(PreferencesView.fitted(dialog, USABLE, 17)).isEqualTo(dialog);
    }

    @Test
    void aDialogTallerThanTheScreenIsShortenedAndWidenedForItsScrollBar() {
        assertThat(PreferencesView.fitted(new Rectangle(240, -20, 500, 800), USABLE, 17))
                .isEqualTo(new Rectangle(240, 0, 517, 720));
    }

    @Test
    void aDialogReachingBelowTheTaskBarIsMovedUp() {
        assertThat(PreferencesView.fitted(new Rectangle(600, 168, 500, 600), USABLE, 17))
                .isEqualTo(new Rectangle(524, 120, 500, 600));
    }
}
