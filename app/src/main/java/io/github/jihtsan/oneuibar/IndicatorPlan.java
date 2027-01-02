package io.github.jihtsan.oneuibar;

import java.util.*;

/** The four user choices stay independent. Notifications belong to Samsung's system setting. */
record IndicatorPlan(boolean time, boolean notifications, boolean status, boolean compact, BarClock format) {
    static final IndicatorPlan NONE = new IndicatorPlan(false, false, true, false, BarClock.HOURS);
    private static final List<String> ORDINARY = List.of("bluetooth", "bluetooth_connected", "hotspot",
            "bt_tethering", "zen", "mode", "alarm_clock", "volume", "mute", "airplane", "rotate",
            "headset", "nfc", "data_saver", "power_saver", "performance_profile", "enhanced_processing",
            "ethernet", "remote_spen", "ims_volte", "ims_volte2", "com.samsung.rcs", "sync_active", "ime");

    boolean customClock() {
        return time && format != BarClock.HOURS;
    }

    IndicatorPlan nativeClock() {
        return new IndicatorPlan(time, notifications, status, compact, BarClock.HOURS);
    }

    Set<String> hiddenSlots(Set<LayoutItem> replacements) {
        Set<String> result = new LinkedHashSet<>();
        if (!time || customClock()) result.add("clock");
        if (!status || (compact && replacements.contains(LayoutItem.DUO)))
            result.addAll(LayoutItem.DUO.slots);
        if (compact && status) for (var item : replacements) result.addAll(item.slots);
        if (!status) result.addAll(ORDINARY);
        return result;
    }

    static int motion(int selected, boolean charging, int level, boolean saving, boolean animations) {
        return charging && level > 0 && !saving && animations ? selected : 2;
    }
}
