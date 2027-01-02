package io.github.jihtsan.oneuibar;

import static org.junit.Assert.*;

import org.junit.Test;

public class IndicatorPlanTest {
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
