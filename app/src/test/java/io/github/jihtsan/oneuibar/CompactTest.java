package io.github.jihtsan.oneuibar;

import static android.os.BatteryManager.*;
import static android.telephony.TelephonyDisplayInfo.*;
import static android.telephony.TelephonyManager.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class CompactTest {
    private static CompactState battery(int level, int status, boolean saving) {
        return new CompactState(level, status, saving, 3, SignalRows.single(3), "4G");
    }

    @Test
    public void automaticallyShowDigitsThroughTwentyPercent() {
        assertTrue(battery(20, BATTERY_STATUS_CHARGING, false).digits(false));
        assertFalse(battery(21, BATTERY_STATUS_DISCHARGING, false).digits(false));
        assertTrue(battery(100, BATTERY_STATUS_FULL, false).digits(true));
    }

    @Test
    public void chargeAndFullOverrideSavingButPluggedPauseDoesNot() {
        assertEquals(0xff31ce82, battery(12, BATTERY_STATUS_CHARGING, true).energyColor(0));
        assertEquals(0xff31ce82, battery(100, BATTERY_STATUS_FULL, false).energyColor(0));
        assertEquals(0xffff6557, battery(20, BATTERY_STATUS_NOT_CHARGING, true).energyColor(0));
        assertEquals(0xffffb433, battery(45, BATTERY_STATUS_DISCHARGING, true).energyColor(0));
        assertEquals(42, battery(80, BATTERY_STATUS_NOT_CHARGING, false).energyColor(42));
    }

    @Test
    public void networkFallbacks() {
        assertEquals("", new CompactState(67, 0, false, 0, SignalRows.single(1), "4G").center());
        assertEquals("5G", new CompactState(67, 0, false, -1, SignalRows.single(3), "5G").center());
        assertEquals("67", new CompactState(67, 0, false, -1, SignalRows.NONE, "").center());
        assertEquals("5G", CompactState.generation(NETWORK_TYPE_NR, 0));
        assertEquals("5G", CompactState.generation(NETWORK_TYPE_LTE, OVERRIDE_NETWORK_TYPE_NR_NSA));
        assertEquals("4G", CompactState.generation(NETWORK_TYPE_LTE, 0));
        assertEquals("", CompactState.generation(NETWORK_TYPE_UNKNOWN, 0));
    }
}
