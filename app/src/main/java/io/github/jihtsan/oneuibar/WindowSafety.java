package io.github.jihtsan.oneuibar;

import android.graphics.Rect;
import android.view.*;
import java.util.*;

/** Reserve one interval for the native group, including any QuickStar speed text. */
final class WindowSafety {
    private final List<SafeArea.Block> blocks = new ArrayList<>();
    private final float width, dp;

    WindowSafety(View view, WindowInsets insets, SamsungBounds measured, ModeIcon mode,
            boolean authorized, float height) {
        dp = view.getResources().getDisplayMetrics().density;
        width = view.getWidth() / dp;
        var bounds = measured.width() == view.getWidth() ? measured : SamsungBounds.NONE;
        if (!bounds.privacyClear()) {
            Rect privacy = insets.getPrivacyIndicatorBounds();
            if (privacy != null && !privacy.isEmpty()) add(privacy, 4, "隐私保护");
            else blocks.add(new SafeArea.Block(width - 48, 0, width, height, "隐私保护"));
        }
        var cutout = insets.getDisplayCutout();
        if (cutout != null) {
            for (Rect r : cutout.getBoundingRects()) add(r, 5, "屏幕开孔");
        }
        var corner = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT);
        if (corner != null) {
            float radius = corner.getRadius() / dp;
            blocks.add(new SafeArea.Block(width - radius * .58f, 0, width, radius, "圆角"));
        }
        float speed = mode.speed || bounds.speed() > 0 ? 32 : 0;
        float estimate = bounds.width() > 0 ? 0 : !authorized ? 95 : mode.needsInset(true) ? 18 : 0;
        float end = SafeArea.nativeEdge(bounds.right() / dp, bounds.speed() / dp, speed, estimate);
        if (end > 0) blocks.add(new SafeArea.Block(width - end - 4, 0, width, height, "原生图标"));
        if (bounds.left() > 0)
            blocks.add(new SafeArea.Block(0, 0, bounds.left() / dp + 4, height, "时间与通知"));
    }

    private void add(Rect r, float pad, String name) {
        blocks.add(new SafeArea.Block(r.left / dp - pad, r.top / dp - 1,
                r.right / dp + pad, r.bottom / dp + 1, name));
    }

    SafeArea.Band right(float y, float size) {
        return SafeArea.solve(width, y, size / 2 + 1, 16, 1, blocks).room();
    }
}
