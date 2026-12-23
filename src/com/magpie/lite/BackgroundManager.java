package com.magpie.lite;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** 自定义背景图与玻璃模糊底图。 */
public class BackgroundManager {
    private static Bitmap original;
    private static Bitmap blurred;
    private static View anchor;

    public static void init(Context c) {
        reload(c);
    }

    public static void reload(Context c) {
        original = null;
        blurred = null;
        File f = new File(c.getFilesDir(), "bg.jpg");
        if (!f.exists()) return;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            int sample = 1;
            int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxSide / sample > 1440) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            original = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            if (original != null) {
                int blur = Prefs.glassBlur(c);
                if (blur <= 0) {
                    // 模糊为 0 时直接用原图采样，避免 320px 缩略图造成的“还是糊”。
                    blurred = original;
                } else {
                    int bw = 320;
                    int bh = Math.max(1, Math.round(original.getHeight() * (bw / (float) original.getWidth())));
                    Bitmap small = Bitmap.createScaledBitmap(original, bw, bh, true);
                    int radius = Math.max(1, Math.round(blur * 0.28f));
                    blurred = boxBlur(small, radius, 3);
                }
            }
        } catch (Exception ignored) {
            original = null;
            blurred = null;
        }
    }

    public static void save(Context c, Uri uri) throws IOException {
        File f = new File(c.getFilesDir(), "bg.jpg");
        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("无法打开图片");
        FileOutputStream out = new FileOutputStream(f);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        in.close();
        out.close();
        reload(c);
    }

    public static void clear(Context c) {
        File f = new File(c.getFilesDir(), "bg.jpg");
        if (f.exists()) f.delete();
        original = null;
        blurred = null;
    }

    public static Bitmap getOriginal() {
        return original;
    }

    public static Bitmap getBlurred() {
        return blurred;
    }

    public static void setAnchor(View v) {
        anchor = v;
    }

    public static View getAnchor() {
        return anchor;
    }

    private static Bitmap boxBlur(Bitmap src, int radius, int passes) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] pixels = new int[w * h];
        src.getPixels(pixels, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        for (int p = 0; p < passes; p++) {
            blurHorizontal(pixels, tmp, w, h, radius);
            blurVertical(tmp, pixels, w, h, radius);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(pixels, 0, w, 0, 0, w, h);
        return out;
    }

    private static void blurHorizontal(int[] src, int[] dst, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int base = y * w;
            for (int x = 0; x < w; x++) {
                int a = 0, rr = 0, g = 0, b = 0;
                for (int k = -r; k <= r; k++) {
                    int xx = Math.min(w - 1, Math.max(0, x + k));
                    int c = src[base + xx];
                    a += (c >>> 24) & 0xff;
                    rr += (c >> 16) & 0xff;
                    g += (c >> 8) & 0xff;
                    b += c & 0xff;
                }
                dst[base + x] = ((a / div) << 24) | ((rr / div) << 16) | ((g / div) << 8) | (b / div);
            }
        }
    }

    private static void blurVertical(int[] src, int[] dst, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int a = 0, rr = 0, g = 0, b = 0;
                for (int k = -r; k <= r; k++) {
                    int yy = Math.min(h - 1, Math.max(0, y + k));
                    int c = src[yy * w + x];
                    a += (c >>> 24) & 0xff;
                    rr += (c >> 16) & 0xff;
                    g += (c >> 8) & 0xff;
                    b += c & 0xff;
                }
                dst[y * w + x] = ((a / div) << 24) | ((rr / div) << 16) | ((g / div) << 8) | (b / div);
            }
        }
    }
}
