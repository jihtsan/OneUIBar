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

/** Runs only for visible smart color or Samsung layout measurements. All state is owned by the main thread. */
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
    private Link link;
    private boolean active, measure, smart, dirty, notices;
    private int measurements, generation;
    private final java.util.function.BiConsumer<SamsungBounds, android.graphics.Bitmap[]> measured;
    private final Runnable refreshBounds = () -> {
        if (link != null && measure) {
            dirty = true;
            link.request();
        }
    };

    void geometryChanged() {
        if (!active || !measure) return;
        generation++;
        main.removeCallbacks(refreshBounds);
        main.postDelayed(refreshBounds, 220);
    }
    private int x, y;
    private int events, reads, failures;

    String diagnostics() {
        return "appearance: visible=" + active + " listening=" + (link != null && link.listening)
                + " events=" + events + " reads=" + reads + " failures=" + failures + " measurements=" + measurements;
    }

    DynamicInk(BarService owner, IntConsumer update, java.util.function.BiConsumer<SamsungBounds, android.graphics.Bitmap[]> measured) {
        this.measured = measured;
        this.update = update;
        args = new Shizuku.UserServiceArgs(new ComponentName(owner, AppearanceWorker.class))
                .daemon(false).processNameSuffix("appearance").version(5);
    }

    static boolean allowed() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    void show(int x, int y, boolean smart, boolean measure, boolean notices) {
        if (!smart && !measure) {
            hide();
            return;
        }
        boolean changed = this.measure != measure || this.smart != smart || this.notices != notices;
        this.notices = notices;
        this.measure = measure;
        this.smart = smart;
        if (changed) {
            generation++;
            dirty = measure;
        }
        boolean moved = this.x != x || this.y != y;
        this.x = x;
        this.y = y;
        if (active) {
            if ((changed || (smart && moved)) && link != null) link.request();
            return;
        }
        failures = 0;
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
        measured.accept(SamsungBounds.NONE, null);
        if (old == null) return;
        try {
            Shizuku.unbindUserService(args, old, true);
        } catch (RuntimeException ignored) {
            // The remote process may already be gone.
        }
    }

    private void reconnect() {
        release();
        // A broken or unsupported stream must not turn into an endless retry loop.
        if (active && ++failures <= 3) main.postDelayed(this::connect, 2000L * failures);
    }

    private final class Link implements ServiceConnection {
        private IAppearance service;
        private boolean listening;
        private final AppearanceEvents.Gate gate = new AppearanceEvents.Gate();
        private final Runnable timeout = () -> {
            if (link == this) reconnect();
        };
        private final IAppearanceEvents callback = new IAppearanceEvents.Stub() {
            @Override public void attributesChanged() {
                main.post(() -> {
                    if (link != Link.this) return;
                    events++;
                    if (measure) geometryChanged();
                    if (!smart) return;
                    request();
                });
            }

            @Override public void streamClosed() {
                main.post(timeout);
            }
        };

        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (link != this || service != null) return;
            service = IAppearance.Stub.asInterface(binder);
            reader.execute(() -> {
                try {
                    if (!service.listen(callback)) {
                        main.post(timeout);
                        return;
                    }
                    main.post(() -> {
                        if (link != this) return;
                        main.removeCallbacks(timeout);
                        listening = true;
                        dirty = measure;
                        request();
                    });
                } catch (RemoteException | RuntimeException unavailable) {
                    main.post(timeout);
                }
            });
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            if (link == this) reconnect();
        }

        private void request() {
            if (listening && gate.request()) main.postDelayed(this::sample, 80);
        }

        private void sample() {
            if (link != this) return;
            gate.begin();
            boolean readInk = smart, readBounds = measure && dirty, withIcons = notices;
            dirty = false;
            if (readInk) reads++;
            if (readBounds) measurements++;
            int px = x, py = y, revision = generation;
            reader.execute(() -> {
                try {
                    int result = readInk ? service.inkAt(px, py) : StatusAppearance.UNKNOWN;
                    var data = readBounds ? service.barBounds(withIcons) : null;
                    int[] values = data == null ? null : data.getIntArray("bounds");
                    int count = data == null ? -1 : data.getInt("count", -1);
                    var icons = count < 0 ? null : new android.graphics.Bitmap[count];
                    for (int i = 0; i < count; i++)
                        icons[i] = data.getParcelable("icon" + i, android.graphics.Bitmap.class);
                    SamsungBounds bounds = values == null || values.length != 5 ? SamsungBounds.NONE
                            : new SamsungBounds(values[0], values[1], values[2], values[3], values[4] == 1);
                    main.post(() -> {
                        if (link != this) return;
                        if (px == x && py == y && smart == readInk) update.accept(result);
                        if (revision == generation && measure && readBounds) measured.accept(bounds, icons);
                        else if (!measure) measured.accept(SamsungBounds.NONE, null);
                        if (gate.finish()) request();
                    });
                } catch (RemoteException | RuntimeException unavailable) {
                    main.post(timeout);
                }
            });
        }
    }
}
