package io.github.jihtsan.oneuibar;

/** Only subscribe to sources used by the currently visible layout. */
record IndicatorPlan(boolean compact, boolean strip, boolean wifi, boolean cell,
        boolean clock, boolean alarm, boolean sound, boolean shift, boolean thermal) {
    static final IndicatorPlan NONE = new IndicatorPlan(false, false, false, false,
            false, false, false, false, false);

    static IndicatorPlan visible(boolean compact, boolean strip, boolean fixed,
            java.util.function.Predicate<String> option) {
        if (compact) return new IndicatorPlan(true, false, true, true,
                false, false, false, !fixed, false);
        if (!strip) return NONE;
        return new IndicatorPlan(false, true, option.test("item_wifi"), option.test("item_cell"),
                option.test("item_clock"), option.test("item_alarm"), option.test("item_mode"),
                false, option.test("item_thermal"));
    }

    static IndicatorPlan layout(boolean fixed, boolean duo, boolean alarm, boolean sound) {
        return new IndicatorPlan(true, false, duo, duo, false, alarm, sound, !fixed, false);
    }

    boolean minute() {
        return clock || shift;
    }

    boolean batteryChanged(int before, int after, int temp, int nextTemp,
            int status, int nextStatus) {
        return before != after || status != nextStatus || (thermal && temp != nextTemp);
    }

    static int motion(int selected, boolean charging, int level, boolean saving, boolean animations) {
        return charging && level > 0 && !saving && animations ? selected : 2;
    }
}
