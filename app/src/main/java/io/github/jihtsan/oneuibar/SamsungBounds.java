package io.github.jihtsan.oneuibar;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.regex.Pattern;

/** Only accept the collapsed bar's named containers. Gone views retain stale dimensions. */
record SamsungBounds(int width, int left, int right, int speed) {
    static final SamsungBounds NONE = new SamsungBounds(0, 0, 0, 0);
    private static final Pattern VIEW = Pattern.compile(
            "\\{\\w+ V\\S* \\S+ (\\d+),\\d+-(\\d+),\\d+ #\\w+ com.android.systemui:id/"
                    + "(status_bar|status_bar_left_container|left_clock_container|samsung_status_bar_chips_container"
                    + "|start_side_notif_and_chip_container|samsung_ongoing_activity_chip_container"
                    + "|system_icon_area|networkSpeed)\\}");

    static SamsungBounds read(BufferedReader input) throws IOException {
        int width = 0, start = 0, clock = 0, chips = 0, notifications = 0;
        int right = -1, speed = 0;
        String line;
        while ((line = input.readLine()) != null) {
            if (!line.contains("com.android.systemui:id/")) continue;
            var match = VIEW.matcher(line);
            if (!match.find()) continue;
            int x = Integer.parseInt(match.group(1)), end = Integer.parseInt(match.group(2));
            if (end < x) return NONE;
            switch (match.group(3)) {
                case "status_bar" -> {
                    if (width != 0 || x != 0) return NONE;
                    width = end;
                }
                case "status_bar_left_container" -> start = x;
                case "left_clock_container" -> clock = end;
                case "samsung_status_bar_chips_container" -> chips = end - x;
                case "system_icon_area" -> {
                    if (end > width) return NONE;
                    right = x == end ? 0 : width - x;
                }
                case "networkSpeed" -> speed = end - x;
                default -> notifications += end - x;
            }
        }
        if (width <= 0 || right < 0 || speed > right) return NONE;
        return new SamsungBounds(width, Math.min(width, start + clock + chips + notifications),
                right, speed);
    }
}
