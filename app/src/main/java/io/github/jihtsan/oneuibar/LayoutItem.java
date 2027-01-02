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
    NFC("NFC", false, "nfc"),
    DATA("节省流量", false, "data_saver"),
    POWER("省电模式", false, "power_saver"),
    SPEED("实时网速", false),
    DUO("三合一", true, "battery_icon", "wifi", "mobile", "mobile2", "stacked_mobile");

    final String title;
    final boolean defaultOn;
    final List<String> slots;

    LayoutItem(String title, boolean defaultOn, String... slots) {
        this.title = title;
        this.defaultOn = defaultOn;
        this.slots = List.of(slots);
    }

    boolean optional() { return this == NFC || this == DATA || this == POWER; }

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
        for (var item : values()) {
            if (items.contains(item)) continue;
            if (items.contains(DUO) && (item == SLEEP || item == SPEED || item.optional())) {
                var list = new ArrayList<>(items);
                list.add(list.indexOf(DUO), item);
                items = new LinkedHashSet<>(list);
            } else items.add(item);
        }
        return new ArrayList<>(items);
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

    record Row(List<Placement> items, Set<LayoutItem> omitted, boolean restore) {
        boolean has(LayoutItem item) { return items.stream().anyMatch(p -> p.item == item); }
    }

    static Row fit(List<LayoutItem> order, Set<LayoutItem> active, SafeArea.Band room,
            float size, float duo, float speed, float gap, boolean simplify) {
        var visible = EnumSet.noneOf(LayoutItem.class);
        visible.addAll(active);
        var omitted = EnumSet.noneOf(LayoutItem.class);
        float width = 0;
        for (var item : visible) width += item == DUO ? duo : item == SPEED ? speed : size;
        // Earlier items have lower priority within a tier. Never drop a critical replacement.
        for (var item : order) {
            if (width <= room.width() || !simplify) break;
            if (item == DUO || item == VPN || item == PLANE || item == HOTSPOT) continue;
            if (visible.remove(item)) {
                omitted.add(item);
                width -= item == SPEED ? speed : size;
            }
        }
        if (width > room.width()) return new Row(List.of(), Set.copyOf(active), true);
        if (visible.isEmpty()) return new Row(List.of(), omitted, false);
        int gaps = visible.size() - 1;
        if (gaps > 0) gap = Math.max(0, Math.min(gap, (room.width() - width) / gaps));
        float x = room.right() - width - gaps * gap;
        var result = new ArrayList<Placement>();
        for (var item : order) {
            if (!visible.contains(item)) continue;
            float w = item == DUO ? duo : item == SPEED ? speed : size;
            result.add(new Placement(item, x + w / 2, w));
            x += w + gap;
        }
        return new Row(List.copyOf(result), Set.copyOf(omitted), false);
    }
}
