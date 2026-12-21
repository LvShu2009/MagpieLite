package com.magpie.lite;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 仅在用户打开“自动拉起”设置后才会被调度。 */
public class RestartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Logs.info(context, "restart receiver: autoRestart=" + Prefs.autoRestart(context) + " userStopped=" + Prefs.isUserStopped(context));
        if (!Prefs.autoRestart(context) || Prefs.isUserStopped(context)) return;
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
