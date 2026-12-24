package com.magpie.lite;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 账号型订阅供应商（ChatGPT 订阅 / Grok 订阅）的 OAuth 登录与令牌管理。
 * 协议参照 RikkaHub（ChatGPT = Codex OAuth + PKCE，Grok = xAI 设备码）。
 */
public class Subscriptions {
    public interface Listener {
        void onDeviceCode(String userCode, String verifyUrl);
        void onLogin(boolean ok, String message);
    }

    // ChatGPT (Codex CLI) OAuth
    public static final String CHATGPT_CLIENT_ID = "app_EMoamEEZ73f0CkXaXp7hrann";
    private static final String CHATGPT_AUTH = "https://auth.openai.com/oauth/authorize";
    private static final String CHATGPT_TOKEN = "https://auth.openai.com/oauth/token";
    private static final String CHATGPT_REDIRECT = "http://127.0.0.1:1455/auth/callback";
    private static final String CHATGPT_SCOPE = "openid profile email offline_access";
    public static final String CHATGPT_BASE = "https://chatgpt.com/backend-api/codex";
    public static final String CODEX_CLIENT_VERSION = "0.177.4";

    // Grok (SuperGrok) device code OAuth
    public static final String GROK_CLIENT_ID = "b1a00492-073a-47ea-816f-4c329264a828";
    private static final String GROK_DEVICE = "https://auth.x.ai/oauth2/device/code";
    private static final String GROK_TOKEN = "https://auth.x.ai/oauth2/token";
    private static final String GROK_SCOPE = "openid profile email offline_access grok-cli:access api:access";
    public static final String GROK_BASE = "https://api.x.ai/v1";

    public static boolean isSubscription(Providers.Provider p) {
        return p != null && ("chatgpt".equals(p.authType) || "grok".equals(p.authType));
    }

    public static String baseUrlFor(Providers.Provider p) {
        if ("chatgpt".equals(p.authType)) return CHATGPT_BASE;
        if ("grok".equals(p.authType)) return GROK_BASE;
        return p.baseUrl == null ? "" : p.baseUrl;
    }

    public static boolean isResponses(Providers.Provider p) {
        return p != null && (isSubscription(p) || "responses".equals(p.api));
    }

    // ---------- OAuth helpers ----------

    public static String pkceVerifier() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return b64url(b);
    }

    public static String pkceChallenge(String verifier) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        return b64url(sha.digest(verifier.getBytes(StandardCharsets.US_ASCII)));
    }

    public static String randomState() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        return b64url(b);
    }

    private static String b64url(byte[] b) {
        return Base64.encodeToString(b, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { return s; }
    }

    public static String chatGPTAuthorizeUrl(String verifier, String state) throws Exception {
        return CHATGPT_AUTH + "?response_type=code"
                + "&client_id=" + enc(CHATGPT_CLIENT_ID)
                + "&redirect_uri=" + enc(CHATGPT_REDIRECT)
                + "&code_challenge=" + enc(pkceChallenge(verifier))
                + "&code_challenge_method=S256"
                + "&state=" + enc(state)
                + "&scope=" + enc(CHATGPT_SCOPE)
                + "&id_token_add_organizations=true"
                + "&codex_cli_simplified_flow=true"
                + "&originator=codex_cli_rs";
    }

    /** ChatGPT 订阅登录：浏览器授权 + 本机 1455 回调；阻塞，需在后台线程调用。 */
    public static void loginChatGPT(final Activity activity, final Providers.Provider p, final Listener l) throws Exception {
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        try {
            ss.bind(new InetSocketAddress("127.0.0.1", 1455));
            ss.setSoTimeout(180000);
            final String verifier = pkceVerifier();
            final String state = randomState();
            final String url = chatGPTAuthorizeUrl(verifier, state);
            activity.runOnUiThread(new Runnable() {
                @Override public void run() {
                    try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
                }
            });
            String code = null;
            for (int i = 0; i < 4 && code == null; i++) {
                Socket s = ss.accept();
                try {
                    s.setSoTimeout(5000);
                    String reqLine = readLine(s.getInputStream());
                    String path = "/";
                    if (reqLine != null) {
                        int a = reqLine.indexOf(' '), b = reqLine.indexOf(' ', a + 1);
                        if (a >= 0 && b > a) path = reqLine.substring(a + 1, b);
                    }
                    boolean callback = path.startsWith("/auth/callback");
                    if (callback) {
                        Map<String, String> q = parseQuery(path);
                        String err = q.get("error");
                        if (err != null) throw new Exception("授权失败: " + err + " " + q.get("error_description"));
                        if (!state.equals(q.get("state"))) throw new Exception("state 校验失败");
                        code = q.get("code");
                    }
                    OutputStream os = s.getOutputStream();
                    String html = "<html><meta charset=utf-8><body style='font-family:sans-serif;padding:24px'>"
                            + (callback ? "<h3>登录完成</h3><p>可以返回 Magpie Lite 了。</p>" : "<h3>Magpie Lite</h3>")
                            + "</body></html>";
                    String resp = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                            + html.getBytes(StandardCharsets.UTF_8).length + "\r\nConnection: close\r\n\r\n" + html;
                    os.write(resp.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                } finally {
                    try { s.close(); } catch (Exception ignored) {}
                }
            }
            if (code == null) throw new Exception("没有收到授权回调");
            JSONObject tok = formPost(CHATGPT_TOKEN, form(
                    "grant_type", "authorization_code",
                    "code", code,
                    "redirect_uri", CHATGPT_REDIRECT,
                    "client_id", CHATGPT_CLIENT_ID,
                    "code_verifier", verifier));
            applyToken(p, tok);
            p.models = new ArrayList<>(fetchModels(p));
            if (l != null) l.onLogin(true, "已登录 ChatGPT" + (p.email == null || p.email.isEmpty() ? "" : "：" + p.email));
        } finally {
            try { ss.close(); } catch (Exception ignored) {}
        }
    }

    /** Grok 订阅登录：设备码（需要用户打开网页输入 code）；阻塞，需在后台线程调用。 */
    public static void loginGrok(final Activity activity, final Providers.Provider p, final Listener l) throws Exception {
        JSONObject dev;
        try {
            dev = formPostJsonError(GROK_DEVICE, form("client_id", GROK_CLIENT_ID, "scope", GROK_SCOPE));
        } catch (HttpError he) {
            throw new Exception("设备码请求失败: HTTP " + he.code + " " + he.body);
        }
        final String deviceCode = dev.optString("device_code", "");
        final String userCode = dev.optString("user_code", "");
        String verify = dev.optString("verification_uri_complete", "");
        if (verify.isEmpty()) verify = dev.optString("verification_uri", "");
        final String verifyUrl = verify;
        if (deviceCode.isEmpty() || userCode.isEmpty()) throw new Exception("设备码请求失败");
        if (l != null) l.onDeviceCode(userCode, verifyUrl);
        final String openUrl = verifyUrl;
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(openUrl))); } catch (Exception ignored) {}
            }
        });
        long interval = Math.max(1, dev.optLong("interval", 5));
        long expiresIn = dev.optLong("expires_in", 600);
        long waited = 0;
        JSONObject tok = null;
        while (waited < expiresIn) {
            Thread.sleep(interval * 1000);
            waited += interval;
            try {
                tok = formPostJsonError(GROK_TOKEN, form(
                        "grant_type", "urn:ietf:params:oauth:grant-type:device_code",
                        "device_code", deviceCode,
                        "client_id", GROK_CLIENT_ID));
                break;
            } catch (HttpError he) {
                JSONObject err = null;
                try { err = new JSONObject(he.body); } catch (Exception ignored) {}
                String code = err == null ? "" : err.optString("error", "");
                if ("authorization_pending".equals(code)) continue;
                if ("slow_down".equals(code)) { interval += 5; continue; }
                throw new Exception("授权失败: " + (code.isEmpty() ? he.body : code));
            }
        }
        if (tok == null) throw new Exception("设备码已过期");
        applyToken(p, tok);
        p.models = new ArrayList<>(fetchModels(p));
        if (l != null) l.onLogin(true, "已登录 Grok" + (p.email == null || p.email.isEmpty() ? "" : "：" + p.email));
    }

    /** 过期前刷新令牌；返回是否已有可用 access token。 */
    public static boolean ensureToken(Context ctx, Providers.Provider p) {
        if (!isSubscription(p)) return true;
        long now = System.currentTimeMillis();
        if (p.accessToken != null && !p.accessToken.isEmpty() && p.tokenExpiresAt > now + 120000) return true;
        if (p.refreshToken == null || p.refreshToken.isEmpty()) return p.accessToken != null && !p.accessToken.isEmpty();
        try {
            JSONObject tok;
            if ("chatgpt".equals(p.authType)) {
                JSONObject body = new JSONObject();
                body.put("grant_type", "refresh_token");
                body.put("refresh_token", p.refreshToken);
                body.put("client_id", CHATGPT_CLIENT_ID);
                tok = jsonPost(CHATGPT_TOKEN, body.toString());
            } else {
                tok = formPost(GROK_TOKEN, form(
                        "grant_type", "refresh_token",
                        "refresh_token", p.refreshToken,
                        "client_id", GROK_CLIENT_ID));
            }
            applyToken(p, tok);
            saveProvider(ctx, p);
            return true;
        } catch (Exception e) {
            Logs.error(ctx, "subscription refresh failed (" + p.id + "): " + e.getMessage());
            return false;
        }
    }

    /** 强制刷新令牌（例如上游返回 401 时）。 */
    public static boolean forceRefresh(Context ctx, Providers.Provider p) {
        p.tokenExpiresAt = 0;
        return ensureToken(ctx, p);
    }

    public static void saveProvider(Context ctx, Providers.Provider p) {
        try {
            List<Providers.Provider> all = Providers.load(ctx);
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).id.equals(p.id)) {
                    all.set(i, p);
                    break;
                }
            }
            Providers.save(ctx, all);
        } catch (Exception ignored) {}
    }

    /** 按供应商类型拉取模型列表。 */
    public static List<String> fetchModels(Providers.Provider p) throws Exception {
        if ("chatgpt".equals(p.authType)) {
            String body = chatgptGet("https://chatgpt.com/backend-api/codex/models?client_version=" + enc(CODEX_CLIENT_VERSION), p);
            JSONObject root = new JSONObject(body);
            JSONArray models = root.optJSONArray("models");
            List<String> out = new ArrayList<>();
            if (models != null) {
                for (int i = 0; i < models.length(); i++) {
                    JSONObject m = models.optJSONObject(i);
                    if (m == null) continue;
                    String slug = m.optString("slug", "");
                    String vis = m.optString("visibility", "");
                    if (!slug.isEmpty() && (vis.isEmpty() || "list".equals(vis))) out.add(slug);
                }
            }
            return out;
        }
        if ("grok".equals(p.authType)) {
            Map<String, String> keyed = new LinkedHashMap<>();
            String[] urls = {"https://cli-chat-proxy.grok.com/v1/models-v2", "https://api.x.ai/v1/models"};
            for (int u = 0; u < urls.length; u++) {
                try {
                    HttpURLConnection c = open(urls[u], "GET", p, u == 0);
                    int code = c.getResponseCode();
                    InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
                    String body = new String(readAll(is), StandardCharsets.UTF_8);
                    c.disconnect();
                    if (code >= 400) continue;
                    JSONObject root = new JSONObject(body);
                    JSONArray data = root.optJSONArray("data");
                    if (data == null) continue;
                    for (int i = 0; i < data.length(); i++) {
                        JSONObject m = data.optJSONObject(i);
                        if (m == null) continue;
                        JSONObject meta = m.optJSONObject("_meta");
                        String id = m.optString("model", m.optString("modelId", m.optString("id", "")));
                        if (id.isEmpty() && meta != null) id = meta.optString("model", meta.optString("modelId", ""));
                        boolean hidden = m.optBoolean("hidden", false) || (meta != null && meta.optBoolean("hidden", false));
                        if (id.isEmpty() || hidden || id.matches("(?i).*(imagine|tts|embed|video).*")) continue;
                        keyed.put(id, id);
                    }
                } catch (Exception ignored) {}
            }
            return new ArrayList<>(keyed.keySet());
        }
        return new ArrayList<>();
    }

    // ---------- HTTP ----------

    private static HttpURLConnection open(String urlStr, String method, Providers.Provider p, boolean grokCli) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "MagpieLite/1.0");
        if (p != null) {
            if ("chatgpt".equals(p.authType)) {
                c.setRequestProperty("Authorization", "Bearer " + p.accessToken);
                if (p.accountId != null && !p.accountId.isEmpty()) c.setRequestProperty("ChatGPT-Account-ID", p.accountId);
                c.setRequestProperty("originator", "codex_cli_rs");
            } else if ("grok".equals(p.authType)) {
                c.setRequestProperty("Authorization", "Bearer " + p.accessToken);
                if (grokCli) c.setRequestProperty("X-XAI-Token-Auth", "xai-grok-cli");
            } else if (p.apiKey != null && !p.apiKey.isEmpty()) {
                c.setRequestProperty("Authorization", "Bearer " + p.apiKey);
            }
            if (p.headers != null) {
                for (Map.Entry<String, String> e : p.headers.entrySet()) {
                    String k = e.getKey();
                    if (k == null || k.trim().isEmpty()) continue;
                    String lk = k.trim().toLowerCase(java.util.Locale.ROOT);
                    if (lk.equals("host") || lk.equals("content-length") || lk.equals("connection")) continue;
                    c.setRequestProperty(k.trim(), e.getValue() == null ? "" : e.getValue());
                }
            }
        }
        return c;
    }

    private static String chatgptGet(String url, Providers.Provider p) throws Exception {
        HttpURLConnection c = open(url, "GET", p, false);
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String body = new String(readAll(is), StandardCharsets.UTF_8);
        c.disconnect();
        if (code >= 400) throw new Exception("HTTP " + code + ": " + body);
        return body;
    }

    private static String form(String... kv) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (sb.length() > 0) sb.append('&');
            sb.append(enc(kv[i])).append('=').append(enc(kv[i + 1]));
        }
        return sb.toString();
    }

    private static JSONObject formPost(String url, String body) throws Exception {
        try {
            return formPostJsonError(url, body);
        } catch (HttpError he) {
            throw new Exception("HTTP " + he.code + ": " + he.body);
        }
    }

    private static JSONObject formPostJsonError(String url, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        c.setRequestProperty("Accept", "application/json");
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(data.length);
        OutputStream os = c.getOutputStream();
        os.write(data);
        os.close();
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String text = new String(readAll(is), StandardCharsets.UTF_8);
        c.disconnect();
        if (code >= 400) throw new HttpError(code, text);
        return new JSONObject(text);
    }

    private static JSONObject jsonPost(String url, String json) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Accept", "application/json");
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(data.length);
        OutputStream os = c.getOutputStream();
        os.write(data);
        os.close();
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String text = new String(readAll(is), StandardCharsets.UTF_8);
        c.disconnect();
        if (code >= 400) throw new Exception("HTTP " + code + ": " + text);
        return new JSONObject(text);
    }

    private static class HttpError extends Exception {
        int code; String body;
        HttpError(int code, String body) { this.code = code; this.body = body; }
    }

    private static byte[] readAll(InputStream is) throws Exception {
        if (is == null) return new byte[0];
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) b.write(buf, 0, n);
        is.close();
        return b.toByteArray();
    }

    private static String readLine(InputStream in) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        return br.readLine();
    }

    private static Map<String, String> parseQuery(String path) {
        Map<String, String> out = new LinkedHashMap<>();
        int q = path.indexOf('?');
        if (q < 0) return out;
        for (String pair : path.substring(q + 1).split("&")) {
            int e = pair.indexOf('=');
            try {
                if (e < 0) out.put(java.net.URLDecoder.decode(pair, "UTF-8"), "");
                else out.put(java.net.URLDecoder.decode(pair.substring(0, e), "UTF-8"),
                        java.net.URLDecoder.decode(pair.substring(e + 1), "UTF-8"));
            } catch (Exception ignored) {}
        }
        return out;
    }

    // ---------- token parsing ----------

    private static void applyToken(Providers.Provider p, JSONObject tok) throws Exception {
        String at = tok.optString("access_token", "");
        if (at.isEmpty()) throw new Exception("响应里没有 access_token");
        p.accessToken = at;
        String rt = tok.optString("refresh_token", "");
        if (!rt.isEmpty()) p.refreshToken = rt;
        long now = System.currentTimeMillis();
        long exp = tok.optLong("expires_in", 0);
        JSONObject accessClaims = null;
        try { accessClaims = jwtClaims(at); } catch (Exception ignored) {}
        JSONObject idClaims = null;
        String idt = tok.optString("id_token", "");
        if (!idt.isEmpty()) {
            try { idClaims = jwtClaims(idt); } catch (Exception ignored) {}
        }
        if (exp > 0) {
            p.tokenExpiresAt = now + exp * 1000L;
        } else if (accessClaims != null && accessClaims.optLong("exp", 0) > 0) {
            p.tokenExpiresAt = accessClaims.optLong("exp") * 1000L;
        }
        JSONObject claims = idClaims != null ? idClaims : accessClaims;
        if ("chatgpt".equals(p.authType)) {
            JSONObject auth = claims == null ? null : claims.optJSONObject("https://api.openai.com/auth");
            if (auth == null && accessClaims != null) auth = accessClaims.optJSONObject("https://api.openai.com/auth");
            if (auth != null) {
                String aid = auth.optString("chatgpt_account_id", "");
                if (!aid.isEmpty()) p.accountId = aid;
                String plan = auth.optString("chatgpt_plan_type", "");
                if (!plan.isEmpty()) p.plan = plan;
            }
            String email = claimEmail(idClaims);
            if (email.isEmpty()) email = claimEmail(accessClaims);
            if (!email.isEmpty()) p.email = email;
        } else {
            String sub = claims == null ? "" : claims.optString("sub", "");
            if (!sub.isEmpty()) p.accountId = sub;
            String email = claimEmail(idClaims);
            if (email.isEmpty()) email = claimEmail(accessClaims);
            if (!email.isEmpty()) p.email = email;
        }
    }

    private static String claimEmail(JSONObject claims) {
        if (claims == null) return "";
        String email = claims.optString("email", "");
        if (!email.isEmpty()) return email;
        JSONObject profile = claims.optJSONObject("https://api.openai.com/profile");
        if (profile != null) return profile.optString("email", "");
        return "";
    }

    private static JSONObject jwtClaims(String token) throws Exception {
        String[] parts = token.split("\\.");
        if (parts.length < 2) throw new Exception("not a jwt");
        byte[] raw = Base64.decode(parts[1], Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        return new JSONObject(new String(raw, StandardCharsets.UTF_8));
    }
}
