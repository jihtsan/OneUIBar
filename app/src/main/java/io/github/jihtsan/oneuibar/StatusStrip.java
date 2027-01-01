package io.github.jihtsan.oneuibar;

import android.app.AlarmManager;
import android.content.Context;
import android.graphics.*;
import android.media.AudioManager;
import android.net.*;
import android.net.wifi.WifiManager;
import android.telephony.*;

import java.util.*;

final class StatusStrip {
    private final Context context;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String, String> labels = new LinkedHashMap<>();
    private int cellLevel, wifiLevel;
    private float span;

    StatusStrip(Context context) {
        this.context = context.getApplicationContext();
        pen.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    @SuppressWarnings("deprecation")
    void sample(Prefs prefs, int level, int temp, float density) {
        labels.clear();
        String time = android.text.format.DateFormat.getTimeFormat(context).format(new Date());
        int audio = context.getSystemService(AudioManager.class).getRingerMode();
        boolean alarm = context.getSystemService(AlarmManager.class).getNextAlarmClock() != null;
        cellLevel = wifiLevel = -1;
        try {
            ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
            for (Network net : cm.getAllNetworks()) {
                NetworkCapabilities cap = cm.getNetworkCapabilities(net);
                if (cap != null
                        && cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        && !cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    WifiManager wm = context.getSystemService(WifiManager.class);
                    if (wm != null)
                        wifiLevel =
                                WifiManager.calculateSignalLevel(
                                        wm.getConnectionInfo().getRssi(), 5);
                    break;
                }
            }
            TelephonyManager tm = context.getSystemService(TelephonyManager.class);
            if (tm != null && tm.getSimState() == TelephonyManager.SIM_STATE_READY) {
                SignalStrength signal = tm.getSignalStrength();
                if (signal != null) cellLevel = signal.getLevel();
            }
        } catch (SecurityException | UnsupportedOperationException ignored) {
        }
        for (String key : prefs.order()) {
            if (!prefs.on("item_" + key)) continue;
            String text =
                    switch (key) {
                        case "clock" -> time;
                        case "wifi" -> wifiLevel >= 0 ? "wifi" : null;
                        case "cell" -> cellLevel >= 0 ? "cell" : null;
                        case "alarm" -> alarm ? "闹钟" : null;
                        case "mode" ->
                                audio == AudioManager.RINGER_MODE_NORMAL
                                        ? null
                                        : audio == AudioManager.RINGER_MODE_VIBRATE ? "振动" : "静音";
                        case "percent" -> level + "%";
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
                for (int n = 0; n < 4; n++) {
                    pen.setAlpha(n < cellLevel ? 255 : 85);
                    c.drawRoundRect(
                            x + n * .32f * size,
                            (.2f - n * .22f) * size,
                            x + (n * .32f + .21f) * size,
                            size * .48f,
                            d,
                            d,
                            pen);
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
