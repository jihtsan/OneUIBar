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
    private boolean bound;
    private final Shizuku.OnRequestPermissionResultListener listener =
            (code, grant) -> {
                if (code != 28) return;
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
                        .version(1);
        Shizuku.addRequestPermissionResultListener(listener);
    }

    void start() {
        try {
            if (!Shizuku.pingBinder()) {
                report("请先启动 Shizuku 服务，再返回重试");
                return;
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) bind();
            else Shizuku.requestPermission(28);
        } catch (RuntimeException e) {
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
        new Thread(
                        () -> {
                            boolean ok = false;
                            try {
                                ok = IGrant.Stub.asInterface(binder).grantBar();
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
        report(ok && NativeIcons.allowed(owner) ? "已启用原生图标管理" : "未取得系统设置写入权限，可改用 ADB");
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
