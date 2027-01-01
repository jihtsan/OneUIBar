package io.github.jihtsan.oneuibar;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;

import rikka.shizuku.Shizuku;

final class GrantFlow implements ServiceConnection {
    private final Activity owner;
    private final Runnable refresh;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Shizuku.UserServiceArgs args;
    private boolean bound, pending;
    private Boolean notificationIcons;
    private final Shizuku.OnRequestPermissionResultListener listener =
            (code, grant) -> {
                if (code != 28 || !pending) return;
                pending = false;
                if (grant == PackageManager.PERMISSION_GRANTED) bind();
                else report("未授予 Shizuku，圆环仍可使用");
            };

    GrantFlow(Activity owner, Runnable refresh) {
        this.owner = owner;
        this.refresh = refresh;
        args =
                new Shizuku.UserServiceArgs(new ComponentName(owner, GrantWorker.class))
                        .daemon(false)
                        .processNameSuffix("setup")
                        .version(2);
        Shizuku.addRequestPermissionResultListener(listener);
    }

    void start() {
        request(null);
    }

    void request(Boolean showIcons) {
        if (bound || pending) return;
        notificationIcons = showIcons;
        try {
            if (!Shizuku.pingBinder()) {
                report("请先启动 Shizuku 服务，再返回重试");
                return;
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) bind();
            else {
                pending = true;
                Shizuku.requestPermission(28);
            }
        } catch (RuntimeException e) {
            pending = false;
            report("无法连接 Shizuku");
        }
    }

    private void bind() {
        if (bound) return;
        try {
            bound = true;
            Shizuku.bindUserService(args, this);
            main.postDelayed(
                    () -> {
                        if (bound) finish(false);
                    },
                    15000);
        } catch (RuntimeException e) {
            finish(false);
        }
    }

    @Override
    public void onServiceConnected(ComponentName name, IBinder binder) {
        if (!bound) return;
        Boolean show = notificationIcons;
        new Thread(
                        () -> {
                            boolean ok = false;
                            try {
                                IGrant api = IGrant.Stub.asInterface(binder);
                                ok = show == null ? api.grantBar() : api.setNotificationIcons(show);
                            } catch (Exception ignored) {
                            }
                            final boolean granted = ok;
                            main.post(
                                    () -> {
                                        if (bound) finish(granted);
                                    });
                        },
                        "oneui-setup")
                .start();
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
        if (bound) finish(false);
    }

    private void release() {
        main.removeCallbacksAndMessages(null);
        if (!bound) return;
        bound = false;
        try {
            Shizuku.unbindUserService(args, this, true);
        } catch (RuntimeException ignored) {
        }
    }

    private void finish(boolean ok) {
        release();
        if (notificationIcons != null) {
            report(ok ? (notificationIcons ? "已显示通知图标" : "已隐藏通知图标") : "未能修改，请在三星通知设置中调整");
        } else report(ok && NativeIcons.allowed(owner) ? "已启用原生图标管理" : "未取得系统设置写入权限，可改用 ADB");
        refresh.run();
    }

    void dispose() {
        release();
        Shizuku.removeRequestPermissionResultListener(listener);
    }

    private void report(String msg) {
        Toast.makeText(owner, msg, Toast.LENGTH_LONG).show();
    }
}
