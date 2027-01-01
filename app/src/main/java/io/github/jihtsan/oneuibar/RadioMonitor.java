package io.github.jihtsan.oneuibar;

import android.content.Context;
import android.net.*;
import android.net.wifi.WifiInfo;
import android.telephony.*;

import java.util.LinkedHashMap;
import java.util.Map;

/** Main-thread subscriptions exist only while the compact indicator is visible. */
final class RadioMonitor {
    private final Context context;
    private final Runnable changed;
    private final ConnectivityManager networks;
    private final Map<Network, Integer> strengths = new LinkedHashMap<>();
    private WifiCallback wifiCallback;
    private CellCallback cellCallback;
    private TelephonyManager phone;
    private int subscription = SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    private int cell = -1;
    private String generation = "";

    RadioMonitor(Context context, Runnable changed) {
        this.context = context;
        this.changed = changed;
        networks = context.getSystemService(ConnectivityManager.class);
    }

    CompactState snapshot(int level, int status, boolean saving) {
        int wifi = -1;
        for (int strength : strengths.values()) wifi = Math.max(wifi, strength);
        return new CompactState(level, status, saving, wifi, cell, generation);
    }

    void start() {
        if (wifiCallback == null) {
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

    void stop() {
        if (wifiCallback != null) {
            try {
                networks.unregisterNetworkCallback(wifiCallback);
            } catch (RuntimeException ignored) {
                // Network service may already have dropped this callback.
            }
            wifiCallback = null;
            strengths.clear();
        }
        stopCell();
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
            cell = signal.getLevel();
            changed.run();
        }

        @Override
        public void onDisplayInfoChanged(TelephonyDisplayInfo info) {
            if (this != cellCallback) return;
            generation = CompactState.generation(info.getNetworkType(), info.getOverrideNetworkType());
            changed.run();
        }
    }

    private final class WifiCallback extends ConnectivityManager.NetworkCallback {
        @Override
        public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
            if (this != wifiCallback) return;
            int dbm = caps.getTransportInfo() instanceof WifiInfo info
                    ? info.getRssi() : caps.getSignalStrength();
            if (dbm <= -127 || dbm >= 0) strengths.remove(network);
            else strengths.put(network, Math.max(0, Math.min(3, (dbm + 95) / 10)));
            changed.run();
        }

        @Override
        public void onLost(Network network) {
            if (this == wifiCallback && strengths.remove(network) != null) changed.run();
        }
    }
}
