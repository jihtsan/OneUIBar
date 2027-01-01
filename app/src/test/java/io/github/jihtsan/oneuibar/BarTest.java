package io.github.jihtsan.oneuibar;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class BarTest {
    @Test
    public void s26DefaultIsBelowCutoutCenter() {
        assertEquals(
                new Geometry.Center(720f, 80.75f), Geometry.place(720, 69.5f, 0, 0, 3 * 3.75f));
    }

    @Test
    public void quarterTurnMapsOffsetsToPhysicalAxes() {
        assertEquals(new Geometry.Center(11, 8), Geometry.place(8, 10, 1, 2, 3));
        assertEquals(new Geometry.Center(6, 7), Geometry.place(8, 10, 2, 2, 3));
        assertEquals(new Geometry.Center(5, 12), Geometry.place(8, 10, 3, 2, 3));
    }

    @Test
    public void invalidBatteryLevelsAreClamped() {
        assertEquals(0, Geometry.charge(-1, 100));
        assertEquals(0, Geometry.charge(1, 0));
        assertEquals(100, Geometry.charge(104, 100));
        assertEquals(67, Geometry.charge(2, 3));
    }

    @Test
    public void preserveForeignEntriesAndDuplicates() {
        String original = "rotate,headset,rotate,left_clock_position";
        var add = IconList.merge(original, Set.of(), List.of("battery_icon", "wifi"));
        var again = IconList.merge(add.value(), add.owned(), List.of("battery_icon", "wifi"));
        assertEquals(add, again);
        var stop = IconList.merge(add.value() + ",alarm_clock", add.owned(), List.of());
        assertEquals(original + ",alarm_clock", stop.value());
        assertTrue(stop.owned().isEmpty());
    }

    @Test
    public void leavePreHiddenBatteryAlone() {
        var add = IconList.merge("battery_icon", List.of(), List.of("wifi", "battery_icon"));
        assertEquals(Set.of("wifi"), add.owned());
        assertEquals("battery_icon", IconList.merge(add.value(), add.owned(), List.of()).value());
    }

    @Test
    public void adjustOneSlotWhileRunning() {
        var edit =
                IconList.merge(
                        "wifi,clock,other",
                        List.of("wifi", "clock"),
                        List.of("clock", "battery_icon"));
        assertEquals("clock,other,battery_icon", edit.value());
        assertEquals(Set.of("clock", "battery_icon"), edit.owned());
    }

    @Test
    public void emptyListRoundTrip() {
        var hidden = IconList.merge("", Set.of(), List.of("battery_icon"));
        assertEquals("battery_icon", hidden.value());
        assertEquals("", IconList.merge(hidden.value(), hidden.owned(), List.of()).value());
    }
}
