package io.github.jihtsan.oneuibar;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class StatusAppearance {
    static final int UNKNOWN = -1, WHITE = 1, BLACK = 2;
    private static final Pattern REGION = Pattern.compile(
            "AppearanceRegion\\{(.*?)bounds=\\[(-?\\d+),(-?\\d+)\\]\\[(-?\\d+),(-?\\d+)\\]\\}");
    private static final Pattern LIGHT = Pattern.compile("\\bLIGHT_STATUS_BARS\\b");

    static int parse(BufferedReader reader, int x, int y) throws IOException {
        boolean primary = false, regions = false;
        int fallback = UNKNOWN, selected = UNKNOWN;
        String line;
        while ((line = reader.readLine()) != null) {
            String field = line.trim();
            if (field.startsWith("Display: mDisplayId=")) {
                primary = field.matches("Display: mDisplayId=0(?:\\s.*)?");
                regions = false;
            } else if (primary && field.startsWith("mLastAppearance=")) {
                fallback = color(field.substring("mLastAppearance=".length()));
            } else if (primary && field.startsWith("mLastStatusBarAppearanceRegions=")) {
                regions = true;
            } else if (primary && regions && field.startsWith("AppearanceRegion{")) {
                Matcher m = REGION.matcher(field);
                if (!m.matches()) continue;
                if (Integer.parseInt(m.group(2)) <= x && x < Integer.parseInt(m.group(4))
                        && Integer.parseInt(m.group(3)) <= y && y < Integer.parseInt(m.group(5))) {
                    selected = color(m.group(1));
                }
            } else {
                regions = false;
            }
        }
        return selected != UNKNOWN ? selected : fallback;
    }

    private static int color(String appearance) {
        // LIGHT_STATUS_BARS means a light background with dark foreground symbols.
        return LIGHT.matcher(appearance).find() ? BLACK : WHITE;
    }
}
