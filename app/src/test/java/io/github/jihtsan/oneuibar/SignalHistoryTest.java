package io.github.jihtsan.oneuibar;

import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.jihtsan.oneuibar.SignalHistory.State.*;

public class SignalHistoryTest {
    private final SignalBars four = new SignalBars(4, true);

    @Test public void staleFourBarsRemainVisibleInLogButNotOnScreen() {
        var session = new SignalHistory.Session(100);
        session.sample(four, -92, 90);
        assertEquals(4, session.reading().bars().dots());
        assertTrue(session.reading().stale());
        assertEquals(0, session.reading().lit());
        session.network(SEARCH, 104);
        session.network(ONLINE, 111);
        assertEquals(0, session.reading().lit());
        session.sample(four, -93, 112);
        assertFalse(session.reading().stale());
        assertEquals(4, session.reading().lit());
    }

    @Test public void freshSignalDuringSearchRequiresRegistration() {
        var session = new SignalHistory.Session(100);
        session.network(SEARCH, 101);
        session.sample(four, -91, 102);
        session.network(SEARCH, 103);
        assertEquals(0, session.reading().lit());
        session.network(ONLINE, 104);
        assertEquals(4, session.reading().lit());
        session.network(OFF, 110);
        assertEquals(0, session.reading().lit());
        session.network(ONLINE, 112);
        assertEquals(0, session.reading().lit());
    }

    @Test public void resumedListenerUsesExistingInServiceReading() {
        var session = new SignalHistory.Session(0);
        session.network(ONLINE, 300);
        assertEquals(0, session.reading().lit());
        session.sample(four, -90, 250);
        assertEquals(4, session.reading().lit());
        session.network(EMERGENCY, 310);
        assertEquals(0, session.reading().lit());
    }

    @Test public void historyOnlyStoresChangesAndKeepsSlotsSeparate() {
        SignalHistory history = new SignalHistory();
        var session = new SignalHistory.Session(0);
        session.network(ONLINE, 100);
        session.sample(four, -90, 101);
        history.record(0, 10, 10, session.reading());
        history.record(0, 11, 11, session.reading());
        assertEquals(1, history.events(0).size());
        for (int i = 0; i <= SignalHistory.LIMIT; i++) {
            session.sample(four, -90 - i % 2, 102 + i);
            history.record(1, i, i, session.reading());
        }
        assertEquals(SignalHistory.LIMIT, history.events(1).size());
        assertEquals(1, history.events(1).get(0).elapsed());
        history.clear(1);
        assertTrue(history.events(1).isEmpty());
        assertEquals(1, history.events(0).size());
    }
}
