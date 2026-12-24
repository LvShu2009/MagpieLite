package com.magpie.lite;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 官方完整版 Magpie：下载到 App 私有目录，写入当前供应商配置，并通过 Root 启动官方二进制。
 * 官方二进制是 Android arm64 原生程序，直接运行在 /data/local/tmp/magpie-official。
 */
public class OfficialMagpie {
    public static final int WEB_PORT = 3431;
    public static final int GATEWAY_PORT = 3599;

    private static final String VERSION = "0.1.7433";
    private static final String ASSET_URL =
            "https://github.com/yetone/magpie-releases/releases/download/v" + VERSION + "/magpie-cli-android-arm64";
    private static final String BIN_NAME = "magpie-cli-android-arm64";
    private static final String EXPECTED_SHA =
            "6fb2c67352294d8694270201f4db5c8f4151149085741668d95edbd19be9af82";
    private static final String LATEST_API = "https://api.github.com/repos/yetone/magpie-releases/releases/latest";
    private static final String LATEST_API_MIRROR = "https://gh-proxy.com/" + LATEST_API;
    private static final String[] MIRRORS = {
            "https://gh-proxy.com/", "https://ghproxy.net/", ""
    };
    private static volatile String activeBase = "";
    private static volatile String activeUrl = ASSET_URL;
    private static volatile String latestVersion = VERSION;
    private static volatile String latestUrl = ASSET_URL;
    private static volatile String latestSha = EXPECTED_SHA;
    private static volatile long latestSize = 0;
    private static volatile Process directProcess = null;
    private static final String REMOTE_DIR = "/data/local/tmp/magpie-official";
    private static final int CHUNK = 2 * 1024 * 1024;
    private static final int THREADS = 12;
    private static final long MIN_BINARY_SIZE = 50L * 1024L * 1024L;

    private static final Object LOCK = new Object();
    private static volatile boolean downloading = false;
    private static volatile long downloaded = 0;
    private static volatile long total = 0;
    private static volatile String error = "";
    private static volatile boolean installed = false;
    private static volatile boolean running = false;
    private static volatile String version = "";

    private static File baseDir(Context c) {
        File d = new File(c.getFilesDir(), "official");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File partsDir(Context c) {
        File d = new File(baseDir(c), "parts");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File binaryFile(Context c) {
        return new File(baseDir(c), BIN_NAME);
    }

    public static File configFile(Context c) {
        return new File(baseDir(c), "providers.json");
    }

    private static File bundledFile(Context c) {
        try {
            String dir = c.getApplicationInfo().nativeLibraryDir;
            if (dir != null) {
                File f = new File(dir, "libmagpie.so");
                if (f.exists() && f.length() >= MIN_BINARY_SIZE) return f;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static File totalFile(Context c) {
        return new File(baseDir(c), "total.txt");
    }

    private static void saveTotal(Context c, long value) {
        try {
            FileOutputStream out = new FileOutputStream(totalFile(c));
            out.write(String.valueOf(value).getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Exception ignored) {
        }
    }

    private static long readTotal(Context c) {
        try {
            File f = totalFile(c);
            if (!f.exists()) return 0;
            byte[] data = readAll(new FileInputStream(f));
            return Long.parseLong(new String(data, StandardCharsets.UTF_8).trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static String readSmallText(File f) {
        try {
            if (!f.exists()) return "";
            byte[] data = readAll(new FileInputStream(f));
            return new String(data, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static void writeText(File f, String text) throws IOException {
        FileOutputStream out = new FileOutputStream(f, false);
        out.write(text.getBytes(StandardCharsets.UTF_8));
        out.close();
    }

    private static byte[] readAll(InputStream is) throws IOException {
        if (is == null) return new byte[0];
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) b.write(buf, 0, n);
        try { is.close(); } catch (Exception ignored) {}
        return b.toByteArray();
    }

    private static long sumParts(Context c) {
        try {
            File[] files = partsDir(c).listFiles();
            if (files == null) return 0;
            long sum = 0;
            for (File f : files) {
                if (f.getName().endsWith(".part")) sum += f.length();
            }
            return sum;
        } catch (Exception e) {
            return 0;
        }
    }

    public static void refresh(Context c) {
        try {
            File bin = binaryFile(c);
            File bundled = bundledFile(c);
            boolean nowInstalled = (bin.exists() && bin.length() >= MIN_BINARY_SIZE) || bundled != null;
            installed = nowInstalled;
            if (!downloading) {
                if (bin.exists() && bin.length() >= MIN_BINARY_SIZE) {
                    total = bin.length();
                    downloaded = total;
                } else if (bundled != null) {
                    total = 0;
                    downloaded = 0;
                } else {
                    long t = readTotal(c);
                    if (t <= 0) t = total;
                    total = t;
                    downloaded = sumParts(c);
                }
            }
            running = portOpen("127.0.0.1", WEB_PORT);
        } catch (Exception ignored) {
        }
    }

    public static void startDownload(final Context ctx) {
        synchronized (LOCK) {
            refresh(ctx);
            if (downloading) return;
            if (installed) return;
            downloading = true;
            error = "";
            downloaded = sumParts(ctx);
            total = readTotal(ctx);
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        download(ctx);
                        refresh(ctx);
                    } catch (Exception e) {
                        String msg = e.getMessage();
                        if (msg == null) msg = "下载失败";
                        error = msg;
                        Logs.error(ctx, "official download failed: " + msg);
                    } finally {
                        downloading = false;
                        refresh(ctx);
                    }
                }
            }).start();
        }
    }

    private static long resolveTotal(String urlStr) throws Exception {
        // 先试 HEAD（避免 Range/GET 被 OkHttp 中途断开）
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(30000);
            conn.setRequestMethod("HEAD");
            conn.setRequestProperty("User-Agent", "MagpieLite/1.0");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("Accept-Encoding", "identity");
            conn.setRequestProperty("Connection", "close");
            int code = conn.getResponseCode();
            long len = conn.getContentLengthLong();
            if (code >= 200 && code < 400 && len > 0) return len;
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        // 回退：GET Range 0-0
        conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(30000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Range", "bytes=0-0");
            conn.setRequestProperty("User-Agent", "MagpieLite/1.0");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("Accept-Encoding", "identity");
            conn.setRequestProperty("Connection", "close");
            int code = conn.getResponseCode();
            if (code == 206) {
                String cr = conn.getHeaderField("Content-Range");
                if (cr != null) {
                    int slash = cr.lastIndexOf('/');
                    if (slash >= 0) {
                        try { return Long.parseLong(cr.substring(slash + 1).trim()); } catch (Exception ignored) {}
                    }
                }
            }
            long len = conn.getContentLengthLong();
            if (len > 0) return len;
            throw new IOException("无法获取官方文件大小");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String httpGetText(String urlStr, int timeoutMs) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", "MagpieLite/1.0");
        conn.setRequestProperty("Accept", "application/json");
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        byte[] data = readAll(is);
        conn.disconnect();
        String text = new String(data, StandardCharsets.UTF_8);
        if (code >= 400) throw new IOException("HTTP " + code + ": " + text);
        return text;
    }

    private static boolean resolveLatest(Context c) {
        String[] apis = {LATEST_API_MIRROR, LATEST_API};
        for (String u : apis) {
            try {
                String text = httpGetText(u, 30000);
                JSONObject root = new JSONObject(text);
                String tag = root.optString("tag_name", "");
                if (tag.startsWith("v")) tag = tag.substring(1);
                JSONArray assets = root.optJSONArray("assets");
                if (assets == null) continue;
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null || !BIN_NAME.equals(a.optString("name"))) continue;
                    String url = a.optString("browser_download_url", "");
                    String digest = a.optString("digest", "");
                    String sha = digest.startsWith("sha256:") ? digest.substring(7) : "";
                    long size = a.optLong("size", 0);
                    if (!tag.isEmpty() && !url.isEmpty() && !sha.isEmpty() && size > MIN_BINARY_SIZE) {
                        latestVersion = tag;
                        latestUrl = url;
                        latestSha = sha;
                        latestSize = size;
                        Logs.info(c, "official latest resolved: v" + tag + " size=" + size);
                        return true;
                    }
                }
            } catch (Exception e) {
                Logs.info(c, "official latest resolve failed: " + e.getMessage());
            }
        }
        return false;
    }

    private static void download(final Context ctx) throws Exception {
        Logs.info(ctx, "official download resolving size");
        boolean haveMeta = resolveLatest(ctx);
        String netdisk = Prefs.officialBinaryNetdiskUrl(ctx);
        boolean useNetdisk = "netdisk".equals(Prefs.officialBinarySource(ctx)) && netdisk != null && !netdisk.trim().isEmpty();
        String url;
        long size = 0;
        Exception lastErr = null;
        String chosen = null;
        if (useNetdisk) {
            // 用户自己的网盘直链：先按直链拿文件大小，不再走 GitHub 镜像
            url = netdisk.trim();
            try {
                size = resolveTotal(url);
            } catch (Exception e) {
                throw new IOException("连接网盘直链失败: " + e.getMessage());
            }
            chosen = "";
            if (!haveMeta) latestSha = "";
            activeBase = "";
            activeUrl = url;
            Logs.info(ctx, "official download via netdisk total=" + size + " version=" + latestVersion);
        } else {
            url = latestUrl;
            for (String base : MIRRORS) {
                try {
                    long t = resolveTotal(base + url);
                    if (t >= MIN_BINARY_SIZE) {
                        chosen = base;
                        size = t;
                        break;
                    }
                } catch (Exception e) {
                    lastErr = e;
                }
            }
            if (chosen == null) {
                String msg = lastErr == null ? "未知错误" : lastErr.getMessage();
                throw new IOException("连接官方下载源失败（已尝试镜像）: " + msg);
            }
            activeBase = chosen;
            activeUrl = url;
            Logs.info(ctx, "official download total=" + size + " version=" + latestVersion + " source=" + (chosen.isEmpty() ? "github" : chosen));
        }
        if (size < MIN_BINARY_SIZE) throw new IOException("官方文件大小异常: " + size);
        total = size;
        saveTotal(ctx, size);
        File parts = partsDir(ctx);
        if (!parts.exists()) parts.mkdirs();
        File vf = new File(parts, "version.txt");
        String oldVersion = readSmallText(vf).trim();
        if (!latestVersion.equals(oldVersion)) {
            File[] oldFiles = parts.listFiles();
            if (oldFiles != null) {
                for (File f : oldFiles) f.delete();
            }
        }
        writeText(vf, latestVersion);
        // 清理旧临时文件
        File[] oldTmp = parts.listFiles();
        if (oldTmp != null) {
            for (File f : oldTmp) {
                if (f.getName().endsWith(".tmp")) f.delete();
            }
        }
        downloaded = sumParts(ctx);
        List<long[]> chunks = new ArrayList<>();
        for (long start = 0; start < size; start += CHUNK) {
            long end = Math.min(start + CHUNK - 1, size - 1);
            chunks.add(new long[]{start, end});
        }
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (final long[] chunk : chunks) {
                final long start = chunk[0];
                final long end = chunk[1];
                final long expect = end - start + 1;
                final File part = new File(parts, String.format("%012d.part", start));
                if (part.exists() && part.length() == expect) {
                    continue;
                }
                futures.add(pool.submit(new Runnable() {
                    @Override public void run() {
                        try {
                            downloadChunk(ctx, start, end, part);
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    }
                }));
            }
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }
        // 合并并校验 SHA-256
        String expected = latestSha;
        File out = new File(parts, "full.tmp");
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        FileOutputStream fos = new FileOutputStream(out);
        for (long[] chunk : chunks) {
            long start = chunk[0];
            long end = chunk[1];
            File part = new File(parts, String.format("%012d.part", start));
            if (!part.exists() || part.length() != (end - start + 1)) {
                fos.close();
                throw new IOException("下载分块缺失，请重试");
            }
            FileInputStream in = new FileInputStream(part);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) {
                fos.write(buf, 0, n);
                md.update(buf, 0, n);
            }
            in.close();
        }
        fos.close();
        String actual = bytesToHex(md.digest());
        if (expected != null && !expected.isEmpty() && !expected.equalsIgnoreCase(actual)) {
            out.delete();
            throw new IOException("官方文件校验失败，可能官方刚更新了版本，请重试下载");
        }
        File bin = binaryFile(ctx);
        if (bin.exists()) bin.delete();
        if (!out.renameTo(bin)) {
            // 某些文件系统 rename 失败，复制后删除
            FileInputStream in = new FileInputStream(out);
            FileOutputStream fout = new FileOutputStream(bin);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) fout.write(buf, 0, n);
            in.close(); fout.close();
            out.delete();
        }
        // 清理分块，释放空间
        File[] leftovers = parts.listFiles();
        if (leftovers != null) {
            for (File f : leftovers) f.delete();
        }
        downloaded = size;
        Prefs.setOfficialDownloadedVersion(ctx, latestVersion);
        logInstall(ctx, size, actual);
    }

    private static void downloadChunk(Context ctx, long start, long end, File part) throws Exception {
        long expect = end - start + 1;
        Exception last = null;
        for (int attempt = 0; attempt < 25; attempt++) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(activeBase + activeUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(30000);
                conn.setReadTimeout(120000);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Range", "bytes=" + start + "-" + end);
                conn.setRequestProperty("User-Agent", "MagpieLite/1.0");
                conn.setRequestProperty("Accept", "*/*");
                conn.setRequestProperty("Accept-Encoding", "identity");
                conn.setRequestProperty("Connection", "close");
                int code = conn.getResponseCode();
                if (code != 206 && code != 200) {
                    throw new IOException("HTTP " + code);
                }
                InputStream is = conn.getInputStream();
                File tmp = new File(part.getParentFile(), part.getName() + ".tmp");
                FileOutputStream out = new FileOutputStream(tmp, false);
                byte[] buf = new byte[16384];
                long got = 0;
                int n;
                while ((n = is.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    got += n;
                }
                out.close();
                try { is.close(); } catch (Exception ignored) {}
                if (got != expect) throw new IOException("分块大小不对: " + got + "/" + expect);
                if (part.exists()) part.delete();
                if (!tmp.renameTo(part)) {
                    FileInputStream in = new FileInputStream(tmp);
                    FileOutputStream fout = new FileOutputStream(part);
                    while ((n = in.read(buf)) != -1) fout.write(buf, 0, n);
                    in.close(); fout.close();
                    tmp.delete();
                }
                synchronized (OfficialMagpie.class) {
                    downloaded = Math.min(total, downloaded + expect);
                }
                return;
            } catch (Exception e) {
                last = e;
                try { Thread.sleep(1500L + attempt * 1500L); } catch (InterruptedException ie) {
                    throw new IOException("下载被中断");
                }
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        throw new IOException("分块下载失败: " + (last == null ? "未知错误" : last.getMessage()));
    }

    private static String bytesToHex(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (byte b : data) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }

    private static void logInstall(Context c, long size, String sha) {
        String path = baseDir(c).getAbsolutePath();
        // 只写安装日志，不写 key
        try {
            Logs.info(c, "official magpie downloaded: size=" + size + " sha256=" + sha + " dir=" + path);
        } catch (Exception ignored) {}
    }

    /** 生成官方 Magnie 格式的 providers.json（只包含启用的供应商）。 */
    public static JSONObject buildProvidersConfig(Context c) throws Exception {
        JSONObject root = new JSONObject();
        JSONArray ps = new JSONArray();
        JSONArray order = new JSONArray();
        for (Providers.Provider p : Providers.load(c)) {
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
        return root;
    }

    public static void writeConfig(Context c) throws Exception {
        JSONObject root = buildProvidersConfig(c);
        writeText(configFile(c), root.toString(2));
    }

    private static String execRoot(String script, long timeoutSeconds) throws Exception {
        // 不同 Root 方案的 su 位置不一样；应用进程的 PATH 里不一定有 su，
        // 之前只试 "su" 会报 Cannot run program "su"，导致下载/启动完整版失败。
        String[] candidates = {"su", "/system/bin/su", "/system/xbin/su", "/data/adb/ksu/bin/su"};
        Exception last = null;
        for (String su : candidates) {
            Process p = null;
            try {
                ProcessBuilder pb = new ProcessBuilder(su, "-c", script);
                pb.redirectErrorStream(true);
                p = pb.start();
                String out = new String(readAll(p.getInputStream()), StandardCharsets.UTF_8);
                boolean finished = p.waitFor(timeoutSeconds, TimeUnit.SECONDS);
                if (!finished) {
                    p.destroy();
                    throw new IOException("Root 命令超时");
                }
                int code = p.exitValue();
                if (code != 0) {
                    throw new IOException("Root 命令失败(" + code + "): " + out.trim());
                }
                return out;
            } catch (IOException e) {
                last = e;
                if (p != null) {
                    try { p.destroy(); } catch (Exception ignored) {}
                }
                // 只有“找不到 su”才继续试下一个路径；已经跑起来但拒绝授权则直接报错。
                String msg = e.getMessage() == null ? "" : e.getMessage();
                if (!(msg.contains("Cannot run program") || msg.contains("No such file") || msg.contains("error=2"))) {
                    throw e;
                }
            }
        }
        throw last != null ? last : new IOException("找不到 su");
    }

    private static String managedWebKey(Context c) {
        String key = Prefs.officialManagedWebKey(c);
        if (key == null || key.isEmpty()) {
            key = "magpie" + Long.toHexString(System.currentTimeMillis()) + Long.toHexString(Double.doubleToLongBits(Math.random()));
            key = key.replaceAll("[^A-Za-z0-9]", "");
            if (key.length() < 20) key = "magpie" + key + "1234567890";
            Prefs.setOfficialManagedWebKey(c, key);
        }
        return key;
    }

    public static String webUrl(Context c) {
        String key = Prefs.officialManagedWebKey(c);
        String url = "http://127.0.0.1:" + WEB_PORT + "/";
        if (key != null && !key.isEmpty()) {
            try { url += "?k=" + URLEncoder.encode(key, "UTF-8"); } catch (Exception ignored) {}
        }
        return url;
    }

    public static boolean isPortOpen(int port) {
        return portOpen("127.0.0.1", port);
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

    private static void copyFile(File from, File to) throws IOException {
        FileInputStream in = new FileInputStream(from);
        FileOutputStream out = new FileOutputStream(to, false);
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        in.close(); out.close();
    }

    /** 尝试不 Root，直接从应用私有目录执行；Android 10+ 通常会因 W^X 拒绝。 */
    private static String tryStartDirect(Context c, String key) {
        try {
            File home = new File(baseDir(c), "home");
            File cfgDir = new File(home, ".config/magpie");
            if (!cfgDir.exists()) cfgDir.mkdirs();
            copyFile(configFile(c), new File(cfgDir, "providers.json"));
            String firstErr = startAndWait(c,
                    new String[]{binaryFile(c).getAbsolutePath(), "serve", "--web=127.0.0.1:" + WEB_PORT},
                    new File(baseDir(c), "direct.log"), home, key);
            if (firstErr == null) return null;
            String linkErr = startAndWait(c,
                    new String[]{"/system/bin/linker64", binaryFile(c).getAbsolutePath(), "serve", "--web=127.0.0.1:" + WEB_PORT},
                    new File(baseDir(c), "linker.log"), home, key);
            if (linkErr == null) return null;
            String libDir = c.getApplicationInfo().nativeLibraryDir;
            String nativeErr = "no native lib dir";
            if (libDir != null) {
                File nativeBin = new File(libDir, "libmagpie.so");
                if (nativeBin.exists()) {
                    nativeErr = startAndWait(c,
                            new String[]{nativeBin.getAbsolutePath(), "serve", "--web=127.0.0.1:" + WEB_PORT},
                            new File(baseDir(c), "native.log"), home, key);
                    if (nativeErr == null) return null;
                }
            }
            return "direct: " + firstErr + "; linker: " + linkErr + "; native: " + nativeErr;
        } catch (Exception e) {
            return "direct: " + e.getMessage();
        }
    }

    private static String startAndWait(Context c, String[] cmd, File log, File home, String key) {
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.environment().put("HOME", home.getAbsolutePath());
            pb.environment().put("MAGPIE_ADDR", "127.0.0.1:" + GATEWAY_PORT);
            pb.environment().put("MAGPIE_WEB_KEY", key);
            pb.redirectErrorStream(true);
            pb.redirectOutput(log);
            p = pb.start();
            for (int i = 0; i < 20; i++) {
                Thread.sleep(300);
                if (portOpen("127.0.0.1", WEB_PORT) && portOpen("127.0.0.1", GATEWAY_PORT)) {
                    directProcess = p;
                    return null;
                }
                if (!p.isAlive()) break;
            }
            String tail = readSmallText(log);
            try { p.destroy(); } catch (Exception ignored) {}
            return tail.isEmpty() ? "未启动" : tail.trim();
        } catch (Exception e) {
            if (p != null) try { p.destroy(); } catch (Exception ignored) {}
            return e.getMessage();
        }
    }

    private static String startWithRoot(Context c, String key) {
        try {
            File bin = binaryFile(c);
            File cfg = configFile(c);
            String script = "mkdir -p " + REMOTE_DIR + "/home/.config/magpie; " +
                    "if [ -f " + REMOTE_DIR + "/magpie.pid ]; then kill $(cat " + REMOTE_DIR + "/magpie.pid) 2>/dev/null || true; fi; " +
                    "pkill -f '" + REMOTE_DIR + "/magpie' 2>/dev/null || true; " +
                    "pkill -f 'com.magpie.lite.*libmagpie.so' 2>/dev/null || true; " +
                    "cp '" + bin.getAbsolutePath() + "' " + REMOTE_DIR + "/magpie; " +
                    "chmod 755 " + REMOTE_DIR + "/magpie; " +
                    "cp '" + cfg.getAbsolutePath() + "' " + REMOTE_DIR + "/home/.config/magpie/providers.json; " +
                    "cd " + REMOTE_DIR + "; rm -f magpie.log; " +
                    "HOME=" + REMOTE_DIR + "/home MAGPIE_ADDR=127.0.0.1:" + GATEWAY_PORT +
                    " MAGPIE_WEB_KEY='" + key + "' nohup ./magpie serve --web=127.0.0.1:" + WEB_PORT +
                    " > magpie.log 2>&1 & echo $! > magpie.pid";
            execRoot(script, 30);
            for (int i = 0; i < 20; i++) {
                Thread.sleep(300);
                if (portOpen("127.0.0.1", WEB_PORT) && portOpen("127.0.0.1", GATEWAY_PORT)) return null;
            }
            String tail = "";
            try { tail = execRoot("tail -20 " + REMOTE_DIR + "/magpie.log", 5); } catch (Exception ignored) {}
            return "启动失败" + (tail.isEmpty() ? "" : ": " + tail);
        } catch (Exception e) {
            return e.getMessage() == null ? "Root 启动失败" : e.getMessage();
        }
    }

    private static String findRish() {
        String[] candidates = {"/data/local/tmp/rish", "/system/bin/rish", "/data/adb/shizuku/rish", "/data/adb/rish"};
        for (String s : candidates) {
            if (new File(s).exists()) return s;
        }
        return null;
    }

    private static String execRish(String rish, String script, long timeoutSeconds) throws Exception {
        ProcessBuilder pb = new ProcessBuilder("sh", rish, "-c", script);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        String out = new String(readAll(p.getInputStream()), StandardCharsets.UTF_8);
        if (!p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            p.destroy();
            throw new IOException("Shizuku 命令超时");
        }
        if (p.exitValue() != 0) {
            throw new IOException("Shizuku 命令失败(" + p.exitValue() + "): " + out.trim());
        }
        return out;
    }

    private static String startWithRish(Context c, String key, String rish) {
        try {
            File ext = c.getExternalFilesDir("official");
            if (ext == null) return "没有外部文件目录";
            if (!ext.exists()) ext.mkdirs();
            File extBin = new File(ext, "magpie");
            File extCfg = new File(ext, "providers.json");
            copyFile(binaryFile(c), extBin);
            copyFile(configFile(c), extCfg);
            execRish(rish, "mkdir -p " + REMOTE_DIR + "/home/.config/magpie", 20);
            execRish(rish, "if [ -f " + REMOTE_DIR + "/magpie.pid ]; then kill $(cat " + REMOTE_DIR + "/magpie.pid) 2>/dev/null || true; fi; pkill -f '" + REMOTE_DIR + "/magpie' 2>/dev/null || true; pkill -f 'com.magpie.lite.*libmagpie.so' 2>/dev/null || true", 10);
            execRish(rish, "cp '" + extBin.getAbsolutePath() + "' " + REMOTE_DIR + "/magpie && chmod 755 " + REMOTE_DIR + "/magpie", 120);
            execRish(rish, "cp '" + extCfg.getAbsolutePath() + "' " + REMOTE_DIR + "/home/.config/magpie/providers.json", 20);
            String script = "cd " + REMOTE_DIR + "; rm -f magpie.log; HOME=" + REMOTE_DIR + "/home MAGPIE_ADDR=127.0.0.1:" + GATEWAY_PORT +
                    " MAGPIE_WEB_KEY='" + key + "' nohup ./magpie serve --web=127.0.0.1:" + WEB_PORT +
                    " > magpie.log 2>&1 & echo $! > magpie.pid";
            execRish(rish, script, 30);
            for (int i = 0; i < 20; i++) {
                Thread.sleep(300);
                if (portOpen("127.0.0.1", WEB_PORT) && portOpen("127.0.0.1", GATEWAY_PORT)) return null;
            }
            String tail = "";
            try { tail = execRish(rish, "tail -20 " + REMOTE_DIR + "/magpie.log", 5); } catch (Exception ignored) {}
            return "Shizuku 启动失败" + (tail.isEmpty() ? "" : ": " + tail);
        } catch (Exception e) {
            return e.getMessage() == null ? "Shizuku 启动失败" : e.getMessage();
        }
    }

    /** 用 Root 或 Shizuku(rish) 启动已下载到私有目录的更新版二进制。 */
    private static String startPrivileged(Context c) {
        try {
            File bin = binaryFile(c);
            if (!bin.exists() || bin.length() < MIN_BINARY_SIZE) return "还没有下载更新包";
            writeConfig(c);
            String key = managedWebKey(c);
            if (directProcess != null) {
                try { directProcess.destroy(); } catch (Exception ignored) {}
                directProcess = null;
            }
            try { Thread.sleep(300); } catch (Exception ignored) {}
            String rootErr = "没有 Root";
            try {
                String idOut = execRoot("id", 10);
                if (idOut.contains("uid=0")) {
                    rootErr = startWithRoot(c, key);
                    if (rootErr == null) {
                        Prefs.setOfficialUseDownloaded(c, true);
                        running = true;
                        Logs.info(c, "official updated/started with root: v" + latestVersion);
                        return null;
                    }
                }
            } catch (Exception e) {
                rootErr = e.getMessage();
            }
            String rish = findRish();
            if (rish != null) {
                String shErr = startWithRish(c, key, rish);
                if (shErr == null) {
                    Prefs.setOfficialUseDownloaded(c, true);
                    running = true;
                    Logs.info(c, "official updated/started with shizuku: v" + latestVersion);
                    return null;
                }
                return "Root: " + rootErr + "; Shizuku: " + shErr;
            }
            return "需要 Root 或 Shizuku（未找到 rish）；Root: " + rootErr;
        } catch (Exception e) {
            return e.getMessage() == null ? "启动更新版失败" : e.getMessage();
        }
    }

    private static String privilegeCheck(Context c) {
        try {
            String idOut = execRoot("id", 10);
            if (idOut.contains("uid=0")) return null;
        } catch (Exception ignored) {}
        if (findRish() != null) return null;
        return "需要 Root 或 Shizuku（未找到 rish）才能更新官方完整版";
    }

    /** 更新官方最新版：动态查最新 release → 下载到私有目录 → Root/Shizuku 启动。 */
    public static void startUpdate(final Context ctx) {
        synchronized (LOCK) {
            if (downloading) return;
            downloading = true;
            error = "";
            downloaded = 0;
            total = 0;
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        String privErr = privilegeCheck(ctx);
                        if (privErr != null) {
                            error = privErr;
                            return;
                        }
                        resolveLatest(ctx);
                        download(ctx);
                        String err = startPrivileged(ctx);
                        if (err != null) {
                            error = err;
                            Logs.error(ctx, "official update start failed: " + err);
                        } else {
                            Logs.info(ctx, "official updated to v" + latestVersion);
                        }
                    } catch (Exception e) {
                        error = e.getMessage() == null ? "更新失败" : e.getMessage();
                        Logs.error(ctx, "official update failed: " + error);
                    } finally {
                        downloading = false;
                        refresh(ctx);
                    }
                }
            }).start();
        }
    }

    /** 启动/重启官方完整版；成功返回 null，失败返回错误信息。 */
    public static String start(Context c) {
        synchronized (LOCK) {
            try {
                refresh(c);
                if (downloading) return "官方 Magpie 还在下载中，请稍候";
                if (!installed) return "还没有下载官方完整版，请先点“下载官方完整版”";
                if (portOpen("127.0.0.1", WEB_PORT) || portOpen("127.0.0.1", GATEWAY_PORT)) {
                    stop(c);
                    try { Thread.sleep(400); } catch (Exception ignored) {}
                    if (portOpen("127.0.0.1", WEB_PORT) || portOpen("127.0.0.1", GATEWAY_PORT)) {
                        return "已有官方 Magpie 在运行，但停止旧进程失败；请先手动停止后重试";
                    }
                }
                writeConfig(c);
                String key = managedWebKey(c);
                if (Prefs.officialUseDownloaded(c) && binaryFile(c).exists()) {
                    String privErr = startPrivileged(c);
                    if (privErr == null) {
                        running = true;
                        Logs.info(c, "official started from downloaded update: v" + latestVersion);
                        return null;
                    }
                    Logs.info(c, "downloaded update start unavailable: " + privErr);
                }
                String directErr = tryStartDirect(c, key);
                if (directErr == null) {
                    running = true;
                    Logs.info(c, "official magpie started directly: web=" + webUrl(c));
                    return null;
                }
                Logs.info(c, "official direct start unavailable: " + directErr);
                String idOut = execRoot("id", 10);
                if (!idOut.contains("uid=0")) {
                    return "需要 Root 权限才能启动官方 Magpie（Android 不允许直接从应用私有目录执行下载的二进制；" + directErr + "）";
                }
                File bin = binaryFile(c);
                File cfg = configFile(c);
                String script = "mkdir -p " + REMOTE_DIR + "/home/.config/magpie; " +
                        "if [ -f " + REMOTE_DIR + "/magpie.pid ]; then kill $(cat " + REMOTE_DIR + "/magpie.pid) 2>/dev/null || true; fi; " +
                        "cp '" + bin.getAbsolutePath() + "' " + REMOTE_DIR + "/magpie; " +
                        "chmod 755 " + REMOTE_DIR + "/magpie; " +
                        "cp '" + cfg.getAbsolutePath() + "' " + REMOTE_DIR + "/home/.config/magpie/providers.json; " +
                        "cd " + REMOTE_DIR + "; " +
                        "rm -f magpie.log; " +
                        "HOME=" + REMOTE_DIR + "/home MAGPIE_ADDR=127.0.0.1:" + GATEWAY_PORT +
                        " MAGPIE_WEB_KEY='" + key + "' nohup ./magpie serve --web=127.0.0.1:" + WEB_PORT +
                        " > magpie.log 2>&1 & echo $! > magpie.pid";
                execRoot(script, 30);
                for (int i = 0; i < 20; i++) {
                    Thread.sleep(300);
                    if (portOpen("127.0.0.1", WEB_PORT) && portOpen("127.0.0.1", GATEWAY_PORT)) {
                        running = true;
                        Logs.info(c, "official magpie started: web=" + webUrl(c) + " gateway=" + GATEWAY_PORT);
                        return null;
                    }
                }
                String tail = "";
                try { tail = execRoot("tail -20 " + REMOTE_DIR + "/magpie.log", 5); } catch (Exception ignored) {}
                return "官方 Magpie 启动失败" + (tail.isEmpty() ? "" : ": " + tail);
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "启动失败" : e.getMessage();
                Logs.error(c, "official magpie start failed: " + msg);
                return msg;
            } finally {
                running = portOpen("127.0.0.1", WEB_PORT);
            }
        }
    }

    public static void stop(Context c) {
        synchronized (LOCK) {
            try {
                if (directProcess != null) {
                    try { directProcess.destroy(); } catch (Exception ignored) {}
                    directProcess = null;
                }
            } catch (Exception ignored) {}
            try {
                execRoot("if [ -f " + REMOTE_DIR + "/magpie.pid ]; then kill $(cat " + REMOTE_DIR + "/magpie.pid) 2>/dev/null || true; fi; " +
                        "pkill -f '" + REMOTE_DIR + "/magpie' 2>/dev/null || true; pkill -f 'com.magpie.lite.*libmagpie.so' 2>/dev/null || true", 10);
            } catch (Exception ignored) {
            }
            String rish = findRish();
            if (rish != null) {
                try {
                    execRish(rish, "if [ -f " + REMOTE_DIR + "/magpie.pid ]; then kill $(cat " + REMOTE_DIR + "/magpie.pid) 2>/dev/null || true; fi; " +
                            "pkill -f '" + REMOTE_DIR + "/magpie' 2>/dev/null || true; pkill -f 'com.magpie.lite.*libmagpie.so' 2>/dev/null || true", 10);
                } catch (Exception ignored) {}
            }
            try {
                Process p = new ProcessBuilder("sh", "-c",
                        "pkill -f 'com.magpie.lite.*libmagpie.so' 2>/dev/null || true; " +
                        "pkill -f '" + REMOTE_DIR + "/magpie' 2>/dev/null || true").start();
                p.waitFor(5, TimeUnit.SECONDS);
            } catch (Exception ignored) {}
            try { Thread.sleep(300); } catch (Exception ignored) {}
            running = portOpen("127.0.0.1", WEB_PORT);
        }
    }

    public static JSONObject status(Context c) {
        refresh(c);
        JSONObject o = new JSONObject();
        try {
            o.put("downloading", downloading);
            o.put("installed", installed);
            o.put("downloaded", downloaded);
            o.put("total", total);
            o.put("error", error == null ? "" : error);
            o.put("running", running);
            o.put("webUrl", webUrl(c));
            o.put("gateway", "http://127.0.0.1:" + GATEWAY_PORT + "/v1");
            String downloadedVer = Prefs.officialDownloadedVersion(c);
            boolean useDownloaded = Prefs.officialUseDownloaded(c);
            String shownVersion = (useDownloaded && !downloadedVer.isEmpty()) ? downloadedVer : VERSION;
            o.put("version", shownVersion);
            o.put("bundledVersion", VERSION);
            o.put("downloadedVersion", downloadedVer);
            o.put("usingDownloaded", useDownloaded);
            File bin = binaryFile(c);
            File bundled = bundledFile(c);
            o.put("bundled", bundled != null);
            o.put("binarySize", bin.exists() ? bin.length() : (bundled != null ? bundled.length() : 0));
        } catch (Exception ignored) {}
        return o;
    }
}
