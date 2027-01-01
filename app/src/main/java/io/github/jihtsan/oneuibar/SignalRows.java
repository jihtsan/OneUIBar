package io.github.jihtsan.oneuibar;

/** -1 is a missing reading. Zero still draws the unlit dots of a registered SIM. */
record SignalRows(int upper, int lower, int dataRow, int count) {
    static final SignalRows NONE = new SignalRows(-1, -1, -1, 0);

    static SignalRows single(int dots) {
        return dots < 0 ? NONE : new SignalRows(dots, -1, 0, 1);
    }

    static SignalRows dual(int upper, int lower, int dataRow) {
        return upper < 0 && lower < 0 ? NONE : new SignalRows(upper, lower, dataRow, 2);
    }

    // The outer track shares the 17-unit battery radius. The inner track is SIM 1.
    float radius(int row) {
        return count == 2 && row == 0 ? 12.5f : 17f;
    }

    static double angle(int dot) {
        return Math.toRadians(126 - 18 * dot);
    }

    int alpha(int row, int dot) {
        int level = row == 0 ? upper : lower;
        if (level < 0) return 0;
        if (dot >= level) return 78;
        return row == dataRow ? 255 : 195;
    }
}
