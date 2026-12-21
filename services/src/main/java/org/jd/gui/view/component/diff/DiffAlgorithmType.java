/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */
package org.jd.gui.view.component.diff;

import java.util.function.Supplier;


/**
 * Built-in line diff algorithms selectable in preferences.
 */
public enum DiffAlgorithmType {

    MYERS("Myers (shortest edit script)", DiffPanel::defaultAlgorithm),
    HUNT_SZYMANSKI("Hunt–Szymanski (classic diff / NetBeans)", HuntSzymanskiDiffAlgorithm::new),
    PATIENCE("Patience (unique-line anchors)", PatienceDiffAlgorithm::new),
    HISTOGRAM("Histogram (low-frequency anchors)", HistogramDiffAlgorithm::new);

    private final String displayName;
    private final Supplier<DiffAlgorithm> factory;

    DiffAlgorithmType(String displayName, Supplier<DiffAlgorithm> factory) {
        this.displayName = displayName;
        this.factory = factory;
    }

    public DiffAlgorithm create() {
        return factory.get();
    }

    public static DiffAlgorithmType fromPreference(String value) {
        if (value == null || value.isBlank()) {
            return MYERS;
        }
        for (DiffAlgorithmType type : values()) {
            if (type.name().equalsIgnoreCase(value.trim())) {
                return type;
            }
        }
        return MYERS;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
