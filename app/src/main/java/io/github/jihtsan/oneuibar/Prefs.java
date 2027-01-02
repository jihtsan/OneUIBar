package io.github.jihtsan.oneuibar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

final class Prefs {
    static final int[] PALETTE = {0xFF5EE6B7, 0xFF8AB9FF, 0xFFFFC575, 0xFFE5B1FF, 0xFFFFFFFF};
    static final String[] KEYS = {"clock", "wifi", "cell", "mode", "alarm", "percent", "thermal"};
    static final String[] LABELS = {"时间", "无线网络", "蜂窝网络", "声音模式", "闹钟", "电量百分比", "电池温度"};
    static final String ORDER = String.join(",", KEYS);
    static final String[] MOTIONS = {"追光", "呼吸", "静态"};
    static final String[] SLOTS = {
        "battery_icon", "clock", "wifi", "mobile", "volume", "alarm_clock"
    };
    static final String[] SOURCES = {"三星电池与数字", "时钟", "Wi-Fi", "移动网络", "声音模式", "闹钟"};
    static final boolean S26 = Build.MODEL.startsWith("SM-S948");
    final SharedPreferences p;

    Prefs(Context context) {
        p = context.getSharedPreferences("bar", Context.MODE_PRIVATE);
    }

    int number(String name, int fallback) {
        return p.getInt(name, fallback);
    }

    boolean on(String name) {
        return p.getBoolean(name, name.equals("avoid") || name.equals("simplify") || name.equals("fullscreen") || name.startsWith("item_"));
    }

    String[] order() {
        return p.getString("order", ORDER).split(",");
    }

    boolean compact() {
        return number("style", 0) == 1;
    }

    String hideKey(String slot) {
        return compact() && (slot.equals("wifi") || slot.equals("mobile"))
                ? "hide_compact_" + slot : "hide_" + slot;
    }

    boolean layout() {
        return compact() && on("layout");
    }

    boolean shows(LayoutItem item) {
        return p.getBoolean(item.key(), item.defaultOn);
    }

    java.util.List<LayoutItem> layoutOrder() {
        return LayoutItem.order(p.getString("row_order", ""));
    }

    boolean smart() {
        return number("ink", 0) == 0;
    }

    int compactInk(boolean night) {
        int mode = number("ink", 0);
        return switch (mode == 0 ? BarService.detectedInk : mode) {
            case 1 -> android.graphics.Color.WHITE;
            case 2 -> android.graphics.Color.BLACK;
            default -> night ? android.graphics.Color.WHITE : android.graphics.Color.BLACK;
        };
    }

    int accent() {
        return PALETTE[number("color", 0)];
    }

    int radius() {
        return number("radius", S26 ? 64 : 60);
    }

    int stroke() {
        return number("stroke", 8);
    }

    int x() {
        return number("x", 0);
    }

    int y() {
        return number("y", S26 ? 12 : 0);
    }

    void set(String k, boolean v) {
        p.edit().putBoolean(k, v).apply();
    }

    void set(String k, int v) {
        p.edit().putInt(k, v).apply();
    }
}
