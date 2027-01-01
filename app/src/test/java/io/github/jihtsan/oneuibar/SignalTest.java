package io.github.jihtsan.oneuibar;

import static android.telephony.TelephonyManager.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class SignalTest {
    @Test
    public void samsungBarsTakePriorityOverLowerAndroidLevel() {
        String nr = "SignalStrength:{mNr={level = 2},SignalBarInfo{ nrLevel=5 },rat=20,primary=CellSignalStrengthNr}";
        for (int standard : new int[] {1, 2})
            assertEquals(new SignalBars(5, true), SignalBars.read(nr, standard));
    }

    @Test
    public void mixedReportsUseServingRadioEvenAtZeroBars() {
        String report = "SignalBarInfo{ lteLevel=4 nrLevel=0 },rat=";
        assertEquals(new SignalBars(4, true), SignalBars.read(report + "14", 1));
        assertEquals(new SignalBars(0, true), SignalBars.read(report + "20", 4));
    }

    @Test
    public void unavailableOrChangedSamsungReportUsesStandardScale() {
        for (String report : new String[] {null, "", "SignalBarInfo{ no level },rat=14",
                "SignalBarInfo{ nrLevel=5 },rat=14", "SignalBarInfo{ nrLevel=50 },rat=20",
                "SignalBarInfo{ nrLevel=6 },rat=20", "SignalBarInfo{ nrLevel=5 },rat=201",
                "SignalBarInfo{ nrLevel=5 },rat=99", "SignalBarInfo{ nrLevel=5 }"}) {
            int[] dots = {0, 1, 3, 4, 5};
            for (int standard = 0; standard < dots.length; standard++)
                assertEquals(new SignalBars(dots[standard], false), SignalBars.read(report, standard));
        }
        assertEquals(SignalBars.UNKNOWN, SignalBars.read(null, -1));
    }

    @Test
    public void disabledPhysicalSimWithValidIdAndStaleBarsDoesNotOccupyRow() {
        int main = SimSlots.readyId(1, SIM_STATE_READY);
        int disabled = SimSlots.readyId(2, 16); // Observed on One UI when the SIM is switched off.
        SimSlots single = SimSlots.select(main, disabled, 1, 1);
        assertEquals(SignalRows.single(5), single.rows(5, 4));
        int esim = SimSlots.readyId(3, SIM_STATE_READY);
        assertEquals(SignalRows.dual(5, 4, 0), SimSlots.select(main, esim, 1, 1).rows(5, 4));
        assertEquals(SignalRows.single(5), SimSlots.select(main, disabled, 1, 1).rows(5, 4));
        assertEquals(-1, SimSlots.readyId(3, SIM_STATE_NOT_READY));
        assertEquals(-1, SimSlots.readyId(Integer.MAX_VALUE, SIM_STATE_READY));
    }

    @Test
    public void absentDuplicateAndSecondSlotOnly() {
        assertEquals(SignalRows.NONE, SimSlots.select(-1, -1, 1, 1).rows(4, 3));
        assertEquals(SignalRows.single(4), SimSlots.select(1, 1, 1, 1).rows(4, 3));
        SimSlots secondOnly = SimSlots.select(-1, 3, 1, 1);
        assertEquals(3, secondOnly.first());
        assertEquals(SignalRows.single(0), secondOnly.rows(0, -1));
    }

    @Test
    public void dataSwitchChangesEmphasisButKeepsSlotOrder() {
        SignalRows first = SimSlots.select(5, 3, 5, 3).rows(2, 4);
        SignalRows second = SimSlots.select(5, 3, 3, 5).rows(2, 4);
        assertEquals(SignalRows.dual(2, 4, 0), first);
        assertEquals(SignalRows.dual(2, 4, 1), second);
        assertEquals(second, SimSlots.select(5, 3, -1, 3).rows(2, 4));
        assertTrue(first.alpha(0, 0) > first.alpha(1, 0));
        assertTrue(second.alpha(0, 0) < second.alpha(1, 0));
    }

    @Test
    public void noReadingIsHiddenButZeroBarsAreVisible() {
        assertEquals(SignalRows.NONE, SignalRows.single(-1));
        assertEquals(SignalRows.NONE, SignalRows.dual(-1, -1, 0));
        SignalRows rows = SignalRows.dual(0, -1, 0);
        for (int dot = 0; dot < 5; dot++) {
            assertTrue(rows.alpha(0, dot) > 0);
            assertEquals(0, rows.alpha(1, dot));
        }
    }

    @Test
    public void bothArcsFollowBottomOfBatteryCircle() {
        SignalRows rows = SignalRows.dual(5, 5, 0);
        assertEquals(17f, SignalRows.single(5).radius(0), .001);
        assertEquals(17f, rows.radius(1), .001);
        assertTrue(rows.radius(1) - rows.radius(0) > 3.82);
        assertEquals(Math.PI / 2, SignalRows.angle(2), .001);
        for (int row = 0; row < 2; row++) {
            double radius = rows.radius(row);
            assertTrue(radius + 1.91 < 20);
            double previousX = -radius;
            for (int dot = 0; dot < 5; dot++) {
                double angle = SignalRows.angle(dot);
                double x = radius * Math.cos(angle);
                assertTrue(x > previousX);
                assertTrue(Math.sin(angle) > 0);
                assertEquals(Math.PI - angle, SignalRows.angle(4 - dot), .001);
                if (dot > 0)
                    assertTrue(2 * radius * Math.sin((SignalRows.angle(dot - 1) - angle) / 2) > 3.82);
                previousX = x;
            }
        }
    }
}
