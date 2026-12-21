package com.magpie.lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class ProvidersActivity extends Activity {
    private LinearLayout listView;
    private List<Providers.Provider> list = new ArrayList<>();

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
        subtitle.setText("管理 Magpie Lite 的上游 API 地址、密钥与模型");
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

        list = Providers.load(this);
        refresh();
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

            TextView idView = new TextView(this);
            idView.setText("ID: " + p.id);
            idView.setTextSize(13);
            idView.setTextColor(0xFF44506A);
            box.addView(idView);

            TextView urlView = new TextView(this);
            urlView.setText("地址: " + p.baseUrl);
            urlView.setTextSize(13);
            urlView.setTextColor(0xFF44506A);
            box.addView(urlView);

            TextView keyView = new TextView(this);
            String k = p.apiKey;
            if (k != null && k.length() > 9) k = k.substring(0, 5) + "…" + k.substring(k.length() - 4);
            else if (k != null && !k.isEmpty()) k = "***";
            keyView.setText("密钥: " + k);
            keyView.setTextSize(13);
            keyView.setTextColor(0xFF44506A);
            box.addView(keyView);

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
                    new AlertDialog.Builder(ProvidersActivity.this)
                            .setTitle("删除供应商")
                            .setMessage("确定删除 " + p.id + " 吗？")
                            .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int w) {
                                    list.remove(p);
                                    Providers.save(ProvidersActivity.this, list);
                                    refresh();
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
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
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13);
        tv.setTextColor(0xFF44506A);
        tv.setPadding(0, dp(8), 0, 0);
        form.addView(tv);
        EditText et = new EditText(this);
        et.setInputType(inputType);
        et.setText(value == null ? "" : value);
        Ui.styleDialogEditText(et, this);
        form.addView(et);
        return et;
    }

    private void showEditDialog(final Providers.Provider existing) {
        final boolean isNew = existing == null;
        final Providers.Provider p = isNew ? new Providers.Provider() : existing;

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout root = new FrameLayout(this);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(18), dp(20), dp(18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xF2FFFFFF, 0xD9F1F5FA});
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), 0x88FFFFFF);
        panel.setBackground(bg);
        panel.setElevation(dp(12));
        root.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText(isNew ? "添加供应商" : "编辑供应商");
        title.setTextSize(20);
        title.setTextColor(0xFF142033);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        panel.addView(title);

        TextView hint = new TextView(this);
        hint.setText("填写上游 API 地址、密钥和模型");
        hint.setTextSize(12);
        hint.setTextColor(0xFF44506A);
        hint.setPadding(0, dp(2), 0, dp(6));
        panel.addView(hint);

        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(form);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final EditText idEt = addField(form, "ID", p.id, InputType.TYPE_CLASS_TEXT);
        final EditText nameEt = addField(form, "名称", p.name, InputType.TYPE_CLASS_TEXT);
        final EditText urlEt = addField(form, "Base URL", p.baseUrl, InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_CLASS_TEXT);
        final EditText keyEt = addField(form, "API Key", p.apiKey, InputType.TYPE_CLASS_TEXT);
        final EditText modelsEt = addField(form, "模型（逗号分隔）", join(p.models, ","), InputType.TYPE_CLASS_TEXT);
        final CheckBox enabledCb = new CheckBox(this);
        enabledCb.setText("启用");
        enabledCb.setChecked(p.enabled);
        Ui.styleCheckBox(enabledCb, this);
        enabledCb.setPadding(0, dp(8), 0, 0);
        form.addView(enabledCb);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(16), 0, 0);
        Button cancel = new Button(this);
        cancel.setText("取消");
        Ui.styleDialogButton(cancel, this, false);
        Button save = new Button(this);
        save.setText("保存");
        Ui.styleDialogButton(save, this, true);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Providers.Provider np = new Providers.Provider();
                np.id = idEt.getText().toString().trim();
                np.name = nameEt.getText().toString().trim();
                if (np.name.isEmpty()) np.name = np.id;
                np.baseUrl = urlEt.getText().toString().trim();
                np.apiKey = keyEt.getText().toString().trim();
                np.enabled = enabledCb.isChecked();
                for (String m : modelsEt.getText().toString().split("[,，\\s]+")) {
                    m = m.trim();
                    if (!m.isEmpty()) np.models.add(m);
                }
                if (np.id.isEmpty() || np.baseUrl.isEmpty()) {
                    Toast.makeText(ProvidersActivity.this, "ID 和 Base URL 不能为空", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (isNew) {
                    list.add(np);
                } else {
                    int idx = list.indexOf(existing);
                    if (idx >= 0) list.set(idx, np);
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
        panel.addView(btnRow);

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.35f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Prefs.hideBackground(this)) {
            finishAndRemoveTask();
        }
    }
}
