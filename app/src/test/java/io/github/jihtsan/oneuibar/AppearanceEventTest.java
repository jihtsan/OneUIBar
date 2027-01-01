package io.github.jihtsan.oneuibar;

import static org.junit.Assert.*;

import org.junit.Test;

public class AppearanceEventTest {
    @Test public void selectOnlyBarAttributeMessages() {
        assertTrue(AppearanceEvents.matches("updateSystemBarAttributes, bhv=2, apr=0, "
                + "statusBarAprRegions=[AppearanceRegion{ bounds=[0,0][1440,3120]}]"));
        assertTrue(AppearanceEvents.matches("updateSystemBarAttributes, bhv=1, apr=520, "
                + "statusBarAprRegions=[AppearanceRegion{LIGHT_STATUS_BARS bounds=[0,0][1440,3120]}]"));
        assertFalse(AppearanceEvents.matches("updateSystemBarAttributes: displayId=0"));
        assertFalse(AppearanceEvents.matches("statusBarAprRegions=[]"));
        assertFalse(AppearanceEvents.matches("unexpected updateSystemBarAttributes, statusBarAprRegions=[]"));
    }

    @Test public void singleRequestHasNoIdleFollowUp() {
        var gate = new AppearanceEvents.Gate();
        assertTrue(gate.request());
        gate.begin();
        assertFalse(gate.finish());
    }

    @Test public void mergeBurstAndHonorLastEventDuringRead() {
        var gate = new AppearanceEvents.Gate();
        assertTrue(gate.request());
        assertFalse(gate.request());
        gate.begin();
        assertFalse(gate.request());
        assertFalse(gate.request());
        assertTrue(gate.finish());
        assertTrue(gate.request());
        gate.begin();
        assertFalse(gate.finish());
    }
}
