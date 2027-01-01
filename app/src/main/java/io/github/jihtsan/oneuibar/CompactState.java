package io.github.jihtsan.oneuibar;

import android.os.BatteryManager;
import android.telephony.TelephonyDisplayInfo;
import android.telephony.TelephonyManager;

/** Missing radio readings are distinct from a measured zero. */
record CompactState(int battery, int status, boolean saving, int wifi, SignalRows cell, String mobile) {
    boolean digits(boolean always) {
        return always || battery <= 20;
    }

    int energyColor(int normal) {
        if (status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL) return 0xff31ce82;
        if (battery <= 20) return 0xffff6557;
        return saving ? 0xffffb433 : normal;
    }

    String center() {
        if (wifi >= 0) return "";
        return mobile.isEmpty() ? Integer.toString(battery) : mobile;
    }

    static String generation(int type, int override) {
        if (override == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA
                || override == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED) return "5G";
        return switch (type) {
            case TelephonyManager.NETWORK_TYPE_NR -> "5G";
            case TelephonyManager.NETWORK_TYPE_LTE -> "4G";
            case TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_HSDPA,
                    TelephonyManager.NETWORK_TYPE_HSUPA, TelephonyManager.NETWORK_TYPE_HSPA,
                    TelephonyManager.NETWORK_TYPE_HSPAP -> "3G";
            case TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS -> "2G";
            default -> "";
        };
    }

    // On S26 Ultra the native mode icon extends ~31 dp from the right edge.
    // Keep any larger user margin instead of adding a second offset to it.
    static int modeEdge(int edge, int gap, boolean visible) {
        return visible ? Math.max(edge, 32 + gap) : edge;
    }

    // Keep the whole glyph in its own half, including after a change in display size.
    static Geometry.Center place(float width, float height, float size, float edge, float top,
            boolean right, boolean dnd, long minute) {
        float r = size / 2;
        float dx = minute < 0 ? 0 : (minute / 2 % 3 - 1) * .5f;
        float dy = minute < 0 ? 0 : (minute / 6 % 3 - 1) * .5f;
        float inset = edge + (right && dnd ? 19 : 0) + r + dx;
        inset = Math.max(r, Math.min(inset, width / 2 - r - 8));
        return new Geometry.Center(right ? width - inset : inset,
                Math.max(r, Math.min(top + dy, height - r)));
    }
}
