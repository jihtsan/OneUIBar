package io.github.jihtsan.oneuibar;

import android.graphics.*;

/** One drawing path for the settings samples and the live overlay. */
final class CompactGlyph {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);

    CompactGlyph() {
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setTypeface(Typeface.DEFAULT_BOLD);
        pen.setStrokeCap(Paint.Cap.ROUND);
    }

    void draw(Canvas c, float x, float y, float size, CompactState s, boolean always, int ink) {
        c.save();
        c.translate(x, y);
        c.scale(size / 40f, size / 40f);
        // A narrow contrasting edge keeps the mark legible over mixed wallpaper.
        paint(c, s, always, ink == Color.BLACK ? 0x99ffffff : 0x99000000, true);
        paint(c, s, always, ink, false);
        c.restore();
    }

    private void paint(Canvas c, CompactState s, boolean always, int ink, boolean outline) {
        boolean top = s.digits(always) && (s.wifi() >= 0 || !s.mobile().isEmpty());
        int accent = outline ? ink : s.energyColor(ink);
        float gap = top ? (s.battery() == 100 ? 39 : 30) : 0;
        float start = s.cell().count() > 0 ? 143 : 90;
        float span = (270 - start - gap) * 2;
        float fill = span * s.battery() / 100f;
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(outline ? 3.8f : 2.6f);
        for (int i = 0; i < 2; i++) {
            float from = i == 0 ? start : 270 + gap;
            pen.setColor(ink);
            if (!outline) pen.setAlpha(80);
            c.drawArc(-17, -17, 17, 17, from, span / 2, false, pen);
            float part = Math.min(span / 2, fill - i * span / 2);
            if (part > 0) {
                pen.setColor(accent);
                c.drawArc(-17, -17, 17, 17, from, part, false, pen);
            }
        }
        if (s.wifi() >= 0) {
            pen.setStrokeWidth(outline ? 3.2f : 2.15f);
            for (int i = 1; i <= 3; i++) {
                float r = 3.9f * i;
                pen.setColor(ink);
                if (!outline && i > s.wifi()) pen.setAlpha(83);
                c.drawArc(-r, 6 - r, r, 6 + r, -131, 82, false, pen);
            }
            pen.setStyle(Paint.Style.FILL);
            pen.setColor(ink);
            c.drawCircle(0, 6, outline ? 2.1f : 1.55f, pen);
        } else {
            text(c, s.center(), 0, 12.5f, ink, outline);
        }
        if (top) text(c, Integer.toString(s.battery()), -15, 9.5f, accent, outline);
        pen.setStyle(Paint.Style.FILL);
        SignalRows rows = s.cell();
        for (int row = 0; row < rows.count(); row++) {
            for (int dot = 0; dot < SignalBars.COUNT; dot++) {
                int alpha = rows.alpha(row, dot);
                if (alpha == 0) continue;
                pen.setColor(ink);
                if (!outline) pen.setAlpha(alpha);
                float radius = rows.radius(row);
                double angle = SignalRows.angle(dot);
                float dotSize = rows.count() == 1 ? 1.67f : 1.48f;
                c.drawCircle(radius * (float) Math.cos(angle), radius * (float) Math.sin(angle),
                        outline ? dotSize + .43f : dotSize, pen);
            }
        }
    }

    private void text(Canvas c, String text, float y, float size, int color, boolean outline) {
        pen.setStyle(outline ? Paint.Style.FILL_AND_STROKE : Paint.Style.FILL);
        pen.setStrokeWidth(1.1f);
        pen.setColor(color);
        pen.setTextSize(size);
        c.drawText(text, 0, y - (pen.ascent() + pen.descent()) * .5f, pen);
    }
}
