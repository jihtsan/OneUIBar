package io.github.jihtsan.oneuibar;

import android.net.TrafficStats;
import android.os.SystemClock;
import android.view.View;

/** Only the text changes on a tick. Never trigger a layout or a SystemUI read here. */
final class TrafficMonitor implements Runnable {
    private final View view;
    private SpeedMeter meter;
    private boolean both;
    SpeedMeter.Reading reading = SpeedMeter.WAIT;

    TrafficMonitor(View view) { this.view = view; }

    void configure(boolean visible, boolean total) {
        if (visible == (meter != null) && (!visible || both == total)) return;
        view.removeCallbacks(this);
        meter = visible ? new SpeedMeter() : null;
        reading = SpeedMeter.WAIT;
        both = total;
        if (visible) run();
    }

    @Override public void run() {
        if (meter == null) return;
        var next = meter.sample(SystemClock.elapsedRealtime(), TrafficStats.getTotalRxBytes(),
                both ? TrafficStats.getTotalTxBytes() : 0, both);
        if (!reading.equals(next)) {
            reading = next;
            view.invalidate();
        }
        view.postDelayed(this, 1000);
    }
}
