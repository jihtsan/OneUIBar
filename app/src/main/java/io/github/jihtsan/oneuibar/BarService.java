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

import java.util.List;
import java.util.Set;

public final class BarService extends Service {
    private static final String CHANNEL = "one-ui-bar", STOP = "stop";
    static boolean active;
    record DisplayPlan(SafeArea.Result area, LayoutItem.Row row, String details) {}
    static DisplayPlan preview;
    static final Set<Runnable> layoutObservers = new java.util.HashSet<>();
    private static void publish(DisplayPlan next) {
        if (java.util.Objects.equals(preview, next)) return;
        preview = next;
        for (Runnable observer : layoutObservers) observer.run();
    }
    static boolean restored;
    static final java.util.Set<Runnable> serviceObservers = new java.util.HashSet<>();
    private static final String DATA_SIM_CHANGED =
            "android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED";
    static final java.util.Set<Runnable> inkObservers = new java.util.HashSet<>();
    static int detectedInk = StatusAppearance.UNKNOWN;
    private Prefs prefs;
    private Set<LayoutItem> keptNative;

    private void syncIcons() {
        keptNative = null;
        indicator.independentReleased = false;
        if (!prefs.layout()) applyIcons(Set.of());
        indicator.requestUpdate();
    }

    private boolean applyIcons(Set<LayoutItem> keep) {
        if (NativeIcons.sync(this, true, keep)) return true;
        android.widget.Toast.makeText(this, "图标设置失败，请检查系统图标权限",
                android.widget.Toast.LENGTH_LONG).show();
        return false;
    }

    private WindowManager manager;
    private Indicator indicator;
    private boolean registered;
    private void notifyState() {
        for (Runnable observer : serviceObservers) observer.run();
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener changes =
            (p, k) -> {
                if (k != null && k.equals("edited_slots")) return;
                if (indicator != null) {
                    if (k == null || k.startsWith("hide_") || k.equals("style") || k.equals("layout"))
                        syncIcons();
                    else indicator.requestUpdate();
                }
            };
    private final BroadcastReceiver events =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (indicator == null) return;
                    String action = intent.getAction();
                    if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                        indicator.pause();
                    } else if (DATA_SIM_CHANGED.equals(action)
                            || android.telephony.SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED.equals(action)
                            || Intent.ACTION_AIRPLANE_MODE_CHANGED.equals(action)) {
                        if (indicator.enabled && indicator.managed && Intent.ACTION_AIRPLANE_MODE_CHANGED.equals(action)) {
                            indicator.signals.updateAirplane();
                            indicator.contentChanged();
                        }
                        indicator.appearance.geometryChanged();
                        if (indicator.plan.cell()) {
                            indicator.radios.checkSubscription();
                            indicator.contentChanged();
                        }
                    } else if (!NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED.equals(action)
                            || (!indicator.watchingDnd && indicator.needsDnd())) {
                        indicator.requestUpdate();
                    }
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
            syncIcons();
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
                        android.net.ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED,
                        android.nfc.NfcAdapter.ACTION_ADAPTER_STATE_CHANGED,
                        Intent.ACTION_HEADSET_PLUG,
                        android.location.LocationManager.MODE_CHANGED_ACTION,
                        NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED,
                        android.telephony.SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED,
                        Intent.ACTION_AIRPLANE_MODE_CHANGED,
                        Intent.ACTION_USER_PRESENT)) filter.addAction(action);
        registerReceiver(events, filter, RECEIVER_NOT_EXPORTED);
        registered = true;
        syncIcons();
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
            out.println(indicator.modeIcon.diagnostics());
            if (preview != null) out.println("layout: " + preview.details() + " " + preview.row()
                    + " speed=" + indicator.traffic.reading);
            out.println("indicator: visible=" + indicator.enabled + " draws=" + indicator.draws
                    + " managed=" + indicator.managed + " stripLayouts=" + indicator.stripLayouts + " animated=" + indicator.framePending
                    + " " + indicator.plan);
        }
    }

    private final class Indicator extends View {
        float dp = getResources().getDisplayMetrics().density;
        final Ring ring = new Ring();
        final StatusStrip strip = new StatusStrip();
        private IndicatorPlan plan = IndicatorPlan.NONE;
        private final StripEvents stripEvents = new StripEvents(BarService.this, this::contentChanged);
        private final RowSignals signals = new RowSignals(BarService.this, this::requestUpdate);
        private final RowPainter painter = new RowPainter();
        private boolean managed;
        private int draws, stripLayouts;
        private boolean enabled, framePending;
        private final Runnable frame = () -> {
            framePending = false;
            if (enabled) invalidate();
        };
        private final BroadcastReceiver battery = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (!enabled) return;
                int next = Geometry.charge(intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0),
                        intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                int heat = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                int state = intent.getIntExtra(BatteryManager.EXTRA_STATUS,
                        BatteryManager.BATTERY_STATUS_UNKNOWN);
                boolean changed = plan.batteryChanged(level, next, temp, heat, status, state);
                level = next;
                temp = heat;
                status = state;
                if (changed) contentChanged();
            }
        };
        private int level, temp = -1;
        private int status = BatteryManager.BATTERY_STATUS_UNKNOWN;
        private final TrafficMonitor traffic = new TrafficMonitor(this);
        private SamsungBounds measured = SamsungBounds.NONE, pendingBounds = SamsungBounds.NONE;
        private SafeArea.Band stripRoom = new SafeArea.Band(0, 0);
        private LayoutItem.Row row = new LayoutItem.Row(List.of(), Set.of(), false);
        private float rowY, drift;
        private boolean syncFailed, independentReleased;
        private Set<String> hidden = Set.of();
        private final Runnable releaseSpace = () -> acceptBounds(pendingBounds);

        private void acceptBounds(SamsungBounds value) {
            if (!enabled || measured.equals(value)) return;
            measured = value;
            reflow();
        }

        private void boundsChanged(SamsungBounds next) {
            if (!enabled) return;
            removeCallbacks(releaseSpace);
            if (next.width() != 0 && measured.width() == next.width()
                    && (measured.left() > next.left() || measured.right() > next.right())) {
                pendingBounds = next;
                acceptBounds(new SamsungBounds(next.width(), Math.max(measured.left(), next.left()),
                        Math.max(measured.right(), next.right()), Math.max(measured.speed(), next.speed())));
                postDelayed(releaseSpace, 400);
            } else acceptBounds(next);
        }
        private final RadioMonitor radios = new RadioMonitor(BarService.this, this::contentChanged);
        private final ModeIcon modeIcon = new ModeIcon(BarService.this, this::requestUpdate);
        private boolean saving, dnd, watchingDnd;
        // Some firmware restricts the interruption-filter broadcast to DND policy holders.
        private final android.database.ContentObserver dndChanges =
                new android.database.ContentObserver(new Handler(Looper.getMainLooper())) {
                    @Override public void onChange(boolean selfChange) {
                        if (enabled && watchingDnd) requestUpdate();
                    }
                };

        private void watchDnd(boolean needed) {
            if (needed == watchingDnd) return;
            if (!needed) {
                getContentResolver().unregisterContentObserver(dndChanges);
                watchingDnd = false;
                return;
            }
            try {
                getContentResolver().registerContentObserver(
                        Settings.Global.getUriFor("zen_mode"), false, dndChanges);
                watchingDnd = true;
            } catch (SecurityException unavailable) {
                // Keep the broadcast and the initial public NotificationManager reading.
            }
        }

        private final DynamicInk appearance = new DynamicInk(BarService.this, ink -> {
            if (detectedInk == ink) return;
            detectedInk = ink;
            for (Runnable observer : inkObservers) observer.run();
            invalidate();
        }, this::boundsChanged);
        private float cx, cy;
        private final Runnable update = this::refresh;
        private WindowInsets lastInsets;

        void requestUpdate() {
            removeCallbacks(update);
            post(update);
        }

        void contentChanged() {
            if (!enabled) return;
            if (plan.compact()) reflow();
            if (plan.strip()) {
                strip.layout(prefs, radios.snapshot(level, status, saving), stripEvents, temp, dp);
                stripLayouts++;
            }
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
            removeCallbacks(releaseSpace);
            traffic.configure(false, false);
            measured = SamsungBounds.NONE;
            publish(null);
            unregisterReceiver(battery);
            watchDnd(false);
            modeIcon.configure(false);
            // While the overlay is paused another mode can take over this shared slot.
            if (active && managed && keptNative != null && !keptNative.contains(LayoutItem.SLEEP)) {
                var keep = java.util.EnumSet.noneOf(LayoutItem.class);
                keep.addAll(keptNative);
                keep.add(LayoutItem.SLEEP);
                keptNative = applyIcons(keep) ? keep : null;
            }
            signals.stop();
            signals.watchNetwork(false);
            plan = IndicatorPlan.NONE;
            appearance.hide();
            radios.configure(plan);
            stripEvents.configure(plan);
            invalidate();
        }

        Indicator() {
            super(BarService.this);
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

        private boolean needsDnd() {
            return enabled && plan.compact() && (managed ? prefs.shows(LayoutItem.DND)
                    : !prefs.on("ignore_dnd") && prefs.number("compact_side", 1) == 1);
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
            if (!power.isInteractive() || !isShown() || getWindowVisibility() != VISIBLE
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
            managed = prefs.layout();
            modeIcon.configure(prefs.compact() || prefs.on("strip"));
            signals.watchNetwork(prefs.on("avoid") && (prefs.compact() || prefs.on("strip"))
                    && "samsung".equalsIgnoreCase(Build.MANUFACTURER));
            signals.configure(managed ? prefs : null);
            if (prefs.compact() || prefs.on("strip")) signals.readOptional();
            try {
                hidden = new java.util.HashSet<>(java.util.Arrays.asList(NativeIcons.read(BarService.this).split(",")));
            } catch (SecurityException unavailable) {
                hidden = new java.util.HashSet<>();
            }
            plan = managed ? IndicatorPlan.layout(prefs.on("fixed"), prefs.shows(LayoutItem.DUO),
                    prefs.shows(LayoutItem.ALARM), prefs.shows(LayoutItem.SOUND))
                    : IndicatorPlan.visible(prefs.compact(), prefs.on("strip"), prefs.on("fixed"), prefs::on);
            stripEvents.configure(plan);
            radios.configure(plan);
            boolean avoidDnd = needsDnd();
            watchDnd(avoidDnd);
            if (!plan.compact()) {
                traffic.configure(false, false);
                if (!plan.strip()) {
                    appearance.hide();
                    publish(null);
                }
            }
            if (plan.compact()) {
                cancelFrame();
                int filter = avoidDnd
                        ? getSystemService(NotificationManager.class).getCurrentInterruptionFilter()
                        : NotificationManager.INTERRUPTION_FILTER_ALL;
                dnd = filter != NotificationManager.INTERRUPTION_FILTER_ALL
                        && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
                reflow();
                appearance.geometryChanged();
                return;
            }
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
            if (plan.strip()) {
                reflow();
                appearance.geometryChanged();
            }
            contentChanged();
        }

        private void reflow() {
            if (!enabled || getWidth() <= 0 || (!plan.compact() && !plan.strip())) return;
            boolean measure = prefs.on("avoid") && "samsung".equalsIgnoreCase(Build.MANUFACTURER);
            float gap = managed ? prefs.number("row_gap", 5) : 5;
            var safety = new WindowSafety(this, prefs, measured, Math.max(2, gap));
            var keep = managed ? signals.keepNative(prefs, modeIcon.sleep()) : Set.<LayoutItem>of();
            safety.nativeBar(managed, modeIcon, dnd, saving, signals, keep, hidden, Math.max(2, gap));
            if (plan.strip()) {
                safety.ring(cx / dp, cy / dp, prefs.radius() / 4f + prefs.stroke() / 8f + 4);
                var area = safety.solve(prefs.number("top", 58), prefs.number("text", 12),
                        prefs.number("inset", 14), prefs.number("side", 1));
                stripRoom = area.room();
                publish(new DisplayPlan(area, new LayoutItem.Row(List.of(), Set.of(), false),
                        "指示栏可用 " + Math.round(stripRoom.width()) + " dp · " + area.reason()));
                appearance.show(0, 0, false, measure);
                invalidate();
                return;
            }
            boolean right = managed || prefs.number("compact_side", 1) == 1;
            float size = prefs.number("compact_size", 32);
            float icon = prefs.number("row_size", 15);
            float font = prefs.number("speed_font", 9);
            float half = Math.max(size / 2, managed && prefs.shows(LayoutItem.SPEED) ? font * 1.2f : 0);
            float edge = managed ? prefs.number("row_edge", 18) : prefs.number("compact_edge", 98);
            float top = Math.max(half + 1, prefs.number("compact_top", 22));
            var area = safety.solve(top, half, edge, right ? 1 : 0);
            var active = managed ? signals.visible(prefs, stripEvents, dnd, modeIcon.sleep(), saving)
                    : java.util.EnumSet.of(LayoutItem.DUO);
            active.removeAll(keep);
            boolean nativeSpeed = modeIcon.speed || (measured.width() == getWidth() && measured.speed() > 0)
                    || prefs.on("reserve_speed");
            if (nativeSpeed) active.remove(LayoutItem.SPEED);
            var room = area.room();
            if (!right && room.width() >= size) room = new SafeArea.Band(room.left(), room.left() + size);
            row = LayoutItem.fit(prefs.layoutOrder(), active, room, icon, size, painter.speedWidth(font),
                    gap, prefs.on("simplify"));
            if (managed) {
                Set<LayoutItem> desired = row.restore() ? java.util.EnumSet.allOf(LayoutItem.class) : keep;
                if (!desired.equals(keptNative) || !hidden.containsAll(LayoutItem.managedSlots(desired))
                        || !NativeIcons.allowed(BarService.this)) {
                    boolean ok = NativeIcons.sync(BarService.this, true, desired);
                    keptNative = ok ? desired : null;
                    syncFailed = !ok;
                    if (ok) hidden.addAll(LayoutItem.managedSlots(desired));
                    else NativeIcons.restore(BarService.this);
                }
                if (syncFailed) row = new LayoutItem.Row(List.of(), Set.copyOf(active), true);
            } else {
                if (row.restore() != independentReleased || syncFailed) {
                    syncFailed = !NativeIcons.sync(BarService.this, !row.restore(), Set.of());
                    if (!syncFailed) independentReleased = row.restore();
                }
            }
            long minute = SystemClock.elapsedRealtime() / 60000;
            rowY = top + (prefs.on("fixed") ? 0 : (minute / 6 % 3 - 1) * .5f);
            float free = 0;
            if (!row.items().isEmpty()) {
                var first = row.items().get(0);
                free = right ? first.center() - first.size() / 2 - room.left()
                        : area.room().right() - first.center() - first.size() / 2;
            }
            drift = prefs.on("fixed") ? 0 : SafeArea.drift(free, right, minute);
            traffic.configure(row.has(LayoutItem.SPEED), prefs.number("traffic", 0) == 1);
            String details = (right ? "右侧 " + Math.round(area.margin()) : "左侧 " + Math.round(room.left()))
                    + " dp · 可用 " + Math.round(room.width()) + " dp"
                    + (measure && measured.width() == getWidth() ? " · 实测" : " · 基础")
                    + (area.reason().isEmpty() ? "" : "\n" + area.reason());
            if (nativeSpeed && managed && prefs.shows(LayoutItem.SPEED)) details += "\n已为原生网速留位，暂停自绘网速";
            if (syncFailed) details += "\n系统图标同步失败，请重新授权并恢复";
            else if (row.restore()) details += "\n空间不足，已交还系统";
            else if (!row.omitted().isEmpty()) {
                var omitted = new java.util.StringJoiner("、");
                for (var item : row.omitted()) omitted.add(item.title);
                details += "\n空间不足，收起 " + omitted;
            }
            publish(new DisplayPlan(area, row, details));
            float point = room.right();
            for (var item : row.items()) {
                point = item.center();
                if (item.item() == LayoutItem.DUO) break;
            }
            appearance.show(Math.round(point * dp), Math.round(top * dp),
                    prefs.smart() && !row.items().isEmpty(), measure);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            if (!enabled) return;
            draws++;
            if (plan.compact()) {
                int ink = prefs.compactInk(getResources().getConfiguration().isNightModeActive());
                c.save();
                c.translate(drift * dp, 0);
                painter.draw(c, prefs, row.items(), radios.snapshot(level, status, saving), ink,
                        rowY * dp, dp, stripEvents.mode == android.media.AudioManager.RINGER_MODE_VIBRATE,
                        traffic.reading);
                c.restore();
                return;
            }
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
            if (plan.strip()) strip.paint(c, prefs, dp, stripRoom);
            if (motion == 2) cancelFrame();
            else if (!framePending) {
                framePending = true;
                postOnAnimationDelayed(frame, motion == 0 ? 40 : 80);
            }
        }
    }
}
