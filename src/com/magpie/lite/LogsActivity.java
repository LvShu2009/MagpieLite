package com.magpie.lite;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

public class LogsActivity extends Activity {
    private TextView logText;
    private TextView sizeText;
    private ScrollView logScroll;

    private int dp(int v) {
        return Ui.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BackgroundManager.init(this);

        FrameLayout root = new FrameLayout(this);
        final ImageView bgView = new ImageView(this);
        bgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(bgView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View dim = new View(this);
        dim.setBackgroundColor(0x14000000);
        root.addView(dim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(20), dp(16), dp(16));
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView title = new TextView(this);
        title.setText("运行日志");
        title.setTextSize(26);
        title.setTextColor(0xFF142033);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        content.addView(title);

        sizeText = new TextView(this);
        sizeText.setTextSize(12);
        sizeText.setTextColor(0xFF44506A);
        sizeText.setPadding(0, dp(2), 0, dp(12));
        content.addView(sizeText);

        GlassCard card = new GlassCard(this);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        content.addView(card, cardLp);

        logScroll = new ScrollView(this);
        logText = new TextView(this);
        logText.setTextSize(12);
        logText.setTextColor(0xFF1A2433);
        logText.setTypeface(android.graphics.Typeface.MONOSPACE);
        logText.setLineSpacing(dp(2), 1f);
        logScroll.addView(logText);
        card.addView(logScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, 0);
        Button refresh = new GlassButton(this);
        refresh.setText("刷新");
        Ui.styleButton(refresh, this);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { refresh(); }
        });
        Button clear = new GlassButton(this);
        clear.setText("清理日志");
        Ui.styleButton(clear, this);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Logs.clear(LogsActivity.this);
                Logs.info(LogsActivity.this, "logs cleared by user");
                refresh();
                android.widget.Toast.makeText(LogsActivity.this, "日志已清理", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        b1.rightMargin = dp(6);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        b2.leftMargin = dp(6);
        row.addView(refresh, b1);
        row.addView(clear, b2);
        content.addView(row);

        setContentView(root);
        Ui.applyBackground(this, bgView);
        Ui.applyImmersive(this, root, content);
        refresh();
    }

    private void refresh() {
        String text = Logs.read(this);
        if (text == null || text.trim().isEmpty()) text = "暂无日志";
        logText.setText(text);
        long bytes = Logs.size(this);
        String sizeStr;
        if (bytes < 1024) {
            sizeStr = bytes + " B";
        } else {
            sizeStr = String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        }
        sizeText.setText("记录启动、请求、错误等 · 当前日志 " + sizeStr);
        logScroll.post(new Runnable() {
            @Override public void run() { logScroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Prefs.hideBackground(this)) {
            finishAndRemoveTask();
        }
    }
}
