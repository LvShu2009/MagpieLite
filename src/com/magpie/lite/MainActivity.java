package com.magpie.lite;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private static final int REQ_PICK_BG = 1001;
    private TextView statusState;
    private TextView statusAddress;
    private TextView statRequests;
    private TextView statModels;
    private TextView statProviders;
    private TextView statusKeep;
    private TextView resultView;
    private EditText portInput;
    private ImageView bgView;
    private final List<GlassCard> cards = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refreshStatus();
            handler.postDelayed(this, 2000);
        }
    };

    private boolean suppressAutoHide = false;

    private int dp(int v) {
        return Ui.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BackgroundManager.init(this);
        Logs.info(this, "app opened");

        FrameLayout root = new FrameLayout(this);
        bgView = new ImageView(this);
        bgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(bgView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View dim = new View(this);
        dim.setBackgroundColor(0x14000000);
        root.addView(dim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int sx, int sy, int osx, int osy) {
                GlassRegistry.invalidateAll();
            }
        });
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(20), dp(16), dp(28));
        scroll.addView(content);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView title = new TextView(this);
        title.setText("Magpie Lite");
        title.setTextSize(28);
        title.setTextColor(0xFF142033);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        content.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("本地 OpenAI 兼容网关 · 127.0.0.1");
        subtitle.setTextSize(13);
        subtitle.setTextColor(0xFF44506A);
        subtitle.setPadding(0, dp(2), 0, dp(16));
        content.addView(subtitle);

        // 状态卡片
        GlassCard statusCard = new GlassCard(this);
        statusCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout statusBox = new LinearLayout(this);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        statusCard.addView(statusBox);

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusState = new TextView(this);
        statusState.setTextSize(18);
        statusState.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        statusState.setTextColor(0xFF142033);
        statusRow.addView(statusState);
        statusAddress = new TextView(this);
        statusAddress.setTextSize(12);
        statusAddress.setTextColor(0xFF44506A);
        statusAddress.setPadding(dp(12), 0, 0, 0);
        statusRow.addView(statusAddress);
        statusBox.addView(statusRow);

        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.setPadding(0, dp(12), 0, 0);
        statRequests = addStat(statsRow, "请求数");
        statModels = addStat(statsRow, "模型数");
        statProviders = addStat(statsRow, "供应商");
        statusBox.addView(statsRow);

        statusKeep = new TextView(this);
        statusKeep.setTextSize(12);
        statusKeep.setTextColor(0xFF44506A);
        statusKeep.setPadding(0, dp(10), 0, 0);
        statusKeep.setLineSpacing(dp(2), 1f);
        statusBox.addView(statusKeep);
        addCard(content, statusCard);

        // 控制卡片
        GlassCard controlCard = new GlassCard(this);
        controlCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout control = new LinearLayout(this);
        control.setOrientation(LinearLayout.VERTICAL);
        controlCard.addView(control);

        LinearLayout portRow = new LinearLayout(this);
        portRow.setOrientation(LinearLayout.HORIZONTAL);
        portRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView portLabel = new TextView(this);
        portLabel.setText("端口");
        portLabel.setTextSize(15);
        portLabel.setTextColor(0xFF1A2433);
        portRow.addView(portLabel);
        portInput = new GlassEditText(this);
        portInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        portInput.setText(String.valueOf(Prefs.port(this)));
        Ui.styleEditText(portInput, this);
        LinearLayout.LayoutParams portLp = new LinearLayout.LayoutParams(dp(110), LinearLayout.LayoutParams.WRAP_CONTENT);
        portLp.leftMargin = dp(12);
        portRow.addView(portInput, portLp);
        control.addView(portRow);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(12), 0, 0);
        Button startBtn = new GlassButton(this);
        startBtn.setText("启动");
        Ui.styleButton(startBtn, this);
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startGateway(); }
        });
        Button stopBtn = new GlassButton(this);
        stopBtn.setText("一键关闭");
        Ui.styleButton(stopBtn, this);
        stopBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stopGateway(); }
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        b1.rightMargin = dp(6);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        b2.leftMargin = dp(6);
        btnRow.addView(startBtn, b1);
        btnRow.addView(stopBtn, b2);
        control.addView(btnRow);

        LinearLayout linkRow = new LinearLayout(this);
        linkRow.setOrientation(LinearLayout.HORIZONTAL);
        linkRow.setPadding(0, dp(8), 0, 0);
        Button copyBtn = new GlassButton(this);
        copyBtn.setText("复制 API");
        Ui.styleButton(copyBtn, this);
        copyBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copyAddress(); }
        });
        Button copyWebBtn = new GlassButton(this);
        copyWebBtn.setText("复制网页");
        Ui.styleButton(copyWebBtn, this);
        copyWebBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copyWebAddress(); }
        });
        Button openBtn = new GlassButton(this);
        openBtn.setText("浏览器打开");
        Ui.styleButton(openBtn, this);
        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openInBrowser(); }
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        l1.rightMargin = dp(3);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        l2.leftMargin = dp(3); l2.rightMargin = dp(3);
        LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        l3.leftMargin = dp(3);
        linkRow.addView(copyBtn, l1);
        linkRow.addView(copyWebBtn, l2);
        linkRow.addView(openBtn, l3);
        control.addView(linkRow);

        Button copyFullApiBtn = new GlassButton(this);
        copyFullApiBtn.setText("复制完整版 API（3599）");
        Ui.styleButton(copyFullApiBtn, this);
        copyFullApiBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copyOfficialApi(); }
        });
        LinearLayout.LayoutParams fullLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fullLp.topMargin = dp(8);
        control.addView(copyFullApiBtn, fullLp);

        addActionButton(control, "电池优化白名单", new View.OnClickListener() {
            @Override public void onClick(View v) { requestBatteryWhitelist(); }
        });
        addActionButton(control, "Root 保活（白名单 + 活跃）", new View.OnClickListener() {
            @Override public void onClick(View v) { runRootKeepAlive(); }
        });
        addActionButton(control, "Shizuku 检测 / 保活", new View.OnClickListener() {
            @Override public void onClick(View v) { runShizukuKeepAlive(); }
        });
        addActionButton(control, "供应商设置", new View.OnClickListener() {
            @Override public void onClick(View v) {
                suppressAutoHide = true;
                startActivity(new Intent(MainActivity.this, ProvidersActivity.class));
            }
        });
        addActionButton(control, "查看运行日志", new View.OnClickListener() {
            @Override public void onClick(View v) {
                suppressAutoHide = true;
                startActivity(new Intent(MainActivity.this, LogsActivity.class));
            }
        });
        addActionButton(control, "官方完整版（下载/启动）", new View.OnClickListener() {
            @Override public void onClick(View v) { openManagedOfficial(); }
        });
        addActionButton(control, "下载官方最新版（Root/Shizuku）", new View.OnClickListener() {
            @Override public void onClick(View v) { startOfficialUpdate(); }
        });
        addActionButton(control, "下载完整版 APK（GitHub）", new View.OnClickListener() {
            @Override public void onClick(View v) { openUrl(Prefs.fullApkGithubUrl(MainActivity.this)); }
        });
        addActionButton(control, "下载完整版 APK（网盘）", new View.OnClickListener() {
            @Override public void onClick(View v) {
                String u = Prefs.officialDownloadUrl(MainActivity.this);
                if (u.isEmpty()) resultView.setText("请先在“完整版下载设置”里填网盘 APK 直链");
                else openUrl(u);
            }
        });
        addActionButton(control, "打开旧官方 Magpie（3430）", new View.OnClickListener() {
            @Override public void onClick(View v) { openOfficialMagpie(); }
        });
        addCard(content, controlCard);

        // 设置与外观卡片
        GlassCard settingsCard = new GlassCard(this);
        settingsCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout settings = new LinearLayout(this);
        settings.setOrientation(LinearLayout.VERTICAL);
        settingsCard.addView(settings);

        final CheckBox autoStartCb = new CheckBox(this);
        autoStartCb.setText("开机自启");
        autoStartCb.setChecked(Prefs.autoStart(this));
        Ui.styleCheckBox(autoStartCb, this);
        autoStartCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean v) { Prefs.setAutoStart(MainActivity.this, v); }
        });
        settings.addView(autoStartCb);

        final CheckBox autoRestartCb = new CheckBox(this);
        autoRestartCb.setText("自动拉起（划掉/被系统杀掉后自动重启）");
        autoRestartCb.setChecked(Prefs.autoRestart(this));
        Ui.styleCheckBox(autoRestartCb, this);
        autoRestartCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean v) {
                Prefs.setAutoRestart(MainActivity.this, v);
                notifyServiceSettingsChanged();
            }
        });
        settings.addView(autoRestartCb);

        final CheckBox hideCb = new CheckBox(this);
        hideCb.setText("隐藏后台（不在最近任务显示，锁屏隐藏通知）");
        hideCb.setChecked(Prefs.hideBackground(this));
        Ui.styleCheckBox(hideCb, this);
        hideCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean v) {
                Prefs.setHideBackground(MainActivity.this, v);
                applyHideBackground();
                notifyServiceSettingsChanged();
            }
        });
        settings.addView(hideCb);

        final CheckBox glassCb = new CheckBox(this);
        glassCb.setText("液态玻璃效果");
        glassCb.setChecked(Prefs.glassEnabled(this));
        Ui.styleCheckBox(glassCb, this);
        glassCb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean v) {
                Prefs.setGlassEnabled(MainActivity.this, v);
                refreshCards();
            }
        });
        settings.addView(glassCb);

        final TextView blurLabel = new TextView(this);
        blurLabel.setTextSize(13);
        blurLabel.setTextColor(0xFF44506A);
        blurLabel.setPadding(0, dp(10), 0, 0);
        final SeekBar blurSeek = new SeekBar(this);
        blurSeek.setMax(40);
        blurSeek.setProgress(Prefs.glassBlur(this));
        blurLabel.setText("模糊强度（0=最清晰）  " + Prefs.glassBlur(this));
        blurSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                blurLabel.setText("模糊强度（0=最清晰）  " + p);
                Prefs.setGlassBlur(MainActivity.this, p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                BackgroundManager.reload(MainActivity.this);
                Ui.applyBackground(MainActivity.this, bgView);
                refreshCards();
            }
        });
        settings.addView(blurLabel);
        settings.addView(blurSeek);

        final TextView opacityLabel = new TextView(this);
        opacityLabel.setTextSize(13);
        opacityLabel.setTextColor(0xFF44506A);
        opacityLabel.setPadding(0, dp(6), 0, 0);
        final SeekBar opacitySeek = new SeekBar(this);
        opacitySeek.setMax(100);
        opacitySeek.setProgress(Prefs.glassOpacity(this));
        opacityLabel.setText("玻璃透明度（越高越透明）  " + Prefs.glassOpacity(this) + "%");
        opacitySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                opacityLabel.setText("玻璃透明度（越高越透明）  " + p + "%");
                Prefs.setGlassOpacity(MainActivity.this, p);
                refreshCards();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        settings.addView(opacityLabel);
        settings.addView(opacitySeek);

        final TextView refractionLabel = new TextView(this);
        refractionLabel.setTextSize(13);
        refractionLabel.setTextColor(0xFF44506A);
        refractionLabel.setPadding(0, dp(6), 0, 0);
        final SeekBar refractionSeek = new SeekBar(this);
        refractionSeek.setMax(100);
        refractionSeek.setProgress(Prefs.glassRefraction(this));
        refractionLabel.setText("折射强度（0=无折射）  " + Prefs.glassRefraction(this) + "%");
        refractionSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                refractionLabel.setText("折射强度（0=无折射）  " + p + "%");
                Prefs.setGlassRefraction(MainActivity.this, p);
                refreshCards();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        settings.addView(refractionLabel);
        settings.addView(refractionSeek);

        LinearLayout bgRow = new LinearLayout(this);
        bgRow.setOrientation(LinearLayout.HORIZONTAL);
        bgRow.setPadding(0, dp(8), 0, 0);
        Button pickBg = new GlassButton(this);
        pickBg.setText("选择背景图");
        Ui.styleButton(pickBg, this);
        pickBg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickBackground(); }
        });
        Button clearBg = new GlassButton(this);
        clearBg.setText("恢复默认背景");
        Ui.styleButton(clearBg, this);
        clearBg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                BackgroundManager.clear(MainActivity.this);
                Ui.applyBackground(MainActivity.this, bgView);
                refreshCards();
                resultView.setText("已恢复默认背景");
            }
        });
        LinearLayout.LayoutParams g1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        g1.rightMargin = dp(6);
        LinearLayout.LayoutParams g2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        g2.leftMargin = dp(6);
        bgRow.addView(pickBg, g1);
        bgRow.addView(clearBg, g2);
        settings.addView(bgRow);

        TextView dlTitle = new TextView(this);
        dlTitle.setText("完整版下载设置");
        dlTitle.setTextSize(15);
        dlTitle.setTextColor(0xFF1A2433);
        dlTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        dlTitle.setPadding(0, dp(14), 0, 0);
        settings.addView(dlTitle);

        TextView apkHint = new TextView(this);
        apkHint.setText("完整版 APK 网盘直链（留空则只显示 GitHub 下载）");
        apkHint.setTextSize(13);
        apkHint.setTextColor(0xFF44506A);
        apkHint.setPadding(0, dp(6), 0, 0);
        settings.addView(apkHint);
        final EditText apkUrlEt = new GlassEditText(this);
        apkUrlEt.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_CLASS_TEXT);
        apkUrlEt.setHint("https://…/MagpieLite.apk");
        apkUrlEt.setText(Prefs.officialDownloadUrl(this));
        Ui.styleDialogEditText(apkUrlEt, this);
        settings.addView(apkUrlEt);

        TextView binSrcHint = new TextView(this);
        binSrcHint.setText("官方 Magpie 二进制下载源");
        binSrcHint.setTextSize(13);
        binSrcHint.setTextColor(0xFF44506A);
        binSrcHint.setPadding(0, dp(10), 0, 0);
        settings.addView(binSrcHint);
        final RadioGroup binSourceGroup = new RadioGroup(this);
        binSourceGroup.setOrientation(RadioGroup.HORIZONTAL);
        final RadioButton rbGithub = new RadioButton(this);
        rbGithub.setText("GitHub");
        rbGithub.setTextSize(13);
        rbGithub.setTextColor(0xFF1A2433);
        rbGithub.setButtonTintList(ColorStateList.valueOf(0xFF3B82F6));
        final RadioButton rbNetdisk = new RadioButton(this);
        rbNetdisk.setText("网盘直链");
        rbNetdisk.setTextSize(13);
        rbNetdisk.setTextColor(0xFF1A2433);
        rbNetdisk.setButtonTintList(ColorStateList.valueOf(0xFF3B82F6));
        binSourceGroup.addView(rbGithub);
        binSourceGroup.addView(rbNetdisk);
        if ("netdisk".equals(Prefs.officialBinarySource(this))) rbNetdisk.setChecked(true);
        else rbGithub.setChecked(true);
        settings.addView(binSourceGroup);

        TextView binHint = new TextView(this);
        binHint.setText("官方 Magpie 二进制网盘直链（选“网盘直链”时使用）");
        binHint.setTextSize(13);
        binHint.setTextColor(0xFF44506A);
        binHint.setPadding(0, dp(6), 0, 0);
        settings.addView(binHint);
        final EditText binUrlEt = new GlassEditText(this);
        binUrlEt.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI | android.text.InputType.TYPE_CLASS_TEXT);
        binUrlEt.setHint("https://…/magpie-cli-android-arm64");
        binUrlEt.setText(Prefs.officialBinaryNetdiskUrl(this));
        Ui.styleDialogEditText(binUrlEt, this);
        settings.addView(binUrlEt);

        Button saveDlBtn = new GlassButton(this);
        saveDlBtn.setText("保存下载设置");
        Ui.styleButton(saveDlBtn, this);
        saveDlBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Prefs.setOfficialDownloadUrl(MainActivity.this, apkUrlEt.getText().toString().trim());
                Prefs.setOfficialBinarySource(MainActivity.this, rbNetdisk.isChecked() ? "netdisk" : "github");
                Prefs.setOfficialBinaryNetdiskUrl(MainActivity.this, binUrlEt.getText().toString().trim());
                resultView.setText("下载设置已保存");
            }
        });
        LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlLp.topMargin = dp(8);
        settings.addView(saveDlBtn, dlLp);

        Button resetLook = new GlassButton(this);
        resetLook.setText("恢复默认外观");
        Ui.styleButton(resetLook, this);
        resetLook.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Prefs.setGlassEnabled(MainActivity.this, true);
                Prefs.setGlassBlur(MainActivity.this, 22);
                Prefs.setGlassOpacity(MainActivity.this, 55);
                glassCb.setChecked(true);
                blurSeek.setProgress(22);
                opacitySeek.setProgress(55);
                BackgroundManager.reload(MainActivity.this);
                Ui.applyBackground(MainActivity.this, bgView);
                refreshCards();
                resultView.setText("已恢复默认外观");
            }
        });
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = dp(8);
        settings.addView(resetLook, rl);
        addCard(content, settingsCard);

        // 结果卡片
        GlassCard resultCard = new GlassCard(this);
        resultCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        resultView = new TextView(this);
        resultView.setTextSize(12);
        resultView.setTextColor(0xFF1A2433);
        resultView.setText("就绪");
        resultCard.addView(resultView);
        addCard(content, resultCard);

        setContentView(root);
        Ui.applyBackground(this, bgView);
        Ui.applyImmersive(this, root, content);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    private TextView addStat(LinearLayout row, String label) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView val = new TextView(this);
        val.setTextSize(20);
        val.setTextColor(0xFF142033);
        val.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        val.setGravity(Gravity.CENTER);
        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextSize(12);
        lab.setTextColor(0xFF44506A);
        lab.setGravity(Gravity.CENTER);
        col.addView(val);
        col.addView(lab);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return val;
    }

    private void addCard(LinearLayout parent, GlassCard card) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        parent.addView(card, lp);
        cards.add(card);
    }

    private void addActionButton(LinearLayout parent, String text, View.OnClickListener l) {
        Button b = new GlassButton(this);
        b.setText(text);
        Ui.styleButton(b, this);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        parent.addView(b, lp);
    }

    private void refreshCards() {
        GlassRegistry.invalidateAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        suppressAutoHide = false;
        applyHideBackground();
        handler.post(refresher);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (!suppressAutoHide && Prefs.hideBackground(this)) {
            finishAndRemoveTask();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_BG && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            resultView.setText("正在设置背景…");
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        BackgroundManager.save(MainActivity.this, uri);
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                Ui.applyBackground(MainActivity.this, bgView);
                                refreshCards();
                                resultView.setText("背景已更新");
                            }
                        });
                    } catch (final Exception e) {
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                resultView.setText("设置背景失败: " + e.getMessage());
                            }
                        });
                    }
                }
            }).start();
        }
    }

    private void pickBackground() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            suppressAutoHide = true;
            startActivityForResult(i, REQ_PICK_BG);
        } catch (Exception e) {
            resultView.setText("无法打开图片选择器: " + e.getMessage());
        }
    }

    private void applyHideBackground() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am != null) {
                boolean hide = Prefs.hideBackground(this);
                List<ActivityManager.AppTask> tasks = am.getAppTasks();
                for (ActivityManager.AppTask t : tasks) t.setExcludeFromRecents(hide);
            }
        } catch (Exception ignored) {}
    }

    private void notifyServiceSettingsChanged() {
        if (!GatewayService.isRunning()) return;
        try {
            Intent i = new Intent(this, GatewayService.class)
                    .setAction(GatewayService.ACTION_START)
                    .putExtra(GatewayService.EXTRA_FROM_USER, true);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        } catch (Exception ignored) {}
    }

    private void refreshStatus() {
        boolean running = GatewayService.isRunning();
        int port = GatewayService.getCurrentPort();
        boolean ignoring = false;
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            ignoring = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception ignored) {}
        List<Providers.Provider> providers = Providers.load(this);
        int models = 0;
        for (Providers.Provider p : providers) if (p.enabled) models += p.models.size();
        statusState.setText(running ? "● 运行中" : "○ 已停止");
        statusState.setTextColor(running ? 0xFF16A34A : 0xFF64748B);
        statusAddress.setText("http://127.0.0.1:" + port + "/v1");
        statRequests.setText(String.valueOf(GatewayService.getRequests()));
        statModels.setText(String.valueOf(models));
        statProviders.setText(String.valueOf(providers.size()));
        statusKeep.setText("电池白名单: " + (ignoring ? "已加入" : "未加入")
                + " · 开机自启: " + (Prefs.autoStart(this) ? "开" : "关")
                + "\n自动拉起: " + (Prefs.autoRestart(this) ? "开" : "关")
                + " · 隐藏后台: " + (Prefs.hideBackground(this) ? "开" : "关")
                + " · 用户已关闭: " + (Prefs.isUserStopped(this) ? "是" : "否")
                + "\n管理页: http://127.0.0.1:" + port + "/");
    }

    private int currentPortForLink() {
        if (GatewayService.isRunning()) return GatewayService.getCurrentPort();
        try { return Integer.parseInt(portInput.getText().toString().trim()); }
        catch (Exception e) { return Prefs.port(this); }
    }

    private void copyAddress() {
        int port = currentPortForLink();
        String url = "http://127.0.0.1:" + port + "/v1";
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Magpie Lite", url));
            resultView.setText("已复制: " + url + "\n浏览器请用 http://，不要用 https://");
        } catch (Exception e) {
            resultView.setText("复制失败: " + e.getMessage());
        }
    }

    private void copyOfficialApi() {
        String url = "http://127.0.0.1:3599/v1";
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Magpie 完整版 API", url));
            resultView.setText("已复制完整版 API: " + url + "\nDSH 的 API 地址填这个");
        } catch (Exception e) {
            resultView.setText("复制失败: " + e.getMessage());
        }
    }

    private void copyWebAddress() {
        int port = currentPortForLink();
        String url = "http://127.0.0.1:" + port + "/";
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Magpie Lite", url));
            resultView.setText("已复制管理页: " + url);
        } catch (Exception e) {
            resultView.setText("复制失败: " + e.getMessage());
        }
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            resultView.setText("无法打开链接: " + e.getMessage());
        }
    }

    private void startOfficialUpdate() {
        resultView.setText("正在检查官方最新版…");
        new Thread(new Runnable() {
            @Override public void run() {
                OfficialMagpie.startUpdate(MainActivity.this);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        resultView.setText("已开始下载官方最新版；进度请看网页完整版页");
                        String url = "http://127.0.0.1:" + Prefs.port(MainActivity.this) + "/?tab=complete";
                        try {
                            suppressAutoHide = true;
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                        } catch (Exception e) {
                            resultView.setText("无法打开浏览器: " + e.getMessage());
                        }
                    }
                });
            }
        }).start();
    }

    private void openManagedOfficial() {
        resultView.setText("检查官方完整版…");
        new Thread(new Runnable() {
            @Override public void run() {
                OfficialMagpie.refresh(MainActivity.this);
                org.json.JSONObject st = OfficialMagpie.status(MainActivity.this);
                boolean installed = st.optBoolean("installed", false);
                boolean running = st.optBoolean("running", false);
                String err = null;
                if (!running && installed) {
                    err = OfficialMagpie.start(MainActivity.this);
                    running = err == null;
                }
                final boolean finalRunning = running;
                final String error = err;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (error != null) {
                            resultView.setText("官方完整版启动失败: " + error);
                            return;
                        }
                        String url;
                        if (finalRunning) {
                            url = OfficialMagpie.webUrl(MainActivity.this);
                        } else {
                            url = "http://127.0.0.1:" + Prefs.port(MainActivity.this) + "/?tab=complete";
                        }
                        try {
                            suppressAutoHide = true;
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                        } catch (Exception e) {
                            resultView.setText("无法打开浏览器: " + e.getMessage());
                        }
                    }
                });
            }
        }).start();
    }

    private void openOfficialMagpie() {
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    java.net.Socket s = new java.net.Socket();
                    s.connect(new java.net.InetSocketAddress("127.0.0.1", 3430), 800);
                    s.close();
                    ok = true;
                } catch (Exception ignored) {}
                final boolean open = ok;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (open) {
                            try {
                                String key = Prefs.officialWebKey(MainActivity.this);
                                String url = "http://127.0.0.1:3430/" + (key.isEmpty() ? "" : "?k=" + key);
                                suppressAutoHide = true;
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                            } catch (Exception e) {
                                resultView.setText("无法打开浏览器: " + e.getMessage());
                            }
                        } else {
                            resultView.setText("官方 Magpie 3430 未运行，等看门狗重启后再试");
                        }
                    }
                });
            }
        }).start();
    }

    private void openInBrowser() {
        int port = currentPortForLink();
        String url = "http://127.0.0.1:" + port + "/";
        try {
            suppressAutoHide = true;
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            resultView.setText("无法打开浏览器: " + e.getMessage());
        }
    }

    private void startGateway() {
        int port;
        try { port = Integer.parseInt(portInput.getText().toString().trim()); }
        catch (Exception e) { port = 3499; }
        if (port <= 0 || port > 65535) port = 3499;
        Prefs.setPort(this, port);
        Prefs.setUserStopped(this, false);
        Intent i = new Intent(this, GatewayService.class)
                .setAction(GatewayService.ACTION_START)
                .putExtra(GatewayService.EXTRA_PORT, port)
                .putExtra(GatewayService.EXTRA_FROM_USER, true);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
            Logs.info(this, "user start gateway port=" + port);
            resultView.setText("已请求启动，端口 " + port);
        } catch (Exception e) {
            resultView.setText("启动失败: " + e.getMessage());
        }
    }

    private void stopGateway() {
        try {
            Prefs.setUserStopped(this, true);
            stopService(new Intent(this, GatewayService.class));
            Logs.info(this, "user stop gateway");
            resultView.setText("已关闭，不会再自动拉起");
        } catch (Exception e) {
            resultView.setText("停止失败: " + e.getMessage());
        }
    }

    private void requestBatteryWhitelist() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
                resultView.setText("已经在电池优化白名单里了");
                return;
            }
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            suppressAutoHide = true;
            startActivity(i);
        } catch (Exception e) {
            try {
                suppressAutoHide = true;
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception e2) {
                resultView.setText("无法打开电池优化设置: " + e.getMessage());
            }
        }
    }

    private String runCommand(String[] cmd, long timeoutMs) {
        StringBuilder sb = new StringBuilder();
        Process p = null;
        try {
            p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            long end = System.currentTimeMillis() + timeoutMs;
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
                if (System.currentTimeMillis() > end) {
                    p.destroy();
                    sb.append("(超时)\n");
                    break;
                }
            }
            if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                p.destroy();
                sb.append("(命令超时)\n");
            } else {
                sb.append("退出码: ").append(p.exitValue()).append('\n');
            }
        } catch (Exception e) {
            sb.append("执行失败: ").append(e.getMessage()).append('\n');
        } finally {
            if (p != null) { try { p.destroy(); } catch (Exception ignored) {} }
        }
        return sb.toString();
    }

    private void runRootKeepAlive() {
        resultView.setText("正在请求 root…");
        final String pkg = getPackageName();
        final String cmd = "cmd deviceidle whitelist +" + pkg
                + "; appops set " + pkg + " RUN_ANY_IN_BACKGROUND allow"
                + "; am set-standby-bucket " + pkg + " active"
                + "; am set-inactive " + pkg + " false"
                + "; dumpsys deviceidle whitelist | grep " + pkg;
        new Thread(new Runnable() {
            @Override public void run() {
                final String out = runCommand(new String[]{"su", "-c", cmd}, 30000);
                Logs.info(MainActivity.this, "root keepalive: " + out.replace('\n', ' '));
                runOnUiThread(new Runnable() {
                    @Override public void run() { resultView.setText("Root 保活结果:\n" + out); }
                });
            }
        }).start();
    }

    private void runShizukuKeepAlive() {
        resultView.setText("正在检测 Shizuku…");
        final String pkg = getPackageName();
        new Thread(new Runnable() {
            @Override public void run() {
                final StringBuilder out = new StringBuilder();
                String ps = runCommand(new String[]{"sh", "-c", "ps -A | grep -i shizuku | grep -v grep"}, 5000);
                out.append("Shizuku 进程:\n").append(ps.isEmpty() ? "未发现\n" : ps);
                String rish = null;
                String[] candidates = {"/data/local/tmp/rish", "/system/bin/rish", "/data/adb/shizuku/rish", "/data/adb/rish"};
                for (String c : candidates) {
                    if (new File(c).exists()) { rish = c; break; }
                }
                if (rish == null) {
                    out.append("未找到 rish（Shizuku 未授权/未安装时可用 Root 保活）\n");
                } else {
                    out.append("找到 rish: ").append(rish).append('\n');
                    String cmd = "cmd deviceidle whitelist +" + pkg
                            + "; appops set " + pkg + " RUN_ANY_IN_BACKGROUND allow"
                            + "; am set-standby-bucket " + pkg + " active"
                            + "; dumpsys deviceidle whitelist | grep " + pkg;
                    String r = runCommand(new String[]{"sh", rish, "-c", cmd}, 15000);
                    out.append(r);
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() { resultView.setText(out.toString()); }
                });
            }
        }).start();
    }
}
