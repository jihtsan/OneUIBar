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
    private IBinder window;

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
    public void destroy() {
        System.exit(0);
    }
}
