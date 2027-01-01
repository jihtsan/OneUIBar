package io.github.jihtsan.oneuibar;

import android.graphics.*;
import android.os.SystemClock;

final class Ring {
    static final long CYCLE_MS = 2100L;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    void draw(
            Canvas canvas,
            float x,
            float y,
            float radius,
            float width,
            int color,
            int level,
            boolean charging,
            int animation) {
        oval.set(x - radius, y - radius, x + radius, y + radius);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeWidth(width + 1.5f);
        pen.setColor(0x59091919);
        canvas.drawOval(oval, pen);
        pen.setStrokeWidth(width);
        pen.setColor(0x4affffff);
        canvas.drawOval(oval, pen);
        float sweep = level * 3.6f;
        float phase = charging && animation != 2
                ? (SystemClock.uptimeMillis() % CYCLE_MS) / (float) CYCLE_MS : 0;
        pen.setColor(!charging && level <= 15 ? 0xFFFF7866 : color);
        if (charging && animation == 1)
            pen.setAlpha((int) (192 + 63 * Math.cos(phase * Math.PI * 2)));
        if (level > 0) canvas.drawArc(oval, -90, sweep, false, pen);
        if (charging && animation == 0 && level > 0) {
            float end = phase * sweep;
            for (int i = 5; i >= 0; i--) {
                float at = end - i * 5;
                if (at <= 0) continue;
                pen.setColor(Color.argb((6 - i) * 39, 255, 255, 255));
                canvas.drawArc(oval, -90 + Math.max(0, at - 5), Math.min(5, at), false, pen);
            }
        }
    }
}
