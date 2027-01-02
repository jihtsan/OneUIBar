package io.github.jihtsan.oneuibar;

import android.content.Context;
import android.provider.Settings;

/** Only the main thread changes these temporary Samsung preferences. Journal before writing. */
final class BarOverrides {
    private static final String NOTICES = "restore_notice_style", SPEED = "restore_speed";
    private static boolean writing, requested;
    private static Runnable changed;

    static boolean journalKey(String key) { return NOTICES.equals(key) || SPEED.equals(key); }

    static boolean pending(Context context) {
        var p = new Prefs(context).p;
        return writing || p.contains(NOTICES) || p.contains(SPEED);
    }

    static boolean noticesOn(Context context) {
        return new Prefs(context).p.contains(NOTICES) || NativeIcons.notificationStyle(context) != 2;
    }

    static boolean disableNotices(Context context) {
        var p = new Prefs(context).p;
        if (!p.contains(NOTICES) || writing || NativeIcons.notificationStyle(context) != 2) return false;
        requested = false;
        return p.edit().remove(NOTICES).commit();
    }

    static boolean notices(Context context, boolean take, Runnable refresh) {
        requested = take;
        changed = take ? refresh : null;
        var prefs = new Prefs(context).p;
        int actual = NativeIcons.notificationStyle(context);
        int saved = prefs.getInt(NOTICES, -1);
        if (writing) return take && actual == 2 && saved >= 0;
        if (take && actual == 2) return saved >= 0;
        if (!take && saved < 0) return false;
        if (!take && actual != 2 && actual >= 0) {
            prefs.edit().remove(NOTICES).apply();
            return false;
        }
        if (actual < 0 || actual > 3 || !DynamicInk.allowed()) return false;
        if (take && !prefs.edit().putInt(NOTICES, actual).commit()) return false;
        writing = true;
        var app = context.getApplicationContext();
        GrantFlow.temporary(app, take ? 2 : saved, ok -> {
            writing = false;
            int current = NativeIcons.notificationStyle(app);
            if (current != 2 && current >= 0)
                prefs.edit().remove(NOTICES).apply();
            if (requested != take) notices(app, requested, changed);
            if (ok && changed != null) changed.run();
        });
        return false;
    }

    static boolean speed(Context context, boolean take) {
        var prefs = new Prefs(context).p;
        boolean saved = prefs.getBoolean(SPEED, false);
        if (!saved && !take) return false;
        var resolver = context.getContentResolver();
        try {
            int value = Settings.Secure.getInt(resolver, ModeIcon.SPEED, -1);
            if (take) {
                if (value == 0) return saved;
                if (value != 1 || !NativeIcons.allowed(context)) return false;
                if (!saved && !prefs.edit().putBoolean(SPEED, true).commit()) return false;
                if (Settings.Secure.putInt(resolver, ModeIcon.SPEED, 0)
                        && Settings.Secure.getInt(resolver, ModeIcon.SPEED, -1) == 0) return true;
            } else if (value == 0 && !Settings.Secure.putInt(resolver, ModeIcon.SPEED, 1)) return false;
            prefs.edit().remove(SPEED).apply();
        } catch (SecurityException denied) {
            // Retain the journal for a later restore attempt.
        }
        return false;
    }

    static void restore(Context context) {
        notices(context, false, null);
        speed(context, false);
    }
}
