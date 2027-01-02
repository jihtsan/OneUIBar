package io.github.jihtsan.oneuibar;

import static io.github.jihtsan.oneuibar.LayoutItem.*;
import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class LayoutTest {
    private static List<Placement> place(List<LayoutItem> order, Set<LayoutItem> active,
            float end, float limit, float size, float duo, float gap) {
        return fit(order, active, new SafeArea.Band(limit, end), size, duo, 32, gap, true).items();
    }

    @Test public void orderIsStableAndForwardCompatible() {
        assertEquals(List.of(values()), order(""));
        assertEquals(List.of(SLEEP, NFC, DATA, POWER, SPEED, DUO, SOUND, VPN, BLUETOOTH, HOTSPOT, DND, ALARM, PLANE),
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

    @Test public void trimGapsBeforeDroppingAndDoNotCrossCamera() {
        var items = order("");
        var pair = EnumSet.of(DUO, SOUND);
        assertEquals(List.of(new Placement(SOUND, 110, 20), new Placement(DUO, 135, 26)),
                place(items, pair, 148, 100, 20, 26, 5));
        var crowded = place(items, EnumSet.allOf(LayoutItem.class), 170, 100, 22, 44, 16);
        assertTrue(crowded.isEmpty());
        var shortRow = fit(items, Set.of(SOUND, DUO, VPN), new SafeArea.Band(100, 170),
                22, 44, 32, 16, true);
        assertEquals(Set.of(SOUND), shortRow.omitted());
        assertEquals(2, shortRow.items().size());
        assertEquals(44, shortRow.items().get(1).size(), .001f);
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

    @Test public void modeReservesOnlyMissingSpaceAndRestoresOriginalMargin() {
        float occupied = SafeArea.nativeEdge(0, 0, 0, 18);
        assertEquals(34, occupied, 0);
        assertEquals(98, SafeArea.solve(384, 22, 13, 98, 1,
                List.of(new SafeArea.Block(384 - occupied - 5, 0, 384, 40, "mode"))).margin(), 0);
        assertFalse(managedSlots(Set.of(SLEEP)).contains("mode"));
    }

    @Test public void modeAndDndCanCoexistWithAnyRightmostItem() {
        for (String order : List.of("VPN,DND,DUO", "DUO,DND,VPN")) {
            float edge = SafeArea.nativeEdge(0, 0, 0, 18) + 5;
            var placed = place(order(order), Set.of(VPN, DND, DUO), 384 - edge, 215, 15, 26, 5);
            assertEquals(3, placed.size());
            var last = placed.get(2);
            assertEquals(384 - 39, last.center() + last.size() / 2, .001f);
            assertTrue(placed.get(0).center() - placed.get(0).size() / 2 >= 215);
        }
    }

    @Test public void sleepFollowsCustomOrderAndOnlyOccupiesSpaceWhenActive() {
        assertTrue(SLEEP.defaultOn);
        var upgraded = order("DND,VPN,DUO,BLUETOOTH,HOTSPOT,PLANE,ALARM,SOUND");
        assertEquals(List.of(DND, VPN, SLEEP, NFC, DATA, POWER, SPEED, DUO, BLUETOOTH, HOTSPOT, PLANE, ALARM, SOUND), upgraded);
        var moved = order("DUO,SLEEP,VPN,SLEEP");
        assertEquals(List.of(new Placement(DUO, 167, 26), new Placement(SLEEP, 192.5f, 15)),
                place(moved, Set.of(DUO, SLEEP), 200, 100, 15, 26, 5));
        assertEquals(List.of(new Placement(DUO, 187, 26)),
                place(moved, Set.of(DUO), 200, 100, 15, 26, 5));
    }

    @Test public void sharedModeSlotIsReturnedAndExternalHidingIsPreserved() {
        var sleep = managedSlots(Set.of());
        var otherMode = managedSlots(Set.of(SLEEP));
        assertTrue(sleep.contains("mode"));
        assertFalse(otherMode.contains("mode"));
        assertTrue(otherMode.contains("zen"));
        for (String before : List.of("rotate,headset", "rotate,mode,headset")) {
            var initial = IconList.merge(before, Set.of(), otherMode);
            var active = IconList.merge(initial.value(), initial.owned(), sleep);
            var restored = IconList.merge(active.value(), active.owned(), otherMode);
            assertEquals(initial, restored);
            assertEquals(before, IconList.merge(active.value(), active.owned(), Set.of()).value());
        }
    }
}
