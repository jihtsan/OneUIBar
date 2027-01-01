package io.github.jihtsan.oneuibar;

import android.content.Context;
import android.net.*;
import android.net.wifi.WifiInfo;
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
    private CellCallback cellCallback;
    private TelephonyManager phone;
    private int subscription = SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    private boolean showType;
    private int cell = -1;
    private String generation = "";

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
        return new CompactState(level, status, saving, wifiLevel(), cell, generation);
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
        else if (cellCallback == null) checkSubscription();
    }

    void checkSubscription() {
        try {
            int id = SubscriptionManager.getDefaultDataSubscriptionId();
            if (cellCallback != null && subscription == id) return;
            stopCell();
            if (!SubscriptionManager.isValidSubscriptionId(id)) return;
            TelephonyManager base = context.getSystemService(TelephonyManager.class);
            if (base == null) return;
            subscription = id;
            phone = base.createForSubscriptionId(id);
            cellCallback = new CellCallback();
            phone.registerTelephonyCallback(context.getMainExecutor(), cellCallback);
        } catch (RuntimeException unavailable) {
            stopCell();
        }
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

    private void stopCell() {
        if (cellCallback != null) {
            try {
                phone.unregisterTelephonyCallback(cellCallback);
            } catch (RuntimeException ignored) {
                // The active subscription may have disappeared.
            }
            cellCallback = null;
        }
        phone = null;
        cell = -1;
        generation = "";
    }

    private final class CellCallback extends TelephonyCallback
            implements TelephonyCallback.SignalStrengthsListener, TelephonyCallback.DisplayInfoListener {
        @Override
        public void onSignalStrengthsChanged(SignalStrength signal) {
            if (this != cellCallback) return;
            if (cell == signal.getLevel()) return;
            cell = signal.getLevel();
            changed.run();
        }

        @Override
        public void onDisplayInfoChanged(TelephonyDisplayInfo info) {
            if (this != cellCallback) return;
            String next = CompactState.generation(info.getNetworkType(), info.getOverrideNetworkType());
            if (generation.equals(next)) return;
            generation = next;
            if (showType && wifiLevel() < 0) changed.run();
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
