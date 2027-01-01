package io.github.jihtsan.oneuibar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Preserve unrelated slot order, duplicates, and entries owned by other tools. */
final class IconList {
    record Change(String value, Set<String> owned) {}

    static Change merge(String initial, Collection<String> previous, Collection<String> wanted) {
        List<String> slots = new ArrayList<>();
        if (!initial.isEmpty()) slots.addAll(Arrays.asList(initial.split(",", -1)));
        Set<String> owned = new LinkedHashSet<>(previous);
        for (String key : previous) {
            if (!wanted.contains(key)) {
                slots.remove(key);
                owned.remove(key);
            }
        }
        for (String key : wanted) {
            if (!slots.contains(key)) {
                slots.add(key);
                owned.add(key);
            }
        }
        return new Change(String.join(",", slots), owned);
    }
}
