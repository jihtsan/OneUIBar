package io.github.jihtsan.oneuibar;

import android.graphics.*;
import java.util.List;

/** Shared by the live overlay and the layout editor. All symbols are drawn in a 24-unit square. */
final class RowPainter {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final CompactGlyph glyph = new CompactGlyph();

    private final Paint rate = new Paint(Paint.ANTI_ALIAS_FLAG);

    RowPainter() {
        rate.setTypeface(Typeface.DEFAULT_BOLD);
        rate.setTextAlign(Paint.Align.CENTER);
    }

    float speedWidth(float font) {
        rate.setTextSize(font);
        float widest = 0;
        for (int i = 0; i <= 9; i++) widest = Math.max(widest, rate.measureText(Integer.toString(i)));
        return (float) Math.ceil(Math.max(4 * widest + rate.measureText("+"),
                rate.measureText("MB/s")) + 2);
    }

    void draw(Canvas canvas, Prefs cfg, List<LayoutItem.Placement> slots, CompactState data,
            int ink, float cy, float unit, boolean vibrate, SpeedMeter.Reading speed) {
        for (var slot : slots) {
            float x = slot.center() * unit, size = slot.size() * unit;
            if (slot.item() == LayoutItem.DUO) {
                glyph.draw(canvas, x, cy, size, data, cfg.on("digits"), ink);
            } else if (slot.item() == LayoutItem.SPEED) {
                rate.setColor(ink);
                float font = cfg.number("speed_font", 9) * unit;
                rate.setTextSize(font);
                float baseline = cy - (rate.ascent() + rate.descent()) / 2;
                canvas.drawText(speed.value(), x, baseline - font * .54f, rate);
                canvas.drawText(speed.unit(), x, baseline + font * .54f, rate);
            } else icon(canvas, slot.item(), x, cy, size, ink, vibrate);
        }
    }

    void icon(Canvas c, LayoutItem item, float x, float y, float size, int ink, boolean vibrate) {
        c.save();
        c.translate(x - size / 2, y - size / 2);
        c.scale(size / 24, size / 24);
        p.setColor(ink);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(2.25f);
        path.rewind();
        switch (item) {
            case SPEED -> throw new IllegalArgumentException("Text requires a speed reading");
            case NFC -> {
                c.drawRoundRect(2, 2, 22, 22, 5, 5, p);
                path.moveTo(7, 17); path.lineTo(7, 7); path.lineTo(17, 17); path.lineTo(17, 7);
                c.drawPath(path, p);
            }
            case POWER -> {
                c.drawRoundRect(2, 6, 19, 18, 3, 3, p);
                c.drawLine(22, 10, 22, 14, p);
                c.drawLine(6, 10, 6, 14, p);
            }
            case DATA -> {
                c.drawArc(2, 2, 22, 22, -60, 300, false, p);
                c.drawLine(12, 7, 12, 17, p);
                c.drawLine(7, 12, 17, 12, p);
            }
            case VPN -> {
                c.drawCircle(6.5f, 12, 4.9f, p);
                c.drawCircle(6.5f, 12, .75f, p);
                c.drawLine(11.5f, 12, 22, 12, p);
                c.drawLine(21, 12, 21, 16, p);
                c.drawLine(16.5f, 12, 16.5f, 15, p);
            }
            case BLUETOOTH -> {
                path.moveTo(5, 6); path.lineTo(17, 17); path.lineTo(11, 22);
                path.lineTo(11, 2); path.lineTo(17, 7); path.lineTo(5, 18);
            }
            case HOTSPOT -> {
                for (int r : new int[]{6, 10})
                    c.drawArc(12-r, 12-r, 12+r, 12+r, 128, 284, false, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(12, 12, 2.8f, p);
            }
            case DND -> {
                c.drawCircle(12, 12, 9.4f, p);
                c.drawLine(7, 12, 17, 12, p);
            }
            case SLEEP -> {
                // Bed and crescent use the same foreground as the other status glyphs.
                c.drawLine(2, 9, 2, 21, p);
                c.drawLine(2, 18, 22, 18, p);
                c.drawLine(22, 18, 22, 21, p);
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(4.5f, 11, 22.5f, 15.7f, 2, 2, p);
                path.moveTo(17, 1);
                path.cubicTo(24, 2, 21, 12, 13.5f, 7.5f);
                path.cubicTo(17.5f, 8, 19, 4, 17, 1);
                path.close();
            }
            case ALARM -> {
                c.drawCircle(12, 13, 8, p);
                c.drawLine(3, 5, 6, 2, p); c.drawLine(18, 2, 21, 5, p);
                path.moveTo(12, 8); path.lineTo(12, 13); path.lineTo(15, 15);
            }
            case SOUND -> {
                if (vibrate) {
                    c.drawRoundRect(6, 4, 18, 20, 2, 2, p);
                    c.drawLine(2, 8, 2, 16, p); c.drawLine(22, 8, 22, 16, p);
                } else {
                    path.moveTo(3, 9); path.lineTo(7, 9); path.lineTo(13, 4);
                    path.lineTo(13, 20); path.lineTo(7, 15); path.lineTo(3, 15); path.close();
                    c.drawLine(17, 10, 21, 14, p); c.drawLine(17, 14, 21, 10, p);
                }
            }
            case PLANE -> {
                p.setStyle(Paint.Style.FILL);
                path.moveTo(11, 2); path.lineTo(13, 2); path.lineTo(14, 9);
                path.lineTo(22, 14); path.lineTo(22, 16); path.lineTo(14, 13);
                path.lineTo(13, 19); path.lineTo(16, 21); path.lineTo(16, 23);
                path.lineTo(12, 22); path.lineTo(8, 23); path.lineTo(8, 21);
                path.lineTo(11, 19); path.lineTo(10, 13); path.lineTo(2, 16);
                path.lineTo(2, 14); path.lineTo(10, 9); path.close();
            }
            case DUO -> {
                c.drawArc(2, 2, 22, 22, 140, 260, false, p);
                c.drawArc(6, 8, 18, 20, 225, 90, false, p);
                c.drawPoint(12, 14, p);
                c.drawPoint(10, 21, p); c.drawPoint(14, 21, p);
            }
        }
        c.drawPath(path, p);
        c.restore();
    }
}
