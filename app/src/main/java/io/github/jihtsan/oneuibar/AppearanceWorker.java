package io.github.jihtsan.oneuibar;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import rikka.shizuku.SystemServiceHelper;

/** Shizuku-only process. Read display policy through a transient pipe, without spawning a shell. */
public final class AppearanceWorker extends IAppearance.Stub {
    private final Context context;
    public AppearanceWorker(Context context) { this.context = context; }
    public AppearanceWorker() { this(null); }

    private Bitmap render(NoticeIcons.Resource icon) {
        if (icon == NoticeIcons.DOT || context == null) return null;
        try {
            var drawable = Icon.createWithResource(icon.pkg(), icon.id()).loadDrawable(context);
            if (drawable == null) return null;
            var bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            drawable.setBounds(0, 0, 64, 64);
            drawable.draw(new Canvas(bitmap));
            return bitmap;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    @Override public synchronized Bundle barBounds(boolean notices) {
        if (destroyed) return null;
        Process child = null;
        try {
            child = new ProcessBuilder("/system/bin/dumpsys", "-t", "2", "activity", "service",
                    "com.android.systemui/.SystemUIService", "PhoneStatusBarViewControllerExt", "PrivacyItemController")
                    .redirectErrorStream(true).start();
            try (var input = new BufferedReader(new InputStreamReader(
                    child.getInputStream(), StandardCharsets.UTF_8))) {
                watchNotices(notices);
                var icons = notices ? new NoticeIcons() : null;
                SamsungBounds result = SamsungBounds.read(input, icons);
                Bundle data = new Bundle();
                data.putIntArray("bounds", new int[]{result.width(), result.left(), result.right(),
                        result.speed(), result.privacyClear() ? 1 : 0});
                if (icons != null && icons.found && context != null) {
                    data.putInt("count", icons.icons.size());
                    for (int i = 0; i < icons.icons.size(); i++)
                        data.putParcelable("icon" + i, render(icons.icons.get(i)));
                }
                return data;
            }
        } catch (IOException | RuntimeException unavailable) {
            return null;
        } finally {
            if (child != null) child.destroyForcibly();
        }
    }

    private IAppearanceEvents observer;
    private volatile Process changes;

    private void watchNotices(boolean enabled) throws IOException {
        if (!enabled) {
            Process old = changes;
            changes = null;
            if (old != null) old.destroyForcibly();
            return;
        }
        if (changes != null || observer == null) return;
        Process child = new ProcessBuilder("/system/bin/logcat", "-b", "events", "-v", "tag",
                "-T", "1", "-s", "notification_enqueue:I", "notification_canceled:I",
                "notification_cancel_all:I").start();
        changes = child;
        new Thread(() -> {
            try (var input = new BufferedReader(new InputStreamReader(child.getInputStream()))) {
                // Use only the event edge. Never send or persist an event's text.
                long last = 0;
                while (changes == child && input.readLine() != null) {
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (now - last < 750) continue;
                    last = now;
                    observer.attributesChanged();
                }
            } catch (IOException | RemoteException ignored) {
            } finally {
                child.destroyForcibly();
                if (changes == child) changes = null;
            }
        }, "bar-icon-changes").start();
    }

    private IBinder window;
    private volatile Process stream;
    private boolean destroyed;

    @Override
    public synchronized boolean listen(IAppearanceEvents events) {
        if (destroyed || events == null || stream != null) return false;
        try {
            // Start at the tail. Filter by buffer, tag and message before reading stdout.
            Process child = new ProcessBuilder(
                    "/system/bin/logcat", "-b", "system", "-v", "raw", "-T", "1",
                    "-e", AppearanceEvents.FILTER, "-s", "WindowManager:D")
                    .redirectErrorStream(true).start();
            observer = events;
            stream = child;
            new Thread(() -> watch(child, events), "status-attributes").start();
            return true;
        } catch (IOException | RuntimeException unavailable) {
            return false;
        }
    }

    private void watch(Process child, IAppearanceEvents events) {
        try (var lines = new BufferedReader(
                new InputStreamReader(child.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while (stream == child && (line = lines.readLine()) != null) {
                if (AppearanceEvents.matches(line)) events.attributesChanged();
            }
        } catch (IOException | RemoteException ignored) {
            // Reader or app disconnected.
        } finally {
            child.destroyForcibly();
            if (stream == child) {
                stream = null;
                try {
                    events.streamClosed();
                } catch (RemoteException ignored) {
                    // No client remains.
                }
            }
        }
    }


    @Override
    public synchronized int inkAt(int x, int y) {
        try {
            if (window == null || !window.isBinderAlive())
                window = SystemServiceHelper.getSystemService("window");
            if (window == null) return StatusAppearance.UNKNOWN;
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            try (var input = new ParcelFileDescriptor.AutoCloseInputStream(pipe[0])) {
                try (var output = pipe[1]) {
                    window.dumpAsync(output.getFileDescriptor(), new String[] {"displays"});
                }
                StructPollfd ready = new StructPollfd();
                ready.fd = input.getFD();
                ready.events = (short) OsConstants.POLLIN;
                if (Os.poll(new StructPollfd[] {ready}, 1200) <= 0) return StatusAppearance.UNKNOWN;
                try (var lines = new BufferedReader(
                        new InputStreamReader(input, StandardCharsets.UTF_8))) {
                    return StatusAppearance.parse(lines, x, y);
                }
            }
        } catch (IOException | RemoteException | RuntimeException | ErrnoException e) {
            return StatusAppearance.UNKNOWN;
        }
    }

    @Override
    public synchronized void destroy() {
        destroyed = true;
        try { watchNotices(false); } catch (IOException ignored) {}
        Process child = stream;
        stream = null;
        if (child != null) child.destroyForcibly();
        System.exit(0);
    }
}
