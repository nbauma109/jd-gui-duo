package org.jd.gui.util.parser.spotbugs;

import java.util.regex.Pattern;

final class SpotBugsSample {

    int nullDereference() {
        String value = null;
        return value.length();
    }

    boolean compare(String value) {
        return value.equals(value);
    }

    Pattern invalidPattern() {
        return Pattern.compile("[");
    }

    int redundantMath(int value) {
        return value & 0;
    }

    boolean compareStrings(String first, String second) {
        return first == second;
    }

    int possibleNull(boolean flag) {
        String value = flag ? "present" : null;
        return value.length();
    }

    void ignoredReturn(String value) {
        value.trim();
    }
}
