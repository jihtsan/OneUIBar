package io.github.jihtsan.oneuibar;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;

import rikka.shizuku.Shizuku;

/** Runs only for a visible smart indicator. All state is owned by the main thread. */
final class DynamicInk {
    static final int REQUEST = 39;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private final IntConsumer update;
    private final Shizuku.UserServiceArgs args;
    private final Shizuku.OnBinderReceivedListener connected = this::connect;
    private final Shizuku.OnBinderDeadListener lost = this::release;
    private final Shizuku.OnRequestPermissionResultListener permission = (code, result) -> {
        if (code == REQUEST) connect();
    };
    private boolean active;
    private Link link;
    private int x, y;

    DynamicInk(BarService owner, IntConsumer update) {
        this.update = update;
        args = new Shizuku.UserServiceArgs(new ComponentName(owner, AppearanceWorker.class))
                .daemon(false).processNameSuffix("appearance").version(1);
    }

    static boolean allowed() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    void show(int x, int y) {
        this.x = x;
        this.y = y;
        if (active) return;
        active = true;
        Shizuku.addBinderDeadListener(lost, main);
        Shizuku.addRequestPermissionResultListener(permission, main);
        Shizuku.addBinderReceivedListenerSticky(connected, main);
    }

    void hide() {
        if (!active) return;
        active = false;
        Shizuku.removeBinderReceivedListener(connected);
        Shizuku.removeBinderDeadListener(lost);
        Shizuku.removeRequestPermissionResultListener(permission);
        release();
    }

    void dispose() {
        hide();
        reader.shutdownNow();
    }

    private void connect() {
        if (!active || link != null || !allowed()) return;
        link = new Link();
        try {
            main.postDelayed(link.timeout, 8000);
            Shizuku.bindUserService(args, link);
        } catch (RuntimeException unavailable) {
            reconnect();
        }
    }

    private void release() {
        main.removeCallbacksAndMessages(null);
        Link old = link;
        link = null;
        update.accept(StatusAppearance.UNKNOWN);
        if (old == null) return;
        try {
            Shizuku.unbindUserService(args, old, true);
        } catch (RuntimeException ignored) {
            // The remote process may already be gone.
        }
    }

    private void reconnect() {
        release();
        if (active) main.postDelayed(this::connect, 5000);
    }

    private final class Link implements ServiceConnection {
        private IAppearance service;
        private final Runnable timeout = () -> {
            if (link == this) reconnect();
        };

        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (link != this || service != null) return;
            main.removeCallbacks(timeout);
            service = IAppearance.Stub.asInterface(binder);
            sample();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            if (link == this) reconnect();
        }

        private void sample() {
            if (link != this) return;
            int px = x, py = y;
            reader.execute(() -> {
                try {
                    int result = service.inkAt(px, py);
                    main.post(() -> {
                        if (link != this) return;
                        if (px == x && py == y) update.accept(result);
                        main.postDelayed(this::sample, result == StatusAppearance.UNKNOWN ? 3000 : 650);
                    });
                } catch (RemoteException | RuntimeException unavailable) {
                    main.post(timeout);
                }
            });
        }
    }
}
