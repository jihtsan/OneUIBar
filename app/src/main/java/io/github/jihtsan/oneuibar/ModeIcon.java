package io.github.jihtsan.oneuibar;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import java.util.Arrays;

/** Samsung Modes and Routines owns the native "mode" slot independently of Do Not Disturb. */
final class ModeIcon extends ContentObserver {
    private static final String ENABLED = "mode_enabled";
    private static final String ID = "mode_id";
    private final Context context;
    private final Runnable update;
    private boolean watching, visible, sleep;
    static final String SPEED = "quickstar_indicator_show_netspeed";
    boolean speed;

    ModeIcon(Context context, Runnable update) {
        super(new Handler(Looper.getMainLooper()));
        this.context = context;
        this.update = update;
    }

    @Override public void onChange(boolean selfChange) {
        if (watching) update.run();
    }

    void configure(boolean rightSide) {
        boolean needed = rightSide && "samsung".equalsIgnoreCase(Build.MANUFACTURER);
        ContentResolver resolver = context.getContentResolver();
        if (!needed) {
            if (watching) resolver.unregisterContentObserver(this);
            watching = false;
            visible = sleep = speed = false;
            return;
        }
        if (!watching) {
            try {
                resolver.registerContentObserver(Settings.Secure.getUriFor(SPEED), false, this);
                resolver.registerContentObserver(Settings.Global.getUriFor(ENABLED), false, this);
                resolver.registerContentObserver(Settings.Global.getUriFor(ID), false, this);
                resolver.registerContentObserver(Settings.Secure.getUriFor("icon_blacklist"), false, this);
                watching = true;
            } catch (SecurityException denied) {
                resolver.unregisterContentObserver(this);
            }
        }
        try {
            speed = Settings.Secure.getInt(resolver, SPEED, 0) == 1;
        } catch (SecurityException unavailable) {
            speed = false;
        }
        try {
            visible = Settings.Global.getInt(resolver, ENABLED, 0) == 1;
        } catch (SecurityException unavailable) {
            visible = false;
        }
        sleep = false;
        if (visible) {
            try {
                // The mode slot is shared. Unknown IDs must retain their native icon.
                sleep = watching && "100".equals(Settings.Global.getString(resolver, ID));
            } catch (SecurityException unavailable) {
                // Keep native mode avoidance when the firmware restricts the ID.
            }
            try {
                visible = !Arrays.asList(NativeIcons.read(context).split(",")).contains("mode");
            } catch (SecurityException unavailable) {
                // Without a readable blacklist, preserve space for the system icon.
            }
        }
    }

    boolean sleep() { return sleep; }

    boolean needsInset(boolean managed) { return visible && !(managed && sleep); }

    String diagnostics() { return "mode: watching=" + watching + " visible=" + visible + " sleep=" + sleep; }
}
