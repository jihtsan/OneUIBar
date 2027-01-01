package io.github.jihtsan.oneuibar;

import static org.junit.Assert.*;

import java.util.Set;
import org.junit.Test;

public class IndicatorPlanTest {
    @Test public void ringAndHiddenLayoutNeedNoStripSources() {
        var ring = IndicatorPlan.visible(false, false, false, ignored -> true);
        assertEquals(IndicatorPlan.NONE, ring);
        assertFalse(ring.minute());
        assertFalse(ring.cell());
        assertFalse(ring.wifi());
    }

    @Test public void compactLayoutIgnoresThePreviousStripItems() {
        var smart = IndicatorPlan.visible(true, true, false, ignored -> true);
        assertFalse(smart.strip());
        assertTrue(smart.wifi() && smart.cell() && smart.shift() && smart.minute());
        assertFalse(smart.clock() || smart.alarm() || smart.sound() || smart.thermal());
        assertFalse(IndicatorPlan.visible(true, true, true, ignored -> true).minute());
    }

    @Test public void stripSelectsOnlyVisibleItems() {
        var selected = Set.of("item_mode", "item_wifi", "item_alarm");
        var strip = IndicatorPlan.visible(false, true, false, selected::contains);
        assertTrue(strip.strip() && strip.sound() && strip.alarm() && strip.wifi());
        assertFalse(strip.cell() || strip.thermal() || strip.minute());
        var clock = IndicatorPlan.visible(false, true, true, "item_clock"::equals);
        assertTrue(clock.clock() && clock.minute());
        assertFalse(clock.wifi() || clock.cell() || clock.sound() || clock.alarm());
    }

    @Test public void ignoreUnchangedReadingsAndHiddenTemperature() {
        var compact = IndicatorPlan.visible(true, false, false, ignored -> true);
        assertFalse(compact.batteryChanged(81, 81, 300, 301, 2, 2));
        assertTrue(compact.batteryChanged(81, 80, 300, 301, 2, 2));
        assertTrue(compact.batteryChanged(81, 81, 300, 301, 2, 3));
        var thermal = IndicatorPlan.visible(false, true, false, "item_thermal"::equals);
        assertFalse(thermal.batteryChanged(81, 81, 300, 300, 2, 2));
        assertTrue(thermal.batteryChanged(81, 81, 300, 301, 2, 2));
    }

    @Test public void animationOnlyWhileChargingWithMotionEnabled() {
        assertEquals(0, IndicatorPlan.motion(0, true, 30, false, true));
        assertEquals(1, IndicatorPlan.motion(1, true, 30, false, true));
        assertEquals(2, IndicatorPlan.motion(2, true, 30, false, true));
        assertEquals(2, IndicatorPlan.motion(0, false, 30, false, true));
        assertEquals(2, IndicatorPlan.motion(0, true, 0, false, true));
        assertEquals(2, IndicatorPlan.motion(0, true, 30, true, true));
        assertEquals(2, IndicatorPlan.motion(0, true, 30, false, false));
    }
}
