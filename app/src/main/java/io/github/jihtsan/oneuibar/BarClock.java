package io.github.jihtsan.oneuibar;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

enum BarClock {
    HOURS("时分", "HH:mm"),
    SECONDS("时分秒", "HH:mm:ss"),
    DATE("日期", "M月d日"),
    MONTH("年月", "yyyy年M月"),
    WEEKDAY("星期", "EEEE"),
    FULL_DATE("年月日", "yyyy/MM/dd"),
    DATE_TIME("日期和时间", "M/d  HH:mm"),
    WEEK_TIME("星期和时间", "EEE  HH:mm"),
    DATE_WEEK("日期和星期", "M/d  EEEE");

    final String title;
    private final DateTimeFormatter formatter;

    BarClock(String title, String pattern) {
        this.title = title;
        formatter = DateTimeFormatter.ofPattern(pattern, Locale.SIMPLIFIED_CHINESE);
    }

    String format(LocalDateTime local) { return formatter.format(local); }

    static BarClock at(int index) {
        return index >= 0 && index < values().length ? values()[index] : HOURS;
    }

    long nextTick(long now) {
        long step = this == SECONDS ? 1000 : 60000;
        return step - Math.floorMod(now, step);
    }
}
