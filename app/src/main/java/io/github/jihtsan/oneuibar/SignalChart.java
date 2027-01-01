package io.github.jihtsan.oneuibar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import io.github.jihtsan.oneuibar.SignalHistory.Event;

/** Time on X, measured power on the left, rendered dots on the right. */
final class SignalChart extends View {
    static final int POWER = 0xff00765e, DOTS = 0xffae5407;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp = getResources().getDisplayMetrics().density;
    private String start, middle, end;
    private List<Event> events = List.of();

    SignalChart(Context context) { super(context); }

    void show(List<Event> events) {
        this.events = events;
        if (!events.isEmpty()) {
            Event first = events.get(0), last = events.get(events.size() - 1);
            long duration = last.elapsed() - first.elapsed();
            var clock = new SimpleDateFormat(duration < 3000 ? "HH:mm:ss.SSS" : "HH:mm:ss", Locale.ROOT);
            start = clock.format(new Date(first.wallTime()));
            middle = clock.format(new Date(first.wallTime() + duration / 2));
            end = clock.format(new Date(last.wallTime()));
            setContentDescription("从 " + start + " 到 " + end + " 的信号强度和亮点数，数据见下方记录");
        } else setContentDescription("暂无信号记录");
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float left = 34 * dp, right = getWidth() - 19 * dp, top = 14 * dp;
        float bottom = getHeight() - 27 * dp, step = (bottom - top) / 5;
        pen.setTextSize(11 * dp);
        pen.setStrokeWidth(dp);
        for (int i = 0; i <= 5; i++) {
            float y = bottom - i * step;
            pen.setColor(0xffe0eae6);
            c.drawLine(left, y, right, y, pen);
            pen.setTextAlign(Paint.Align.RIGHT);
            pen.setColor(POWER);
            c.drawText(String.valueOf(-140 + 20 * i), left - 6 * dp, y + 4 * dp, pen);
            pen.setTextAlign(Paint.Align.LEFT);
            pen.setColor(DOTS);
            c.drawText(String.valueOf(i), right + 6 * dp, y + 4 * dp, pen);
        }
        pen.setColor(0xff536e69);
        pen.setTextAlign(Paint.Align.CENTER);
        if (events.isEmpty()) {
            c.drawText("等待信号变化", (left + right) / 2, bottom - step * 2.5f, pen);
            return;
        }
        Event first = events.get(0), last = events.get(events.size() - 1);
        long duration = last.elapsed() - first.elapsed();
        if (duration == 0) {
            c.drawText(end, (left + right) / 2, bottom + 21 * dp, pen);
        } else {
            pen.setTextAlign(Paint.Align.LEFT);
            c.drawText(start, left, bottom + 21 * dp, pen);
            pen.setTextAlign(Paint.Align.RIGHT);
            c.drawText(end, right, bottom + 21 * dp, pen);
            if (duration >= 3000) {
                pen.setTextAlign(Paint.Align.CENTER);
                c.drawText(middle,
                        (left + right) / 2, bottom + 21 * dp, pen);
            }
        }
        for (int series = 0; series < 2; series++) {
            boolean power = series == 0;
            float prevX = 0, prevY = 0;
            boolean connected = false;
            pen.setColor(power ? POWER : DOTS);
            pen.setStrokeWidth(1.6f * dp);
            for (Event event : events) {
                var sample = event.reading();
                if (sample.state().end() || (power ? sample.dbm() == SignalHistory.NO_DBM : sample.lit() < 0)) {
                    connected = false;
                    continue;
                }
                float x = duration == 0 ? (left + right) / 2 :
                        left + (right - left) * (event.elapsed() - first.elapsed()) / duration;
                float height = power ? (sample.dbm() + 140) / 20f : sample.lit();
                float y = bottom - step * Math.max(0, Math.min(5, height));
                if (connected) {
                    if (power) c.drawLine(prevX, prevY, x, y, pen);
                    else {
                        c.drawLine(prevX, prevY, x, prevY, pen);
                        c.drawLine(x, prevY, x, y, pen);
                    }
                }
                c.drawCircle(x, y, dp * (power ? 2.3f : 3), pen);
                prevX = x;
                prevY = y;
                connected = true;
            }
        }
    }
}
