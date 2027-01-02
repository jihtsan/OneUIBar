package io.github.jihtsan.oneuibar;

import java.util.Locale;

final class SpeedMeter {
    private static final String[] UNITS = {"B/s", "KB/s", "MB/s", "GB/s"};
    record Reading(String value, String unit) {}
    static final Reading WAIT = new Reading("—", "B/s");
    private long time = -1, received, sent;

    Reading sample(long now, long rx, long tx, boolean both) {
        if (rx < 0 || (both && tx < 0)) {
            time = -1;
            return WAIT;
        }
        long elapsed = now - time;
        boolean valid = time >= 0 && elapsed > 0 && rx >= received && (!both || tx >= sent);
        double bytes = rx - received + (both ? (double) (tx - sent) : 0);
        time = now;
        received = rx;
        sent = tx;
        return valid ? format(bytes * 1000 / elapsed) : WAIT;
    }

    static Reading format(double rate) {
        int unit = 0;
        while (rate >= 1023.5 && unit < UNITS.length - 1) {
            rate /= 1024;
            unit++;
        }
        if (rate > 9999) return new Reading("9999+", UNITS[unit]);
        String format = unit == 0 || rate >= 99.95 ? "%.0f" : rate >= 9.995 ? "%.1f" : "%.2f";
        return new Reading(String.format(Locale.ROOT, format, rate), UNITS[unit]);
    }
}
