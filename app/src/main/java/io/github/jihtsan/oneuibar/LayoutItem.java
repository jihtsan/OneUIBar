package io.github.jihtsan.oneuibar;

import java.util.*;

/** The order is always left to right. An inactive conditional item reserves no space. */
enum LayoutItem {
    VPN("VPN", true, "vpn"),
    BLUETOOTH("蓝牙", true, "bluetooth", "bluetooth_connected"),
    HOTSPOT("个人热点", true, "hotspot"),
    DND("勿扰模式", true, "zen"),
    ALARM("闹钟", false, "alarm_clock"),
    SOUND("静音 / 振动", false, "volume", "mute"),
    PLANE("飞行模式", true, "airplane"),
    SLEEP("睡眠模式", true, "mode"),
    DUO("三合一", true, "battery_icon", "wifi", "mobile", "mobile2", "stacked_mobile");

    final String title;
    final boolean defaultOn;
    final List<String> slots;

    LayoutItem(String title, boolean defaultOn, String... slots) {
        this.title = title;
        this.defaultOn = defaultOn;
        this.slots = List.of(slots);
    }

    String key() {
        return "row_" + name();
    }

    static List<LayoutItem> order(String stored) {
        Set<LayoutItem> items = new LinkedHashSet<>();
        for (String key : stored.split(",")) {
            try {
                items.add(valueOf(key));
            } catch (IllegalArgumentException ignored) {
                // Ignore removed keys when restoring settings from an older version.
            }
        }
        // An existing order may already end with DUO. Insert the new item before it
        // without disturbing prior choices, including an explicitly moved sleep icon.
        boolean insertSleep = items.contains(DUO) && !items.contains(SLEEP);
        Collections.addAll(items, values());
        var result = new ArrayList<>(items);
        if (insertSleep) {
            result.remove(SLEEP);
            result.add(result.indexOf(DUO), SLEEP);
        }
        return result;
    }

    static Set<String> managedSlots(Set<LayoutItem> keepNative) {
        Set<String> result = new LinkedHashSet<>();
        for (var item : values()) {
            if (keepNative.contains(item)) continue;
            result.addAll(item.slots);
        }
        return result;
    }

    record Placement(LayoutItem item, float center, float size) {}

    static List<Placement> place(List<LayoutItem> order, Set<LayoutItem> active,
            float end, float limit, float size, float duo, float gap) {
        List<Placement> result = new ArrayList<>();
        float width = 0;
        for (var item : order) {
            if (active.contains(item)) width += (item == DUO ? duo : size) + gap;
        }
        if (width <= 0 || end <= limit) return result;
        // Reduce gaps first, then scale the group to keep it out of the camera cutout.
        int count = active.size();
        float icons = width - count * gap;
        if (count > 1) gap = Math.max(0, Math.min(gap, (end - limit - icons) / (count - 1)));
        float scale = Math.min(1, (end - limit) / icons);
        float x = end - icons * scale - (count - 1) * gap;
        for (var item : order) {
            if (!active.contains(item)) continue;
            float w = (item == DUO ? duo : size) * scale;
            result.add(new Placement(item, x + w / 2, w));
            x += w + gap;
        }
        return result;
    }
}
