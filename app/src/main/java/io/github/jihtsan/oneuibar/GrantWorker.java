package io.github.jihtsan.oneuibar;

import java.util.concurrent.TimeUnit;

/** One fixed operation, invoked through a temporary Shizuku user service. */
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
    public void destroy() {
        System.exit(0);
    }
}
