package com.magpie.lite;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.widget.Button;

/** 液态玻璃按钮：和卡片一样的背景模糊裁切 + 半透明渐变 + 描边。 */
public class GlassButton extends Button {
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private final float radius;

    public GlassButton(Context c) {
        super(c);
        radius = Ui.dp(c, 16);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Ui.dp(c, 1));
        setWillNotDraw(false);
        GlassRegistry.register(this);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            super.onDraw(canvas);
            return;
        }
        rect.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
        boolean glass = Prefs.glassEnabled(getContext());

        canvas.save();
        canvas.clipPath(clip);
        if (glass) {
            Bitmap bmp = BackgroundManager.getBlurred();
            View anchor = BackgroundManager.getAnchor();
            if (bmp != null && anchor != null && anchor.getWidth() > 0 && anchor.getHeight() > 0) {
                Ui.drawGlassBackground(canvas, this, rect, radius, bmp, anchor, bitmapPaint);
            }
            int opacity = Math.max(0, Math.min(100, Prefs.glassOpacity(getContext())));
            int alphaTop = Math.round(255 * (1f - opacity / 100f));
            int alphaBottom = Math.round(alphaTop * 0.72f);
            LinearGradient lg = new LinearGradient(0, 0, w, h,
                    new int[]{Color.argb(alphaTop, 255, 255, 255), Color.argb(alphaBottom, 241, 245, 250)},
                    null, Shader.TileMode.CLAMP);
            fillPaint.setShader(lg);
            canvas.drawRect(rect, fillPaint);
            fillPaint.setShader(null);
            if (isPressed()) {
                fillPaint.setColor(0x22000000);
                canvas.drawRect(rect, fillPaint);
            }
        } else {
            fillPaint.setShader(null);
            fillPaint.setColor(isPressed() ? 0xFFE2E7EE : 0xFFF2F4F7);
            canvas.drawRect(rect, fillPaint);
        }
        canvas.restore();

        borderPaint.setColor(glass ? 0x66FFFFFF : 0xFFE0E4EA);
        canvas.drawRoundRect(rect, radius, radius, borderPaint);
        super.onDraw(canvas);
    }
}
