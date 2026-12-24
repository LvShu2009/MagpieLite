package com.magpie.lite;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Lightweight local OpenAI-compatible gateway.
 * Listens on 127.0.0.1:port and proxies /v1/* to configured providers.
 */
public class GatewayServer {
    public static final AtomicLong requests = new AtomicLong();

    private final Context ctx;
    private final int port;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private volatile boolean running;
    private ServerSocket serverSocket;
    private final long startedAt = System.currentTimeMillis();

    public GatewayServer(Context ctx, int port) {
        this.ctx = ctx.getApplicationContext();
        this.port = port;
    }

    public int getPort() {
        return port;
    }

    public boolean isAlive() {
        return running && serverSocket != null && !serverSocket.isClosed();
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress("127.0.0.1", port));
        running = true;
        Thread accept = new Thread(new Runnable() {
            @Override
            public void run() {
                while (running) {
                    try {
                        final Socket s = serverSocket.accept();
                        pool.execute(new Runnable() {
                            @Override
                            public void run() {
                                handle(s);
                            }
                        });
                    } catch (IOException e) {
                        if (running) {
                            try { Thread.sleep(100); } catch (InterruptedException ignored) {}
                        }
                    }
                }
            }
        }, "gateway-accept");
        accept.setDaemon(true);
        accept.start();
    }

    public void stop() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        pool.shutdownNow();
    }

    private static class Request {
        String method;
        String path;
        Map<String, String> headers = new LinkedHashMap<>();
        byte[] body = new byte[0];
    }

    private static class Candidate {
        Providers.Provider provider;
        String model;
        Candidate(Providers.Provider p, String m) { provider = p; model = m; }
    }

    private void handle(Socket socket) {
        try {
            socket.setSoTimeout(180000);
            InputStream in = new BufferedInputStream(socket.getInputStream());
            OutputStream out = new BufferedOutputStream(socket.getOutputStream());
            Request req = readRequest(in);
            if (req == null) return;
            requests.incrementAndGet();
            if ("GET".equalsIgnoreCase(req.method)
                    && (req.path.equals("/v1/models") || req.path.equals("/models")
                    || req.path.equals("/v1") || req.path.equals("/v1/"))) {
                handleModels(out);
                return;
            }
            if ("GET".equalsIgnoreCase(req.method)
                    && (req.path.equals("/") || req.path.equals("/ui") || req.path.equals("/ui/"))) {
                handleWebUi(out);
                return;
            }
            if ("GET".equalsIgnoreCase(req.method)
                    && (req.path.equals("/health") || req.path.equals("/v1/health"))) {
                handleHealth(out);
                return;
            }
            if (req.path.startsWith("/api/")) {
                handleApi(req, out);
                return;
            }
            if (req.path.startsWith("/v1/")) {
                handleProxy(req, out);
                return;
            }
            sendJson(out, 404, "{\"error\":{\"message\":\"not found\",\"type\":\"not_found\"}}");
        } catch (Exception ignored) {
        } finally {
            try { socket.close(); } catch (Exception ignored) {}
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 65536) break;
        }
        if (c == -1 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    private static void readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n == -1) throw new IOException("unexpected EOF");
            off += n;
        }
    }

    private Request readRequest(InputStream in) throws IOException {
        ByteArrayOutputStream hb = new ByteArrayOutputStream();
        int state = 0;
        int c;
        while ((c = in.read()) != -1) {
            hb.write(c);
            if (c == '\r') {
                if (state == 0) state = 1; else if (state == 2) state = 3; else state = 0;
            } else if (c == '\n') {
                if (state == 1) state = 2; else if (state == 3) break; else state = 0;
            } else {
                state = 0;
            }
            if (hb.size() > 131072) throw new IOException("header too large");
        }
        if (hb.size() == 0) return null;
        String head = hb.toString("UTF-8");
        String[] lines = head.split("\r\n");
        if (lines.length == 0) return null;
        String[] parts = lines[0].split(" ");
        if (parts.length < 2) return null;
        Request req = new Request();
        req.method = parts[0];
        req.path = parts[1];
        int q = req.path.indexOf('?');
        if (q >= 0) req.path = req.path.substring(0, q);
        for (int i = 1; i < lines.length; i++) {
            int idx = lines[i].indexOf(':');
            if (idx > 0) {
                req.headers.put(lines[i].substring(0, idx).trim().toLowerCase(Locale.ROOT),
                        lines[i].substring(idx + 1).trim());
            }
        }
        String te = req.headers.get("transfer-encoding");
        String cl = req.headers.get("content-length");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        if (te != null && te.toLowerCase(Locale.ROOT).contains("chunked")) {
            while (true) {
                String line = readLine(in);
                if (line == null) break;
                int semi = line.indexOf(';');
                String hex = (semi >= 0 ? line.substring(0, semi) : line).trim();
                int size;
                try { size = Integer.parseInt(hex, 16); } catch (Exception e) { break; }
                if (size == 0) {
                    while (true) {
                        String t = readLine(in);
                        if (t == null || t.isEmpty()) break;
                    }
                    break;
                }
                byte[] buf = new byte[size];
                readFully(in, buf);
                body.write(buf);
                readLine(in);
            }
        } else if (cl != null) {
            try {
                int len = Integer.parseInt(cl.trim());
                if (len > 0) {
                    byte[] buf = new byte[len];
                    readFully(in, buf);
                    body.write(buf);
                }
            } catch (NumberFormatException ignored) {}
        }
        req.body = body.toByteArray();
        return req;
    }

    private void handleWebUi(OutputStream out) throws IOException {
        try {
            InputStream is = ctx.getResources().openRawResource(R.raw.webui);
            byte[] data = readAll(is);
            is.close();
            sendRaw(out, 200, "text/html; charset=utf-8", data);
        } catch (Exception e) {
            sendJson(out, 500, "{\"error\":{\"message\":\"webui error\"}}");
        }
    }

    private static String maskKey(String key) {
        if (key == null || key.isEmpty()) return "";
        if (key.length() <= 9) return "***";
        return key.substring(0, 5) + "…" + key.substring(key.length() - 4);
    }

    private void handleApi(Request req, OutputStream out) throws IOException {
        try {
            if (req.path.equals("/api/status") && "GET".equalsIgnoreCase(req.method)) {
                JSONObject o = new JSONObject();
                o.put("name", "Magpie Lite");
                o.put("running", true);
                o.put("port", port);
                o.put("requests", requests.get());
                o.put("uptimeMs", System.currentTimeMillis() - startedAt);
                List<Providers.Provider> all = Providers.load(ctx);
                int models = 0;
                for (Providers.Provider p : all) if (p.enabled) models += p.models.size();
                o.put("providers", all.size());
                o.put("models", models);
                o.put("logSize", Logs.size(ctx));
                o.put("autoStart", Prefs.autoStart(ctx));
                o.put("autoRestart", Prefs.autoRestart(ctx));
                o.put("hideBackground", Prefs.hideBackground(ctx));
                o.put("userStopped", Prefs.isUserStopped(ctx));
                boolean officialRunning = portOpen("127.0.0.1", 3430);
                o.put("officialRunning", officialRunning);
                String officialKey = Prefs.officialWebKey(ctx);
                String officialUrl = "http://127.0.0.1:3430/";
                if (!officialKey.isEmpty()) {
                    officialUrl += "?k=" + URLEncoder.encode(officialKey, "UTF-8");
                }
                o.put("officialWebUrl", officialUrl);
                o.put("officialWebKey", officialKey);
                o.put("officialDownloadUrl", Prefs.officialDownloadUrl(ctx));
                o.put("fullApkGithubUrl", Prefs.fullApkGithubUrl(ctx));
                o.put("officialBinarySource", Prefs.officialBinarySource(ctx));
                o.put("officialBinaryNetdiskUrl", Prefs.officialBinaryNetdiskUrl(ctx));
                sendJson(out, 200, o.toString());
                return;
            }
            if (req.path.equals("/api/presets") && "GET".equalsIgnoreCase(req.method)) {
                JSONArray arr = new JSONArray();
                for (Providers.Provider p : Providers.presets()) {
                    JSONObject o = new JSONObject();
                    o.put("id", p.id);
                    o.put("name", p.name);
                    o.put("baseUrl", p.baseUrl);
                    JSONArray ms = new JSONArray();
                    for (String m : p.models) ms.put(m);
                    o.put("models", ms);
                    o.put("api", p.api == null ? "chat" : p.api);
                    o.put("authType", p.authType == null ? "apiKey" : p.authType);
                    arr.put(o);
                }
                sendJson(out, 200, arr.toString());
                return;
            }
            if (req.path.equals("/api/providers") && "GET".equalsIgnoreCase(req.method)) {
                JSONArray arr = new JSONArray();
                for (Providers.Provider p : Providers.load(ctx)) {
                    JSONObject o = new JSONObject();
                    o.put("id", p.id);
                    o.put("name", p.name);
                    o.put("baseUrl", Subscriptions.baseUrlFor(p));
                    o.put("apiKey", maskKey(p.apiKey));
                    JSONArray ms = new JSONArray();
                    for (String m : p.models) ms.put(m);
                    o.put("models", ms);
                    o.put("enabled", p.enabled);
                    o.put("api", p.api == null ? "chat" : p.api);
                    o.put("authType", p.authType == null ? "apiKey" : p.authType);
                    JSONObject hs = new JSONObject();
                    if (p.headers != null) {
                        for (Map.Entry<String, String> e : p.headers.entrySet()) hs.put(e.getKey(), e.getValue() == null ? "" : e.getValue());
                    }
                    o.put("headers", hs);
                    o.put("signedIn", p.accessToken != null && !p.accessToken.isEmpty());
                    o.put("email", p.email == null ? "" : p.email);
                    o.put("plan", p.plan == null ? "" : p.plan);
                    arr.put(o);
                }
                sendJson(out, 200, arr.toString());
                return;
            }
            if (req.path.equals("/api/provider/save") && "POST".equalsIgnoreCase(req.method)) {
                JSONObject in = new JSONObject(new String(req.body, StandardCharsets.UTF_8));
                String originalId = in.optString("originalId", "");
                String id = in.optString("id", "").trim();
                String name = in.optString("name", "").trim();
                if (name.isEmpty()) name = id;
                String baseUrl = in.optString("baseUrl", "").trim();
                String apiKey = in.optString("apiKey", "");
                boolean enabled = in.optBoolean("enabled", true);
                List<String> models = new ArrayList<>();
                JSONArray ms = in.optJSONArray("models");
                if (ms != null) {
                    for (int i = 0; i < ms.length(); i++) {
                        String m = ms.optString(i, "").trim();
                        if (!m.isEmpty()) models.add(m);
                    }
                } else {
                    for (String m : in.optString("models", "").split("[,，\\s]+")) {
                        m = m.trim();
                        if (!m.isEmpty()) models.add(m);
                    }
                }
                List<Providers.Provider> all = Providers.load(ctx);
                int existing = -1;
                if (!originalId.isEmpty()) {
                    for (int i = 0; i < all.size(); i++) {
                        if (all.get(i).id.equals(originalId)) { existing = i; break; }
                    }
                }
                if (existing >= 0) {
                    for (int i = 0; i < all.size(); i++) {
                        if (i != existing && all.get(i).id.equals(id)) {
                            JSONObject e = new JSONObject();
                            e.put("error", new JSONObject().put("message", "供应商 ID 已存在"));
                            sendJson(out, 409, e.toString());
                            return;
                        }
                    }
                } else {
                    for (Providers.Provider q : all) {
                        if (q.id.equals(id)) {
                            JSONObject e = new JSONObject();
                            e.put("error", new JSONObject().put("message", "供应商 ID 已存在"));
                            sendJson(out, 409, e.toString());
                            return;
                        }
                    }
                }
                Providers.Provider p = existing >= 0 ? all.get(existing) : new Providers.Provider();
                p.id = id;
                p.name = name;
                String authType = in.has("authType") ? in.optString("authType", "apiKey") : (p.authType == null ? "apiKey" : p.authType);
                if (authType.isEmpty()) authType = "apiKey";
                p.authType = authType;
                String api = in.has("api") ? in.optString("api", "chat") : (p.api == null ? "chat" : p.api);
                if (api.isEmpty()) api = "chat";
                p.api = api;
                if ("chatgpt".equals(authType) || "grok".equals(authType)) {
                    p.baseUrl = Subscriptions.baseUrlFor(p);
                    p.api = "responses";
                } else {
                    p.baseUrl = baseUrl;
                    if (!apiKey.isEmpty()) p.apiKey = apiKey;
                }
                if (in.has("headers")) {
                    JSONObject hs = in.optJSONObject("headers");
                    Map<String, String> h = new LinkedHashMap<>();
                    if (hs != null) {
                        java.util.Iterator<String> it = hs.keys();
                        while (it.hasNext()) {
                            String k = it.next();
                            if (k != null && !k.trim().isEmpty()) h.put(k.trim(), hs.optString(k, ""));
                        }
                    }
                    p.headers = h;
                }
                p.models = models;
                p.enabled = enabled;
                if (existing < 0) all.add(p);
                if (p.id.isEmpty() || p.baseUrl.isEmpty()) {
                    JSONObject e = new JSONObject();
                    e.put("error", new JSONObject().put("message", "ID 和 Base URL 不能为空"));
                    sendJson(out, 400, e.toString());
                    return;
                }
                Providers.save(ctx, all);
                Logs.info(ctx, "provider saved: id=" + id + " models=" + models.size() + " auth=" + p.authType);
                sendJson(out, 200, "{\"ok\":true,\"id\":\"" + id.replace("\"", "") + "\"}");
                return;
            }
            if (req.path.equals("/api/provider/delete") && "POST".equalsIgnoreCase(req.method)) {
                JSONObject in = new JSONObject(new String(req.body, StandardCharsets.UTF_8));
                String id = in.optString("id", "");
                List<Providers.Provider> all = Providers.load(ctx);
                boolean removed = false;
                for (int i = all.size() - 1; i >= 0; i--) {
                    if (all.get(i).id.equals(id)) { all.remove(i); removed = true; }
                }
                if (!removed) {
                    sendJson(out, 404, "{\"error\":{\"message\":\"供应商不存在\"}}");
                    return;
                }
                Providers.save(ctx, all);
                Logs.info(ctx, "provider deleted: id=" + id);
                sendJson(out, 200, "{\"ok\":true}");
                return;
            }
            if (req.path.equals("/api/provider/toggle") && "POST".equalsIgnoreCase(req.method)) {
                String body = new String(req.body, StandardCharsets.UTF_8);
                String id = null;
                String en = null;
                for (String pair : body.split("&")) {
                    int eq = pair.indexOf('=');
                    if (eq < 0) continue;
                    String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                    String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                    if ("id".equals(k)) id = v;
                    if ("enabled".equals(k)) en = v;
                }
                List<Providers.Provider> all = Providers.load(ctx);
                boolean found = false;
                if (id != null) {
                    for (Providers.Provider p : all) {
                        if (p.id.equals(id)) {
                            p.enabled = "true".equalsIgnoreCase(en);
                            found = true;
                            break;
                        }
                    }
                }
                if (!found) {
                    sendJson(out, 404, "{\"error\":{\"message\":\"provider not found\"}}");
                    return;
                }
                Providers.save(ctx, all);
                sendJson(out, 200, "{\"ok\":true}");
                return;
            }
            if (req.path.equals("/api/groups") && "GET".equalsIgnoreCase(req.method)) {
                JSONArray arr = new JSONArray();
                for (Groups.Group g : Groups.load(ctx)) {
                    JSONObject o = new JSONObject();
                    o.put("id", g.id);
                    o.put("name", g.name);
                    JSONArray ts = new JSONArray();
                    for (String t : g.targets) ts.put(t);
                    o.put("targets", ts);
                    o.put("enabled", g.enabled);
                    arr.put(o);
                }
                sendJson(out, 200, arr.toString());
                return;
            }
            if (req.path.equals("/api/group/save") && "POST".equalsIgnoreCase(req.method)) {
                JSONObject in = new JSONObject(new String(req.body, StandardCharsets.UTF_8));
                String originalId = in.optString("originalId", "");
                String id = in.optString("id", "").trim();
                String name = in.optString("name", "").trim();
                if (name.isEmpty()) name = id;
                List<String> targets = new ArrayList<>();
                JSONArray ts = in.optJSONArray("targets");
                if (ts != null) {
                    for (int i = 0; i < ts.length(); i++) {
                        String t = ts.optString(i, "").trim();
                        if (!t.isEmpty()) targets.add(t);
                    }
                }
                boolean enabled = in.optBoolean("enabled", true);
                if (id.isEmpty()) {
                    sendJson(out, 400, "{\"error\":{\"message\":\"分组 ID 不能为空\"}}");
                    return;
                }
                List<Groups.Group> all = Groups.load(ctx);
                int existing = -1;
                if (!originalId.isEmpty()) {
                    for (int i = 0; i < all.size(); i++) {
                        if (all.get(i).id.equals(originalId)) { existing = i; break; }
                    }
                }
                if (existing >= 0) {
                    for (int i = 0; i < all.size(); i++) {
                        if (i != existing && all.get(i).id.equals(id)) {
                            sendJson(out, 409, "{\"error\":{\"message\":\"分组 ID 已存在\"}}");
                            return;
                        }
                    }
                    Groups.Group g = all.get(existing);
                    g.id = id; g.name = name; g.targets = targets; g.enabled = enabled;
                } else {
                    for (Groups.Group g : all) {
                        if (g.id.equals(id)) {
                            sendJson(out, 409, "{\"error\":{\"message\":\"分组 ID 已存在\"}}");
                            return;
                        }
                    }
                    Groups.Group g = new Groups.Group();
                    g.id = id; g.name = name; g.targets = targets; g.enabled = enabled;
                    all.add(g);
                }
                Groups.save(ctx, all);
                Logs.info(ctx, "group saved: id=" + id + " targets=" + targets.size());
                sendJson(out, 200, "{\"ok\":true}");
                return;
            }
            if (req.path.equals("/api/group/delete") && "POST".equalsIgnoreCase(req.method)) {
                JSONObject in = new JSONObject(new String(req.body, StandardCharsets.UTF_8));
                String id = in.optString("id", "");
                List<Groups.Group> all = Groups.load(ctx);
                boolean removed = false;
                for (int i = all.size() - 1; i >= 0; i--) {
                    if (all.get(i).id.equals(id)) { all.remove(i); removed = true; }
                }
                if (!removed) {
                    sendJson(out, 404, "{\"error\":{\"message\":\"分组不存在\"}}");
                    return;
                }
                Groups.save(ctx, all);
                Logs.info(ctx, "group deleted: id=" + id);
                sendJson(out, 200, "{\"ok\":true}");
                return;
            }
            if (req.path.equals("/api/usage") && "GET".equalsIgnoreCase(req.method)) {
                sendJson(out, 200, Usage.read(ctx));
                return;
            }
            if (req.path.equals("/api/usage/clear") && "POST".equalsIgnoreCase(req.method)) {
                Usage.clear(ctx);
                sendJson(out, 200, "{\"ok\":true}");
                return;
            }
            if (req.path.equals("/api/settings/save") && "POST".equalsIgnoreCase(req.method)) {
                JSONObject in = new JSONObject(new String(req.body, StandardCharsets.UTF_8));
                int newPort = in.optInt("port", port);
                if (newPort < 1 || newPort > 65535) {
                    sendJson(out, 400, "{\"error\":{\"message\":\"端口不合法\"}}");
                    return;
                }
                final int finalPort = newPort;
                boolean portChanged = newPort != port;
                if (portChanged) Prefs.setPort(ctx, newPort);
                if (in.has("autoStart")) Prefs.setAutoStart(ctx, in.optBoolean("autoStart", Prefs.autoStart(ctx)));
                if (in.has("autoRestart")) Prefs.setAutoRestart(ctx, in.optBoolean("autoRestart", Prefs.autoRestart(ctx)));
                if (in.has("hideBackground")) Prefs.setHideBackground(ctx, in.optBoolean("hideBackground", Prefs.hideBackground(ctx)));
                if (in.has("officialWebKey")) Prefs.setOfficialWebKey(ctx, in.optString("officialWebKey", ""));
                if (in.has("officialDownloadUrl")) Prefs.setOfficialDownloadUrl(ctx, in.optString("officialDownloadUrl", ""));
                if (in.has("officialBinarySource")) Prefs.setOfficialBinarySource(ctx, in.optString("officialBinarySource", "github"));
                if (in.has("officialBinaryNetdiskUrl")) Prefs.setOfficialBinaryNetdiskUrl(ctx, in.optString("officialBinaryNetdiskUrl", ""));
                Logs.info(ctx, "settings saved: port=" + newPort + " autoStart=" + Prefs.autoStart(ctx)
                        + " autoRestart=" + Prefs.autoRestart(ctx) + " hideBackground=" + Prefs.hideBackground(ctx));
                sendJson(out, 200, "{\"ok\":true,\"port\":" + newPort + "}");
                if (portChanged) {
                    new Thread(new Runnable() {
                        @Override public void run() {
                            try { Thread.sleep(600); } catch (InterruptedException ignored) {}
                            try {
                                Intent i = new Intent(ctx, GatewayService.class)
                                        .setAction(GatewayService.ACTION_CHANGE_PORT)
                                        .putExtra(GatewayService.EXTRA_PORT, finalPort);
                                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i); else ctx.startService(i);
                            } catch (Exception ignored) {}
                        }
                    }).start();
                } else {
                    try {
                        Intent i = new Intent(ctx, GatewayService.class).setAction(GatewayService.ACTION_REFRESH);
                        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i); else ctx.startService(i);
                    } catch (Exception ignored) {}
                }
                return;
            }
            if (req.path.equals("/api/backup/export") && "GET".equalsIgnoreCase(req.method)) {
                JSONObject root = new JSONObject();
                root.put("version", 1);
                root.put("exportedAt", System.currentTimeMillis());
                JSONArray ps = new JSONArray();
                for (Providers.Provider p : Providers.load(ctx)) {
                    ps.put(Providers.toJsonObject(p));
                }
                root.put("providers", ps);
                JSONArray gs = new JSONArray();
                for (Groups.Group g : Groups.load(ctx)) {
                    JSONObject o = new JSONObject();
                    o.put("id", g.id);
                    o.put("name", g.name);
                    JSONArray ts = new JSONArray();
                    for (String t : g.targets) ts.put(t);
                    o.put("targets", ts);
                    o.put("enabled", g.enabled);
                    gs.put(o);
                }
                root.put("groups", gs);
                sendJson(out, 200, root.toString());
                return;
            }
            if (req.path.equals("/api/backup/import") && "POST".equalsIgnoreCase(req.method)) {
                JSONObject in = new JSONObject(new String(req.body, StandardCharsets.UTF_8));
                JSONArray ps = in.optJSONArray("providers");
                JSONArray gs = in.optJSONArray("groups");
                int pc = 0, gc = 0;
                if (ps != null) {
                    List<Providers.Provider> list = Providers.fromJson(ps.toString());
                    Providers.save(ctx, list);
                    pc = list.size();
                }
                if (gs != null) {
                    List<Groups.Group> list = Groups.fromJson(gs.toString());
                    Groups.save(ctx, list);
                    gc = list.size();
                }
                Logs.info(ctx, "backup imported: providers=" + pc + " groups=" + gc);
                sendJson(out, 200, "{\"ok\":true,\"providers\":" + pc + ",\"groups\":" + gc + "}");
                return;
            }
            if (req.path.equals("/api/preset/export") && "GET".equalsIgnoreCase(req.method)) {
                JSONObject root = new JSONObject();
                JSONArray ps = new JSONArray();
                JSONArray order = new JSONArray();
                for (Providers.Provider p : Providers.load(ctx)) {
                    if (!p.enabled || p.id.isEmpty() || p.baseUrl.isEmpty()) continue;
                    JSONObject o = new JSONObject();
                    o.put("id", p.id);
                    o.put("name", p.name);
                    o.put("key", p.apiKey);
                    o.put("chat", p.baseUrl);
                    JSONArray ms = new JSONArray();
                    for (String m : p.models) ms.put(m);
                    o.put("models", ms);
                    ps.put(o);
                    order.put(p.id);
                }
                root.put("providers", ps);
                root.put("order", order);
                root.put("deleted", new JSONArray());
                String providersJson = root.toString(2);
                String script = "#!/bin/sh\nset -e\nDIR=\"$HOME/.config/magpie\"\nmkdir -p \"$DIR\"\nif [ -f \"$DIR/providers.json\" ]; then cp \"$DIR/providers.json\" \"$DIR/providers.json.bak.$(date +%s)\"; fi\ncp \"$(dirname \"$0\")/providers.json\" \"$DIR/providers.json\"\necho \"providers.json 已写入 $DIR/providers.json\"\necho \"请重启官方 Magpie 后生效\"\n";
                String readme = "Magpie Lite 官方完整版预设\n\n1. 下载官方 Magpie（Android arm64）:\n   https://github.com/yetone/magpie-releases/releases/latest/download/magpie-cli-android-arm64\n   发布页: https://github.com/yetone/magpie-releases/releases/latest\n2. 把本包里的 providers.json 复制到官方 Magpie 的配置目录:\n   ~/.config/magpie/providers.json\n   （可以先运行 install-preset.sh，它会自动备份原来的 providers.json）\n3. 启动官方 Magpie，例如:\n   ./magpie-cli-android-arm64 serve --web=127.0.0.1:3430\n4. 打开官方网页管理界面（默认 127.0.0.1:3430），即可看到这里预置的供应商和模型。\n\n注意: 本预设包含当前 Magpie Lite 的 API Key，请妥善保管。\n";
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                ZipOutputStream zos = new ZipOutputStream(bos);
                addZipEntry(zos, "providers.json", providersJson.getBytes(StandardCharsets.UTF_8));
                addZipEntry(zos, "install-preset.sh", script.getBytes(StandardCharsets.UTF_8));
                addZipEntry(zos, "README.txt", readme.getBytes(StandardCharsets.UTF_8));
                zos.close();
                sendZip(out, bos.toByteArray(), "magpie-preset.zip");
                return;
            }
            if (req.path.equals("/api/provider/fetch-models") && "POST".equalsIgnoreCase(req.method)) {
                JSONObject in = new JSONObject(new String(req.body, StandardCharsets.UTF_8));
                String baseUrl = in.optString("baseUrl", "").trim();
                String apiKey = in.optString("apiKey", "");
                String id = in.optString("id", "");
                Providers.Provider target = null;
                if (!id.isEmpty()) {
                    for (Providers.Provider p : Providers.load(ctx)) {
                        if (p.id.equals(id)) { target = p; break; }
                    }
                }
                if (target == null) {
                    target = new Providers.Provider();
                    target.id = id.isEmpty() ? "test" : id;
                    target.authType = "apiKey";
                }
                if (!Subscriptions.isSubscription(target)) {
                    if (!baseUrl.isEmpty()) target.baseUrl = baseUrl;
                    if (!apiKey.isEmpty()) target.apiKey = apiKey;
                }
                if (target.baseUrl == null || target.baseUrl.trim().isEmpty()) {
                    sendJson(out, 400, "{\"error\":{\"message\":\"Base URL 不能为空\"}}");
                    return;
                }
                try {
                    List<String> models = fetchModelsFor(target);
                    JSONArray arr = new JSONArray();
                    for (String m : models) arr.put(m);
                    JSONObject o = new JSONObject();
                    o.put("models", arr);
                    sendJson(out, 200, o.toString());
                } catch (Exception e) {
                    JSONObject err = new JSONObject();
                    err.put("error", new JSONObject().put("message", e.getMessage()));
                    sendJson(out, 502, err.toString());
                }
                return;
            }
            if (req.path.equals("/api/provider/test") && "POST".equalsIgnoreCase(req.method)) {
                JSONObject in = new JSONObject(new String(req.body, StandardCharsets.UTF_8));
                String baseUrl = in.optString("baseUrl", "").trim();
                String apiKey = in.optString("apiKey", "");
                String id = in.optString("id", "");
                Providers.Provider target = null;
                if (!id.isEmpty()) {
                    for (Providers.Provider p : Providers.load(ctx)) {
                        if (p.id.equals(id)) { target = p; break; }
                    }
                }
                if (target == null) {
                    target = new Providers.Provider();
                    target.id = id.isEmpty() ? "test" : id;
                    target.authType = "apiKey";
                }
                if (!Subscriptions.isSubscription(target)) {
                    if (!baseUrl.isEmpty()) target.baseUrl = baseUrl;
                    if (!apiKey.isEmpty()) target.apiKey = apiKey;
                }
                long t0 = System.currentTimeMillis();
                try {
                    List<String> models = fetchModelsFor(target);
                    Logs.info(ctx, "provider test ok: " + target.baseUrl + " models=" + models.size());
                    JSONObject o = new JSONObject();
                    o.put("ok", true);
                    o.put("models", models.size());
                    o.put("ms", System.currentTimeMillis() - t0);
                    sendJson(out, 200, o.toString());
                } catch (Exception e) {
                    Logs.warn(ctx, "provider test failed: " + target.baseUrl + ": " + e.getMessage());
                    JSONObject o = new JSONObject();
                    o.put("ok", false);
                    o.put("error", e.getMessage());
                    sendJson(out, 200, o.toString());
                }
                return;
            }
            if (req.path.equals("/api/official/update") && "POST".equalsIgnoreCase(req.method)) {
                OfficialMagpie.startUpdate(ctx);
                sendJson(out, 200, OfficialMagpie.status(ctx).toString());
                return;
            }
            if (req.path.equals("/api/official/status") && "GET".equalsIgnoreCase(req.method)) {
                sendJson(out, 200, OfficialMagpie.status(ctx).toString());
                return;
            }
            if (req.path.equals("/api/official/install") && "POST".equalsIgnoreCase(req.method)) {
                OfficialMagpie.startDownload(ctx);
                sendJson(out, 200, OfficialMagpie.status(ctx).toString());
                return;
            }
            if (req.path.equals("/api/official/start") && "POST".equalsIgnoreCase(req.method)) {
                String err = OfficialMagpie.start(ctx);
                JSONObject st = OfficialMagpie.status(ctx);
                st.put("ok", err == null);
                st.put("error", err == null ? "" : err);
                sendJson(out, 200, st.toString());
                return;
            }
            if (req.path.equals("/api/official/stop") && "POST".equalsIgnoreCase(req.method)) {
                OfficialMagpie.stop(ctx);
                sendJson(out, 200, OfficialMagpie.status(ctx).toString());
                return;
            }
            if (req.path.equals("/api/logs") && "GET".equalsIgnoreCase(req.method)) {
                String text = Logs.read(ctx);
                if (text.length() > 40000) text = text.substring(text.length() - 40000);
                JSONObject o = new JSONObject();
                o.put("text", text);
                o.put("size", Logs.size(ctx));
                sendJson(out, 200, o.toString());
                return;
            }
            if (req.path.equals("/api/logs/clear") && "POST".equalsIgnoreCase(req.method)) {
                Logs.clear(ctx);
                Logs.info(ctx, "logs cleared from web ui");
                sendJson(out, 200, "{\"ok\":true}");
                return;
            }
            sendJson(out, 404, "{\"error\":{\"message\":\"api not found\"}}");
        } catch (Exception e) {
            sendJson(out, 500, "{\"error\":{\"message\":\"api error: " + e.getMessage() + "\"}}");
        }
    }

    private static void addZipEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }

    private static void sendZip(OutputStream out, byte[] data, String filename) throws IOException {
        StringBuilder hdr = new StringBuilder();
        hdr.append("HTTP/1.1 200 OK\r\n");
        hdr.append("Content-Type: application/zip\r\n");
        hdr.append("Content-Disposition: attachment; filename=\"").append(filename).append("\"\r\n");
        hdr.append("Content-Length: ").append(data.length).append("\r\n");
        hdr.append("Connection: close\r\n\r\n");
        out.write(hdr.toString().getBytes(StandardCharsets.UTF_8));
        out.write(data);
        out.flush();
    }

    private static String httpGet(String urlStr, Providers.Provider p) throws IOException {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "MagpieLite/1.0");
        applyProviderHeaders(conn, p);
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        byte[] data = readAll(is);
        conn.disconnect();
        String text = new String(data, StandardCharsets.UTF_8);
        if (code >= 400) throw new IOException("HTTP " + code + ": " + text);
        return text;
    }

    /** 根据供应商类型拉取模型列表（订阅供应商走各自专有接口）。 */
    private List<String> fetchModelsFor(Providers.Provider p) throws Exception {
        if (Subscriptions.isSubscription(p)) {
            if (!Subscriptions.ensureToken(ctx, p)) throw new IOException("订阅登录已过期，请重新登录");
            return Subscriptions.fetchModels(p);
        }
        String base = p.baseUrl == null ? "" : p.baseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        List<String> urls = new ArrayList<>();
        if (base.endsWith("/v1")) {
            urls.add(base + "/models");
        } else {
            urls.add(base + "/models");
            urls.add(base + "/v1/models");
        }
        Exception last = null;
        for (String u : urls) {
            try {
                String text = httpGet(u, p);
                JSONObject root = new JSONObject(text);
                JSONArray data = root.optJSONArray("data");
                if (data == null) throw new IOException("no data array");
                List<String> models = new ArrayList<>();
                for (int i = 0; i < data.length(); i++) {
                    Object item = data.opt(i);
                    if (item instanceof JSONObject) {
                        String id = ((JSONObject) item).optString("id", "");
                        if (!id.isEmpty()) models.add(id);
                    } else if (item instanceof String) {
                        models.add((String) item);
                    }
                }
                return models;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("no models endpoint");
    }

    private static boolean portOpen(String host, int port) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 500);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    private void handleModels(OutputStream out) throws IOException {
        List<Providers.Provider> all = Providers.load(ctx);
        Set<String> autoNames = new LinkedHashSet<>();
        JSONArray data = new JSONArray();
        try {
            for (Providers.Provider p : all) {
                if (!p.enabled) continue;
                for (String m : p.models) {
                    JSONObject o = new JSONObject();
                    o.put("id", p.id + "/" + m);
                    o.put("object", "model");
                    o.put("created", 0);
                    o.put("owned_by", p.id);
                    data.put(o);
                    autoNames.add(m);
                }
            }
            for (String m : autoNames) {
                JSONObject o = new JSONObject();
                o.put("id", "auto/" + m);
                o.put("object", "model");
                o.put("created", 0);
                o.put("owned_by", "auto");
                data.put(o);
            }
            for (Groups.Group g : Groups.load(ctx)) {
                if (!g.enabled) continue;
                JSONObject o = new JSONObject();
                o.put("id", "group/" + g.id);
                o.put("object", "model");
                o.put("created", 0);
                o.put("owned_by", "group");
                data.put(o);
            }
            JSONObject root = new JSONObject();
            root.put("object", "list");
            root.put("data", data);
            sendJson(out, 200, root.toString());
        } catch (Exception e) {
            sendJson(out, 500, "{\"error\":{\"message\":\"models error\"}}");
        }
    }

    private void handleHealth(OutputStream out) throws IOException {
        try {
            JSONObject o = new JSONObject();
            o.put("status", "ok");
            o.put("name", "Magpie Lite");
            o.put("port", port);
            o.put("requests", requests.get());
            o.put("uptimeMs", System.currentTimeMillis() - startedAt);
            List<Providers.Provider> all = Providers.load(ctx);
            o.put("providers", all.size());
            sendJson(out, 200, o.toString());
        } catch (Exception e) {
            sendJson(out, 500, "{\"error\":{\"message\":\"health error\"}}");
        }
    }

    private void handleProxy(Request req, OutputStream out) throws IOException {
        long started = System.currentTimeMillis();
        List<Providers.Provider> all = Providers.load(ctx);
        String model = null;
        JSONObject json = null;
        try {
            json = new JSONObject(new String(req.body, StandardCharsets.UTF_8));
            model = json.optString("model", null);
        } catch (Exception ignored) {}
        boolean isStream = json != null && json.optBoolean("stream", false);
        if (model == null || model.isEmpty()) {
            Logs.warn(ctx, req.method + " " + req.path + " missing model");
            sendJson(out, 400, "{\"error\":{\"message\":\"missing model\"}}");
            return;
        }
        List<Candidate> candidates = resolve(all, model);
        Logs.info(ctx, req.method + " " + req.path + " model=" + model + " candidates=" + candidates.size());
        if (candidates.isEmpty()) {
            Logs.warn(ctx, "no provider for model " + model);
            sendJson(out, 404, "{\"error\":{\"message\":\"no provider for model " + model + "\"}}");
            return;
        }
        boolean wantsChat = req.path.endsWith("/chat/completions");
        for (int i = 0; i < candidates.size(); i++) {
            Candidate c = candidates.get(i);
            boolean last = (i == candidates.size() - 1);
            Providers.Provider p = c.provider;
            try {
                if (Subscriptions.isSubscription(p)) Subscriptions.ensureToken(ctx, p);
                // Response API（含 ChatGPT / Grok 订阅）：把 Chat Completions 请求翻译成 /responses
                if (wantsChat && json != null && Subscriptions.isResponses(p)) {
                    String err = forwardResponsesChat(p, c.model, json, isStream, out);
                    if (err == null) return;
                    Logs.warn(ctx, "upstream responses error provider=" + p.id + " model=" + c.model + " " + err);
                    Usage.record(ctx, p.id, c.model, false, 0, 0);
                    if (last) {
                        JSONObject e = new JSONObject();
                        e.put("error", new JSONObject().put("message", "upstream error: " + err));
                        sendJson(out, 502, e.toString());
                    }
                    continue;
                }
                JSONObject upBody = json != null ? new JSONObject(json.toString()) : null;
                if (upBody != null) upBody.put("model", c.model);
                byte[] payload = upBody != null ? upBody.toString().getBytes(StandardCharsets.UTF_8) : req.body;
                String suffix = req.path.startsWith("/v1") ? req.path.substring(3) : req.path;
                if (suffix.isEmpty()) suffix = "/";
                String base = Subscriptions.baseUrlFor(p);
                if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
                URL url = new URL(base + suffix);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod(req.method);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(600000);
                conn.setDoOutput(true);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestProperty("Content-Type", req.headers.getOrDefault("content-type", "application/json"));
                conn.setRequestProperty("Accept", req.headers.getOrDefault("accept", "*/*"));
                conn.setRequestProperty("User-Agent", "MagpieLite/1.0");
                applyProviderHeaders(conn, p);
                if (payload.length > 0) {
                    conn.setFixedLengthStreamingMode(payload.length);
                    OutputStream os = conn.getOutputStream();
                    os.write(payload);
                    os.flush();
                    os.close();
                } else {
                    conn.connect();
                }
                int code = conn.getResponseCode();
                if (code >= 400) {
                    InputStream es = conn.getErrorStream();
                    byte[] err = readAll(es);
                    String errText = new String(err, StandardCharsets.UTF_8).replace('\n', ' ').replace('\r', ' ');
                    Logs.warn(ctx, "upstream error provider=" + c.provider.id + " model=" + c.model
                            + " status=" + code + " body=" + errText);
                    Usage.record(ctx, c.provider.id, c.model, false, 0, 0);
                    if (!last) {
                        conn.disconnect();
                        continue;
                    }
                    sendRaw(out, code, "application/json", err);
                    conn.disconnect();
                    return;
                }
                Logs.info(ctx, "upstream ok provider=" + c.provider.id + " model=" + c.model
                        + " status=" + code + " ms=" + (System.currentTimeMillis() - started));
                long clen = -1;
                String clh = conn.getHeaderField("Content-Length");
                if (clh != null) {
                    try { clen = Long.parseLong(clh); } catch (Exception ignored) {}
                }
                String ctype = conn.getContentType();
                if (ctype == null) ctype = "application/json";
                StringBuilder hdr = new StringBuilder();
                hdr.append("HTTP/1.1 ").append(code).append(" OK\r\n");
                hdr.append("Content-Type: ").append(ctype).append("\r\n");
                hdr.append("Cache-Control: no-cache\r\n");
                hdr.append("Connection: close\r\n");
                InputStream is = conn.getInputStream();
                if (clen >= 0 || !isStream) {
                    byte[] respBody = readAll(is);
                    long promptTok = 0;
                    long compTok = 0;
                    try {
                        JSONObject uj = new JSONObject(new String(respBody, StandardCharsets.UTF_8));
                        JSONObject u = uj.optJSONObject("usage");
                        if (u != null) {
                            promptTok = u.optLong("prompt_tokens", 0);
                            compTok = u.optLong("completion_tokens", 0);
                        }
                    } catch (Exception ignored) {}
                    Usage.record(ctx, c.provider.id, c.model, true, promptTok, compTok);
                    hdr.append("Content-Length: ").append(respBody.length).append("\r\n\r\n");
                    out.write(hdr.toString().getBytes(StandardCharsets.UTF_8));
                    out.write(respBody);
                    out.flush();
                } else {
                    hdr.append("Transfer-Encoding: chunked\r\n\r\n");
                    out.write(hdr.toString().getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = is.read(buf)) != -1) {
                        if (n == 0) continue;
                        out.write((Integer.toHexString(n) + "\r\n").getBytes(StandardCharsets.US_ASCII));
                        out.write(buf, 0, n);
                        out.write("\r\n".getBytes(StandardCharsets.US_ASCII));
                        out.flush();
                    }
                    out.write("0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                    out.flush();
                    Usage.record(ctx, c.provider.id, c.model, true, 0, 0);
                }
                try { is.close(); } catch (Exception ignored) {}
                conn.disconnect();
                return;
            } catch (Exception e) {
                Logs.error(ctx, "request failed provider=" + c.provider.id + " model=" + c.model
                        + ": " + e.getMessage());
                Usage.record(ctx, c.provider.id, c.model, false, 0, 0);
                if (last) {
                    try {
                        JSONObject err = new JSONObject();
                        err.put("error", new JSONObject().put("message", "upstream error: " + e.getMessage()));
                        sendJson(out, 502, err.toString());
                    } catch (Exception ex) {
                        sendJson(out, 502, "{\"error\":{\"message\":\"upstream error\"}}");
                    }
                }
            }
        }
    }

    private static void applyProviderHeaders(HttpURLConnection conn, Providers.Provider p) {
        try {
            String token = p.apiKey;
            if ("chatgpt".equals(p.authType)) {
                token = p.accessToken;
                if (p.accountId != null && !p.accountId.isEmpty()) conn.setRequestProperty("ChatGPT-Account-ID", p.accountId);
                conn.setRequestProperty("originator", "codex_cli_rs");
            } else if ("grok".equals(p.authType)) {
                token = p.accessToken;
            }
            if (token != null && !token.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + token);
            if (p.headers != null) {
                for (Map.Entry<String, String> e : p.headers.entrySet()) {
                    String k = e.getKey();
                    if (k == null || k.trim().isEmpty()) continue;
                    String lk = k.trim().toLowerCase(Locale.ROOT);
                    if (lk.equals("host") || lk.equals("content-length") || lk.equals("connection")) continue;
                    conn.setRequestProperty(k.trim(), e.getValue() == null ? "" : e.getValue());
                }
            }
        } catch (Exception ignored) {}
    }

    private HttpURLConnection openResponsesUpstream(String urlStr, Providers.Provider p, byte[] payload) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(600000);
        conn.setDoOutput(true);
        conn.setInstanceFollowRedirects(false);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "text/event-stream, application/json");
        conn.setRequestProperty("User-Agent", "MagpieLite/1.0");
        applyProviderHeaders(conn, p);
        if (payload.length > 0) {
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();
        } else {
            conn.connect();
        }
        return conn;
    }

    private static void writeSseEvent(OutputStream out, String data) throws IOException {
        byte[] b = ("data: " + data + "\n\n").getBytes(StandardCharsets.UTF_8);
        out.write((Integer.toHexString(b.length) + "\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(b);
        out.write("\r\n".getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    /** 返回 null 表示已经把响应写到 out；否则返回上游错误信息。 */
    private String forwardResponsesChat(Providers.Provider p, String model, JSONObject json,
                                        boolean isStream, OutputStream out) {
        try {
            if (Subscriptions.isSubscription(p) && !Subscriptions.ensureToken(ctx, p)) {
                return "订阅登录已过期，请重新登录";
            }
            String base = Subscriptions.baseUrlFor(p);
            while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            String endpoint = base + "/responses";
            JSONObject up = ResponsesApi.buildRequest(json, p);
            up.put("model", model);
            byte[] payload = up.toString().getBytes(StandardCharsets.UTF_8);
            HttpURLConnection conn = openResponsesUpstream(endpoint, p, payload);
            int code = conn.getResponseCode();
            if (code == 401 && Subscriptions.isSubscription(p)
                    && p.refreshToken != null && !p.refreshToken.isEmpty()) {
                conn.disconnect();
                Subscriptions.forceRefresh(ctx, p);
                conn = openResponsesUpstream(endpoint, p, payload);
                code = conn.getResponseCode();
            }
            if (code >= 400) {
                String err = new String(readAll(conn.getErrorStream()), StandardCharsets.UTF_8);
                conn.disconnect();
                return "HTTP " + code + ": " + err;
            }
            InputStream is = conn.getInputStream();
            if (isStream) {
                StringBuilder hdr = new StringBuilder();
                hdr.append("HTTP/1.1 200 OK\r\n");
                hdr.append("Content-Type: text/event-stream; charset=utf-8\r\n");
                hdr.append("Cache-Control: no-cache\r\n");
                hdr.append("Connection: close\r\n");
                hdr.append("Transfer-Encoding: chunked\r\n\r\n");
                out.write(hdr.toString().getBytes(StandardCharsets.UTF_8));
                out.flush();
                ResponsesApi.StreamDecoder decoder = new ResponsesApi.StreamDecoder(p);
                BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                try {
                    String line;
                    while ((line = br.readLine()) != null) {
                        if (!line.startsWith("data:")) continue;
                        String data = line.substring(5).trim();
                        if (data.isEmpty()) continue;
                        if ("[DONE]".equals(data)) break;
                        JSONObject ev;
                        try { ev = new JSONObject(data); } catch (Exception e) { continue; }
                        List<JSONObject> chunks = decoder.feed(ev);
                        for (JSONObject ch : chunks) writeSseEvent(out, ch.toString());
                        if (decoder.isFinished()) break;
                    }
                } catch (Exception e) {
                    JSONObject err = new JSONObject();
                    err.put("error", new JSONObject().put("message", e.getMessage() == null ? "responses stream error" : e.getMessage()));
                    writeSseEvent(out, err.toString());
                }
                writeSseEvent(out, "[DONE]");
                out.write("0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.flush();
                try { is.close(); } catch (Exception ignored) {}
                conn.disconnect();
                Usage.record(ctx, p.id, model, true, 0, 0);
                return null;
            }
            String text = new String(readAll(is), StandardCharsets.UTF_8).trim();
            try { is.close(); } catch (Exception ignored) {}
            conn.disconnect();
            JSONObject chat;
            if (text.startsWith("{")) {
                chat = ResponsesApi.toChatCompletion(new JSONObject(text));
            } else {
                ResponsesApi.StreamDecoder decoder = new ResponsesApi.StreamDecoder(p);
                for (String line : text.split("\n")) {
                    line = line.trim();
                    if (!line.startsWith("data:")) continue;
                    String data = line.substring(5).trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) continue;
                    try { decoder.feed(new JSONObject(data)); } catch (Exception ignored) {}
                }
                chat = decoder.aggregate();
            }
            long pt = 0, ct = 0;
            try {
                JSONObject u = chat.optJSONObject("usage");
                if (u != null) { pt = u.optLong("prompt_tokens", 0); ct = u.optLong("completion_tokens", 0); }
            } catch (Exception ignored) {}
            Usage.record(ctx, p.id, model, true, pt, ct);
            byte[] rb = chat.toString().getBytes(StandardCharsets.UTF_8);
            sendRaw(out, 200, "application/json", rb);
            return null;
        } catch (Exception e) {
            return e.getMessage() == null ? "responses error" : e.getMessage();
        }
    }

    private List<Candidate> resolve(List<Providers.Provider> all, String model) {
        List<Candidate> out = new ArrayList<>();
        int slash = model.indexOf('/');
        if (slash > 0) {
            String prefix = model.substring(0, slash);
            String rest = model.substring(slash + 1);
            if ("group".equals(prefix)) {
                for (Groups.Group g : Groups.load(ctx)) {
                    if (g.id.equals(rest) && g.enabled) {
                        for (String t : g.targets) {
                            int ts = t.indexOf('/');
                            if (ts > 0) {
                                String pid = t.substring(0, ts);
                                String pm = t.substring(ts + 1);
                                for (Providers.Provider p : all) {
                                    if (p.enabled && p.id.equals(pid)) out.add(new Candidate(p, pm));
                                }
                            } else {
                                for (Providers.Provider p : all) {
                                    if (p.enabled && p.models.contains(t)) out.add(new Candidate(p, t));
                                }
                            }
                        }
                        break;
                    }
                }
                return out;
            }
            if ("auto".equals(prefix)) {
                for (Providers.Provider p : all) {
                    if (p.enabled && p.models.contains(rest)) out.add(new Candidate(p, rest));
                }
                if (out.isEmpty()) {
                    for (Providers.Provider p : all) {
                        if (p.enabled) out.add(new Candidate(p, rest));
                    }
                }
            } else {
                for (Providers.Provider p : all) {
                    if (p.enabled && p.id.equals(prefix)) out.add(new Candidate(p, rest));
                }
                if (out.isEmpty()) {
                    for (Providers.Provider p : all) {
                        if (p.enabled) out.add(new Candidate(p, model));
                    }
                }
            }
        } else {
            for (Providers.Provider p : all) {
                if (p.enabled && p.models.contains(model)) out.add(new Candidate(p, model));
            }
            if (out.isEmpty()) {
                for (Providers.Provider p : all) {
                    if (p.enabled) out.add(new Candidate(p, model));
                }
            }
        }
        return out;
    }

    private static byte[] readAll(InputStream is) throws IOException {
        if (is == null) return new byte[0];
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) b.write(buf, 0, n);
        return b.toByteArray();
    }

    private static void sendJson(OutputStream out, int code, String json) throws IOException {
        sendRaw(out, code, "application/json", json.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendRaw(OutputStream out, int code, String contentType, byte[] body) throws IOException {
        StringBuilder hdr = new StringBuilder();
        hdr.append("HTTP/1.1 ").append(code).append(" ").append(code == 200 ? "OK" : "Error").append("\r\n");
        hdr.append("Content-Type: ").append(contentType).append("\r\n");
        hdr.append("Content-Length: ").append(body.length).append("\r\n");
        hdr.append("Connection: close\r\n\r\n");
        out.write(hdr.toString().getBytes(StandardCharsets.UTF_8));
        out.write(body);
        out.flush();
    }
}
