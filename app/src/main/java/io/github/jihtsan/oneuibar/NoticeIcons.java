package io.github.jihtsan.oneuibar;

import java.util.*;
import java.util.regex.*;

/** Only the collapsed notification container's icon descriptors, never notification payloads. */
final class NoticeIcons {
    record Resource(String pkg, int id) {}
    static final Resource DOT = new Resource("", 0);
    private static final Pattern PRIMARY = Pattern.compile("\\buser=0\\b");
    private static final Pattern ICON = Pattern.compile(
            "icon=Icon\\(typ=RESOURCE pkg=([a-zA-Z0-9_.]+) id=0x([0-9a-fA-F]{1,8})\\)");
    final List<Resource> icons = new ArrayList<>();
    boolean found;
    private boolean done;

    void accept(String line) {
        if (done) return;
        if (!found) {
            found = line.contains("com.android.systemui:id/notificationIcons}");
            return;
        }
        if (!line.contains(":::StatusBarIconView(")) {
            if (line.contains(":::")) done = true;
            return;
        }
        int end = line.indexOf("notification=");
        if (end < 0) return;
        String descriptor = line.substring(0, end);
        if (descriptor.contains("visibleState=HIDDEN")) return;
        if (icons.size() >= 3 || descriptor.contains("visibleState=DOT")) {
            icons.add(DOT);
            done = true;
            return;
        }
        if (!descriptor.contains("visibleState=ICON")) return;
        var match = ICON.matcher(descriptor);
        if (!match.find() || !PRIMARY.matcher(descriptor).find()) icons.add(DOT);
        else icons.add(new Resource(match.group(1), Integer.parseUnsignedInt(match.group(2), 16)));
    }
}
