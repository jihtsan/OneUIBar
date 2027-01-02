package io.github.jihtsan.oneuibar;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

final class Prefs {
    static final int[] PALETTE = {0xFF5EE6B7, 0xFF8AB9FF, 0xFFFFC575, 0xFFE5B1FF, 0xFFFFFFFF};
    static final String[] MOTIONS = {"追光", "呼吸", "静态"};
    static final boolean S26 = Build.MODEL.startsWith("SM-S948");
    final SharedPreferences p;

    Prefs(Context context) {
        p = context.getSharedPreferences("bar", Context.MODE_PRIVATE);
    }

    int number(String name, int fallback) {
        return p.getInt(name, fallback);
    }

    boolean on(String name) {
        return p.getBoolean(name, name.equals("fullscreen"));
    }

    boolean compact() {
        return number("style", 0) == 1;
    }

    boolean duo() {
        return compact() && p.getBoolean("duo", !on("layout") || p.getBoolean("row_DUO", true));
    }

    boolean time() {
        return p.getBoolean("show_time", !on("hide_clock"));
    }

    boolean status() {
        return p.getBoolean("show_status", !on("layout"));
    }

    BarClock clock() { return BarClock.at(number("clock_format", 0)); }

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
