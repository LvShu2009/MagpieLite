package com.magpie.lite;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

public class GatewayService extends Service {
    public static final String ACTION_START = "com.magpie.lite.action.START";
    public static final String ACTION_STOP = "com.magpie.lite.action.STOP";
    public static final String ACTION_REFRESH = "com.magpie.lite.action.REFRESH";
    public static final String ACTION_CHANGE_PORT = "com.magpie.lite.action.CHANGE_PORT";
    public static final String EXTRA_PORT = "port";
    public static final String EXTRA_FROM_USER = "from_user";
    private static final String CHANNEL_ID = "gateway";
    private static final int NOTIF_ID = 1001;
    private static final int JOB_ID = 2001;

    private static volatile boolean running = false;
    private static volatile int currentPort = 3499;
    private static volatile GatewayServer server;

    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;
    private Thread watchdog;
    private volatile boolean alive = true;

    public static boolean isRunning() {
        return running;
    }

    public static int getCurrentPort() {
        return currentPort;
    }

    public static long getRequests() {
        return GatewayServer.requests.get();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Logs.info(this, "service created");
        createChannel();
        acquireLocks();
        watchdog = new Thread(new Runnable() {
            @Override
            public void run() {
                while (alive) {
                    try {
                        Thread.sleep(10000);
                    } catch (InterruptedException e) {
                        break;
                    }
                    if (!alive) break;
                    if (running && (server == null || !server.isAlive())) {
                        Logs.warn(GatewayService.this, "watchdog: gateway not alive, restarting port=" + currentPort);
                        startServer(currentPort);
                    }
                }
            }
        }, "gateway-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            Prefs.setUserStopped(this, true);
            Logs.info(this, "stop requested by user");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_REFRESH.equals(intent.getAction())) {
            startForegroundCompat(buildNotification(currentPort));
            scheduleJob();
            return START_STICKY;
        }
        if (intent != null && ACTION_CHANGE_PORT.equals(intent.getAction())) {
            int newPort = intent.getIntExtra(EXTRA_PORT, Prefs.port(this));
            Prefs.setPort(this, newPort);
            currentPort = newPort;
            Logs.info(this, "port changed to " + newPort);
            startForegroundCompat(buildNotification(newPort));
            startServer(newPort);
            scheduleJob();
            return START_STICKY;
        }
        boolean fromUser = intent != null && intent.getBooleanExtra(EXTRA_FROM_USER, false);
        if (fromUser) {
            Prefs.setUserStopped(this, false);
        }
        if (Prefs.isUserStopped(this)) {
            Logs.info(this, "start ignored because userStopped=true");
            if (intent != null) {
                // 满足 startForegroundService 的约定后再退出
                startForegroundCompat(buildNotification(Prefs.port(this)));
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        int port = Prefs.port(this);
        if (intent != null && intent.hasExtra(EXTRA_PORT)) {
            port = intent.getIntExtra(EXTRA_PORT, port);
            Prefs.setPort(this, port);
        }
        currentPort = port;
        Logs.info(this, "start requested port=" + port + (fromUser ? " (user)" : ""));
        startForegroundCompat(buildNotification(port));
        running = true;
        if (server == null || !server.isAlive() || server.getPort() != port) {
            startServer(port);
        }
        scheduleJob();
        return START_STICKY;
    }

    private void startForegroundCompat(Notification notif) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notif, 0);
        } else {
            startForeground(NOTIF_ID, notif);
        }
    }

    private void startServer(int port) {
        try {
            if (server != null) {
                try { server.stop(); } catch (Exception ignored) {}
                server = null;
            }
            GatewayServer s = new GatewayServer(this, port);
            s.start();
            server = s;
            running = true;
            Logs.info(this, "gateway listening on 127.0.0.1:" + port);
        } catch (Exception e) {
            running = false;
            Logs.error(this, "gateway bind failed on port " + port + ": " + e.getMessage());
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                Notification n = new Notification.Builder(this, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_stat_gateway)
                        .setContentTitle("Magpie Lite 启动失败")
                        .setContentText("端口 " + port + " 无法监听: " + e.getMessage())
                        .setOngoing(true)
                        .build();
                nm.notify(NOTIF_ID, n);
            }
        }
    }

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "本地网关", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Magpie Lite 本地 API 网关");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification(int port) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, GatewayService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Action stopAction = new Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_stat_gateway), "关闭", stopPi).build();
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_gateway)
                .setContentTitle("Magpie Lite 运行中")
                .setContentText("127.0.0.1:" + port + " · 点击打开")
                .setContentIntent(pi)
                .addAction(stopAction)
                .setOngoing(true);
        if (Prefs.hideBackground(this)) {
            b.setVisibility(Notification.VISIBILITY_SECRET);
        }
        return b.build();
    }

    private void acquireLocks() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "magpie:gateway");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire();
            }
        } catch (Exception ignored) {}
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            if (wm != null) {
                wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "magpie:wifi");
                wifiLock.setReferenceCounted(false);
                wifiLock.acquire();
            }
        } catch (Exception ignored) {}
    }

    private void releaseLocks() {
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Exception ignored) {}
        try { if (wifiLock != null && wifiLock.isHeld()) wifiLock.release(); } catch (Exception ignored) {}
    }

    private void scheduleJob() {
        try {
            JobScheduler js = (JobScheduler) getSystemService(JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            if (Prefs.autoRestart(this) && !Prefs.isUserStopped(this)) {
                JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(this, KeepAliveJobService.class))
                        .setPeriodic(15 * 60 * 1000L)
                        .build();
                js.schedule(job);
            } else {
                js.cancel(JOB_ID);
            }
        } catch (Exception ignored) {}
    }

    private void scheduleRestartAlarm() {
        try {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am != null) {
                PendingIntent pi = PendingIntent.getBroadcast(this, 1,
                        new Intent(this, RestartReceiver.class),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 3000, pi);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Logs.info(this, "task removed: autoRestart=" + Prefs.autoRestart(this) + " userStopped=" + Prefs.isUserStopped(this));
        // 只有用户主动打开“自动拉起”设置时，划掉后才重启
        if (Prefs.autoRestart(this) && !Prefs.isUserStopped(this)) {
            scheduleRestartAlarm();
        } else {
            Prefs.setUserStopped(this, true);
            stopSelf();
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        Logs.info(this, "service destroyed");
        alive = false;
        running = false;
        if (server != null) {
            try { server.stop(); } catch (Exception ignored) {}
            server = null;
        }
        releaseLocks();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
