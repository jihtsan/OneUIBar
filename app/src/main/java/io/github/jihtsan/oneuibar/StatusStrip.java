package io.github.jihtsan.oneuibar;

import android.graphics.*;
import android.media.AudioManager;

import java.util.*;

final class StatusStrip {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String, String> labels = new LinkedHashMap<>();
    private SignalRows cells = SignalRows.NONE;
    private int wifiLevel;
    private float span;

    StatusStrip() {
        pen.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    void layout(Prefs prefs, CompactState data, StripEvents events, int temp, float density) {
        labels.clear();
        cells = data.cell();
        wifiLevel = data.wifi();
        for (String key : prefs.order()) {
            if (!prefs.on("item_" + key)) continue;
            String text =
                    switch (key) {
                        case "clock" -> events.time;
                        case "wifi" -> wifiLevel >= 0 ? "wifi" : null;
                        case "cell" -> cells.count() > 0 ? "cell" : null;
                        case "alarm" -> events.alarm ? "闹钟" : null;
                        case "mode" ->
                                events.mode == AudioManager.RINGER_MODE_NORMAL
                                        ? null
                                        : events.mode == AudioManager.RINGER_MODE_VIBRATE ? "振动" : "静音";
                        case "percent" -> data.battery() + "%";
                        case "thermal" ->
                                temp < 0 ? null : String.format(Locale.ROOT, "%.1f°", temp / 10f);
                        default -> null;
                    };
            if (text != null) labels.put(key, text);
        }
        pen.setTextSize(density * prefs.number("text", 12));
        span = 0;
        for (String value : labels.values()) span += length(value) + density * 7;
    }

    private float length(String label) {
        return label.equals("cell") || label.equals("wifi")
                ? pen.getTextSize() * 1.24f
                : pen.measureText(label);
    }

    void paint(Canvas c, Prefs config, float d, float cameraY, float radius) {
        if (labels.isEmpty()) return;
        float size = pen.getTextSize(),
                pad = 5 * d,
                width = span + pad,
                edge = config.number("inset", 14) * d;
        int side = config.number("side", 1);
        float cy = config.number("top", 58) * d;
        float room = c.getWidth() - edge * 2;
        if (Math.abs(cy - cameraY) < radius + size && side != 2) room = room / 2 - radius - 8 * d;
        if (room <= 0) return;
        float scale = Math.min(1, room / width);
        float left =
                switch (side) {
                    case 0 -> edge;
                    case 1 -> c.getWidth() - edge - width * scale;
                    default -> (c.getWidth() - width * scale) / 2;
                };
        c.save();
        c.translate(left, cy);
        c.scale(scale, scale);
        pen.setColor(0xDA102624);
        if (!config.on("clear")) c.drawRoundRect(0, -size, width, size, size, size, pen);
        pen.setColor(config.on("dark") ? 0xFF103731 : Color.WHITE);
        if (!config.on("clear")) pen.setColor(Color.WHITE);
        float x = pad;
        for (String value : labels.values()) {
            if (value.equals("cell")) {
                for (int row = 0; row < cells.count(); row++) {
                    for (int n = 0; n < SignalBars.COUNT; n++) {
                        pen.setAlpha(cells.alpha(row, n));
                        float start = x + n * .26f * size;
                        if (cells.count() == 1) {
                            c.drawRoundRect(start, (.2f - n * .17f) * size, start + .17f * size,
                                    size * .48f, d, d, pen);
                        } else {
                            c.drawCircle(start + .09f * size, (row - .5f) * size * .38f, size * .1f, pen);
                        }
                    }
                }
            } else if (value.equals("wifi")) {
                float cx = x + size * .6f, bottom = size * .42f;
                pen.setStyle(Paint.Style.STROKE);
                pen.setStrokeWidth(size * .135f);
                pen.setStrokeCap(Paint.Cap.ROUND);
                for (int n = 1; n <= 3; n++) {
                    pen.setAlpha(n <= wifiLevel ? 255 : 85);
                    float r = n * size * .275f;
                    c.drawArc(cx - r, bottom - r, cx + r, bottom + r, -132, 84, false, pen);
                }
                pen.setStyle(Paint.Style.FILL);
                pen.setAlpha(255);
                c.drawCircle(cx, bottom, size * .09f, pen);
            } else c.drawText(value, x, -(pen.ascent() + pen.descent()) / 2, pen);
            pen.setAlpha(255);
            x += length(value) + 7 * d;
        }
        c.restore();
    }
}
