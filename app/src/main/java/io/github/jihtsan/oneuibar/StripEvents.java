package io.github.jihtsan.oneuibar;

import android.app.AlarmManager;
import android.content.*;
import android.media.AudioManager;
import android.os.SystemClock;
import android.text.format.DateFormat;

import java.util.Date;

/** One initial read per enabled field, followed by broadcasts for that field only. */
final class StripEvents extends BroadcastReceiver {
    private final Context context;
    private final Runnable changed;
    private IndicatorPlan plan = IndicatorPlan.NONE;
    private boolean registered;
    private long shiftStep;
    String time = "";
    int mode = AudioManager.RINGER_MODE_NORMAL;
    boolean alarm;

    StripEvents(Context context, Runnable changed) {
        this.context = context;
        this.changed = changed;
    }

    void configure(IndicatorPlan next) {
        if (next.equals(plan)) return;
        if (registered) context.unregisterReceiver(this);
        plan = next;
        IntentFilter filter = new IntentFilter();
        if (plan.minute()) filter.addAction(Intent.ACTION_TIME_TICK);
        if (plan.clock()) {
            filter.addAction(Intent.ACTION_TIME_CHANGED);
            filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            filter.addAction(Intent.ACTION_LOCALE_CHANGED);
        }
        if (plan.sound()) filter.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
        if (plan.alarm()) filter.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
        registered = filter.countActions() > 0;
        if (registered) context.registerReceiver(this, filter, Context.RECEIVER_NOT_EXPORTED);
        if (plan.clock()) time = formattedTime();
        if (plan.sound()) mode = currentMode();
        if (plan.alarm()) alarm = hasAlarm();
        shiftStep = SystemClock.elapsedRealtime() / 120000;
    }

    private String formattedTime() {
        return DateFormat.getTimeFormat(context).format(new Date());
    }

    private int currentMode() {
        try {
            return context.getSystemService(AudioManager.class).getRingerMode();
        } catch (SecurityException | UnsupportedOperationException unavailable) {
            return AudioManager.RINGER_MODE_NORMAL;
        }
    }

    private boolean hasAlarm() {
        try {
            return context.getSystemService(AlarmManager.class).getNextAlarmClock() != null;
        } catch (SecurityException | UnsupportedOperationException unavailable) {
            return false;
        }
    }

    @Override public void onReceive(Context c, Intent event) {
        String action = event.getAction();
        if (AudioManager.RINGER_MODE_CHANGED_ACTION.equals(action)) {
            if (!plan.sound()) return;
            int now = event.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1);
            if (now < 0) now = currentMode();
            if (mode == now) return;
            mode = now;
        } else if (AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED.equals(action)) {
            if (!plan.alarm()) return;
            boolean now = hasAlarm();
            if (alarm == now) return;
            alarm = now;
        } else if (plan.clock()) {
            String now = formattedTime();
            if (time.equals(now)) return;
            time = now;
        } else if (plan.shift()) {
            long now = SystemClock.elapsedRealtime() / 120000;
            if (shiftStep == now) return;
            shiftStep = now;
        } else return;
        changed.run();
    }
}
