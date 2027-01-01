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
    private final Context context;
    private final Runnable update;
    private boolean watching, visible;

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
            visible = false;
            return;
        }
        if (!watching) {
            try {
                resolver.registerContentObserver(Settings.Global.getUriFor(ENABLED), false, this);
                resolver.registerContentObserver(Settings.Secure.getUriFor("icon_blacklist"), false, this);
                watching = true;
            } catch (SecurityException denied) {
                resolver.unregisterContentObserver(this);
            }
        }
        try {
            visible = Settings.Global.getInt(resolver, ENABLED, 0) == 1;
        } catch (SecurityException unavailable) {
            visible = false;
        }
        if (visible) {
            try {
                visible = !Arrays.asList(NativeIcons.read(context).split(",")).contains("mode");
            } catch (SecurityException unavailable) {
                // Without a readable blacklist, preserve space for the system icon.
            }
        }
    }

    boolean visible() { return visible; }

    String diagnostics() { return "mode: watching=" + watching + " visible=" + visible; }
}
