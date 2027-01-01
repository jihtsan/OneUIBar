package io.github.jihtsan.oneuibar;

import static android.view.WindowManager.LayoutParams;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;

import java.util.List;

public final class BarService extends Service {
    private static final String CHANNEL = "one-ui-bar", STOP = "stop";
    static boolean active;
    static final java.util.Set<Runnable> inkObservers = new java.util.HashSet<>();
    static int detectedInk = StatusAppearance.UNKNOWN;
    private Prefs prefs;
    private WindowManager manager;
    private Indicator indicator;
    private boolean registered;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SharedPreferences.OnSharedPreferenceChangeListener changes =
            (p, k) -> {
                if (k != null && k.equals("edited_slots")) return;
                if (indicator != null) {
                    if (k != null && (k.startsWith("hide_") || k.equals("style")) && !NativeIcons.sync(this, true))
                        android.widget.Toast.makeText(
                                        this, "图标设置失败，请检查授权", android.widget.Toast.LENGTH_LONG)
                                .show();
                    indicator.refresh();
                }
            };
    private final BroadcastReceiver events =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (indicator == null) return;
                    if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                        indicator.level =
                                Geometry.charge(
                                        intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0),
                                        intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                        indicator.temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                        indicator.status = intent.getIntExtra(BatteryManager.EXTRA_STATUS,
                                BatteryManager.BATTERY_STATUS_UNKNOWN);
                    }
                    indicator.refresh();
                }
            };

    @Override
    public int onStartCommand(Intent request, int flags, int id) {
        if ((request != null && STOP.equals(request.getAction()))
                || !Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (active) return START_STICKY;
        prefs = new Prefs(this);
        manager = getSystemService(WindowManager.class);
        NotificationManager notices = getSystemService(NotificationManager.class);
        notices.createNotificationChannel(
                new NotificationChannel(CHANNEL, "状态指示器", NotificationManager.IMPORTANCE_LOW));
        int behavior = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open =
                PendingIntent.getActivity(this, 11, new Intent(this, MainActivity.class), behavior);
        PendingIntent stop =
                PendingIntent.getService(
                        this, 12, new Intent(this, BarService.class).setAction(STOP), behavior);
        Notification n =
                new Notification.Builder(this, CHANNEL)
                        .setContentTitle("One UI Bar")
                        .setContentText("状态指示器运行中 · 点按设置")
                        .setSmallIcon(R.drawable.small)
                        .setOngoing(true)
                        .setContentIntent(open)
                        .addAction(new Notification.Action.Builder(null, "停用并还原", stop).build())
                        .build();
        try {
            startForeground(45, n);
            indicator = new Indicator();
            LayoutParams window =
                    new LayoutParams(
                            LayoutParams.MATCH_PARENT,
                            overlayHeight(),
                            LayoutParams.TYPE_APPLICATION_OVERLAY,
                            LayoutParams.FLAG_NOT_FOCUSABLE
                                    | LayoutParams.FLAG_NOT_TOUCHABLE
                                    | LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                            PixelFormat.TRANSLUCENT);
            window.setTitle("One UI Bar");
            window.gravity = Gravity.TOP | Gravity.START;
            window.setFitInsetsTypes(0);
            window.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            // Keep this passive window below Android's pass-through opacity threshold.
            window.alpha =
                    Math.min(
                            .79f,
                            getSystemService(android.hardware.input.InputManager.class)
                                    .getMaximumObscuringOpacityForTouch());
            manager.addView(indicator, window);
            active = true;
        } catch (RuntimeException ex) {
            stopSelf();
            return START_NOT_STICKY;
        }
        prefs.p.registerOnSharedPreferenceChangeListener(changes);
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        for (String action :
                List.of(
                        Intent.ACTION_SCREEN_ON,
                        Intent.ACTION_SCREEN_OFF,
                        Intent.ACTION_TIME_TICK,
                        PowerManager.ACTION_POWER_SAVE_MODE_CHANGED,
                        NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED,
                        android.telephony.SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED,
                        Intent.ACTION_AIRPLANE_MODE_CHANGED,
                        Intent.ACTION_CONFIGURATION_CHANGED,
                        Intent.ACTION_USER_PRESENT)) filter.addAction(action);
        registerReceiver(events, filter, RECEIVER_NOT_EXPORTED);
        registered = true;
        NativeIcons.sync(this, true);
        return START_STICKY;
    }

    private int overlayHeight() {
        int rotation = getDisplayRotation();
        return rotation == Surface.ROTATION_0
                ? Math.round(112 * indicator.dp)
                : LayoutParams.MATCH_PARENT;
    }

    private int getDisplayRotation() {
        return getSystemService(android.hardware.display.DisplayManager.class)
                .getDisplay(Display.DEFAULT_DISPLAY)
                .getRotation();
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (indicator != null && indicator.isAttachedToWindow()) {
            LayoutParams params = (LayoutParams) indicator.getLayoutParams();
            params.height = overlayHeight();
            manager.updateViewLayout(indicator, params);
            indicator.post(indicator.update);
        }
    }

    @Override
    public void onDestroy() {
        active = false;
        ui.removeCallbacksAndMessages(null);
        if (registered) unregisterReceiver(events);
        if (prefs != null) prefs.p.unregisterOnSharedPreferenceChangeListener(changes);
        NativeIcons.sync(this, false);
        if (indicator != null) {
            indicator.appearance.dispose();
            indicator.radios.stop();
            if (indicator.isAttachedToWindow()) manager.removeViewImmediate(indicator);
        }
        indicator = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    protected void dump(java.io.FileDescriptor fd, java.io.PrintWriter out, String[] args) {
        if (indicator != null) out.println(indicator.appearance.diagnostics());
    }

    private final class Indicator extends View {
        final float dp = getResources().getDisplayMetrics().density;
        final Ring ring = new Ring();
        final StatusStrip strip = new StatusStrip(BarService.this);
        private int level, temp = -1;
        private int status = BatteryManager.BATTERY_STATUS_UNKNOWN;
        private boolean enabled;
        private final CompactGlyph glyph = new CompactGlyph();
        private final RadioMonitor radios = new RadioMonitor(BarService.this, this::invalidate);
        private boolean saving, dnd;
        private final DynamicInk appearance = new DynamicInk(BarService.this, ink -> {
            if (detectedInk == ink) return;
            detectedInk = ink;
            for (Runnable observer : inkObservers) observer.run();
            invalidate();
        });
        private float cx, cy;
        private final Runnable update = this::refresh;

        Indicator() {
            super(BarService.this);
            setOnApplyWindowInsetsListener(
                    (v, insets) -> {
                        post(update);
                        return insets;
                    });
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            post(update);
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(update);
            super.onDetachedFromWindow();
        }

        void refresh() {
            ui.removeCallbacks(update);
            if (!isAttachedToWindow() || !active || indicator != this) return;
            if (!Settings.canDrawOverlays(BarService.this)) {
                stopSelf();
                return;
            }
            WindowInsets insets = getRootWindowInsets();
            int rotation = getDisplay().getRotation();
            boolean landscape = getWidth() > manager.getCurrentWindowMetrics().getBounds().height();
            enabled =
                    getSystemService(PowerManager.class).isInteractive()
                            && (!landscape || !prefs.on("landscape"))
                            && (!prefs.on("fullscreen")
                                    || insets == null
                                    || insets.isVisible(WindowInsets.Type.statusBars()));
            if (!enabled || !prefs.compact() || !prefs.smart()) appearance.hide();
            if (enabled && prefs.compact()) {
                saving = getSystemService(PowerManager.class).isPowerSaveMode();
                int filter = getSystemService(NotificationManager.class).getCurrentInterruptionFilter();
                dnd = filter != NotificationManager.INTERRUPTION_FILTER_ALL
                        && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
                if (prefs.smart()) {
                    // The anti-burn-in offset is cosmetic. It must not cause policy reads.
                    Geometry.Center point = compactCenter(-1);
                    appearance.show(Math.round(point.x() * dp), Math.round(point.y() * dp));
                }
                radios.start();
                invalidate();
                return;
            }
            radios.stop();
            float x = getWidth() / 2f, y = dp * 20;
            DisplayCutout cutout =
                    manager.getCurrentWindowMetrics().getWindowInsets().getDisplayCutout();
            if (cutout != null && !cutout.getBoundingRects().isEmpty()) {
                Rect hole = cutout.getBoundingRects().get(0);
                x = hole.exactCenterX();
                y = hole.exactCenterY();
            } else rotation = Surface.ROTATION_0;
            Geometry.Center origin =
                    Geometry.place(x, y, rotation, prefs.x() * dp / 4, prefs.y() * dp / 4);
            cx = origin.x();
            cy = origin.y();
            if (enabled && prefs.on("strip")) {
                try {
                    strip.sample(prefs, level, temp, dp);
                } catch (RuntimeException unavailable) {
                    prefs.set("strip", false);
                }
                ui.postDelayed(update, 4000);
            }
            invalidate();
        }

        private Geometry.Center compactCenter(long minute) {
            return CompactState.place(getWidth() / dp, getHeight() / dp,
                    prefs.number("compact_size", 32), prefs.number("compact_edge", 98), prefs.number("compact_top", 22),
                    prefs.number("compact_side", 1) == 1, dnd && !prefs.on("ignore_dnd"),
                    minute);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (!enabled) return;
            if (prefs.compact()) {
                float size = prefs.number("compact_size", 32);
                Geometry.Center center = compactCenter(
                        prefs.on("fixed") ? -1 : SystemClock.elapsedRealtime() / 60000);
                glyph.draw(c, center.x() * dp, center.y() * dp, size * dp,
                        radios.snapshot(level, status, saving), prefs.on("digits"),
                        prefs.compactInk(getResources().getConfiguration().isNightModeActive()));
                return;
            }
            boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING;
            float r = prefs.radius() * dp / 4;
            ring.draw(
                    c,
                    cx,
                    cy,
                    r,
                    prefs.stroke() * dp / 4,
                    prefs.accent(),
                    level,
                    charging,
                    prefs.number("anim", 0));
            if (prefs.on("strip")) strip.paint(c, prefs, dp, cy, r);
            if (charging && prefs.number("anim", 0) != 2) postInvalidateDelayed(42);
        }
    }
}
