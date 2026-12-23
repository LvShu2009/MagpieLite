package com.magpie.lite;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;

public class Ui {
    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable buttonDrawable(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 16));
        g.setColor(0xCCFFFFFF);
        g.setStroke(dp(c, 1), 0x66FFFFFF);
        return g;
    }

    public static GradientDrawable editDrawable(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 14));
        g.setColor(0xD9FFFFFF);
        g.setStroke(dp(c, 1), 0x66FFFFFF);
        return g;
    }

    public static GradientDrawable dialogFieldDrawable(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 12));
        g.setColor(0x1A000000);
        g.setStroke(dp(c, 1), 0x33000000);
        return g;
    }

    public static GradientDrawable dialogButtonDrawable(Context c, boolean primary) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, 14));
        if (primary) {
            g.setColor(0xFF3B82F6);
        } else {
            g.setColor(0x1A000000);
            g.setStroke(dp(c, 1), 0x33000000);
        }
        return g;
    }

    public static void styleDialogEditText(EditText et, Context c) {
        et.setBackground(dialogFieldDrawable(c));
        et.setTextColor(0xFF1A2433);
        et.setHintTextColor(0x8844506A);
        et.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        et.setTextSize(15);
        et.setMinHeight(dp(c, 44));
    }

    public static void styleDialogButton(Button b, Context c, boolean primary) {
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(primary ? 0xFFFFFFFF : 0xFF1A2433);
        b.setBackground(dialogButtonDrawable(c, primary));
        b.setMinHeight(dp(c, 44));
        b.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            b.setStateListAnimator(null);
        }
    }

    public static void styleButton(Button b, Context c) {
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(0xFF1A2433);
        if (b instanceof GlassButton) {
            b.setBackground(null);
        } else {
            b.setBackground(buttonDrawable(c));
        }
        b.setMinHeight(dp(c, 44));
        b.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            b.setStateListAnimator(null);
        }
    }

    public static void styleCheckBox(CheckBox cb, Context c) {
        cb.setTextColor(0xFF1A2433);
        cb.setTextSize(14);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            cb.setButtonTintList(ColorStateList.valueOf(0xFF3B82F6));
        }
    }

    public static void styleEditText(EditText et, Context c) {
        if (et instanceof GlassEditText) {
            et.setBackground(null);
        } else {
            et.setBackground(editDrawable(c));
        }
        et.setTextColor(0xFF1A2433);
        et.setHintTextColor(0x8844506A);
        et.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        et.setTextSize(15);
    }

    /** 统一的玻璃弹窗：标题 + 正文 + 两个按钮，整体风格和主界面一致。 */
    public static void showGlassConfirm(Activity a, String title, String message,
                                        String positive, final Runnable onPositive) {
        if (a == null || a.isFinishing()) return;
        final Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root = new FrameLayout(a);
        root.setPadding(dp(a, 20), dp(a, 20), dp(a, 20), dp(a, 20));

        GlassCard panel = new GlassCard(a);
        panel.setPadding(dp(a, 20), dp(a, 18), dp(a, 20), dp(a, 18));
        root.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        panel.addView(box);

        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(19);
        t.setTextColor(0xFF142033);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        box.addView(t);

        TextView m = new TextView(a);
        m.setText(message);
        m.setTextSize(13);
        m.setTextColor(0xFF3B4358);
        m.setPadding(0, dp(a, 8), 0, dp(a, 6));
        box.addView(m);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(a, 14), 0, 0);

        GlassButton cancel = new GlassButton(a);
        cancel.setText("取消");
        styleButton(cancel, a);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        Button ok = new GlassButton(a);
        ok.setText(positive);
        styleButton(ok, a);
        ok.setTextColor(0xFF2563EB);
        ok.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog.dismiss();
                if (onPositive != null) onPositive.run();
            }
        });

        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        l1.rightMargin = dp(a, 6);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        l2.leftMargin = dp(a, 6);
        row.addView(cancel, l1);
        row.addView(ok, l2);
        box.addView(row);

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.18f);
        }
        dialog.show();
        GlassRegistry.invalidateAll();
    }

    /**
     * 沉浸式状态栏/导航栏：系统栏透明，背景图延伸到状态栏下面，内容通过 inset 让出安全区。
     */
    /** 画玻璃后面的背景：中心 1:1 对齐，折射强度只作用于边缘的环形区域。 */
    public static void drawGlassBackground(Canvas canvas, View view, RectF rect, float radius,
                                           Bitmap bmp, View anchor, Paint bitmapPaint) {
        if (bmp == null || anchor == null || anchor.getWidth() <= 0 || anchor.getHeight() <= 0) return;
        int w = Math.round(rect.width());
        int h = Math.round(rect.height());
        int[] loc = new int[2];
        int[] aloc = new int[2];
        view.getLocationOnScreen(loc);
        anchor.getLocationOnScreen(aloc);
        float vx = loc[0] - aloc[0];
        float vy = loc[1] - aloc[1];
        float scale = Math.max(anchor.getWidth() / (float) bmp.getWidth(),
                anchor.getHeight() / (float) bmp.getHeight());
        float dispW = bmp.getWidth() * scale;
        float dispH = bmp.getHeight() * scale;
        float offX = (anchor.getWidth() - dispW) / 2f;
        float offY = (anchor.getHeight() - dispH) / 2f;
        float sx = (vx - offX) / scale;
        float sy = (vy - offY) / scale;
        float sw = w / scale;
        float sh = h / scale;
        drawGlassCrop(canvas, bmp, sx, sy, sw, sh, rect, bitmapPaint);

        int ref = Math.max(0, Math.min(100, Prefs.glassRefraction(view.getContext())));
        if (ref > 0) {
            float maxZoom = 1f + ref / 100f * 0.12f;
            int rings = 2;
            float thickness = Math.min(rect.width(), rect.height()) * 0.16f;
            float cx = sx + sw / 2f;
            float cy = sy + sh / 2f;
            for (int i = 0; i < rings; i++) {
                float outerInset = thickness * i / rings;
                float innerInset = thickness * (i + 1) / rings;
                Path band = new Path();
                float r1 = Math.max(1f, radius - outerInset);
                band.addRoundRect(new RectF(rect.left + outerInset, rect.top + outerInset,
                        rect.right - outerInset, rect.bottom - outerInset), r1, r1, Path.Direction.CW);
                Path inner = new Path();
                float r2 = Math.max(1f, radius - innerInset);
                inner.addRoundRect(new RectF(rect.left + innerInset, rect.top + innerInset,
                        rect.right - innerInset, rect.bottom - innerInset), r2, r2, Path.Direction.CW);
                band.op(inner, Path.Op.DIFFERENCE);
                float zoom = 1f + (maxZoom - 1f) * (1f - i / (float) rings);
                float sw2 = sw / zoom;
                float sh2 = sh / zoom;
                float sx2 = cx - sw2 / 2f;
                float sy2 = cy - sh2 / 2f;
                canvas.save();
                canvas.clipPath(band);
                drawGlassCrop(canvas, bmp, sx2, sy2, sw2, sh2, rect, bitmapPaint);
                canvas.restore();
            }
        }
        // 主界面的背景上盖了一层 0x14000000 的压暗层；玻璃内部也要有同样的压暗，
        // 否则玻璃里的背景会明显比外面亮，看起来像“折射/错位”。折射为 0 时也必须压暗。
        Paint dim = new Paint();
        dim.setColor(0x14000000);
        canvas.drawRect(rect, dim);
    }

    private static void drawGlassCrop(Canvas canvas, Bitmap bmp, float sx, float sy,
                                      float sw, float sh, RectF dst, Paint paint) {
        // 卡片可能被滚动/屏幕裁掉一部分。此时源矩形会被裁到图片边界，
        // 目标矩形也必须同步裁掉对应部分；否则整张背景会被压缩进卡片，
        // 滚动后看起来就像“折射/错位”。
        float sL = sx, sT = sy, sR = sx + sw, sB = sy + sh;
        float dL = dst.left, dT = dst.top, dR = dst.right, dB = dst.bottom;
        float dw = dst.width();
        float dh = dst.height();
        if (sL < 0) { dL += (-sL) / sw * dw; sL = 0; }
        if (sT < 0) { dT += (-sT) / sh * dh; sT = 0; }
        if (sR > bmp.getWidth()) { dR -= (sR - bmp.getWidth()) / sw * dw; sR = bmp.getWidth(); }
        if (sB > bmp.getHeight()) { dB -= (sB - bmp.getHeight()) / sh * dh; sB = bmp.getHeight(); }
        if (sR <= sL || sB <= sT || dR <= dL || dB <= dT) return;
        int left = Math.round(sL);
        int top = Math.round(sT);
        int right = Math.max(left + 1, Math.round(sR));
        int bottom = Math.max(top + 1, Math.round(sB));
        canvas.drawBitmap(bmp, new Rect(left, top, right, bottom),
                new RectF(dL, dT, dR, dB), paint);
    }

    public static void applyImmersive(final Activity a, final View root, final View content) {
        final Window w = a.getWindow();
        if (w == null || root == null || content == null) return;
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            android.view.WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(light, light);
            }
        } else {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        final int baseLeft = content.getPaddingLeft();
        final int baseTop = content.getPaddingTop();
        final int baseRight = content.getPaddingRight();
        final int baseBottom = content.getPaddingBottom();
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int top;
                int bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                    top = bars.top;
                    bottom = bars.bottom;
                } else {
                    top = insets.getSystemWindowInsetTop();
                    bottom = insets.getSystemWindowInsetBottom();
                }
                content.setPadding(baseLeft, baseTop + top, baseRight, baseBottom + bottom);
                return insets;
            }
        });
        root.requestApplyInsets();
    }

    public static void applyBackground(Activity a, ImageView bgView) {
        Bitmap bmp = BackgroundManager.getOriginal();
        if (bmp != null) {
            bgView.setImageBitmap(bmp);
            bgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            bgView.setBackground(null);
        } else {
            bgView.setImageDrawable(null);
            GradientDrawable g = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFFE8F1FF, 0xFFF3E9FF, 0xFFE6F7F3});
            bgView.setBackground(g);
        }
        BackgroundManager.setAnchor(bgView);
    }
}
