package io.github.jihtsan.oneuibar;

import java.util.*;

/** Fixed order from left to right. Only the available space to the left of DUO can shrink. */
enum LayoutItem {
    BLUETOOTH("bluetooth", "bluetooth_connected"),
    ALARM("alarm_clock"),
    SOUND("volume", "mute"),
    DND("zen"),
    SLEEP("mode"),
    NFC("nfc"),
    DATA("data_saver"),
    POWER("power_saver"),
    SPEED,
    HOTSPOT("hotspot"),
    PLANE("airplane"),
    DUO("battery_icon", "wifi", "mobile", "mobile2", "stacked_mobile");

    final List<String> slots;

    LayoutItem(String... slots) { this.slots = List.of(slots); }

    record Placement(LayoutItem item, float center, float size) {}
    record Row(List<Placement> items, Set<LayoutItem> omitted, boolean restore) {
        static final Row EMPTY = new Row(List.of(), Set.of(), false);
    }

    static Row fit(Set<LayoutItem> active, SafeArea.Band room, float size, float duo, float gap) {
        if (!active.contains(DUO)) return Row.EMPTY;
        if (room.width() < duo) return new Row(List.of(), Set.copyOf(active), true);
        var visible = EnumSet.copyOf(active);
        var omitted = EnumSet.noneOf(LayoutItem.class);
        float width = duo + (visible.size() - 1) * size + (visible.contains(SPEED) ? 32 - size : 0);
        for (var item : values()) {
            if (width <= room.width() || item == DUO) break;
            if (visible.remove(item)) {
                omitted.add(item);
                width -= item == SPEED ? 32 : size;
            }
        }
        int gaps = visible.size() - 1;
        if (gaps > 0) gap = Math.max(0, Math.min(gap, (room.width() - width) / gaps));
        float x = room.right() - width - gaps * gap;
        var result = new ArrayList<Placement>();
        for (var item : visible) {
            float w = item == DUO ? duo : item == SPEED ? 32 : size;
            result.add(new Placement(item, x + w / 2, w));
            x += w + gap;
        }
        return new Row(List.copyOf(result), Set.copyOf(omitted), false);
    }
}
