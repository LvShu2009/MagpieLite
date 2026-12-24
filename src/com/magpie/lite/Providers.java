package com.magpie.lite;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Providers {
    public static class Provider {
        public String id = "";
        public String name = "";
        public String baseUrl = "";
        public String apiKey = "";
        public List<String> models = new ArrayList<>();
        public boolean enabled = true;
        /** "chat" = /chat/completions（默认），"responses" = /responses（Response API） */
        public String api = "chat";
        /** 自定义请求头（对所有上游请求生效） */
        public Map<String, String> headers = new LinkedHashMap<>();
        /** "apiKey"（默认）| "chatgpt" | "grok" */
        public String authType = "apiKey";
        public String accessToken = "";
        public String refreshToken = "";
        public long tokenExpiresAt = 0;
        public String accountId = "";
        public String email = "";
        public String plan = "";
    }

    public static List<Provider> presets() {
        List<Provider> list = new ArrayList<>();
        addPreset(list, "deepseek", "DeepSeek 官方", "https://api.deepseek.com/v1",
                new String[]{"deepseek-chat", "deepseek-reasoner"});
        addPreset(list, "antdigital", "蚂蚁数科（Ant Digital / 支付宝系）", "https://maas-api.antdigital.com/v1",
                new String[]{"deepseek-v4.1-flash-1214", "deepseek-v4.1-flash-1017", "minimax-m4",
                        "ling-3.2-air", "ling-3.2-flash", "ling-3.1-flash", "glm-5.4", "qwen4-max",
                        "kimi-k3.1-pro", "lingsante-3.1-air-vl", "lingsante-medguard-4b", "lingsante-3.1-flash"});
        addPreset(list, "openai", "OpenAI 官方", "https://api.openai.com/v1",
                new String[]{"gpt-4o", "gpt-4o-mini", "gpt-4.1", "gpt-4.1-mini", "gpt-4.1-nano",
                        "o3", "o3-mini", "o4-mini"});
        addPreset(list, "claude", "Claude 官方（Anthropic）", "https://api.anthropic.com/v1",
                new String[]{"claude-sonnet-4-5", "claude-opus-4-1", "claude-haiku-4-5",
                        "claude-sonnet-4-20250514", "claude-opus-4-20250514", "claude-3-7-sonnet-20250219",
                        "claude-3-5-sonnet-20241022", "claude-3-5-haiku-20241022"});
        addPreset(list, "siliconflow", "硅基流动", "https://api.siliconflow.cn/v1",
                new String[]{"deepseek-ai/DeepSeek-V3", "deepseek-ai/DeepSeek-R1",
                        "Qwen/Qwen2.5-72B-Instruct", "Qwen/Qwen2.5-32B-Instruct",
                        "Qwen/Qwen2.5-Coder-32B-Instruct", "meta-llama/Llama-3.3-70B-Instruct"});
        addPreset(list, "google", "Google Gemini（OpenAI 兼容）", "https://generativelanguage.googleapis.com/v1beta/openai/",
                new String[]{"gemini-3.1-pro", "gemini-2.5-pro", "gemini-2.5-flash"});
        addPreset(list, "grok", "Grok（xAI API Key）", "https://api.x.ai/v1",
                new String[]{"grok-4", "grok-3", "grok-3-mini"});
        addSubscriptionPreset(list, "chatgpt", "ChatGPT 订阅（Codex 后端）", "chatgpt",
                Subscriptions.CHATGPT_BASE);
        addSubscriptionPreset(list, "grok-sub", "Grok 订阅（SuperGrok）", "grok",
                Subscriptions.GROK_BASE);
        return list;
    }

    private static void addSubscriptionPreset(List<Provider> list, String id, String name,
                                              String authType, String baseUrl) {
        Provider p = new Provider();
        p.id = id;
        p.name = name;
        p.baseUrl = baseUrl;
        p.apiKey = "";
        p.enabled = false;
        p.authType = authType;
        p.api = "responses";
        list.add(p);
    }

    private static void addPreset(List<Provider> list, String id, String name, String baseUrl, String[] models) {
        Provider p = new Provider();
        p.id = id;
        p.name = name;
        p.baseUrl = baseUrl;
        p.apiKey = "";
        p.enabled = false;
        for (String m : models) p.models.add(m);
        list.add(p);
    }

    public static List<Provider> defaults() {
        // 全新安装：内置官方预设，但不带任何个人 API Key；用户填自己的 Key 即可。
        return presets();
    }

    public static String defaultJson() {
        return toJson(defaults());
    }

    private static volatile boolean migrationChecked = false;

    public static List<Provider> load(Context c) {
        try {
            List<Provider> list = fromJson(Prefs.providersJson(c));
            if (!migrationChecked) {
                migrationChecked = true;
                if (!Prefs.presetsMigrated(c)) {
                    boolean changed = false;
                    for (Provider d : defaults()) {
                        boolean exists = false;
                        for (Provider p : list) {
                            if (d.id.equals(p.id)) { exists = true; break; }
                        }
                        if (!exists) { list.add(d); changed = true; }
                    }
                    Prefs.setPresetsMigrated(c, true);
                    if (changed) save(c, list);
                }
            }
            return list;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static void save(Context c, List<Provider> list) {
        Prefs.setProvidersJson(c, toJson(list));
    }

    public static JSONObject toJsonObject(Provider p) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", p.id);
        o.put("name", p.name);
        o.put("baseUrl", p.baseUrl);
        o.put("apiKey", p.apiKey);
        JSONArray ms = new JSONArray();
        for (String m : p.models) ms.put(m);
        o.put("models", ms);
        o.put("enabled", p.enabled);
        if (p.api != null && !p.api.isEmpty() && !"chat".equals(p.api)) o.put("api", p.api);
        if (p.authType != null && !p.authType.isEmpty() && !"apiKey".equals(p.authType)) o.put("authType", p.authType);
        if (p.headers != null && !p.headers.isEmpty()) {
            JSONObject hs = new JSONObject();
            for (Map.Entry<String, String> e : p.headers.entrySet()) {
                if (e.getKey() != null && !e.getKey().trim().isEmpty()) hs.put(e.getKey().trim(), e.getValue() == null ? "" : e.getValue());
            }
            o.put("headers", hs);
        }
        if (p.accessToken != null && !p.accessToken.isEmpty()) o.put("accessToken", p.accessToken);
        if (p.refreshToken != null && !p.refreshToken.isEmpty()) o.put("refreshToken", p.refreshToken);
        if (p.tokenExpiresAt > 0) o.put("tokenExpiresAt", p.tokenExpiresAt);
        if (p.accountId != null && !p.accountId.isEmpty()) o.put("accountId", p.accountId);
        if (p.email != null && !p.email.isEmpty()) o.put("email", p.email);
        if (p.plan != null && !p.plan.isEmpty()) o.put("plan", p.plan);
        return o;
    }

    public static String toJson(List<Provider> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Provider p : list) arr.put(toJsonObject(p));
            return arr.toString(2);
        } catch (JSONException e) {
            return "[]";
        }
    }

    public static List<Provider> fromJson(String s) throws JSONException {
        List<Provider> list = new ArrayList<>();
        if (s == null) return list;
        s = s.trim();
        if (s.isEmpty()) return list;
        JSONArray arr;
        if (s.startsWith("[")) {
            arr = new JSONArray(s);
        } else {
            JSONObject root = new JSONObject(s);
            arr = root.optJSONArray("providers");
            if (arr == null) return list;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Provider p = new Provider();
            p.id = o.optString("id", "");
            p.name = o.optString("name", p.id);
            p.baseUrl = o.optString("baseUrl", o.optString("url", o.optString("chat", "")));
            p.apiKey = o.optString("apiKey", o.optString("key", ""));
            JSONArray ms = o.optJSONArray("models");
            if (ms != null) {
                for (int j = 0; j < ms.length(); j++) {
                    String m = ms.optString(j, "").trim();
                    if (!m.isEmpty()) p.models.add(m);
                }
            } else {
                String mstr = o.optString("models", "");
                for (String m : mstr.split(",")) {
                    m = m.trim();
                    if (!m.isEmpty()) p.models.add(m);
                }
            }
            p.enabled = o.optBoolean("enabled", true);
            p.api = o.optString("api", "chat");
            p.authType = o.optString("authType", "apiKey");
            JSONObject hs = o.optJSONObject("headers");
            if (hs != null) {
                java.util.Iterator<String> it = hs.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    if (k != null && !k.trim().isEmpty()) p.headers.put(k.trim(), hs.optString(k, ""));
                }
            }
            p.accessToken = o.optString("accessToken", "");
            p.refreshToken = o.optString("refreshToken", "");
            p.tokenExpiresAt = o.optLong("tokenExpiresAt", 0);
            p.accountId = o.optString("accountId", "");
            p.email = o.optString("email", "");
            p.plan = o.optString("plan", "");
            if (!p.id.isEmpty()) list.add(p);
        }
        return list;
    }
}
