package com.magpie.lite;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Window;
import android.view.WindowManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ProvidersActivity extends Activity {
    private LinearLayout listView;
    private List<Providers.Provider> list = new ArrayList<>();
    private boolean oauthInProgress = false;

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

        TextView title = new TextView(this);
        title.setText("供应商");
        title.setTextSize(26);
        title.setTextColor(0xFF142033);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        content.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("管理 Magpie Lite 的上游 API 地址、密钥、订阅与模型");
        subtitle.setTextSize(13);
        subtitle.setTextColor(0xFF44506A);
        subtitle.setPadding(0, dp(2), 0, dp(16));
        content.addView(subtitle);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setPadding(0, 0, 0, dp(14));
        Button addBtn = new GlassButton(this);
        addBtn.setText("添加供应商");
        Ui.styleButton(addBtn, this);
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showEditDialog(null); }
        });
        Button resetBtn = new GlassButton(this);
        resetBtn.setText("恢复默认");
        Ui.styleButton(resetBtn, this);
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                list = Providers.defaults();
                Providers.save(ProvidersActivity.this, list);
                refresh();
                Toast.makeText(ProvidersActivity.this, "已恢复默认", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        t1.rightMargin = dp(6);
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        t2.leftMargin = dp(6);
        top.addView(addBtn, t1);
        top.addView(resetBtn, t2);
        content.addView(top);

        listView = new LinearLayout(this);
        listView.setOrientation(LinearLayout.VERTICAL);
        content.addView(listView);

        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        Ui.applyBackground(this, bgView);
        Ui.applyImmersive(this, root, content);

        list = Providers.load(this);
        refresh();
    }

    private static String typeLabel(Providers.Provider p) {
        if ("chatgpt".equals(p.authType)) return "ChatGPT 订阅";
        if ("grok".equals(p.authType)) return "Grok 订阅";
        return "API Key" + ("responses".equals(p.api) ? " · Response API" : "");
    }

    private void refresh() {
        listView.removeAllViews();
        for (int i = 0; i < list.size(); i++) {
            final Providers.Provider p = list.get(i);
            GlassCard card = new GlassCard(this);
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(14);
            card.setLayoutParams(lp);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            card.addView(box);

            TextView name = new TextView(this);
            name.setText(p.name + (p.enabled ? "" : "  (已停用)"));
            name.setTextSize(17);
            name.setTextColor(0xFF142033);
            name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            box.addView(name);

            TextView typeView = new TextView(this);
            typeView.setText("类型: " + typeLabel(p)
                    + (Subscriptions.isSubscription(p) && p.email != null && !p.email.isEmpty() ? " · " + p.email : ""));
            typeView.setTextSize(13);
            typeView.setTextColor(0xFF44506A);
            box.addView(typeView);

            TextView idView = new TextView(this);
            idView.setText("ID: " + p.id);
            idView.setTextSize(13);
            idView.setTextColor(0xFF44506A);
            box.addView(idView);

            TextView urlView = new TextView(this);
            urlView.setText("地址: " + Subscriptions.baseUrlFor(p));
            urlView.setTextSize(13);
            urlView.setTextColor(0xFF44506A);
            box.addView(urlView);

            if (!Subscriptions.isSubscription(p)) {
                TextView keyView = new TextView(this);
                String k = p.apiKey;
                if (k != null && k.length() > 9) k = k.substring(0, 5) + "…" + k.substring(k.length() - 4);
                else if (k != null && !k.isEmpty()) k = "***";
                keyView.setText("密钥: " + k);
                keyView.setTextSize(13);
                keyView.setTextColor(0xFF44506A);
                box.addView(keyView);
            }

            if (p.headers != null && !p.headers.isEmpty()) {
                TextView hv = new TextView(this);
                hv.setText("自定义 Headers: " + p.headers.size() + " 个");
                hv.setTextSize(13);
                hv.setTextColor(0xFF44506A);
                box.addView(hv);
            }

            TextView modelsView = new TextView(this);
            modelsView.setText("模型: " + join(p.models, ", "));
            modelsView.setTextSize(13);
            modelsView.setTextColor(0xFF44506A);
            box.addView(modelsView);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(8), 0, 0);
            Button edit = new GlassButton(this);
            edit.setText("编辑");
            Ui.styleButton(edit, this);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showEditDialog(p); }
            });
            Button del = new GlassButton(this);
            del.setText("删除");
            Ui.styleButton(del, this);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Ui.showGlassConfirm(ProvidersActivity.this, "删除供应商",
                            "确定删除 " + p.id + " 吗？", "删除",
                            new Runnable() {
                                @Override public void run() {
                                    list.remove(p);
                                    Providers.save(ProvidersActivity.this, list);
                                    refresh();
                                }
                            });
                }
            });
            LinearLayout.LayoutParams e1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            e1.rightMargin = dp(6);
            LinearLayout.LayoutParams e2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            e2.leftMargin = dp(6);
            row.addView(edit, e1);
            row.addView(del, e2);
            box.addView(row);

            listView.addView(card);
        }
    }

    private static String join(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    private EditText addField(LinearLayout form, String label, String value, int inputType) {
        return addField(form, label, value, inputType, null);
    }

    private EditText addField(LinearLayout form, String label, String value, int inputType, List<View> group) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13);
        tv.setTextColor(0xFF44506A);
        tv.setPadding(0, dp(8), 0, 0);
        form.addView(tv);
        if (group != null) group.add(tv);
        EditText et = new GlassEditText(this);
        et.setInputType(inputType);
        et.setText(value == null ? "" : value);
        Ui.styleDialogEditText(et, this);
        form.addView(et);
        if (group != null) group.add(et);
        return et;
    }

    private RadioButton radio(String text) {
        RadioButton rb = new RadioButton(this);
        rb.setText(text);
        rb.setTextSize(13);
        rb.setTextColor(0xFF1A2433);
        rb.setButtonTintList(ColorStateList.valueOf(0xFF3B82F6));
        return rb;
    }

    private static String headersToText(Map<String, String> headers) {
        if (headers == null) return "";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.getKey()).append(": ").append(e.getValue());
        }
        return sb.toString();
    }

    private static Map<String, String> parseHeaders(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        if (text == null) return out;
        for (String line : text.split("\\r?\\n")) {
            int c = line.indexOf(':');
            if (c <= 0) continue;
            String k = line.substring(0, c).trim();
            String v = line.substring(c + 1).trim();
            if (!k.isEmpty()) out.put(k, v);
        }
        return out;
    }

    /** 同一厂商可以有多条供应商（每个账号一条），生成一个不重复的默认 ID。 */
    private String uniqueProviderId(String base) {
        for (int n = 1; ; n++) {
            String candidate = n == 1 ? base : base + "-" + n;
            boolean used = false;
            for (Providers.Provider other : list) {
                if (other != null && candidate.equals(other.id)) {
                    used = true;
                    break;
                }
            }
            if (!used) return candidate;
        }
    }

    private String uniqueProviderName(String base) {
        for (int n = 1; ; n++) {
            String candidate = n == 1 ? base : base + " " + n;
            boolean used = false;
            for (Providers.Provider other : list) {
                if (other != null && candidate.equals(other.name)) {
                    used = true;
                    break;
                }
            }
            if (!used) return candidate;
        }
    }

    private void showEditDialog(final Providers.Provider existing) {
        final boolean isNew = existing == null;
        final Providers.Provider p = isNew ? new Providers.Provider() : existing;
        if (p.authType == null || p.authType.isEmpty()) p.authType = "apiKey";
        if (p.api == null || p.api.isEmpty()) p.api = "chat";

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root = new FrameLayout(this);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        GlassCard panel = new GlassCard(this);
        panel.setPadding(dp(20), dp(18), dp(20), dp(18));
        root.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout panelBox = new LinearLayout(this);
        panelBox.setOrientation(LinearLayout.VERTICAL);
        panel.addView(panelBox);

        TextView title = new TextView(this);
        title.setText(isNew ? "添加供应商" : "编辑供应商");
        title.setTextSize(20);
        title.setTextColor(0xFF142033);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        panelBox.addView(title);

        TextView hint = new TextView(this);
        hint.setText("API Key 或账号订阅；订阅只登录账号，不需要填 Key；同一厂商多开账号请用不同 ID");
        hint.setTextSize(12);
        hint.setTextColor(0xFF44506A);
        hint.setPadding(0, dp(2), 0, dp(6));
        panelBox.addView(hint);

        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(form);
        int maxFormHeight = Math.round(getResources().getDisplayMetrics().heightPixels * 0.50f);
        panelBox.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxFormHeight));

        final RadioGroup typeGroup = new RadioGroup(this);
        typeGroup.setOrientation(RadioGroup.VERTICAL);
        final RadioButton rbKey = radio("API Key");
        final RadioButton rbChat = radio("ChatGPT 订阅");
        final RadioButton rbGrok = radio("Grok 订阅");
        typeGroup.addView(rbKey);
        typeGroup.addView(rbChat);
        typeGroup.addView(rbGrok);
        if ("chatgpt".equals(p.authType)) rbChat.setChecked(true);
        else if ("grok".equals(p.authType)) rbGrok.setChecked(true);
        else rbKey.setChecked(true);
        form.addView(typeGroup);

        final String[] authType = { p.authType };
        final List<View> apiGroup = new ArrayList<>();

        final EditText idEt = addField(form, "ID", p.id, InputType.TYPE_CLASS_TEXT);
        final EditText nameEt = addField(form, "名称", p.name, InputType.TYPE_CLASS_TEXT);

        // 账号订阅的登录区
        final LinearLayout loginBox = new LinearLayout(this);
        loginBox.setOrientation(LinearLayout.VERTICAL);
        final TextView loginStatus = new TextView(this);
        loginStatus.setTextSize(12);
        loginStatus.setTextColor(0xFF44506A);
        loginStatus.setPadding(0, dp(8), 0, 0);
        final GlassButton loginBtn = new GlassButton(this);
        Ui.styleButton(loginBtn, this);
        loginBtn.setText("登录");
        loginBox.addView(loginStatus);
        loginBox.addView(loginBtn);
        form.addView(loginBox);

        final EditText urlEt = addField(form, "Base URL", p.baseUrl,
                InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_CLASS_TEXT, apiGroup);
        final EditText keyEt = addField(form, "API Key", p.apiKey, InputType.TYPE_CLASS_TEXT, apiGroup);

        final CheckBox responseCb = new CheckBox(this);
        responseCb.setText("Response API");
        responseCb.setChecked("responses".equals(p.api));
        Ui.styleCheckBox(responseCb, this);
        form.addView(responseCb);
        apiGroup.add(responseCb);
        final TextView responseHint = new TextView(this);
        responseHint.setText("OpenAI 新一代 /responses 接口。大部分提供商并不支持，如果你不知道这是什么，不要开启。");
        responseHint.setTextSize(12);
        responseHint.setTextColor(0xFF6B7280);
        form.addView(responseHint);
        apiGroup.add(responseHint);

        final EditText headersEt = addField(form, "自定义 Headers（每行一个，如 X-Foo: bar）",
                headersToText(p.headers), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, apiGroup);
        headersEt.setMinLines(2);

        final EditText modelsEt = addField(form, "模型（逗号分隔）", join(p.models, ","), InputType.TYPE_CLASS_TEXT);
        final CheckBox enabledCb = new CheckBox(this);
        enabledCb.setText("启用");
        enabledCb.setChecked(p.enabled);
        Ui.styleCheckBox(enabledCb, this);
        enabledCb.setPadding(0, dp(8), 0, 0);
        form.addView(enabledCb);

        final Runnable syncType = new Runnable() {
            @Override public void run() {
                String t = authType[0];
                boolean sub = !"apiKey".equals(t);
                for (View v : apiGroup) v.setVisibility(sub ? View.GONE : View.VISIBLE);
                loginBox.setVisibility(sub ? View.VISIBLE : View.GONE);
                if (sub) {
                    loginBtn.setText("chatgpt".equals(t) ? "登录 ChatGPT" : "登录 Grok");
                    if (p.accessToken != null && !p.accessToken.isEmpty()) {
                        loginStatus.setText("已登录" + (p.email == null || p.email.isEmpty() ? "" : "：" + p.email)
                                + (p.plan == null || p.plan.isEmpty() ? "" : "（" + p.plan + "）"));
                    } else {
                        loginStatus.setText("未登录；登录后会使用你的订阅账号，无需 API Key");
                    }
                    if (idEt.getText().toString().trim().isEmpty()) {
                        idEt.setText(uniqueProviderId("chatgpt".equals(t) ? "chatgpt" : "grok-sub"));
                    }
                    if (nameEt.getText().toString().trim().isEmpty()) {
                        nameEt.setText(uniqueProviderName("chatgpt".equals(t) ? "ChatGPT 订阅" : "Grok 订阅"));
                    }
                    if (urlEt.getText().toString().trim().isEmpty() || isNew) {
                        urlEt.setText("chatgpt".equals(t) ? Subscriptions.CHATGPT_BASE : Subscriptions.GROK_BASE);
                    }
                }
            }
        };

        typeGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (checkedId == rbChat.getId()) authType[0] = "chatgpt";
                else if (checkedId == rbGrok.getId()) authType[0] = "grok";
                else authType[0] = "apiKey";
                syncType.run();
            }
        });
        syncType.run();

        loginBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final String t = authType[0];
                if ("apiKey".equals(t)) return;
                p.authType = t;
                p.api = "responses";
                p.baseUrl = Subscriptions.baseUrlFor(p);
                oauthInProgress = true;
                loginBtn.setEnabled(false);
                loginStatus.setText("正在等待浏览器授权…");
                new Thread(new Runnable() {
                    @Override public void run() {
                        Subscriptions.Listener l = new Subscriptions.Listener() {
                            @Override public void onDeviceCode(final String code, final String url) {
                                runOnUiThread(new Runnable() {
                                    @Override public void run() {
                                        loginStatus.setText("请在浏览器里确认验证码: " + code + "\n" + url);
                                    }
                                });
                            }
                            @Override public void onLogin(final boolean ok, final String msg) {
                                runOnUiThread(new Runnable() {
                                    @Override public void run() {
                                        oauthInProgress = false;
                                        loginBtn.setEnabled(true);
                                        loginStatus.setText(msg);
                                        if (ok) {
                                            String joined = join(p.models, ",");
                                            if (!joined.isEmpty()) modelsEt.setText(joined);
                                        }
                                    }
                                });
                            }
                        };
                        try {
                            if ("chatgpt".equals(t)) Subscriptions.loginChatGPT(ProvidersActivity.this, p, l);
                            else Subscriptions.loginGrok(ProvidersActivity.this, p, l);
                        } catch (Exception e) {
                            final String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    oauthInProgress = false;
                                    loginBtn.setEnabled(true);
                                    loginStatus.setText("登录失败: " + msg);
                                }
                            });
                        }
                    }
                }).start();
            }
        });

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(16), 0, 0);
        GlassButton cancel = new GlassButton(this);
        cancel.setText("取消");
        Ui.styleButton(cancel, this);
        GlassButton save = new GlassButton(this);
        save.setText("保存");
        Ui.styleButton(save, this);
        save.setTextColor(0xFF2563EB);
        save.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String t = authType[0];
                Providers.Provider np = new Providers.Provider();
                np.id = idEt.getText().toString().trim();
                np.name = nameEt.getText().toString().trim();
                if (np.name.isEmpty()) np.name = np.id;
                np.enabled = enabledCb.isChecked();
                np.authType = t;
                if ("apiKey".equals(t)) {
                    np.baseUrl = urlEt.getText().toString().trim();
                    np.apiKey = keyEt.getText().toString().trim();
                    np.api = responseCb.isChecked() ? "responses" : "chat";
                    np.headers = parseHeaders(headersEt.getText().toString());
                } else {
                    if (p.accessToken == null || p.accessToken.isEmpty()) {
                        Toast.makeText(ProvidersActivity.this, "请先登录 " + ("chatgpt".equals(t) ? "ChatGPT" : "Grok"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    p.authType = t;
                    np.baseUrl = Subscriptions.baseUrlFor(p);
                    np.api = "responses";
                    np.apiKey = "";
                    np.accessToken = p.accessToken;
                    np.refreshToken = p.refreshToken;
                    np.tokenExpiresAt = p.tokenExpiresAt;
                    np.accountId = p.accountId;
                    np.email = p.email;
                    np.plan = p.plan;
                    np.headers = p.headers == null ? new LinkedHashMap<String, String>() : new LinkedHashMap<String, String>(p.headers);
                }
                for (String m : modelsEt.getText().toString().split("[,，\\s]+")) {
                    m = m.trim();
                    if (!m.isEmpty()) np.models.add(m);
                }
                if (np.id.isEmpty() || np.baseUrl.isEmpty()) {
                    Toast.makeText(ProvidersActivity.this, "ID 和 Base URL 不能为空", Toast.LENGTH_SHORT).show();
                    return;
                }
                for (Providers.Provider other : list) {
                    if (other == existing) continue;
                    if (other != null && np.id.equals(other.id)) {
                        Toast.makeText(ProvidersActivity.this, "供应商 ID 已存在，请给这个账号换一个 ID（例如 " + np.id + "-2）", Toast.LENGTH_SHORT).show();
                        return;
                    }
                }
                if (isNew) {
                    list.add(np);
                } else {
                    int idx = list.indexOf(existing);
                    if (idx >= 0) list.set(idx, np);
                    else {
                        for (int i = 0; i < list.size(); i++) {
                            if (list.get(i).id.equals(p.id)) { list.set(i, np); break; }
                        }
                    }
                }
                Providers.save(ProvidersActivity.this, list);
                refresh();
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        c1.rightMargin = dp(6);
        LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        c2.leftMargin = dp(6);
        btnRow.addView(cancel, c1);
        btnRow.addView(save, c2);
        panelBox.addView(btnRow);

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.18f);
            // 之前用 ADJUST_RESIZE：输入框收起键盘后对话框窗口常常停在“键盘还开着”的矮高度，
            // 整张表单被压扁。弹窗本身已有 ScrollView，改用 ADJUST_PAN，并在 IME 隐藏后
            // 主动把窗口高度恢复成 WRAP_CONTENT，避免布局残留。
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
        }
        dialog.show();
        final Window dialogWindow = dialog.getWindow();
        if (dialogWindow != null) {
            final View decorView = dialogWindow.getDecorView();
            final ViewTreeObserver observer = decorView.getViewTreeObserver();
            final boolean[] imeWasVisible = {false};
            final ViewTreeObserver.OnGlobalLayoutListener imeListener =
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            Rect visible = new Rect();
                            decorView.getWindowVisibleDisplayFrame(visible);
                            int screenHeight = getResources().getDisplayMetrics().heightPixels;
                            boolean imeVisible = (screenHeight - visible.height()) > screenHeight * 0.15f;
                            if (imeWasVisible[0] && !imeVisible) {
                                dialogWindow.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT);
                                root.requestLayout();
                                panel.requestLayout();
                                scroll.requestLayout();
                            }
                            imeWasVisible[0] = imeVisible;
                        }
                    };
            observer.addOnGlobalLayoutListener(imeListener);
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                @Override public void onDismiss(DialogInterface d) {
                    try {
                        observer.removeOnGlobalLayoutListener(imeListener);
                    } catch (Exception ignored) {
                        // ViewTreeObserver 已随窗口销毁。
                    }
                }
            });
        }
        GlassRegistry.invalidateAll();
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (oauthInProgress) return; // 登录时浏览器会切走；别把正在等回调的页面关掉
        if (Prefs.hideBackground(this)) {
            finishAndRemoveTask();
        }
    }
}
