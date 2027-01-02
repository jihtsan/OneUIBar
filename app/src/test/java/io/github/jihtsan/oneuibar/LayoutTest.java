package io.github.jihtsan.oneuibar;

import static org.junit.Assert.*;

import java.time.LocalDateTime;
import java.util.*;
import org.junit.Test;

public class LayoutTest {
    @Test public void independentSwitchesAndFormatsPreserveProtectedSlots() {
        for (int bits = 0; bits < 16; bits++) for (BarClock format : BarClock.values()) {
            boolean time = (bits & 1) != 0, notices = (bits & 2) != 0;
            boolean status = (bits & 4) != 0, duo = (bits & 8) != 0;
            var plan = new IndicatorPlan(time, notices, status, duo, format);
            var slots = plan.hiddenSlots(Set.of(LayoutItem.DUO));
            assertEquals(time, plan.customClock() ^ !slots.contains("clock"));
            assertEquals(!status, slots.contains("mode"));
            assertEquals(!status, slots.contains("alarm_clock"));
            for (String key : List.of("wifi", "mobile", "mobile2", "stacked_mobile", "battery_icon"))
                assertEquals(!status || duo, slots.contains(key));
            for (String key : List.of("camera", "microphone", "screen_record", "location", "cast", "vpn"))
                assertFalse(slots.contains(key));
            assertEquals(slots, new IndicatorPlan(time, !notices, status, duo, format).hiddenSlots(Set.of(LayoutItem.DUO)));
        }
    }

    @Test public void allSwitchTransitionsRestorePreexistingEntries() {
        String old = "headset,rotate,headset,left_clock_position";
        var state = IconList.merge(old, Set.of(), Set.of());
        for (int n = 0; n < 16; n++) {
            var plan = new IndicatorPlan((n&1)>0, (n&2)>0, (n&4)>0, (n&8)>0, BarClock.SECONDS);
            state = IconList.merge(state.value(), state.owned(), plan.hiddenSlots(Set.of(LayoutItem.DUO)));
            assertTrue(state.value().startsWith(old));
        }
        assertEquals(old, IconList.merge(state.value(), state.owned(), Set.of()).value());
    }

    @Test public void clockExamplesUseLocalWallTime() {
        var local = LocalDateTime.of(2027, 1, 3, 9, 8, 7);
        assertEquals("09:08", BarClock.HOURS.format(local));
        assertEquals("09:08:07", BarClock.SECONDS.format(local));
        assertEquals("1月3日", BarClock.DATE.format(local));
        assertEquals("2027年1月", BarClock.MONTH.format(local));
        assertEquals("星期日", BarClock.WEEKDAY.format(local));
        assertEquals("2027/01/03", BarClock.FULL_DATE.format(local));
        assertTrue(BarClock.DATE_TIME.format(local).endsWith("09:08"));
        assertTrue(BarClock.WEEK_TIME.format(local).contains("日"));
        assertTrue(BarClock.DATE_WEEK.format(local).endsWith("星期日"));
        assertEquals(BarClock.HOURS, BarClock.at(-1));
        assertEquals(BarClock.HOURS, BarClock.at(99));
    }

    @Test public void clockAlignsToNextBoundary() {
        assertEquals(1, BarClock.SECONDS.nextTick(999));
        assertEquals(1000, BarClock.SECONDS.nextTick(1000));
        assertEquals(60000, BarClock.HOURS.nextTick(60000));
        assertEquals(100, BarClock.WEEKDAY.nextTick(59900));
    }

    @Test public void nativeClockAlwaysPrecedesNotificationsForHours() {
        for (boolean duo : List.of(true, false)) {
            var p = new IndicatorPlan(true, true, true, duo, BarClock.HOURS);
            assertFalse(p.customClock());
            assertFalse(p.hiddenSlots(Set.of()).contains("clock"));
        }
    }

    @Test public void customTimeStaysLeftAndFitsBeforeCutout() {
        for (float height : new float[]{28, 40, 48}) for (int notices = 0; notices <= 5; notices++)
            for (float end : new float[]{70, 125, 166}) for (float ems : new float[]{0, 4, 8, 14}) {
                var clock = ClockPosition.place(22, end, height, ems, notices);
                assertEquals(22, clock.x(), .001);
                assertTrue(clock.x() + ems * clock.font() <= end + .001f);
                assertEquals(height * .55f, clock.y(), .001);
                assertTrue(clock.iconsX() >= clock.x() + ems * clock.font());
                float iconsWidth = clock.count() * ClockPosition.STEP + (clock.overflow() ? 6 : 0);
                if (iconsWidth > 0) assertTrue(clock.iconsX() + iconsWidth <= end + .001);
                assertTrue(clock.count() <= notices);
            }
    }

    @Test public void secondsAndDatesLeaveSpaceForIconsOnTheSameLine() {
        for (int count = 0; count < 5; count++) {
            var row = ClockPosition.place(12, 168, 40, 4.4f, count);
            assertEquals(22, row.y(), 0);
            assertEquals(count, row.count());
            assertEquals(82, row.iconsX(), .001);
        }
        var date = ClockPosition.place(12, 168, 40, 6.5f, 4);
        assertEquals(22, date.y(), 0);
        assertEquals(2, date.count());
        assertTrue(date.overflow());
    }

    @Test public void onlyActiveReplacementsTakeOverAndReleaseTogether() {
        var p = new IndicatorPlan(true, false, true, true, BarClock.HOURS);
        assertEquals(Set.of(), p.hiddenSlots(Set.of()));
        var slots = p.hiddenSlots(Set.of(LayoutItem.SOUND, LayoutItem.DUO));
        assertTrue(slots.containsAll(List.of("volume", "mute", "battery_icon")));
        assertFalse(slots.contains("bluetooth"));
        assertFalse(slots.contains("vpn"));
    }
}
