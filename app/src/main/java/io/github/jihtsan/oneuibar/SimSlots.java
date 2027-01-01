package io.github.jihtsan.oneuibar;

import android.telephony.TelephonyManager;

/** Active subscriptions in logical slot order, independent of which one carries data. */
record SimSlots(int first, int second, int data) {
    static final SimSlots NONE = new SimSlots(-1, -1, -1);

    // Samsung can retain a valid subscription for a SIM disabled in SIM manager.
    // Gate on card readiness, never on signal level (a usable card can have zero bars).
    static int readyId(int id, int state) {
        return state == TelephonyManager.SIM_STATE_READY && id >= 0 && id != Integer.MAX_VALUE
                ? id : -1;
    }

    static SimSlots select(int slot0, int slot1, int active, int preferred) {
        if (slot0 < 0) return slot1 < 0 ? NONE : new SimSlots(slot1, -1, slot1);
        if (slot1 < 0 || slot1 == slot0) return new SimSlots(slot0, -1, slot0);
        int data = active == slot1 || (active != slot0 && preferred == slot1) ? slot1 : slot0;
        return new SimSlots(slot0, slot1, data);
    }

    int dataRow() {
        return second >= 0 && data == second ? 1 : 0;
    }

    SignalRows rows(int upper, int lower) {
        if (first < 0) return SignalRows.NONE;
        if (second < 0) return SignalRows.single(upper);
        return SignalRows.dual(upper, lower, dataRow());
    }
}
