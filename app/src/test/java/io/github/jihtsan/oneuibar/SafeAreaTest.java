package io.github.jihtsan.oneuibar;

import static io.github.jihtsan.oneuibar.LayoutItem.*;
import static org.junit.Assert.*;

import java.io.*;
import java.util.*;
import org.junit.Test;

public class SafeAreaTest {
    private static final SafeArea.Block PRIVACY = new SafeArea.Block(335, 0, 384, 40, "privacy");
    private static final SafeArea.Block CAMERA = new SafeArea.Block(177, 0, 207, 37, "camera");

    @Test public void unionAvoidsDoubleCountingAndSkipsOtherRows() {
        var blocks = List.of(PRIVACY, CAMERA, new SafeArea.Block(330, 0, 355, 40, "speed"));
        assertEquals(new SafeArea.Band(207, 330), SafeArea.solve(384, 22, 13, 18, 1, blocks).room());
        assertEquals(60, SafeArea.solve(384, 22, 13, 60, 1, blocks).margin(), 0);
        assertEquals(18, SafeArea.solve(384, 58, 12, 18, 1, blocks).margin(), 0);
        assertEquals(new SafeArea.Band(18, 177), SafeArea.solve(384, 22, 13, 18, 2, blocks).room());
    }

    @Test public void unknownGroupAndVariableSpeedUseOneReservation() {
        assertEquals(0, SafeArea.nativeEdge(0, 0, 0, 0), 0);
        assertEquals(48, SafeArea.nativeEdge(32, 18, 32, 0), 0);
        assertEquals(48, SafeArea.nativeEdge(41, 27, 32, 0), 0);
        assertEquals(74, SafeArea.nativeEdge(60, 18, 32, 18), 0);
        assertEquals(85, SafeArea.nativeEdge(0, 0, 32, 18 + 19), 0);
    }

    @Test public void allSubsetsStayWithinOneSegmentOrReturnCriticalItems() {
        var order = order("SPEED,DUO,NFC");
        for (int mask = 0; mask < 1 << values().length; mask++) {
            var active = EnumSet.noneOf(LayoutItem.class);
            for (var item : values()) if ((mask & (1 << item.ordinal())) != 0) active.add(item);
            for (int width : new int[]{0, 20, 60, 128, 260}) {
                var room = new SafeArea.Band(215, 215 + width);
                var row = fit(order, active, room, 15, 26, 32, 5, true);
                float x = 215;
                var union = EnumSet.noneOf(LayoutItem.class);
                for (var slot : row.items()) {
                    assertTrue(slot.center() - slot.size()/2 >= x - .001f);
                    x = slot.center() + slot.size()/2;
                    assertTrue(x <= room.right() + .001f);
                    assertTrue(union.add(slot.item()));
                }
                if (row.restore()) assertTrue(union.isEmpty());
                else for (var key : List.of(VPN, PLANE, HOTSPOT, DUO))
                    if (active.contains(key)) assertTrue(union.contains(key));
                union.addAll(row.omitted());
                assertEquals(active, union);
            }
        }
    }

    @Test public void inwardDriftNeverCrossesAnObstacle() {
        for (int minute = 0; minute < 24; minute++) {
            float dx = SafeArea.drift(.4f, true, minute);
            assertTrue(dx <= 0 && dx >= -.4f);
            assertEquals(-dx, SafeArea.drift(.4f, false, minute), 0);
            assertEquals(0, SafeArea.drift(0, true, minute), 0);
        }
    }

    @Test public void standaloneAndOverlappingRegionsNeverCrossTheCamera() {
        for (int side : new int[]{0, 1}) {
            var result = SafeArea.solve(320, 22, 22, 140, side, List.of(CAMERA, PRIVACY));
            assertTrue(result.room().width() < 44);
            assertTrue(fit(order(""), Set.of(DUO), result.room(), 15, 44, 32, 5, true).restore());
        }
    }

    @Test public void disablingSimplificationRestoresInsteadOfClipping() {
        assertTrue(fit(order(""), Set.of(DUO, SPEED), new SafeArea.Band(0, 52),
                15, 26, 32, 5, false).restore());
        assertFalse(managedSlots(Set.of(NFC, POWER, DATA)).contains("nfc"));
        for (var key : List.of("camera", "microphone", "location", "screen_record", "cast"))
            assertFalse(managedSlots(Set.of()).contains(key));
    }

    private SamsungBounds parse(String input) throws IOException {
        return SamsungBounds.read(new BufferedReader(new StringReader(input)));
    }

    @Test public void collapsedBarOnlyAndGoneSpeedIsNotActive() throws Exception {
        String base = "Bar{aaa V.E...... ........ 0,0-1440,149 #abc com.android.systemui:id/status_bar}\n"
                + "Layout{bb V.E...... ........ 1319,0-1388,117 #abc com.android.systemui:id/system_icon_area}\n";
        String speed = "Speed{cc V.E...... ......ID 0,27-69,89 #abc com.android.systemui:id/networkSpeed}";
        assertEquals(new SamsungBounds(1440, 0, 121, 69), parse(base + speed));
        assertEquals(0, parse(base + speed.replace("V.E", "G.E")).speed());
        assertEquals(SamsungBounds.NONE, parse(speed));
        assertEquals(SamsungBounds.NONE, parse(base + base));
        assertEquals(SamsungBounds.NONE, parse(base.replace("1388", "1900")));
    }

    @Test public void speedUsesElapsedTimeAndRebasesAfterCounterReset() {
        var meter = new SpeedMeter();
        assertEquals(SpeedMeter.WAIT, meter.sample(1, 200, 400, true));
        assertEquals(new SpeedMeter.Reading("118", "B/s"), meter.sample(2001, 400, 436, true));
        assertEquals(SpeedMeter.WAIT, meter.sample(3001, 10, 460, true));
        assertEquals(new SpeedMeter.Reading("1.00", "KB/s"), meter.sample(4001, 1034, 9999, false));
        assertEquals(SpeedMeter.WAIT, meter.sample(4001, 1034, 9999, false));
        assertEquals(SpeedMeter.WAIT, meter.sample(5001, -1, -1, true));
        assertEquals(new SpeedMeter.Reading("128", "MB/s"), SpeedMeter.format(128 * 1048576d));
        assertEquals("9999+", SpeedMeter.format(1e15).value());
    }
}
