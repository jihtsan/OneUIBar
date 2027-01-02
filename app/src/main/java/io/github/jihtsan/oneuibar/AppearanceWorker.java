package io.github.jihtsan.oneuibar;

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
    @Override public synchronized int[] barBounds() {
        if (destroyed) return null;
        Process child = null;
        try {
            child = new ProcessBuilder("/system/bin/dumpsys", "-t", "2", "activity", "service",
                    "com.android.systemui/.SystemUIService", "PhoneStatusBarViewControllerExt")
                    .redirectErrorStream(true).start();
            try (var input = new BufferedReader(new InputStreamReader(
                    child.getInputStream(), StandardCharsets.UTF_8))) {
                SamsungBounds result = SamsungBounds.read(input);
                return new int[]{result.width(), result.left(), result.right(), result.speed()};
            }
        } catch (IOException | RuntimeException unavailable) {
            return null;
        } finally {
            if (child != null) child.destroyForcibly();
        }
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
        Process child = stream;
        stream = null;
        if (child != null) child.destroyForcibly();
        System.exit(0);
    }
}
