package io.github.jihtsan.oneuibar;

import static android.view.WindowManager.LayoutParams;

import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;

import java.util.*;

public final class BarService extends Service {
    private static final String CHANNEL = "one-ui-bar", STOP = "stop";
    static boolean active;
    static boolean restored;
    static final java.util.Set<Runnable> serviceObservers = new java.util.HashSet<>();
    private static final String DATA_SIM_CHANGED =
            "android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED";
    static final java.util.Set<Runnable> inkObservers = new java.util.HashSet<>();
    static int detectedInk = StatusAppearance.UNKNOWN;
    private Prefs prefs;
    private WindowManager manager;
    private Indicator indicator;
    private boolean registered;
    private void notifyState() {
        for (Runnable observer : serviceObservers) observer.run();
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener changes =
            (p, k) -> {
                if ("edited_slots".equals(k) || BarOverrides.journalKey(k)) return;
                if (indicator != null) indicator.requestUpdate();
            };
    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent event) {
            if (indicator == null) return;
            String action = event.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                indicator.pause();
                return;
            }
            if (indicator.enabled && indicator.plan.compact() && (DATA_SIM_CHANGED.equals(action)
                    || android.telephony.SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED.equals(action)
                    || Intent.ACTION_AIRPLANE_MODE_CHANGED.equals(action))) {
                indicator.radios.checkSubscription();
            }
            indicator.requestUpdate();
        }
    };

    @Override
    public int onStartCommand(Intent request, int flags, int id) {
        if ((request != null && STOP.equals(request.getAction()))
                || !Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (active) {
            indicator.requestUpdate();
            return START_STICKY;
        }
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
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        for (String action :
                List.of(
                        Intent.ACTION_SCREEN_OFF,
                        DATA_SIM_CHANGED,
                        PowerManager.ACTION_POWER_SAVE_MODE_CHANGED,
                        AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED,
                        NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED,
                        android.media.AudioManager.RINGER_MODE_CHANGED_ACTION,
                        android.nfc.NfcAdapter.ACTION_ADAPTER_STATE_CHANGED,
                        android.net.ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED,
                        Intent.ACTION_TIME_CHANGED,
                        Intent.ACTION_TIMEZONE_CHANGED,
                        Intent.ACTION_DATE_CHANGED,
                        android.telephony.SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED,
                        Intent.ACTION_AIRPLANE_MODE_CHANGED,
                        Intent.ACTION_USER_PRESENT)) filter.addAction(action);
        registerReceiver(events, filter, RECEIVER_NOT_EXPORTED);
        registered = true;
        indicator.requestUpdate();
        notifyState();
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
            indicator.requestUpdate();
        }
    }

    @Override
    public void onDestroy() {
        active = false;
        if (registered) unregisterReceiver(events);
        if (prefs != null) prefs.p.unregisterOnSharedPreferenceChangeListener(changes);
        restored = NativeIcons.restore(this);
        if (indicator != null) {
            indicator.pause();
            indicator.appearance.dispose();
            if (indicator.isAttachedToWindow()) manager.removeViewImmediate(indicator);
        }
        indicator = null;
        notifyState();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    protected void dump(java.io.FileDescriptor fd, java.io.PrintWriter out, String[] args) {
        if (indicator != null) {
            out.println(indicator.appearance.diagnostics());
            out.println(indicator.radios.diagnostics());
            out.println("indicator: visible=" + indicator.enabled + " draws=" + indicator.draws
                    + " sync=" + indicator.synced + " " + indicator.plan + " " + indicator.clock
                    + " " + indicator.row + " " + indicator.measured);
        }
    }

    private final class Indicator extends View {
        float dp = getResources().getDisplayMetrics().density;
        private final Ring ring = new Ring();
        private final RowPainter painter = new RowPainter();
        private final RowSignals signals = new RowSignals(BarService.this, this::requestUpdate);
        private final ModeIcon mode = new ModeIcon(BarService.this, this::requestUpdate);
        private final TrafficMonitor traffic = new TrafficMonitor(this);
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF iconRect = new RectF();
        private Bitmap[] notices;
        private boolean custom;
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RadioMonitor radios = new RadioMonitor(BarService.this, this::invalidate);
        private IndicatorPlan plan = IndicatorPlan.NONE;
        private boolean enabled, framePending, saving, synced, observing;
        private int draws, level, status = BatteryManager.BATTERY_STATUS_UNKNOWN;
        private float cx, cy;
        private String label = "";
        private ClockPosition clock;
        private LayoutItem.Row row = LayoutItem.Row.EMPTY;
        private float rowY;
        private SamsungBounds measured = SamsungBounds.NONE;
        private final Runnable frame = () -> {
            framePending = false;
            if (enabled) invalidate();
        };
        private final BroadcastReceiver battery = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (!enabled) return;
                level = Geometry.charge(intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0),
                        intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
                invalidate();
            }
        };
        private final android.database.ContentObserver system = new android.database.ContentObserver(
                new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean selfChange) { if (enabled) requestUpdate(); }
        };
        private final DynamicInk appearance = new DynamicInk(BarService.this, ink -> {
            if (detectedInk == ink) return;
            detectedInk = ink;
            for (Runnable observer : inkObservers) observer.run();
            invalidate();
        }, this::boundsChanged);

        private void boundsChanged(SamsungBounds next, Bitmap[] icons) {
            if (!enabled || (measured.equals(next) && notices == null && icons == null)) return;
            if (getSystemService(KeyguardManager.class).isKeyguardLocked()) {
                pause();
                return;
            }
            measured = next;
            notices = icons;
            arrange();
        }

        private final Runnable update = this::refresh;
        private final Runnable tick = this::updateTime;
        private WindowInsets lastInsets;

        void requestUpdate() {
            removeCallbacks(update);
            post(update);
        }

        private void updateTime() {
            removeCallbacks(tick);
            if (enabled && synced && custom) {
                label = plan.format().format(java.time.LocalDateTime.now());
                postDelayed(tick, plan.format().nextTick(System.currentTimeMillis()));
            } else label = "";
            if (!label.isEmpty()) positionClock();
            else clock = null;
            invalidate();
        }

        private void cancelFrame() {
            if (framePending) removeCallbacks(frame);
            framePending = false;
        }

        void pause() {
            removeCallbacks(update);
            cancelFrame();
            if (!enabled) return;
            enabled = false;
            removeCallbacks(tick);
            measured = SamsungBounds.NONE;
            notices = null;
            traffic.configure(false, false);
            signals.stop();
            signals.watchNetwork(false);
            mode.configure(false);
            unregisterReceiver(battery);
            if (observing) getContentResolver().unregisterContentObserver(system);
            observing = false;
            plan = IndicatorPlan.NONE;
            if (active) NativeIcons.restore(BarService.this);
            appearance.hide();
            radios.configure(plan);
            invalidate();
        }

        Indicator() {
            super(BarService.this);
            text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            text.setFontFeatureSettings("tnum");
            setOnApplyWindowInsetsListener(
                    (v, insets) -> {
                        if (!insets.equals(lastInsets)) {
                            lastInsets = insets;
                            requestUpdate();
                        }
                        return insets;
                    });
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            requestUpdate();
        }

        @Override
        public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            if (visible) requestUpdate();
            else pause();
        }

        @Override
        protected void onDetachedFromWindow() {
            pause();
            super.onDetachedFromWindow();
        }

        void refresh() {
            if (!isAttachedToWindow() || !active || indicator != this) return;
            if (!Settings.canDrawOverlays(BarService.this)) {
                stopSelf();
                return;
            }
            PowerManager power = getSystemService(PowerManager.class);
            WindowInsets insets = getRootWindowInsets();
            boolean landscape = getResources().getConfiguration().orientation
                    == Configuration.ORIENTATION_LANDSCAPE;
            if (!power.isInteractive() || getSystemService(KeyguardManager.class).isKeyguardLocked()
                    || !isShown() || getWindowVisibility() != VISIBLE
                    || (landscape && prefs.on("landscape"))
                    || (prefs.on("fullscreen") && insets != null
                            && !insets.isVisible(WindowInsets.Type.statusBars()))) {
                pause();
                return;
            }
            if (!enabled) {
                enabled = true;
                registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                        RECEIVER_NOT_EXPORTED);
            }
            dp = getResources().getDisplayMetrics().density;
            saving = power.isPowerSaveMode();
            if (!observing) {
                try {
                    getContentResolver().registerContentObserver(Settings.System.getUriFor("simple_status_bar"), false, system);
                    getContentResolver().registerContentObserver(Settings.Secure.getUriFor("icon_blacklist"), false, system);
                    observing = true;
                } catch (SecurityException unavailable) {
                    getContentResolver().unregisterContentObserver(system);
                }
            }
            plan = new IndicatorPlan(prefs.time(), BarOverrides.noticesOn(BarService.this),
                    prefs.status(), prefs.duo(), prefs.clock());
            mode.configure(plan.compact() || !plan.status());
            if (!plan.customClock() || !plan.notifications()) notices = null;
            signals.watchNetwork(plan.compact());
            signals.configure(plan.compact() && plan.status() && NativeIcons.allowed(BarService.this));
            if (prefs.compact()) cancelFrame();
            int rotation = getDisplay().getRotation();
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
            arrange();
            appearance.geometryChanged();
        }

        private float barHeight() {
            WindowInsets insets = getRootWindowInsets();
            float height = insets == null ? 0 :
                    insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top / dp;
            return height > 0 ? height : 40;
        }

        private void arrange() {
            if (!enabled || getWidth() == 0) return;
            var active = EnumSet.noneOf(LayoutItem.class);
            row = LayoutItem.Row.EMPTY;
            boolean allowed = NativeIcons.allowed(BarService.this);
            boolean speed = BarOverrides.speed(BarService.this,
                    allowed && (!plan.status() || plan.compact()));
            if (plan.compact()) {
                if (plan.status() && speed && measured.speed() == 0 && !mode.speed)
                    active.add(LayoutItem.SPEED);
                active.add(LayoutItem.DUO);
                if (allowed && plan.status()) active.addAll(signals.visible(mode.sleep(), saving));
                float height = barHeight();
                float size = Math.min(height * .86f, Math.min(34, prefs.number("compact_size", 26)));
                rowY = Math.min(height - size / 2, height * .55f);
                var safety = new WindowSafety(this, manager.getCurrentWindowMetrics().getWindowInsets(),
                        measured, mode, allowed, height);
                var room = safety.right(rowY, size);
                row = LayoutItem.fit(active, room, 15, size, 5);
                if (row.restore()) active.clear();
            }
            boolean follow = plan.customClock() && plan.notifications();
            boolean ready = notices != null && measured.width() == getWidth();
            boolean taken = BarOverrides.notices(BarService.this,
                    follow && ready && allowed, this::requestUpdate);
            custom = plan.customClock() && (!follow || taken);
            var display = custom ? plan : plan.nativeClock();
            synced = NativeIcons.sync(BarService.this, display.hiddenSlots(active));
            if (!synced) {
                NativeIcons.restore(BarService.this);
                if (allowed) row = LayoutItem.Row.EMPTY;
            }
            traffic.configure(row.items().stream().anyMatch(p -> p.item() == LayoutItem.SPEED), true);
            radios.configure(row.items().isEmpty() ? IndicatorPlan.NONE : plan);
            updateTime();
            if (!plan.compact() && clock == null && !follow) {
                appearance.hide();
                return;
            }
            boolean hasRow = !row.items().isEmpty();
            float x = hasRow ? row.items().get(row.items().size() - 1).center() : clock == null ? 0 : clock.x();
            float y = hasRow ? rowY : clock == null ? 0 : clock.y();
            appearance.show(Math.round(x * dp), Math.round(y * dp), prefs.smart() && (hasRow || clock != null),
                    "samsung".equalsIgnoreCase(Build.MANUFACTURER), follow && allowed);
        }

        private void positionClock() {
            WindowInsets insets = getRootWindowInsets();
            float height = barHeight();
            float left = 12;
            float end = getWidth() / (2 * dp) - 24;
            if (insets != null) {
                var cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    left = Math.max(left, cutout.getSafeInsetLeft() / dp + 4);
                    for (Rect r : cutout.getBoundingRects()) {
                        if (r.top >= height * dp || r.left >= getWidth()/2) continue;
                        if (r.right < getWidth()/4) left = Math.max(left, r.right / dp + 4);
                        else end = Math.min(end, r.left / dp - 8);
                    }
                }
                var corner = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT);
                if (corner != null) left = Math.max(left, corner.getRadius() / dp * .42f);
                Rect privacy = insets.getPrivacyIndicatorBounds();
                if (privacy != null && privacy.left < getWidth()/2) left = Math.max(left, privacy.right / dp + 3);
            }
            text.setTextSize(100);
            clock = ClockPosition.place(left, end, height, text.measureText(label) / 100f,
                    notices == null ? 0 : notices.length);
            text.setTextSize(clock.font() * dp);
        }

        private void drawNotices(Canvas canvas, int ink) {
            if (notices == null) return;
            float y = clock.y() * dp;
            float x = clock.iconsX() * dp;
            iconPaint.setColor(ink);
            for (int i = 0; i < clock.count(); i++) {
                float center = x + ClockPosition.STEP * dp / 2;
                Bitmap image = notices[i];
                if (image == null) canvas.drawCircle(center, y, 2 * dp, iconPaint);
                else {
                    float r = 7 * dp;
                    iconRect.set(center - r, y - r, center + r, y + r);
                    iconPaint.setColorFilter(new PorterDuffColorFilter(ink, PorterDuff.Mode.SRC_IN));
                    canvas.drawBitmap(image, null, iconRect, iconPaint);
                    iconPaint.setColorFilter(null);
                }
                x += ClockPosition.STEP * dp;
            }
            if (clock.overflow()) canvas.drawCircle(x + 3 * dp, y, 2 * dp, iconPaint);
        }

        @Override protected void onDraw(Canvas c) {
            if (!enabled) return;
            draws++;
            if (!row.items().isEmpty() || clock != null) {
                int ink = prefs.compactInk(getResources().getConfiguration().isNightModeActive());
                if (!row.items().isEmpty())
                    painter.draw(c, prefs, row.items(), radios.snapshot(level, status, saving), ink,
                            rowY * dp, dp, signals.vibrate, traffic.reading);
                if (clock != null && clock.font() > 0) {
                    text.setColor(ink);
                    c.drawText(label, clock.x() * dp, clock.y() * dp - (text.ascent() + text.descent()) / 2, text);
                    drawNotices(c, ink);
                }
            }
            if (prefs.compact()) return;
            boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING;
            int motion = IndicatorPlan.motion(prefs.number("anim", 0), charging, level, saving,
                    ValueAnimator.areAnimatorsEnabled());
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
                    motion);
            if (motion == 2) cancelFrame();
            else if (!framePending) {
                framePending = true;
                postOnAnimationDelayed(frame, motion == 0 ? 40 : 80);
            }
        }
    }
}
