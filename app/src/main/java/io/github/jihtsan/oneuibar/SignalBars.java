package io.github.jihtsan.oneuibar;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The radio's level and the level shown in One UI need not be the same. */
record SignalBars(int dots, boolean samsung) {
    static final int COUNT = 5;
    static final SignalBars UNKNOWN = new SignalBars(-1, false);

    // Some Galaxy builds include a separate bar report in the SignalStrength callback.
    // These are Samsung radio codes, not TelephonyManager.NETWORK_TYPE_* values.
    private static final Pattern REPORT = Pattern.compile(
            "SignalBarInfo\\{([^{}]*)\\}\\s*,\\s*rat=(\\d{1,2})(?=[,}\\s]|$)");
    private static final Pattern LEVEL = Pattern.compile(
            "(?:^|[\\s,])(\\w+)Level=([0-5])(?=[\\s,]|$)");

    static String radio(String report) {
        if (report == null) return "";
        Matcher bar = REPORT.matcher(report);
        return bar.find() ? bar.group(2) : "";
    }

    static SignalBars read(String report, int standard) {
        if (report != null) {
            Matcher bar = REPORT.matcher(report);
            if (bar.find()) {
                String tech = switch (bar.group(2)) {
                    case "3" -> "wcdma";
                    case "6" -> "cdma";
                    case "8" -> "evdo";
                    case "14" -> "lte";
                    case "16" -> "gsm";
                    case "17" -> "tdscdma";
                    case "20" -> "nr";
                    default -> "";
                };
                Matcher level = LEVEL.matcher(bar.group(1));
                while (level.find()) {
                    if (tech.equals(level.group(1)))
                        return new SignalBars(Integer.parseInt(level.group(2)), true);
                }
            }
        }
        if (standard < 0 || standard > 4) return UNKNOWN;
        return new SignalBars(Math.round(standard * COUNT / 4f), false);
    }
}
