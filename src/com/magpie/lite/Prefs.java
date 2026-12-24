package com.magpie.lite;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {
    private static final String NAME = "magpie_lite";

    public static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static int port(Context c) {
        return sp(c).getInt("port", 3499);
    }

    public static void setPort(Context c, int p) {
        sp(c).edit().putInt("port", p).apply();
    }

    public static boolean autoStart(Context c) {
        return sp(c).getBoolean("auto_start", false);
    }

    public static void setAutoStart(Context c, boolean v) {
        sp(c).edit().putBoolean("auto_start", v).apply();
    }

    public static boolean autoRestart(Context c) {
        return sp(c).getBoolean("auto_restart", false);
    }

    public static void setAutoRestart(Context c, boolean v) {
        sp(c).edit().putBoolean("auto_restart", v).apply();
    }

    public static boolean hideBackground(Context c) {
        return sp(c).getBoolean("hide_background", false);
    }

    public static void setHideBackground(Context c, boolean v) {
        sp(c).edit().putBoolean("hide_background", v).apply();
    }

    public static boolean glassEnabled(Context c) {
        return sp(c).getBoolean("glass_enabled", true);
    }

    public static void setGlassEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean("glass_enabled", v).apply();
    }

    public static int glassBlur(Context c) {
        return sp(c).getInt("glass_blur", 22);
    }

    public static void setGlassBlur(Context c, int v) {
        sp(c).edit().putInt("glass_blur", v).apply();
    }

    public static int glassOpacity(Context c) {
        android.content.SharedPreferences p = sp(c);
        if (!p.getBoolean("glass_opacity_inverted", false)) {
            // 旧版滑块实际是“白色蒙版浓度”：0 最透明、100 最白。
            // 迁移为真正的“透明度”：0 最白、100 最透明，保持原来的观感。
            int old = p.getInt("glass_opacity", 55);
            int migrated = Math.max(0, Math.min(100, 100 - old));
            p.edit().putInt("glass_opacity", migrated)
                    .putBoolean("glass_opacity_inverted", true).apply();
            return migrated;
        }
        return p.getInt("glass_opacity", 45);
    }

    public static int glassRefraction(Context c) {
        return sp(c).getInt("glass_refraction", 30);
    }

    public static void setGlassRefraction(Context c, int v) {
        sp(c).edit().putInt("glass_refraction", Math.max(0, Math.min(100, v))).apply();
    }

    public static void setGlassOpacity(Context c, int v) {
        sp(c).edit().putInt("glass_opacity", Math.max(0, Math.min(100, v)))
                .putBoolean("glass_opacity_inverted", true).apply();
    }

    public static final String DEFAULT_OFFICIAL_DOWNLOAD_URL =
            "https://github.com/LvShu2009/MagpieLite/releases/latest/download/MagpieLite.apk";

    /** 完整版 APK 的默认网盘入口（小飞机网盘分享页；不是 HTTP 文件直链）。 */
    public static final String DEFAULT_OFFICIAL_APK_NETDISK_URL =
            "https://share.feijipan.com/s/hWhmElFp";

    /** 完整版 APK 的 GitHub 下载地址。 */
    public static String fullApkGithubUrl(Context c) {
        return DEFAULT_OFFICIAL_DOWNLOAD_URL;
    }

    /** 官方完整版二进制下载源：github（默认）或 netdisk。 */
    public static String officialBinarySource(Context c) {
        String s = sp(c).getString("official_binary_source", "github");
        return "netdisk".equals(s) ? "netdisk" : "github";
    }

    public static void setOfficialBinarySource(Context c, String source) {
        sp(c).edit().putString("official_binary_source", "netdisk".equals(source) ? "netdisk" : "github").apply();
    }

    /** 网盘里的官方 Magpie 二进制直链（source=netdisk 时使用）。 */
    public static String officialBinaryNetdiskUrl(Context c) {
        String s = sp(c).getString("official_binary_netdisk_url", "");
        return s == null ? "" : s.trim();
    }

    public static void setOfficialBinaryNetdiskUrl(Context c, String url) {
        sp(c).edit().putString("official_binary_netdisk_url", url == null ? "" : url.trim()).apply();
    }

    public static boolean officialUseDownloaded(Context c) {
        return sp(c).getBoolean("official_use_downloaded", false);
    }

    public static void setOfficialUseDownloaded(Context c, boolean use) {
        sp(c).edit().putBoolean("official_use_downloaded", use).apply();
    }

    public static String officialDownloadedVersion(Context c) {
        return sp(c).getString("official_downloaded_version", "");
    }

    public static void setOfficialDownloadedVersion(Context c, String version) {
        sp(c).edit().putString("official_downloaded_version", version == null ? "" : version).apply();
    }

    /** 完整版 APK 的网盘入口（默认小飞机分享页；留空则只显示 GitHub 下载）。 */
    public static String officialDownloadUrl(Context c) {
        String s = sp(c).getString("official_download_url", DEFAULT_OFFICIAL_APK_NETDISK_URL);
        return s == null ? "" : s.trim();
    }

    public static void setOfficialDownloadUrl(Context c, String url) {
        sp(c).edit().putString("official_download_url", url == null ? "" : url.trim()).apply();
    }

    public static String officialManagedWebKey(Context c) {
        return sp(c).getString("official_managed_web_key", "");
    }

    public static void setOfficialManagedWebKey(Context c, String key) {
        sp(c).edit().putString("official_managed_web_key", key == null ? "" : key).apply();
    }

    public static String officialWebKey(Context c) {
        return sp(c).getString("official_web_key", "");
    }

    public static void setOfficialWebKey(Context c, String key) {
        sp(c).edit().putString("official_web_key", key == null ? "" : key).apply();
    }

    public static String groupsJson(Context c) {
        String s = sp(c).getString("groups_json", null);
        if (s == null || s.trim().isEmpty()) {
            s = "[]";
            sp(c).edit().putString("groups_json", s).apply();
        }
        return s;
    }

    public static void setGroupsJson(Context c, String s) {
        sp(c).edit().putString("groups_json", s).apply();
    }

    public static boolean isUserStopped(Context c) {
        return sp(c).getBoolean("user_stopped", false);
    }

    public static void setUserStopped(Context c, boolean v) {
        sp(c).edit().putBoolean("user_stopped", v).apply();
    }

    public static String providersJson(Context c) {
        String s = sp(c).getString("providers_json", null);
        if (s == null || s.trim().isEmpty()) {
            s = Providers.defaultJson();
            sp(c).edit().putString("providers_json", s).apply();
        }
        return s;
    }

    public static void setProvidersJson(Context c, String s) {
        sp(c).edit().putString("providers_json", s).apply();
    }

    /** v1.13.0 新增预设（Google、Grok、订阅）只迁移一次，用户删掉后不会反复加回来。 */
    public static boolean presetsMigrated(Context c) {
        return sp(c).getBoolean("presets_migrated_v1_13", false);
    }

    public static void setPresetsMigrated(Context c, boolean v) {
        sp(c).edit().putBoolean("presets_migrated_v1_13", v).apply();
    }
}
