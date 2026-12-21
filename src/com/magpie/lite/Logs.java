package com.magpie.lite;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 轻量运行日志：写到应用私有目录，单文件超过 512KB 自动滚动，支持一键清理。 */
public class Logs {
    private static final String DIR = "logs";
    private static final String FILE = "magpie.log";
    private static final String OLD = "magpie.old.log";
    private static final long MAX_BYTES = 512 * 1024;
    private static final Object LOCK = new Object();

    public static File dir(Context c) {
        return new File(c.getFilesDir(), DIR);
    }

    public static File file(Context c) {
        return new File(dir(c), FILE);
    }

    public static File oldFile(Context c) {
        return new File(dir(c), OLD);
    }

    public static void info(Context c, String msg) {
        write(c, "INFO", msg);
    }

    public static void warn(Context c, String msg) {
        write(c, "WARN", msg);
    }

    public static void error(Context c, String msg) {
        write(c, "ERROR", msg);
    }

    public static void write(Context c, String level, String msg) {
        if (c == null) return;
        synchronized (LOCK) {
            try {
                File d = dir(c);
                if (!d.exists()) d.mkdirs();
                File f = file(c);
                if (f.exists() && f.length() > MAX_BYTES) {
                    File old = oldFile(c);
                    if (old.exists()) old.delete();
                    f.renameTo(old);
                }
                String text = msg == null ? "" : msg;
                if (text.length() > 2000) text = text.substring(0, 2000) + "…";
                String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())
                        + " [" + level + "] " + text + "\n";
                FileOutputStream out = new FileOutputStream(f, true);
                out.write(line.getBytes("UTF-8"));
                out.close();
                int priority = "ERROR".equals(level) ? android.util.Log.ERROR
                        : ("WARN".equals(level) ? android.util.Log.WARN : android.util.Log.INFO);
                android.util.Log.println(priority, "MagpieLite", text);
            } catch (Exception ignored) {
            }
        }
    }

    public static String read(Context c) {
        StringBuilder sb = new StringBuilder();
        synchronized (LOCK) {
            File old = oldFile(c);
            if (old.exists()) sb.append(readFile(old));
            File f = file(c);
            if (f.exists()) sb.append(readFile(f));
        }
        return sb.toString();
    }

    private static String readFile(File f) {
        StringBuilder sb = new StringBuilder();
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) sb.append(new String(buf, 0, n, "UTF-8"));
            in.close();
        } catch (Exception ignored) {
        }
        return sb.toString();
    }

    public static long size(Context c) {
        long total = 0;
        File old = oldFile(c);
        if (old.exists()) total += old.length();
        File f = file(c);
        if (f.exists()) total += f.length();
        return total;
    }

    public static void clear(Context c) {
        synchronized (LOCK) {
            try {
                File d = dir(c);
                if (d.exists() && d.isDirectory()) {
                    File[] files = d.listFiles();
                    if (files != null) {
                        for (File f : files) f.delete();
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }
}
