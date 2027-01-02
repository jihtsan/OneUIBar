package io.github.jihtsan.oneuibar;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import rikka.shizuku.Shizuku;

import java.util.*;
import java.util.function.*;

public final class MainActivity extends Activity {
    private static final int INK = 0xFF113730,
            MUTED = 0xFF536E69,
            GREEN = 0xFF076953,
            MINT = 0xFFD8F5E9,
            SOFT = 0xFFF0F5F3,
            WHITE = Color.WHITE;
    private Prefs cfg;
    private GrantFlow grant;
    private LinearLayout root, tabs, body;
    private ScrollView scroll;
    private Preview demo;
    private View samples;
    private TextView power, state, smartStatus, smartButton;
    private boolean recovering;
    private final Runnable serviceChanged = () -> {
        if (recovering && !BarService.active) {
            recovering = false;
            reportRecovery(BarService.restored);
        }
        render();
    };
    private final Runnable refreshSmart = this::showSmartStatus;
    private final Shizuku.OnBinderReceivedListener connected = () -> {
        if (!BarService.active && BarOverrides.pending(this)) BarOverrides.restore(this);
        showSmartStatus();
    };
    private final Shizuku.OnBinderDeadListener disconnected = this::showSmartStatus;
    private final Shizuku.OnRequestPermissionResultListener permission = (code, result) -> {
        if (code == DynamicInk.REQUEST) showSmartStatus();
    };
    private MenuPage page;
    private final OnBackInvokedCallback backToSettings = () -> navigate(MenuPage.SETTINGS);
    private boolean handlingBack;
    private int battery, temperature;
    private boolean charging;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        cfg = new Prefs(this);
        signalSlot = saved == null ? 0 : saved.getInt("signalSlot");
        page = MenuPage.restore(saved == null ? null : saved.getString("menu"));
        grant = new GrantFlow(this, () -> {
            if (BarService.active) startService(new Intent(this, BarService.class));
            render();
        });
        root = column();
        root.setOnApplyWindowInsetsListener(
                (v, window) -> {
                    Insets gap =
                            window.getInsets(
                                    WindowInsets.Type.systemBars()
                                            | WindowInsets.Type.displayCutout());
                    int top = gap.top + dp(12);
                    v.setPadding(gap.left + dp(17), top, gap.right + dp(17), gap.bottom);
                    return window;
                });
        LinearLayout title = row();
        TextView heading = label("One UI Bar", 26, INK, true);
        title.addView(heading, weight());
        power = button("", GREEN, WHITE, this::toggle);
        title.addView(power);
        root.addView(title);
        state = label("", 13, MUTED, false);
        root.addView(state);
        tabs = row();
        tabs.setBackground(pill(0xFFE2EBE7, 19));
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        space(root, 12);
        root.addView(tabs);
        scroll = new ScrollView(this);
        body = column();
        body.setPadding(0, 0, 0, dp(30));
        scroll.addView(body);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        if (!BarService.active) NativeIcons.restore(this);
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("menu", page.name());
        state.putInt("signalSlot", signalSlot);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private final BroadcastReceiver batteryListener =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent now) {
                    int next =
                            Geometry.charge(
                                    now.getIntExtra(BatteryManager.EXTRA_LEVEL, 0),
                                    now.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                    int heat = now.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                    boolean nextCharging = now.getIntExtra(BatteryManager.EXTRA_STATUS, 0)
                            == BatteryManager.BATTERY_STATUS_CHARGING;
                    boolean changed = battery != next;
                    boolean previewChanged = changed || temperature != heat || charging != nextCharging;
                    battery = next;
                    temperature = heat;
                    charging = nextCharging;
                    if (changed) updateTitle();
                    if (demo != null && previewChanged) demo.invalidate();
                }
            };

    @Override
    protected void onStart() {
        super.onStart();
        BarService.serviceObservers.add(serviceChanged);
        BarService.inkObservers.add(refreshSmart);
        SignalHistory.LIVE.observers.add(historyChanged);
        Shizuku.addBinderReceivedListenerSticky(connected, main);
        Shizuku.addBinderDeadListener(disconnected, main);
        Shizuku.addRequestPermissionResultListener(permission, main);
        registerReceiver(
                batteryListener,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                RECEIVER_NOT_EXPORTED);
    }

    @Override
    protected void onStop() {
        BarService.serviceObservers.remove(serviceChanged);
        BarService.inkObservers.remove(refreshSmart);
        SignalHistory.LIVE.observers.remove(historyChanged);
        root.removeCallbacks(refreshHistory);
        Shizuku.removeBinderReceivedListener(connected);
        Shizuku.removeBinderDeadListener(disconnected);
        Shizuku.removeRequestPermissionResultListener(permission);
        unregisterReceiver(batteryListener);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        grant.dispose();
        super.onDestroy();
    }

    private void toggle() {
        Intent s = new Intent(this, BarService.class);
        if (BarService.active) {
            stopService(s);
        } else if (!Settings.canDrawOverlays(this)) {
            navigate(MenuPage.SETTINGS);
            overlay();
            return;
        } else {
            try {
                startForegroundService(s);
            } catch (RuntimeException e) {
                message("系统未允许启动，请检查悬浮窗权限");
            }
        }
    }

    private void overlay() {
        Intent intent =
                new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        }
    }

    private void updateTitle() {
        boolean on = BarService.active;
        power.setText(on ? "停用" : "启用");
        setColor(power, on ? MINT : GREEN, on ? GREEN : WHITE);
        root.requestApplyInsets();
        String style = !cfg.compact() ? "前摄环" : cfg.duo() ? "三合一" : "状态栏";
        state.setText(getString(R.string.status_text, style + (on ? "运行中" : "已关闭"), battery));
    }

    private void navigate(MenuPage destination) {
        page = destination;
        scroll.scrollTo(0, 0);
        render();
    }

    private void render() {
        updateTitle();
        demo = null;
        samples = null;
        smartStatus = smartButton = null;
        signalChart = null;
        signalEvents = null;
        latest = null;
        tabs.removeAllViews();
        for (MenuPage tab : MenuPage.TABS) {
            boolean selected = page.tab() == tab;
            TextView item = button(tab.title, selected ? WHITE : 0, selected ? INK : MUTED,
                    () -> navigate(tab));
            item.setSelected(selected);
            tabs.addView(item, weight());
        }
        int savedY = scroll.getScrollY();
        body.removeAllViews();
        boolean detail = page != page.tab();
        if (handlingBack != detail) {
            if (detail) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backToSettings);
            else getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backToSettings);
            handlingBack = detail;
        }
        if (detail) {
            space(body, 10);
            LinearLayout header = row();
            TextView back = button("‹  设置", SOFT, GREEN, () -> navigate(MenuPage.SETTINGS));
            back.setContentDescription("返回设置");
            header.addView(back);
            spaceBetween(header);
            header.addView(label(page.title, 18, INK, true), weight());
            body.addView(header);
        }
        switch (page) {
            case STYLE -> ringControls();
            case LAYOUT -> layoutControls();
            case SETTINGS -> settingsControls();
            case SYSTEM_ICONS -> systemIconAccess();
            case SIGNAL -> signalControls();
            case RECOVERY -> recoveryControls();
        }
        scroll.post(() -> scroll.scrollTo(0, savedY));
    }

    private void ringControls() {
        LinearLayout styles = card("指示器样式");
        choose(styles, "style", new String[] {"前摄电量环", "三合一"}, 0);
        if (cfg.compact()) compactControls();
        else cameraControls();
        LinearLayout behavior = card("显示条件");
        toggleRow(behavior, "全屏应用中隐藏", "fullscreen");
        toggleRow(behavior, "横屏时隐藏", "landscape");
    }

    private void cameraControls() {
        space(body, 14);
        demo = new Preview();
        body.addView(demo, new LinearLayout.LayoutParams(-1, dp(141)));
        LinearLayout calibration = card("前摄校准");
        hint(calibration, "对照实物镜头微调。圆环偏上时增加纵向偏移，每格 0.25 dp。");
        slider(calibration, "横向偏移", "x", 0, -80, 80, 4);
        slider(calibration, "纵向偏移", "y", Prefs.S26 ? 12 : 0, -80, 80, 4);
        slider(calibration, "半径", "radius", Prefs.S26 ? 64 : 60, 32, 124, 4);
        slider(calibration, "线宽", "stroke", 8, 3, 24, 4);
        space(calibration, 8);
        calibration.addView(
                button(
                        "重置校准",
                        SOFT,
                        GREEN,
                        () -> {
                            cfg.p
                                    .edit()
                                    .remove("x")
                                    .remove("y")
                                    .remove("radius")
                                    .remove("stroke")
                                    .apply();
                            render();
                        }));
        LinearLayout colors = card("配色与充电");
        LinearLayout palette = row();
        String[] tone = {"松绿", "海蓝", "琥珀", "丁香", "白色"};
        for (int i = 0; i < Prefs.PALETTE.length; i++) {
            int n = i;
            TextView sw =
                    button(
                            cfg.number("color", 0) == i ? "✓" : "",
                            Prefs.PALETTE[i],
                            INK,
                            () -> {
                                cfg.set("color", n);
                                render();
                            });
            sw.setContentDescription(tone[i]);
            sw.setTextSize(19);
            GradientDrawable bg = pill(Prefs.PALETTE[i], 25);
            bg.setStroke(
                    dp(n == cfg.number("color", 0) ? 2 : 1),
                    n == cfg.number("color", 0) ? INK : 0x22000000);
            sw.setBackground(bg);
            LinearLayout.LayoutParams w = new LinearLayout.LayoutParams(0, dp(43), 1);
            w.setMargins(dp(3), 0, dp(3), 0);
            palette.addView(sw, w);
        }
        colors.addView(palette);
        space(colors, 13);
        choose(colors, "anim", Prefs.MOTIONS, 0);
        hint(colors, "预览播放一轮，点按可重播。实际圆环仅在充电时播放，省电模式下静止。电量低于或等于 15% 且未充电时变为珊瑚红。");
    }

    private void compactControls() {
        space(body, 12);
        samples = new CompactPreview();
        body.addView(samples, new LinearLayout.LayoutParams(-1, dp(110)));
        LinearLayout style = card("三合一显示");
        hint(style, "外弧表示电量，底部每弧五点，优先显示三星信号等级。单卡一弧，双卡内弧为卡 1、外弧为卡 2，数据卡更亮。中间优先显示 Wi-Fi，其次是移动网络类型，均不可用时显示电量。");
        choose(style, "ink", new String[] {"智能动态", "白色", "黑色", "随系统"}, 0);
        if (cfg.smart()) {
            smartStatus = label("", 13, GREEN, false);
            smartStatus.setPadding(0, dp(10), 0, dp(7));
            style.addView(smartStatus);
            smartButton = button("授权 Shizuku 智能动态", MINT, GREEN, this::requestSmart);
            style.addView(smartButton);
            hint(style, "通过 Shizuku 监听三星状态栏变化，只在需要时读取明暗。不截屏，不保存日志。断开时跟随系统主题。");
            showSmartStatus();
        }
        toggleRow(style, "始终显示电量数字", "digits");
        hint(style, "20% 及以下自动显示数字。充电或充满时变绿，低电变红，省电变黄。");
        slider(style, "图标大小", "compact_size", 26, 22, 34, 1);
    }

    private void requestSmart() {
        try {
            if (Shizuku.pingBinder()) Shizuku.requestPermission(DynamicInk.REQUEST);
            else message("请先启动 Shizuku，再返回授权");
        } catch (RuntimeException unavailable) {
            message("请在 Shizuku 的授权管理中允许 One UI Bar");
        }
    }

    private void showSmartStatus() {
        if (smartStatus == null) return;
        boolean allowed = DynamicInk.allowed();
        smartButton.setVisibility(allowed ? View.GONE : View.VISIBLE);
        String status;
        if (!allowed) status = "Shizuku 未连接或未授权 · 暂随系统";
        else if (!BarService.active) status = "已授权 · 启用后跟随状态栏";
        else status = switch (BarService.detectedInk) {
            case StatusAppearance.WHITE -> "正在跟随状态栏 · 白色";
            case StatusAppearance.BLACK -> "正在跟随状态栏 · 黑色";
            default -> "等待状态栏明暗信息 · 暂随系统";
        };
        if (!status.contentEquals(smartStatus.getText())) {
            smartStatus.setText(status);
            if (samples != null) samples.invalidate();
        }
    }

    private void layoutControls() {
        LinearLayout panel = card("显示内容");
        boolean allowed = NativeIcons.allowed(this);
        option(panel, "时间", "优先显示在左上角", cfg.time(), allowed, enabled -> {
            cfg.set("show_time", enabled);
            render();
        });
        if (cfg.time()) {
            settingsRow(panel, "时间格式", cfg.clock().title, () -> {
                var now = java.time.LocalDateTime.now();
                String[] choices = Arrays.stream(BarClock.values())
                        .map(format -> format.title + "　" + format.format(now)).toArray(String[]::new);
                new AlertDialog.Builder(this).setTitle("时间格式")
                        .setSingleChoiceItems(choices, cfg.clock().ordinal(), (dialog, index) -> {
                            cfg.set("clock_format", index);
                            dialog.dismiss();
                            render();
                        }).setNegativeButton("取消", null).show();
            });
        }
        option(panel, "通知", "紧跟时间显示，仍可下拉查看", BarOverrides.noticesOn(this), true,
                enabled -> {
                    if (enabled || !BarOverrides.disableNotices(this)) grant.request(enabled);
                    else if (BarService.active) startService(new Intent(this, BarService.class));
                    render();
                });
        option(panel, "状态栏", "显示其他系统状态图标", cfg.status(), allowed,
                enabled -> cfg.set("show_status", enabled));
        if (cfg.compact()) {
            option(panel, "三合一", "优先放在右上角，其他图标向左排列", cfg.duo(), true,
                    enabled -> {
                        cfg.set("duo", enabled);
                        updateTitle();
                    });
        }
        if (!allowed) {
            hint(panel, "授权管理系统图标后可自定义时钟和状态图标，避免重复显示。");
            panel.addView(button("管理系统图标", MINT, GREEN, () -> navigate(MenuPage.SYSTEM_ICONS)));
        }
        if (cfg.time() && cfg.clock() != BarClock.HOURS && BarOverrides.noticesOn(this))
            hint(panel, "用 Shizuku 将通知图标排在时间右侧。无法读取图标时，回到系统时分。");
        hint(panel, "通知开关会修改三星通知风格，停用后保留。隐私提示始终由系统显示。");
    }

    private void option(LinearLayout panel, String title, String detail, boolean checked,
            boolean enabled, Consumer<Boolean> change) {
        if (panel.getChildCount() > 2) {
            View divider = new View(this);
            divider.setBackgroundColor(SOFT);
            panel.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        LinearLayout line = row();
        line.setPadding(0, dp(14), 0, dp(14));
        LinearLayout labels = column();
        labels.addView(label(title, 17, INK, true));
        space(labels, 3);
        labels.addView(label(detail, 13, MUTED, false));
        line.addView(labels, weight());
        spaceBetween(line);
        Switch sw = new Switch(this);
        sw.setContentDescription(title);
        sw.setChecked(checked);
        sw.setEnabled(enabled);
        sw.setMinimumHeight(dp(48));
        sw.setOnCheckedChangeListener((v, on) -> change.accept(on));
        line.addView(sw);
        if (enabled) line.setOnClickListener(v -> sw.toggle());
        panel.addView(line);
    }

    private int signalSlot;
    private SignalChart signalChart;
    private LinearLayout signalEvents;
    private TextView latest;
    private final Runnable refreshHistory = this::showHistory;
    private final Runnable historyChanged = () -> {
        if (signalChart != null) {
            root.removeCallbacks(refreshHistory);
            root.postOnAnimation(refreshHistory);
        }
    };

    private void signalControls() {
        LinearLayout selector = row();
        space(body, 12);
        body.addView(selector);
        for (int slot = 0; slot < 2; slot++) {
            final int index = slot;
            boolean selected = slot == signalSlot;
            selector.addView(button("卡槽 " + (slot + 1), selected ? GREEN : WHITE, selected ? WHITE : MUTED, () -> {
                signalSlot = index;
                scroll.scrollTo(0, 0);
                render();
            }), weight());
            if (slot == 0) spaceBetween(selector);
        }
        LinearLayout graph = card("信号变化");
        latest = label("", 14, INK, true);
        graph.addView(latest);
        space(graph, 12);
        LinearLayout legend = row();
        legend.addView(label("●  强度  dBm", 13, SignalChart.POWER, true), weight());
        TextView dots = label("●  点亮数  0–5", 13, SignalChart.DOTS, true);
        dots.setGravity(Gravity.END);
        legend.addView(dots, weight());
        graph.addView(legend);
        signalChart = new SignalChart(this);
        graph.addView(signalChart, new LinearLayout.LayoutParams(-1, dp(185)));
        LinearLayout log = card("变化记录");
        hint(log, "最新变化在上。* 表示旧读数，— 表示无读数。未入网或等待读数更新时不点亮。");
        log.addView(eventRow(true, "时间", "状态", "dBm", "上报", "亮点"));
        signalEvents = column();
        log.addView(signalEvents);
        hint(log, "每个卡槽仅在内存保留最近 120 条变化。状态栏停止监听时暂停记录。");
        log.addView(button("清空本卡槽记录", SOFT, GREEN, () -> SignalHistory.LIVE.clear(signalSlot)));
        showHistory();
    }

    private void spaceBetween(LinearLayout host) {
        host.addView(new View(this), new LinearLayout.LayoutParams(dp(8), 1));
    }

    private LinearLayout eventRow(boolean header, String... columns) {
        LinearLayout line = row();
        line.setPadding(0, dp(7), 0, dp(7));
        float[] widths = {2.55f, 1.8f, 1.15f, 1.65f, 1f};
        for (int i = 0; i < columns.length; i++) {
            int color = header ? MUTED : i == 4 ? SignalChart.DOTS : i == 2 ? SignalChart.POWER : INK;
            TextView cell = label(columns[i], 12, color, header || i == 4);
            cell.setGravity(i == 0 ? Gravity.START : Gravity.CENTER);
            line.addView(cell, new LinearLayout.LayoutParams(0, -2, widths[i]));
        }
        return line;
    }

    private void showHistory() {
        if (signalChart == null) return;
        var events = SignalHistory.LIVE.events(signalSlot);
        signalChart.show(events);
        if (events.isEmpty()) {
            signalEvents.removeAllViews();
            latest.setText("暂无记录 · 启用三合一并等待信号变化");
            return;
        }
        Object last = signalEvents.getChildCount() == 0 ? null : signalEvents.getChildAt(0).getTag();
        int pending = 0;
        while (pending < events.size() && events.get(events.size() - 1 - pending) != last) pending++;
        while (signalEvents.getChildCount() > events.size() - pending)
            signalEvents.removeViewAt(signalEvents.getChildCount() - 1);
        var clock = new java.text.SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT);
        for (int i = events.size() - pending; i < events.size(); i++) {
            var event = events.get(i);
            var reading = event.reading();
            String dbm = reading.dbm() == SignalHistory.NO_DBM ? "—" : String.valueOf(reading.dbm());
            String source = reading.bars().samsung() ? "三星" : "安卓";
            String reported = reading.bars().dots() < 0 ? "—" : source + " " + reading.bars().dots() + (reading.stale() ? "*" : "");
            String lit = reading.lit() < 0 ? "—" : String.valueOf(reading.lit());
            if (i == events.size() - 1) {
                latest.setText(reading.state().end() ? reading.state().label :
                        getString(R.string.signal_latest, reading.state().label, dbm, lit));
            }
            LinearLayout line = eventRow(false, clock.format(new Date(event.wallTime())),
                    reading.status(), dbm, reported, lit);
            line.setTag(event);
            signalEvents.addView(line, 0);
        }
        for (int i = 0; i < signalEvents.getChildCount(); i++) {
            signalEvents.getChildAt(i).setBackgroundColor(i % 2 == 0 ? SOFT : WHITE);
        }
    }

    private void settingsControls() {
        LinearLayout permissions = card("应用权限");
        boolean overlay = Settings.canDrawOverlays(this);
        settingsRow(permissions, "悬浮窗", overlay ? "已允许" : "启用前需要允许", this::overlay);
        settingsRow(permissions, MenuPage.SYSTEM_ICONS.title, NativeIcons.allowed(this) ? "已授权" : "未授权",
                () -> navigate(MenuPage.SYSTEM_ICONS));
        boolean notices = checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        settingsRow(permissions, "通知", notices ? "已允许" : "可选", () -> {
            if (notices) startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
            else requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 8);
        });
        boolean nearby = RowSignals.nearby(this);
        settingsRow(permissions, "附近设备", nearby ? "已允许" : "可选", () -> {
            if (nearby) startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
            else requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT}, 12);
        });
        hint(permissions, "允许通知后可从通知栏停用。附近设备权限用于显示蓝牙连接状态。");

        LinearLayout tools = card("工具");
        settingsRow(tools, MenuPage.SIGNAL.title, "强度与亮点", () -> navigate(MenuPage.SIGNAL));
        settingsRow(tools, MenuPage.RECOVERY.title, "原生图标", () -> navigate(MenuPage.RECOVERY));
        TextView version = label("One UI Bar  0.10.0    ·    本地运行，无联网权限", 12, MUTED, false);
        version.setGravity(Gravity.CENTER);
        space(body, 18);
        body.addView(version);
    }

    private void settingsRow(LinearLayout group, String title, String summary, Runnable open) {
        if (group.getChildCount() > 2) {
            View divider = new View(this);
            divider.setBackgroundColor(SOFT);
            group.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        LinearLayout line = row();
        line.setMinimumHeight(dp(52));
        line.addView(label(title, 15, INK, false), weight());
        line.addView(label(summary, 13, GREEN, false));
        spaceBetween(line);
        TextView arrow = label("›", 22, MUTED, false);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.addView(arrow);
        line.setOnClickListener(v -> open.run());
        line.setFocusable(true);
        android.util.TypedValue background = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, background, true);
        line.setBackgroundResource(background.resourceId);
        group.addView(line);
    }

    private void systemIconAccess() {
        LinearLayout admin = card("写入安全设置");
        hint(
                admin,
                NativeIcons.allowed(this)
                        ? "已授权。可在「布局」设置时间、通知、状态栏和三合一。"
                        : "可选。仅在管理原生图标时使用。通过 Shizuku 为本应用授予写入安全设置权限，此权限会一直保留到撤销或卸载。");
        if (!NativeIcons.allowed(this)) {
            admin.addView(
                    button(
                            "通过 Shizuku 授权",
                            MINT,
                            GREEN,
                            () ->
                                    new AlertDialog.Builder(this)
                                            .setTitle("允许管理原生图标？")
                                            .setMessage(
                                                    "将通过 Shizuku 为 One UI Bar 授予"
                                                        + " WRITE_SECURE_SETTINGS。自定义时间与通知同行时还需要"
                                                        + " Shizuku 运行。")
                                            .setPositiveButton("继续", (d, i) -> grant.start())
                                            .setNegativeButton("取消", null)
                                            .show()));
            hint(admin, "也可在已连接的电脑上执行");
            TextView cmd =
                    label(
                            "adb shell pm grant "
                                    + getPackageName()
                                    + " android.permission.WRITE_SECURE_SETTINGS",
                            13,
                            INK,
                            false);
            cmd.setTextIsSelectable(true);
            admin.addView(cmd);
        }
        if (NativeIcons.allowed(this))
            admin.addView(button("前往布局", MINT, GREEN, () -> navigate(MenuPage.LAYOUT)));
    }

    private void reportRecovery(boolean restored) {
        if (!restored) message("请先恢复授权");
        else if (BarOverrides.pending(this)) message("正在还原。若仍有缺失，请启动 Shizuku 后重试");
        else message("已还原");
    }

    private void recoveryControls() {
        LinearLayout recovery = card("还原系统图标");
        hint(recovery, "卸载前请先停用。三星通知风格单独保留。若系统强行结束服务，重开应用即可尝试还原本应用隐藏的图标。");
        recovery.addView(
                button(
                        "停用并恢复原生状态图标",
                        SOFT,
                        GREEN,
                        () -> {
                            recovering = stopService(new Intent(this, BarService.class));
                            if (!recovering) {
                                reportRecovery(NativeIcons.restore(this));
                                render();
                            }
                        }));
        if (NativeIcons.allowed(this) && NativeIcons.outsideBattery(this)) {
            hint(recovery, "检测到其他工具隐藏了电池。需要接管或还原时，可单独清除此项。");
            recovery.addView(
                    button(
                            "恢复原生电池",
                            MINT,
                            GREEN,
                            () -> {
                                    message(NativeIcons.restoreBattery(this) ? "已恢复原生电池" : "未能恢复");
                                render();
                            }));
        }
    }

    private void choose(LinearLayout host, String key, String[] names, int def) {
        LinearLayout line = row();
        for (int i = 0; i < names.length; i++) {
            int idx = i;
            boolean chosen = i == cfg.number(key, def);
            line.addView(
                    button(
                            names[i],
                            chosen ? GREEN : SOFT,
                            chosen ? WHITE : MUTED,
                            () -> {
                                cfg.set(key, idx);
                                render();
                            }),
                    weight());
            if (names.length == 4) {
                TextView option = (TextView) line.getChildAt(line.getChildCount() - 1);
                option.setPadding(dp(2), dp(7), dp(2), dp(7));
            }
            if (i + 1 < names.length)
                line.addView(new View(this), new LinearLayout.LayoutParams(dp(5), 1));
        }
        host.addView(line);
    }

    private void slider(
            LinearLayout host, String title, String key, int def, int min, int max, int unit) {
        space(host, 8);
        LinearLayout header = row();
        TextView amount = label("", 14, GREEN, true);
        header.addView(label(title, 15, INK, false), weight());
        header.addView(amount);
        host.addView(header);
        LinearLayout line = row();
        SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(cfg.number(key, def) - min);
        seek.setContentDescription(title);
        IntConsumer apply =
                value -> {
                    if (samples != null) samples.invalidate();
                    amount.setText(
                            String.format(
                                    Locale.ROOT,
                                    "%s dp",
                                    new java.math.BigDecimal(value)
                                            .divide(java.math.BigDecimal.valueOf(unit))
                                            .stripTrailingZeros()
                                            .toPlainString()));
                    if (demo != null) demo.invalidate();
                };
        apply.accept(cfg.number(key, def));
        seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    public void onStartTrackingTouch(SeekBar s) {}

                    public void onStopTrackingTouch(SeekBar s) {
                        root.requestApplyInsets();
                    }

                    public void onProgressChanged(SeekBar s, int v, boolean user) {
                        cfg.set(key, v + min);
                        apply.accept(v + min);
                        if (!user) root.requestApplyInsets();
                    }
                });
        TextView minus = button("−", SOFT, GREEN, () -> seek.incrementProgressBy(-1));
        TextView plus = button("＋", SOFT, GREEN, () -> seek.incrementProgressBy(1));
        minus.setContentDescription("减小" + title);
        plus.setContentDescription("增加" + title);
        line.addView(minus);
        line.addView(seek, weight());
        line.addView(plus);
        host.addView(line);
    }

    private void toggleRow(LinearLayout host, String name, String key) {
        LinearLayout line = row();
        Switch control = new Switch(this);
        control.setContentDescription(name);
        control.setChecked(cfg.on(key));
        control.setOnCheckedChangeListener(
                (v, b) -> {
                    cfg.set(key, b);
                    if (samples != null) samples.invalidate();
                });
        line.addView(label(name, 15, INK, false), weight());
        line.addView(control);
        line.setOnClickListener(v -> control.toggle());
        line.setMinimumHeight(dp(47));
        host.addView(line);
    }

    private final class CompactPreview extends View {
        private final CompactGlyph glyph = new CompactGlyph();
        private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final CompactState[] states = {
            new CompactState(73, BatteryManager.BATTERY_STATUS_DISCHARGING, false, 3, SignalRows.single(5), "4G"),
            new CompactState(58, BatteryManager.BATTERY_STATUS_CHARGING, false, -1, SignalRows.dual(5, 2, 0), "5G"),
            new CompactState(16, BatteryManager.BATTERY_STATUS_DISCHARGING, false, 2, SignalRows.single(2), "")
        };
        private final String[] names = {"单卡 · Wi-Fi", "双卡 · 充电", "低电量"};

        CompactPreview() {
            super(MainActivity.this);
            setContentDescription("三合一示例，模拟单卡无线网络、双卡 5G 充电和低电量");
            label.setTextAlign(Paint.Align.CENTER);
            label.setTextSize(dp(12));
            setPreviewInk();
        }

        private int previousInk;

        private int setPreviewInk() {
            int ink = cfg.compactInk(getResources().getConfiguration().isNightModeActive());
            if (ink == previousInk) return ink;
            previousInk = ink;
            label.setColor(ink == Color.BLACK ? INK : MINT);
            setBackground(pill(ink == Color.BLACK ? 0xffdfede7 : 0xff123e38, 23));
            return ink;
        }

        @Override
        protected void onDraw(Canvas c) {
            int ink = setPreviewInk();
            float size = Math.min(dp(cfg.number("compact_size", 26)) * 1.55f, getWidth() / 4f);
            for (int i = 0; i < states.length; i++) {
                float x = getWidth() * (i + .5f) / states.length;
                glyph.draw(c, x, dp(44), size, states[i], cfg.on("digits"), ink);
                c.drawText(names[i], x, dp(93), label);
            }
        }
    }

    private final class Preview extends View {
        private final Ring ring = new Ring();
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Runnable frame = this::invalidate;
        private final Rect visible = new Rect();
        private long until;

        private void replay() {
            removeCallbacks(frame);
            boolean allow = !getSystemService(PowerManager.class).isPowerSaveMode()
                    && android.animation.ValueAnimator.areAnimatorsEnabled();
            until = allow ? SystemClock.uptimeMillis() + Ring.CYCLE_MS : 0;
            invalidate();
        }

        @Override public void onVisibilityAggregated(boolean shown) {
            super.onVisibilityAggregated(shown);
            if (shown) replay();
            else {
                until = 0;
                removeCallbacks(frame);
            }
        }

        @Override protected void onDetachedFromWindow() {
            removeCallbacks(frame);
            super.onDetachedFromWindow();
        }

        Preview() {
            super(MainActivity.this);
            setOnClickListener(v -> replay());
            GradientDrawable bg =
                    new GradientDrawable(
                            GradientDrawable.Orientation.TL_BR, new int[] {0xff14352f, 0xff184d48});
            bg.setCornerRadius(dp(24));
            setBackground(bg);
            setContentDescription("充电动画预览，点按重播");
        }

        @Override
        protected void onDraw(Canvas c) {
            int motion = SystemClock.uptimeMillis() < until && getLocalVisibleRect(visible)
                    ? cfg.number("anim", 0) : 2;
            float h = getHeight() / 2f;
            float x = getWidth() * .755f,
                    scale = getResources().getDisplayMetrics().density * 2.15f;
            pen.setColor(0xff081918);
            c.drawCircle(x, h, scale * 10, pen);
            ring.draw(
                    c,
                    x + cfg.x() * scale / 4,
                    h + (cfg.y() - (Prefs.S26 ? 12 : 0)) * scale / 4,
                    cfg.radius() * scale / 4,
                    cfg.stroke() * scale / 4,
                    cfg.accent(),
                    battery,
                    true,
                    motion);
            pen.setColor(0xffb5e9d8);
            pen.setTextSize(dp(13));
            pen.setFakeBoldText(false);
            c.drawText("充电动画预览", dp(21), h - dp(30), pen);
            pen.setTextSize(dp(34));
            pen.setColor(WHITE);
            pen.setFakeBoldText(true);
            c.drawText(battery + "%", dp(20), h + dp(10), pen);
            pen.setFakeBoldText(false);
            pen.setTextSize(dp(13));
            pen.setColor(0xffb5e9d8);
            c.drawText(
                    (charging ? "正在充电" : "未在充电")
                            + (temperature >= 0 ? "   " + temperature / 10f + "°C" : ""),
                    dp(21),
                    h + dp(36),
                    pen);
            removeCallbacks(frame);
            if (motion != 2 && battery > 0) postOnAnimationDelayed(frame, motion == 0 ? 40 : 80);
        }
    }

    private int dp(int n) {
        return Math.round(getResources().getDisplayMetrics().density * n);
    }

    private GradientDrawable pill(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private void space(LinearLayout host, int h) {
        host.addView(new View(this), new LinearLayout.LayoutParams(1, dp(h)));
    }

    private TextView label(String s, float sz, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextColor(color);
        v.setTextSize(sz);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private void setColor(TextView v, int bg, int fg) {
        v.setBackground(pill(bg, 16));
        v.setTextColor(fg);
    }

    private TextView button(String s, int bg, int fg, Runnable run) {
        TextView v = label(s, 14, fg, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(9), dp(7), dp(9), dp(7));
        v.setMinimumHeight(dp(40));
        v.setMinWidth(dp(43));
        v.setOnClickListener(x -> run.run());
        v.setFocusable(true);
        setColor(v, bg, fg);
        return v;
    }

    private void hint(LinearLayout l, String msg) {
        TextView v = label(msg, 13, MUTED, false);
        v.setLineSpacing(dp(2), 1);
        v.setPadding(0, dp(7), 0, dp(10));
        l.addView(v);
    }

    private LinearLayout card(String s) {
        space(body, 14);
        LinearLayout l = column();
        l.setPadding(dp(17), dp(16), dp(17), dp(16));
        l.setBackground(pill(WHITE, 23));
        l.addView(label(s, 18, INK, true));
        space(l, 5);
        body.addView(l);
        return l;
    }

    private void message(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
