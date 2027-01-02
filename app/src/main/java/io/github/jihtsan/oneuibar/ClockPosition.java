package io.github.jihtsan.oneuibar;

/** Keep the time first. Reserve an overflow dot if the last icon would cross the camera. */
record ClockPosition(float x, float y, float font, float iconsX, int count, boolean overflow) {
    static final float STEP = 18, DOT = 6;

    static ClockPosition place(float left, float end, float height, float ems, int icons) {
        float width = Math.max(0, end - left);
        float font = Math.min(15, height * .48f);
        if (ems > 0) font = Math.min(font, width / ems);
        float start = left + ems * font + 4;
        float room = Math.max(0, end - start);
        int count = Math.min(icons, (int) (room / STEP));
        if (count < icons && room - count * STEP < DOT && count > 0) count--;
        return new ClockPosition(left, height * .55f, font, start, count, count < icons && room >= DOT);
    }
}
