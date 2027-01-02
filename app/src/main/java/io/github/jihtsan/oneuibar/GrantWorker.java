package io.github.jihtsan.oneuibar;

import java.util.concurrent.TimeUnit;

/** Fixed, scoped operations, invoked through a temporary Shizuku user service. */
public final class GrantWorker extends IGrant.Stub {
    @Override
    public boolean grantBar() {
        try {
            Process p =
                    new ProcessBuilder(
                                    "/system/bin/pm",
                                    "grant",
                                    "io.github.jihtsan.oneuibar",
                                    "android.permission.WRITE_SECURE_SETTINGS")
                            .start();
            if (p.waitFor(8, TimeUnit.SECONDS)) return p.exitValue() == 0;
            p.destroy();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException ignored) {
        }
        return false;
    }

    @Override
    public boolean setNotificationStyle(int style) {
        if (!"samsung".equalsIgnoreCase(android.os.Build.MANUFACTURER)) return false;
        if (style < 0 || style > 3) return false;
        String value = Integer.toString(style);
        try {
            Process write = new ProcessBuilder("/system/bin/settings", "put", "system",
                    "simple_status_bar", value).start();
            if (!write.waitFor(4, TimeUnit.SECONDS)) {
                write.destroyForcibly();
                return false;
            }
            if (write.exitValue() != 0) return false;
            Process read = new ProcessBuilder("/system/bin/settings", "get", "system",
                    "simple_status_bar").start();
            if (!read.waitFor(4, TimeUnit.SECONDS)) {
                read.destroyForcibly();
                return false;
            }
            try (var lines = new java.io.BufferedReader(
                    new java.io.InputStreamReader(read.getInputStream()))) {
                return read.exitValue() == 0 && value.equals(lines.readLine());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException ignored) {
        }
        return false;
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
