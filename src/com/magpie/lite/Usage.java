package com.magpie.lite;

import android.content.Context;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/** 简单的请求/Token 用量统计，存在应用私有目录 usage.json。 */
public class Usage {
    private static final String FILE = "usage.json";
    private static final Object LOCK = new Object();

    public static void record(Context c, String provider, String model, boolean ok, long promptTokens, long completionTokens) {
        if (c == null) return;
        synchronized (LOCK) {
            try {
                File f = new File(c.getFilesDir(), FILE);
                JSONObject root = f.exists() ? new JSONObject(readFile(f)) : new JSONObject();
                JSONObject total = root.optJSONObject("total");
                if (total == null) total = new JSONObject();
                add(total, ok, promptTokens, completionTokens);
                root.put("total", total);

                JSONObject providers = root.optJSONObject("providers");
                if (providers == null) providers = new JSONObject();
                JSONObject p = providers.optJSONObject(provider);
                if (p == null) p = new JSONObject();
                add(p, ok, promptTokens, completionTokens);
                providers.put(provider, p);
                root.put("providers", providers);

                JSONObject models = root.optJSONObject("models");
                if (models == null) models = new JSONObject();
                String key = provider + "/" + model;
                JSONObject m = models.optJSONObject(key);
                if (m == null) m = new JSONObject();
                add(m, ok, promptTokens, completionTokens);
                models.put(key, m);
                root.put("models", models);

                writeFile(f, root.toString());
            } catch (Exception ignored) {
            }
        }
    }

    private static void add(JSONObject o, boolean ok, long prompt, long completion) throws JSONException {
        o.put("requests", o.optLong("requests", 0) + 1);
        if (ok) o.put("success", o.optLong("success", 0) + 1);
        else o.put("errors", o.optLong("errors", 0) + 1);
        if (prompt > 0) o.put("promptTokens", o.optLong("promptTokens", 0) + prompt);
        if (completion > 0) o.put("completionTokens", o.optLong("completionTokens", 0) + completion);
    }

    public static String read(Context c) {
        synchronized (LOCK) {
            File f = new File(c.getFilesDir(), FILE);
            if (!f.exists()) return "{}";
            try {
                return readFile(f);
            } catch (Exception e) {
                return "{}";
            }
        }
    }

    public static void clear(Context c) {
        synchronized (LOCK) {
            File f = new File(c.getFilesDir(), FILE);
            if (f.exists()) f.delete();
        }
    }

    private static String readFile(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        byte[] buf = new byte[8192];
        StringBuilder sb = new StringBuilder();
        int n;
        while ((n = in.read(buf)) != -1) sb.append(new String(buf, 0, n, "UTF-8"));
        in.close();
        return sb.toString();
    }

    private static void writeFile(File f, String text) throws Exception {
        FileOutputStream out = new FileOutputStream(f, false);
        out.write(text.getBytes("UTF-8"));
        out.close();
    }
}
