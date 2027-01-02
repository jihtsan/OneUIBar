package io.github.jihtsan.oneuibar;

import android.graphics.Rect;
import android.view.*;
import java.util.*;

/** Build one obstacle map for the compact row, independent glyph, legacy strip and preview. */
final class WindowSafety {
    private final List<SafeArea.Block> blocks = new ArrayList<>();
    private final float width, dp, bar;
    private final Prefs prefs;
    private final SamsungBounds bounds;
    private final StringJoiner estimates = new StringJoiner("、");
    private float nativeWidth;

    WindowSafety(View view, Prefs prefs, SamsungBounds measured, float gap) {
        this.prefs = prefs;
        dp = view.getResources().getDisplayMetrics().density;
        width = view.getWidth() / dp;
        bounds = measured.width() == view.getWidth() && prefs.on("avoid") ? measured : SamsungBounds.NONE;
        WindowInsets insets = view.getRootWindowInsets();
        float height = insets == null ? 0 :
                insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top / dp;
        bar = height > 0 ? height : 40;
        Rect privacy = insets == null ? null : insets.getPrivacyIndicatorBounds();
        if (privacy == null || privacy.isEmpty()) {
            WindowManager manager = view.getContext().getSystemService(WindowManager.class);
            privacy = manager.getCurrentWindowMetrics().getWindowInsets().getPrivacyIndicatorBounds();
        }
        if (privacy != null && !privacy.isEmpty()) add(privacy, gap, "隐私保护");
        else blocks.add(new SafeArea.Block(width - 44 - gap, 0, width, bar, "隐私保护（估算）"));
        if (insets == null) return;
        var cutout = insets.getDisplayCutout();
        if (cutout != null) {
            for (Rect r : cutout.getBoundingRects()) add(r, 4, "屏幕开孔");
        }
        for (int corner : new int[]{RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT}) {
            var round = insets.getRoundedCorner(corner);
            if (round == null) continue;
            float radius = round.getRadius() / dp;
            boolean left = corner == RoundedCorner.POSITION_TOP_LEFT;
            blocks.add(new SafeArea.Block(left ? 0 : width - radius, 0,
                    left ? radius : width, radius, "圆角"));
        }
    }

    private void add(Rect r, float pad, String name) {
        blocks.add(new SafeArea.Block(r.left / dp - pad, r.top / dp - 1,
                r.right / dp + pad, r.bottom / dp + 1, name));
    }

    void ring(float x, float y, float radius) {
        blocks.add(new SafeArea.Block(x - radius, y - radius, x + radius, y + radius, "前摄环"));
    }

    private void reserve(boolean active, String reason, float size) {
        if (!active) return;
        estimates.add(reason);
        nativeWidth += size;
    }

    void nativeBar(boolean managed, ModeIcon mode, boolean dnd, boolean saving, RowSignals signals,
            Set<LayoutItem> keep, Set<String> hidden, float gap) {
        boolean auto = prefs.on("avoid");
        boolean known = bounds.width() > 0;
        boolean speed = prefs.on("reserve_speed") || (auto && (mode.speed || bounds.speed() > 0));
        float speedRoom = speed ? prefs.number("speed_reserve", 32) : 0;
        if (auto) {
            reserve(mode.needsInset(managed), "三星模式", 18);
            reserve(!managed && dnd && !prefs.on("ignore_dnd") && !hidden.contains("zen"), "勿扰", 19);
            for (var item : List.of(LayoutItem.VPN, LayoutItem.BLUETOOTH, LayoutItem.HOTSPOT)) {
                reserve(managed && keep.contains(item) && !hidden.containsAll(item.slots),
                        item.title + "回退", 19);
            }
            if (!known) {
                reserve(!managed && !hidden.contains("battery_icon"), "电池", 34);
                reserve(!managed && !hidden.contains("wifi"), "无线网络", 19);
                reserve(!managed && !hidden.contains("mobile"), "移动网络", 28);
                reserve((!managed || keep.contains(LayoutItem.NFC)) && Boolean.TRUE.equals(signals.nfc) && !hidden.contains("nfc"), "NFC", 19);
                reserve((!managed || keep.contains(LayoutItem.DATA)) && Boolean.TRUE.equals(signals.saver) && !hidden.contains("data_saver"), "节省流量", 19);
                reserve((!managed || keep.contains(LayoutItem.POWER)) && saving && !hidden.contains("power_saver"), "省电", 19);
            }
            float left = known ? bounds.left() / dp : 64;
            if (left > 0) blocks.add(new SafeArea.Block(0, 0, left + gap + 4, bar,
                    known ? "时间与通知" : "左侧估算"));
        }
        if (speed) estimates.add("网速");
        float end = SafeArea.nativeEdge(bounds.right() / dp, bounds.speed() / dp, speedRoom, nativeWidth);
        if (end > 0) {
            String source = known ? "系统实测 " + Math.round(bounds.right() / dp) + " dp" : "原生估算";
            blocks.add(new SafeArea.Block(width - end - gap, 0, width, bar,
                    source + (estimates.length() == 0 ? "" : " / " + estimates)));
        }
    }

    SafeArea.Result solve(float center, float half, float margin, int side) {
        if (!prefs.compact() && center - half > bar + 1) side = 2;
        var result = SafeArea.solve(width, center, half + 1, margin, side, blocks);
        int extra = prefs.number("extra_space", 0);
        if (extra == 0 || side == 0) return result;
        float end = result.room().right();
        blocks.add(new SafeArea.Block(end - extra, 0, width, Float.MAX_VALUE, "额外留白"));
        return SafeArea.solve(width, center, half + 1, margin, side, blocks);
    }
}
