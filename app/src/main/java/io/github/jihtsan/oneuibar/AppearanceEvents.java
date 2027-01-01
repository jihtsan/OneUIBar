package io.github.jihtsan.oneuibar;

import java.util.regex.Pattern;

/** Samsung WindowManager emits this record even when only the current window's flags change. */
final class AppearanceEvents {
    static final String PREFIX = "updateSystemBarAttributes,";
    static final String REGIONS = "statusBarAprRegions=";
    static final String FILTER = "^" + PREFIX + ".*" + REGIONS;
    private static final Pattern ENTRY = Pattern.compile(FILTER);

    /** Coalesce a transition burst and remember changes arriving during a read. */
    static final class Gate {
        private boolean pending, reading, dirty;

        boolean request() {
            if (reading) {
                dirty = true;
                return false;
            }
            if (pending) return false;
            pending = true;
            return true;
        }

        void begin() {
            pending = false;
            reading = true;
        }

        boolean finish() {
            reading = false;
            boolean again = dirty;
            dirty = false;
            return again;
        }
    }

    static boolean matches(String line) {
        return ENTRY.matcher(line).find();
    }
}
