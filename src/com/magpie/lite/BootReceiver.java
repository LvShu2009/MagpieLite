package com.magpie.lite;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Logs.info(context, "receiver " + (intent != null ? intent.getAction() : "null")
                + ": autoStart=" + Prefs.autoStart(context) + " userStopped=" + Prefs.isUserStopped(context));
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            // 安装新 APK 后，旧的内置官方进程可能还在运行；先停掉，用户再点启动即可用新版本。
            new Thread(new Runnable() {
                @Override public void run() {
                    try { OfficialMagpie.stop(context); } catch (Exception ignored) {}
                }
            }).start();
        }
        if (!Prefs.autoStart(context) || Prefs.isUserStopped(context)) return;
        try {
            Intent i = new Intent(context, GatewayService.class).setAction(GatewayService.ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(i);
            } else {
                context.startService(i);
            }
        } catch (Exception ignored) {}
    }
}
