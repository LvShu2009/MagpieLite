package com.magpie.lite;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Providers {
    public static class Provider {
        public String id = "";
        public String name = "";
        public String baseUrl = "";
        public String apiKey = "";
        public List<String> models = new ArrayList<>();
        public boolean enabled = true;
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
        return list;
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

    public static List<Provider> load(Context c) {
        try {
            return fromJson(Prefs.providersJson(c));
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static void save(Context c, List<Provider> list) {
        Prefs.setProvidersJson(c, toJson(list));
    }

    public static String toJson(List<Provider> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Provider p : list) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("baseUrl", p.baseUrl);
                o.put("apiKey", p.apiKey);
                JSONArray ms = new JSONArray();
                for (String m : p.models) ms.put(m);
                o.put("models", ms);
                o.put("enabled", p.enabled);
                arr.put(o);
            }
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
            if (!p.id.isEmpty()) list.add(p);
        }
        return list;
    }
}
