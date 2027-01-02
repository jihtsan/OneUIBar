package io.github.jihtsan.oneuibar;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.*;
import android.os.Build;
import android.os.Handler;
import android.provider.Settings;

import java.util.*;

/** Optional network and device indicators. No polling or notification access. */
final class RowSignals {
    private final Context context;
    private final Runnable changed;
    private final ConnectivityManager networks;
    private final Set<Network> tunnels = new HashSet<>();
    private ConnectivityManager.NetworkCallback vpn, network;

    void watchNetwork(boolean enabled) {
        if (enabled == (network != null)) return;
        if (!enabled) {
            try {
                networks.unregisterNetworkCallback(network);
            } catch (RuntimeException ignored) {
                // Registration may already be gone.
            }
            network = null;
            return;
        }
        network = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { if (network == this) changed.run(); }
            @Override public void onLost(Network n) { if (network == this) changed.run(); }
        };
        try {
            networks.registerNetworkCallback(new NetworkRequest.Builder().clearCapabilities().build(),
                    network, new Handler(context.getMainLooper()));
        } catch (RuntimeException unavailable) {
            network = null;
        }
    }

    private BluetoothReceiver bluetooth;
    private Hotspot hotspot;
    private boolean airplane, connected, sharing;
    Boolean nfc, saver;

    void readOptional() {
        try {
            var manager = context.getSystemService(android.nfc.NfcManager.class);
            var adapter = manager == null ? null : manager.getDefaultAdapter();
            nfc = adapter == null ? null : Boolean.valueOf(adapter.isEnabled());
        } catch (RuntimeException unavailable) {
            nfc = null;
        }
        try {
            saver = networks.getRestrictBackgroundStatus() != ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED;
        } catch (RuntimeException unavailable) {
            saver = null;
        }
    }

    RowSignals(Context context, Runnable changed) {
        this.context = context;
        this.changed = changed;
        networks = context.getSystemService(ConnectivityManager.class);
    }

    static boolean nearby(Context context) {
        return context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    void configure(Prefs p) {
        if (p == null) {
            stop();
            return;
        }
        updateAirplane();
        if (p.shows(LayoutItem.VPN)) startVpn();
        else stopVpn();
        if (p.shows(LayoutItem.BLUETOOTH) && nearby(context)) startBluetooth();
        else stopBluetooth();
        if (Build.VERSION.SDK_INT >= 36 && p.shows(LayoutItem.HOTSPOT)) {
            if (hotspot == null) {
                hotspot = new Hotspot();
                try {
                    context.getSystemService(TetheringManager.class)
                            .registerTetheringEventCallback(context.getMainExecutor(), hotspot);
                } catch (RuntimeException unavailable) {
                    hotspot = null;
                }
            }
        } else stopHotspot();
    }

    // Keep a system indicator when its replacement was requested but registration failed.
    Set<LayoutItem> keepNative(Prefs prefs, boolean sleep) {
        var keep = EnumSet.noneOf(LayoutItem.class);
        if (!sleep) keep.add(LayoutItem.SLEEP);
        if (!prefs.shows(LayoutItem.NFC) || nfc == null) keep.add(LayoutItem.NFC);
        if (!prefs.shows(LayoutItem.DATA) || saver == null) keep.add(LayoutItem.DATA);
        if (!prefs.shows(LayoutItem.POWER)) keep.add(LayoutItem.POWER);
        if (vpn == null && prefs.shows(LayoutItem.VPN)) keep.add(LayoutItem.VPN);
        if (bluetooth == null && prefs.shows(LayoutItem.BLUETOOTH)) keep.add(LayoutItem.BLUETOOTH);
        if (hotspot == null && prefs.shows(LayoutItem.HOTSPOT)) keep.add(LayoutItem.HOTSPOT);
        return keep;
    }

    void stop() {
        stopVpn();
        stopBluetooth();
        stopHotspot();
    }

    void updateAirplane() {
        airplane = Settings.Global.getInt(context.getContentResolver(),
                Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
    }

    EnumSet<LayoutItem> visible(Prefs p, StripEvents events, boolean dnd, boolean sleep, boolean power) {
        EnumSet<LayoutItem> active = EnumSet.noneOf(LayoutItem.class);
        for (var item : LayoutItem.values()) {
            if (!p.shows(item)) continue;
            boolean enabled = switch (item) {
                case DUO -> true;
                case VPN -> !tunnels.isEmpty();
                case BLUETOOTH -> connected;
                case HOTSPOT -> sharing;
                case PLANE -> airplane;
                case ALARM -> events.alarm;
                case SOUND -> events.mode != android.media.AudioManager.RINGER_MODE_NORMAL;
                case DND -> dnd;
                case SLEEP -> sleep;
                case SPEED -> true;
                case NFC -> Boolean.TRUE.equals(nfc);
                case DATA -> Boolean.TRUE.equals(saver);
                case POWER -> power;
            };
            if (enabled) active.add(item);
        }
        return active;
    }

    private void startVpn() {
        if (vpn != null) return;
        vpn = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) {
                if (this == vpn && tunnels.add(network) && tunnels.size() == 1) changed.run();
            }
            @Override public void onLost(Network network) {
                if (this == vpn && tunnels.remove(network) && tunnels.isEmpty()) changed.run();
            }
        };
        try {
            networks.registerNetworkCallback(new NetworkRequest.Builder().clearCapabilities()
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN).build(), vpn,
                    new Handler(context.getMainLooper()));
        } catch (RuntimeException unavailable) {
            vpn = null;
        }
    }

    private void stopVpn() {
        if (vpn == null) return;
        try {
            networks.unregisterNetworkCallback(vpn);
        } catch (RuntimeException ignored) {
            // Network service already released the registration.
        }
        vpn = null;
        tunnels.clear();
    }

    @SuppressLint("MissingPermission")
    private void startBluetooth() {
        if (bluetooth != null) return;
        try {
            BluetoothManager manager = context.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null) return;
            var receiver = new BluetoothReceiver();
            var filter = new IntentFilter(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            // Bluetooth broadcasts may originate from the privileged Bluetooth process.
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            bluetooth = receiver;
            if (!adapter.isEnabled()) return;
            for (int profile : new int[]{BluetoothProfile.HEADSET, BluetoothProfile.A2DP,
                    BluetoothProfile.HEARING_AID, BluetoothProfile.LE_AUDIO, BluetoothProfile.GATT}) {
                try {
                    if (adapter.getProfileConnectionState(profile) == BluetoothAdapter.STATE_CONNECTED) {
                        connected = true;
                        break;
                    }
                } catch (UnsupportedOperationException | IllegalArgumentException ignored) {
                    // Some devices only support a subset of audio profiles.
                }
            }
        } catch (SecurityException | UnsupportedOperationException | IllegalArgumentException ignored) {
            // Unsupported profiles can still send adapter connection events.
        }
    }

    private void stopBluetooth() {
        if (bluetooth != null) context.unregisterReceiver(bluetooth);
        bluetooth = null;
        connected = false;
    }

    private final class BluetoothReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent intent) {
            if (this != bluetooth) return;
            int state = intent.getIntExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, -1);
            if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) != BluetoothAdapter.STATE_OFF) return;
                state = BluetoothAdapter.STATE_DISCONNECTED;
            }
            if (state != BluetoothAdapter.STATE_CONNECTED && state != BluetoothAdapter.STATE_DISCONNECTED) return;
            boolean value = state == BluetoothAdapter.STATE_CONNECTED;
            if (value != connected) {
                connected = value;
                changed.run();
            }
        }
    }

    @androidx.annotation.RequiresApi(36)
    private final class Hotspot implements TetheringManager.TetheringEventCallback {
        @Override public void onTetheredInterfacesChanged(Set<TetheringInterface> interfaces) {
            if (this != hotspot) return;
            boolean value = interfaces.stream().anyMatch(t -> t.getType() == TetheringManager.TETHERING_WIFI);
            if (value != sharing) {
                sharing = value;
                changed.run();
            }
        }
    }

    private void stopHotspot() {
        if (Build.VERSION.SDK_INT >= 36 && hotspot != null) {
            try {
                context.getSystemService(TetheringManager.class).unregisterTetheringEventCallback(hotspot);
            } catch (RuntimeException ignored) {
                // Tethering may be unavailable on this build.
            }
        }
        hotspot = null;
        sharing = false;
    }
}
