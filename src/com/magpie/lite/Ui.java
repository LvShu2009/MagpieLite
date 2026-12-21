package com.magpie.lite;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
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
