package com.magpie.lite;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Intent;
import android.os.Build;

/** 仅在用户打开“自动拉起”设置后才会被调度。 */
public class KeepAliveJobService extends JobService {
    @Override
    public boolean onStartJob(JobParameters params) {
        Logs.info(this, "job tick: running=" + GatewayService.isRunning() + " autoRestart=" + Prefs.autoRestart(this));
        if (!GatewayService.isRunning()
                && Prefs.autoRestart(this)
                && !Prefs.isUserStopped(this)) {
            try {
                Intent i = new Intent(this, GatewayService.class).setAction(GatewayService.ACTION_START);
                if (Build.VERSION.SDK_INT >= 26) {
                    startForegroundService(i);
                } else {
                    startService(i);
                }
            } catch (Exception ignored) {}
        }
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
