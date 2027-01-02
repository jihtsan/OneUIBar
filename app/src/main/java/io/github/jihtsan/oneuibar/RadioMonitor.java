package io.github.jihtsan.oneuibar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.*;
import android.net.wifi.WifiInfo;
import android.os.Build;
import android.os.SystemClock;
import io.github.jihtsan.oneuibar.SignalHistory.State;
import android.telephony.*;

import java.util.LinkedHashMap;
import java.util.Map;

/** Main-thread subscriptions exist only for visible network indicators. */
final class RadioMonitor {
    private final Context context;
    private final Runnable changed;
    private final ConnectivityManager networks;
    private final Map<Network, Integer> strengths = new LinkedHashMap<>();
    private WifiCallback wifiCallback;
    private final CellCallback[] callbacks = new CellCallback[2];
    private SimSlots slots = SimSlots.NONE;
    private boolean showType, observingSlots;
    private static final boolean SAMSUNG = "samsung".equalsIgnoreCase(Build.MANUFACTURER);

    private final BroadcastReceiver subscriptionChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent event) {
            // Re-read the public slot mapping, never trust broadcast extras.
            if (observingSlots && checkSubscription()) changed.run();
        }
    };

    RadioMonitor(Context context, Runnable changed) {
        this.context = context;
        this.changed = changed;
        networks = context.getSystemService(ConnectivityManager.class);
    }

    private int wifiLevel() {
        int wifi = -1;
        for (int strength : strengths.values()) wifi = Math.max(wifi, strength);
        return wifi;
    }

    CompactState snapshot(int level, int status, boolean saving) {
        CellCallback data = callbacks[slots.dataRow()];
        return new CompactState(level, status, saving, wifiLevel(), rows(),
                data == null ? "" : data.generation);
    }

    void configure(IndicatorPlan plan) {
        showType = plan.compact();
        if (!plan.compact()) stopWifi();
        else if (wifiCallback == null) {
            NetworkRequest request = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
            wifiCallback = new WifiCallback();
            try {
                networks.registerNetworkCallback(request, wifiCallback,
                        new android.os.Handler(context.getMainLooper()));
            } catch (RuntimeException unavailable) {
                wifiCallback = null;
            }
        }
        if (!plan.compact()) stopCell();
        else if (!observingSlots) {
            IntentFilter filter = new IntentFilter(TelephonyManager.ACTION_MULTI_SIM_CONFIG_CHANGED);
            filter.addAction(CarrierConfigManager.ACTION_CARRIER_CONFIG_CHANGED);
            filter.addAction("android.intent.action.SIM_STATE_CHANGED");
            context.registerReceiver(subscriptionChanges, filter, Context.RECEIVER_EXPORTED);
            observingSlots = true;
            checkSubscription(true);
        }
    }

    @SuppressWarnings("deprecation")
    private int slotId(int slot, int fallback) {
        int id;
        try {
            if (Build.VERSION.SDK_INT >= 34) id = SubscriptionManager.getSubscriptionId(slot);
            else {
                int[] ids = context.getSystemService(SubscriptionManager.class).getSubscriptionIds(slot);
                id = ids == null || ids.length == 0 ? -1 : ids[0];
            }
            if (id < 0 && fallback >= 0 && SubscriptionManager.getSlotIndex(fallback) == slot)
                id = fallback;
            int state = context.getSystemService(TelephonyManager.class).getSimState(slot);
            return SimSlots.readyId(id, state);
        } catch (RuntimeException unavailable) {
            return -1;
        }
    }

    boolean checkSubscription() { return checkSubscription(false); }

    private boolean checkSubscription(boolean resumed) {
        if (!observingSlots) return false;
        int preferred = -1, active = -1;
        try {
            preferred = SubscriptionManager.getDefaultDataSubscriptionId();
            active = SubscriptionManager.getActiveDataSubscriptionId();
        } catch (RuntimeException unavailable) {
            // If only one of the data IDs is available, use it.
        }
        int fallback = active >= 0 ? active : preferred;
        int first = slotId(0, fallback), second = slotId(1, fallback);
        SimSlots next = SimSlots.select(first, second, active, preferred);
        boolean update = !next.equals(slots);
        SimSlots previous = slots;
        slots = next;
        for (int i = 0; i < callbacks.length; i++) {
            CellCallback old = callbacks[i];
            if (old == null) continue;
            int id = i == 0 ? slots.first() : slots.second();
            if (old.id != id || old.slot != (id == first ? 0 : 1)) {
                unregister(i, old.id == first || old.id == second ? State.PAUSE : State.STOP);
            }
        }
        for (int i = 0; i < callbacks.length; i++) {
            int id = i == 0 ? slots.first() : slots.second();
            if (id < 0 || callbacks[i] != null) continue;
            int slot = id == first ? 0 : 1;
            boolean added = !resumed && id != previous.first() && id != previous.second();
            try {
                TelephonyManager phone = context.getSystemService(TelephonyManager.class)
                        .createForSubscriptionId(id);
                callbacks[i] = new CellCallback(phone, id, i, slot, added);
                phone.registerTelephonyCallback(context.getMainExecutor(), callbacks[i]);
                update = true;
            } catch (RuntimeException unavailable) {
                unregister(i, State.ERROR);
            }
        }
        return update;
    }

    private SignalRows rows() {
        return slots.rows(dots(0), dots(1));
    }

    private int dots(int row) {
        return callbacks[row] == null ? -1 : callbacks[row].reading.lit();
    }

    String diagnostics() {
        StringBuilder result = new StringBuilder("signal: rows=").append(rows().count());
        for (var callback : callbacks) {
            if (callback == null) continue;
            result.append(" row").append(callback.row + 1).append('=')
                    .append(callback.reading.bars().samsung() ? "samsung" : "android")
                    .append('/').append(callback.reading.bars().dots())
                    .append(" lit=").append(callback.reading.lit())
                    .append(" state=").append(callback.reading.state());
        }
        return result.toString();
    }

    private void stopWifi() {
        if (wifiCallback != null) {
            try {
                networks.unregisterNetworkCallback(wifiCallback);
            } catch (RuntimeException ignored) {
                // Network service may already have dropped this callback.
            }
            wifiCallback = null;
            strengths.clear();
        }
    }

    private void unregister(int row, State reason) {
        CellCallback old = callbacks[row];
        callbacks[row] = null;
        if (old == null) return;
        log(old.slot, new SignalHistory.Reading(reason, SignalBars.UNKNOWN, SignalHistory.NO_DBM, false));
        try {
            old.phone.unregisterTelephonyCallback(old);
        } catch (RuntimeException ignored) {
            // The active subscription may have disappeared.
        }
    }

    private void stopCell() {
        if (observingSlots) context.unregisterReceiver(subscriptionChanges);
        observingSlots = false;
        for (int i = 0; i < callbacks.length; i++) unregister(i, State.PAUSE);
        slots = SimSlots.NONE;
    }

    private static void log(int slot, SignalHistory.Reading reading) {
        SignalHistory.LIVE.record(slot, SystemClock.elapsedRealtime(), System.currentTimeMillis(), reading);
    }

    @SuppressWarnings("deprecation")
    private static State registration(ServiceState service) {
        if (service.getState() == ServiceState.STATE_POWER_OFF) return State.OFF;
        boolean hasCellularInfo = false;
        for (NetworkRegistrationInfo info : service.getNetworkRegistrationInfoList()) {
            if (info.getTransportType() != AccessNetworkConstants.TRANSPORT_TYPE_WWAN) continue;
            hasCellularInfo = true;
            if (Build.VERSION.SDK_INT >= 34 ? info.isNetworkRegistered() : info.isRegistered())
                return State.ONLINE;
        }
        if (!hasCellularInfo && service.getState() == ServiceState.STATE_IN_SERVICE) return State.ONLINE;
        return service.getState() == ServiceState.STATE_EMERGENCY_ONLY ? State.EMERGENCY : State.SEARCH;
    }

    private static int strength(SignalStrength signal, String radio) {
        var cells = signal.getCellSignalStrengths();
        for (CellSignalStrength cell : cells) {
            if (radio.equals("20") && cell instanceof CellSignalStrengthNr
                    || radio.equals("14") && cell instanceof CellSignalStrengthLte)
                return cell.getDbm();
        }
        return cells.size() == 1 ? cells.get(0).getDbm() : SignalHistory.NO_DBM;
    }

    private final class CellCallback extends TelephonyCallback
            implements TelephonyCallback.SignalStrengthsListener, TelephonyCallback.DisplayInfoListener,
            TelephonyCallback.ServiceStateListener {
        private final TelephonyManager phone;
        private final int id, row, slot;
        private final SignalHistory.Session session;
        private SignalHistory.Reading reading;
        private String generation = "";

        CellCallback(TelephonyManager phone, int id, int row, int slot, boolean added) {
            this.phone = phone;
            this.id = id;
            this.row = row;
            this.slot = slot;
            session = new SignalHistory.Session(added ? SystemClock.elapsedRealtime() : 0);
            reading = session.reading();
            log(slot, reading);
        }

        private void publish() {
            int before = reading.lit();
            reading = session.reading();
            log(slot, reading);
            if (reading.lit() != before) changed.run();
        }

        @Override public void onServiceStateChanged(ServiceState service) {
            if (this != callbacks[row]) return;
            session.network(registration(service), SystemClock.elapsedRealtime());
            publish();
        }

        @Override public void onSignalStrengthsChanged(SignalStrength signal) {
            if (this != callbacks[row]) return;
            String report = SAMSUNG ? signal.toString() : null;
            session.sample(SignalBars.read(report, signal.getLevel()),
                    strength(signal, SignalBars.radio(report)), signal.getTimestampMillis());
            publish();
        }

        @Override public void onDisplayInfoChanged(TelephonyDisplayInfo info) {
            if (this != callbacks[row]) return;
            String next = CompactState.generation(info.getNetworkType(), info.getOverrideNetworkType());
            if (generation.equals(next)) return;
            generation = next;
            if (showType && id == slots.data() && wifiLevel() < 0) changed.run();
        }
    }

    private final class WifiCallback extends ConnectivityManager.NetworkCallback {
        @Override
        public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
            if (this != wifiCallback) return;
            int previous = wifiLevel();
            int dbm = caps.getTransportInfo() instanceof WifiInfo info
                    ? info.getRssi() : caps.getSignalStrength();
            if (dbm <= -127 || dbm >= 0) strengths.remove(network);
            else strengths.put(network, Math.max(0, Math.min(3, (dbm + 95) / 10)));
            if (previous != wifiLevel()) changed.run();
        }

        @Override
        public void onLost(Network network) {
            if (this != wifiCallback) return;
            int previous = wifiLevel();
            strengths.remove(network);
            if (previous != wifiLevel()) changed.run();
        }
    }
}
