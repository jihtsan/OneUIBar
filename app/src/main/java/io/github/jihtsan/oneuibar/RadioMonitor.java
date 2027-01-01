package io.github.jihtsan.oneuibar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.*;
import android.net.wifi.WifiInfo;
import android.os.Build;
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
        if (!plan.wifi()) stopWifi();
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
        if (!plan.cell()) stopCell();
        else if (!observingSlots) {
            IntentFilter filter = new IntentFilter(TelephonyManager.ACTION_MULTI_SIM_CONFIG_CHANGED);
            filter.addAction(CarrierConfigManager.ACTION_CARRIER_CONFIG_CHANGED);
            filter.addAction("android.intent.action.SIM_STATE_CHANGED");
            context.registerReceiver(subscriptionChanges, filter, Context.RECEIVER_EXPORTED);
            observingSlots = true;
            checkSubscription();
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

    boolean checkSubscription() {
        if (!observingSlots) return false;
        int preferred = -1, active = -1;
        try {
            preferred = SubscriptionManager.getDefaultDataSubscriptionId();
            active = SubscriptionManager.getActiveDataSubscriptionId();
        } catch (RuntimeException unavailable) {
            // If only one of the data IDs is available, use it.
        }
        int fallback = active >= 0 ? active : preferred;
        SimSlots next = SimSlots.select(slotId(0, fallback), slotId(1, fallback), active, preferred);
        boolean update = !next.equals(slots);
        slots = next;
        for (int i = 0; i < callbacks.length; i++) {
            int id = i == 0 ? slots.first() : slots.second();
            CellCallback old = callbacks[i];
            if (old != null && old.id == id) continue;
            unregister(i);
            if (id < 0) continue;
            try {
                TelephonyManager phone = context.getSystemService(TelephonyManager.class)
                        .createForSubscriptionId(id);
                callbacks[i] = new CellCallback(phone, id, i);
                phone.registerTelephonyCallback(context.getMainExecutor(), callbacks[i]);
                update = true;
            } catch (RuntimeException unavailable) {
                unregister(i);
            }
        }
        return update;
    }

    private SignalRows rows() {
        return slots.rows(dots(0), dots(1));
    }

    private int dots(int row) {
        return callbacks[row] == null ? -1 : callbacks[row].bars.dots();
    }

    String diagnostics() {
        StringBuilder result = new StringBuilder("signal: rows=").append(rows().count());
        for (var callback : callbacks) {
            if (callback == null) continue;
            result.append(" row").append(callback.row + 1).append('=')
                    .append(callback.bars.samsung() ? "samsung" : "android")
                    .append('/').append(callback.bars.dots());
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

    private void unregister(int row) {
        CellCallback old = callbacks[row];
        callbacks[row] = null;
        if (old == null) return;
        try {
            old.phone.unregisterTelephonyCallback(old);
        } catch (RuntimeException ignored) {
            // The active subscription may have disappeared.
        }
    }

    private void stopCell() {
        if (observingSlots) context.unregisterReceiver(subscriptionChanges);
        observingSlots = false;
        for (int i = 0; i < callbacks.length; i++) unregister(i);
        slots = SimSlots.NONE;
    }

    private final class CellCallback extends TelephonyCallback
            implements TelephonyCallback.SignalStrengthsListener, TelephonyCallback.DisplayInfoListener {
        private final TelephonyManager phone;
        private final int id, row;
        private SignalBars bars = SignalBars.UNKNOWN;
        private String generation = "";

        CellCallback(TelephonyManager phone, int id, int row) {
            this.phone = phone;
            this.id = id;
            this.row = row;
        }

        @Override public void onSignalStrengthsChanged(SignalStrength signal) {
            if (this != callbacks[row]) return;
            SignalBars next = SignalBars.read(SAMSUNG ? signal.toString() : null, signal.getLevel());
            boolean redraw = next.dots() != bars.dots();
            bars = next;
            if (redraw) changed.run();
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
