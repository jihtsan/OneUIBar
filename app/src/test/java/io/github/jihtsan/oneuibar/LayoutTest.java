package io.github.jihtsan.oneuibar;

import static io.github.jihtsan.oneuibar.LayoutItem.*;
import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class LayoutTest {
    @Test public void orderIsStableAndForwardCompatible() {
        assertEquals(List.of(values()), order(""));
        assertEquals(List.of(DUO, SOUND, VPN, BLUETOOTH, HOTSPOT, DND, ALARM, PLANE),
                order("DUO,removed,SOUND,,DUO"));
        assertFalse(ALARM.defaultOn);
        assertFalse(SOUND.defaultOn);
        assertTrue(DUO.defaultOn);
    }

    @Test public void rightAlignmentFollowsCustomOrderAndSkipsInactiveIcons() {
        var active = EnumSet.of(DUO, VPN);
        assertEquals(List.of(new Placement(DUO, 162, 26), new Placement(VPN, 190, 20)),
                place(order("DUO"), active, 200, 100, 20, 26, 5));
        assertEquals(List.of(new Placement(DUO, 187, 26)),
                place(order("VPN"), Set.of(DUO), 200, 100, 20, 26, 5));
        assertTrue(place(order(""), Set.of(), 200, 100, 20, 26, 5).isEmpty());
    }

    @Test public void trimGapsBeforeResizingAndDoNotCrossCamera() {
        var items = order("");
        var pair = EnumSet.of(DUO, SOUND);
        assertEquals(List.of(new Placement(SOUND, 110, 20), new Placement(DUO, 135, 26)),
                place(items, pair, 148, 100, 20, 26, 5));
        var crowded = place(items, EnumSet.allOf(LayoutItem.class), 170, 100, 22, 44, 16);
        float left = 100;
        for (var icon : crowded) {
            assertTrue(icon.size() > 0);
            assertEquals(left, icon.center() - icon.size() / 2, .001f);
            left = icon.center() + icon.size() / 2;
        }
        assertEquals(170, left, .001f);
        assertTrue(place(items, pair, 90, 100, 20, 26, 5).isEmpty());
    }

    @Test public void slotFallbacksRespectExistingOwnersAndRestorePriorStyle() {
        String before = "rotate,rotate,headset,bluetooth,battery_icon,wifi,mobile";
        var original = Set.of("battery_icon", "wifi", "mobile");
        var shown = managedSlots(Set.of());
        assertTrue(shown.containsAll(List.of("vpn", "volume", "zen", "mobile2", "hotspot")));
        assertFalse(shown.contains("clock"));
        var first = IconList.merge(before, original, shown);
        assertFalse(first.owned().contains("bluetooth"));
        var fallback = IconList.merge(first.value(), first.owned(), managedSlots(Set.of(BLUETOOTH, HOTSPOT, VPN)));
        assertFalse(fallback.owned().contains("bluetooth_connected"));
        assertFalse(fallback.owned().contains("hotspot"));
        assertFalse(fallback.owned().contains("vpn"));
        assertEquals(before, IconList.merge(fallback.value(), fallback.owned(), original).value());
        assertEquals("rotate,rotate,headset,bluetooth",
                IconList.merge(first.value(), first.owned(), Set.of()).value());
    }

    @Test public void hiddenDuoReleasesRadiosAndKeepsOptionalEvents() {
        var plan = IndicatorPlan.layout(true, false, true, true);
        assertTrue(plan.compact() && plan.alarm() && plan.sound());
        assertFalse(plan.wifi() || plan.cell() || plan.strip() || plan.minute());
        var duo = IndicatorPlan.layout(false, true, false, false);
        assertTrue(duo.wifi() && duo.cell() && duo.minute());
        assertFalse(duo.alarm() || duo.sound() || duo.clock());
    }
}
