package io.github.jihtsan.oneuibar;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

import java.util.*;

final class NativeIcons {
    private static final String FIELD = "icon_blacklist", OWNED = "edited_slots";

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static String read(Context c) {
        return Objects.toString(Settings.Secure.getString(c.getContentResolver(), FIELD), "");
    }

    static boolean outsideBattery(Context c) {
        try {
            return Arrays.asList(read(c).split(",")).contains("battery_icon")
                    && !new Prefs(c)
                            .p
                            .getStringSet(OWNED, Collections.emptySet())
                            .contains("battery_icon");
        } catch (SecurityException e) {
            return false;
        }
    }

    static boolean restore(Context c) {
        return sync(c, false, Set.of());
    }

    static boolean sync(Context c, boolean active, Set<LayoutItem> keepNative) {
        Prefs cfg = new Prefs(c);
        Set<String> owned = cfg.p.getStringSet(OWNED, Collections.emptySet());
        Set<String> wanted = new LinkedHashSet<>();
        if (active && cfg.layout()) {
            wanted = LayoutItem.managedSlots(keepNative);
        } else if (active)
            for (String slot : Prefs.SLOTS) {
                if (cfg.on(cfg.hideKey(slot))) wanted.add(slot);
            }
        if (owned.isEmpty() && wanted.isEmpty()) return true;
        if (!allowed(c)) return false;
        try {
            String before = read(c);
            IconList.Change plan = IconList.merge(before, owned, wanted);
            if (!before.equals(plan.value())) {
                // Journal additions before writing. Never restore a whole stale blacklist.
                Set<String> pending = new HashSet<>(owned);
                pending.addAll(plan.owned());
                if (!cfg.p.edit().putStringSet(OWNED, pending).commit()) return false;
                if (!Settings.Secure.putString(c.getContentResolver(), FIELD, plan.value())
                        || !plan.value().equals(read(c)))
                    return false;
            }
            if (!owned.equals(plan.owned()) || !before.equals(plan.value()))
                return cfg.p.edit().putStringSet(OWNED, plan.owned()).commit();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // Called only by the explicit "restore battery" button.
    static boolean restoreBattery(Context c) {
        if (!allowed(c)) return false;
        try {
            String old = read(c);
            String after =
                    IconList.merge(
                                    old,
                                    Collections.singleton("battery_icon"),
                                    Collections.emptySet())
                            .value();
            return old.equals(after)
                    || Settings.Secure.putString(c.getContentResolver(), FIELD, after);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
