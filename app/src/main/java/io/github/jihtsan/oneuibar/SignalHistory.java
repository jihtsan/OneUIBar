package io.github.jihtsan.oneuibar;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Main-thread only. Never retain subscription IDs, phone numbers or raw radio reports. */
final class SignalHistory {
    static final SignalHistory LIVE = new SignalHistory();
    static final int LIMIT = 120;
    static final int NO_DBM = Integer.MAX_VALUE;
    enum State {
        START("监听开始"), SEARCH("未入网"), OFF("无线关闭"), EMERGENCY("仅紧急"),
        ONLINE("已入网"), STOP("已停用"), PAUSE("监听暂停"), ERROR("监听失败");

        final String label;
        State(String label) { this.label = label; }
        boolean end() { return this == STOP || this == PAUSE || this == ERROR; }
    }

    record Reading(State state, SignalBars bars, int dbm, boolean stale) {
        int lit() {
            if (state.end()) return -1;
            if (state != State.ONLINE || stale || bars.dots() < 0) return 0;
            return bars.dots();
        }

        String status() {
            if (stale && state == State.ONLINE) return "等新值";
            if (state == State.ONLINE && bars.dots() < 0) return "等信号";
            return state.label;
        }
    }

    record Event(long elapsed, long wallTime, Reading reading) {}

    /** Keep radio samples separate from the registration gate used by the real indicator. */
    static final class Session {
        private long since;
        private State state = State.START;
        private SignalBars bars = SignalBars.UNKNOWN;
        private int dbm = NO_DBM;
        private long measured;

        Session(long since) { this.since = since; }

        void network(State next, long now) {
            if (next == state) return;
            if (next != State.ONLINE) since = now;
            state = next;
        }

        void sample(SignalBars report, int strength, long timestamp) {
            bars = report;
            dbm = strength;
            measured = timestamp;
        }

        Reading reading() {
            return new Reading(state, bars, dbm, bars.dots() >= 0 && measured < since);
        }
    }

    private final List<ArrayDeque<Event>> slots = List.of(new ArrayDeque<>(), new ArrayDeque<>());
    final Set<Runnable> observers = new HashSet<>();

    List<Event> events(int slot) { return List.copyOf(slots.get(slot)); }

    void record(int slot, long elapsed, long time, Reading reading) {
        ArrayDeque<Event> log = slots.get(slot);
        if (!log.isEmpty() && log.getLast().reading().equals(reading)) return;
        if (log.size() == LIMIT) log.removeFirst();
        log.addLast(new Event(elapsed, time, reading));
        for (Runnable observer : observers) observer.run();
    }

    void clear(int slot) {
        slots.get(slot).clear();
        for (Runnable observer : observers) observer.run();
    }
}
