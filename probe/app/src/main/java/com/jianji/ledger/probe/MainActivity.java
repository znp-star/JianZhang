package com.jianji.ledger.probe;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** 阶段 0 探针主界面：开启权限、选择场景、打开微信/支付宝、导出与清空。 */
public class MainActivity extends Activity {

    private CaptureStore store;

    private TextView statusA11y;
    private TextView statusNotif;
    private TextView scenarioLabel;
    private TextView scenarioHint;
    private TextView countsView;
    private TextView previewView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = CaptureStore.get(this);
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.WHITE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        final int pad = dp(16);
        root.setPadding(pad, pad, pad, pad * 2);
        // Android 15+ 强制 edge-to-edge，手动给内容加上系统栏内边距，避免标题被状态栏挡住
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(pad, pad + top, pad, pad * 2 + bottom);
            return insets;
        });
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("简账探针（阶段 0）");
        title.setTextSize(22);
        title.setTextColor(Color.BLACK);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        root.addView(bodyText(
                "用途：在这台小米手机上采集微信、支付宝的支付 / 转账 / 红包等页面文字和通知原文，供后续解析规则使用。\n"
                        + "隐私保护：只保存与支付/转账/红包/退款/账单详情相关的页面；密码页、普通聊天页面、非支付通知会自动跳过，不会保存。\n"
                        + "被跳过的页面只记录“元数据诊断”（包名、页面类名、文本条数、跳过原因），不记录任何页面文字。\n"
                        + "本工具只把数据存在本机，不联网、不记账；测试完成后可以卸载。",
                14, Color.parseColor("#333333")));

        root.addView(sectionTitle("一、开启权限（只需一次）"));

        statusA11y = bodyText("", 15, Color.BLACK);
        root.addView(statusA11y);
        root.addView(button("① 去开启无障碍服务", v -> openAccessibilitySettings()));

        statusNotif = bodyText("", 15, Color.BLACK);
        root.addView(statusNotif);
        root.addView(button("② 去开启通知使用权", v -> openNotificationListenerSettings()));

        root.addView(sectionTitle("二、选择场景并操作"));

        scenarioLabel = bodyText("", 16, Color.BLACK);
        scenarioLabel.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(scenarioLabel);

        scenarioHint = bodyText("", 14, Color.parseColor("#555555"));
        root.addView(scenarioHint);

        root.addView(button("③ 切换测试场景", v -> showScenarioPicker()));

        LinearLayout openRow = new LinearLayout(this);
        openRow.setOrientation(LinearLayout.HORIZONTAL);
        Button openWx = button("打开微信", v -> launchPackage(CaptureStore.PKG_WECHAT, "微信"));
        Button openAli = button("打开支付宝", v -> launchPackage(CaptureStore.PKG_ALIPAY, "支付宝"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(0, dp(4), dp(4), dp(4));
        openRow.addView(openWx, lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp2.setMargins(dp(4), dp(4), 0, dp(4));
        openRow.addView(openAli, lp2);
        root.addView(openRow);

        root.addView(bodyText(
                "用法：先选好场景 → 去微信/支付宝完成对应操作并停留 2~3 秒 → 回来换下一个场景。"
                        + "同一场景可以做多笔，每条记录都会带上当前场景标签。",
                13, Color.parseColor("#666666")));

        root.addView(sectionTitle("三、查看与导出"));

        countsView = bodyText("", 15, Color.BLACK);
        countsView.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(countsView);

        previewView = bodyText("", 11, Color.parseColor("#444444"));
        previewView.setTypeface(Typeface.MONOSPACE);
        previewView.setTextIsSelectable(true);
        previewView.setBackgroundColor(Color.parseColor("#F2F2F2"));
        int pp = dp(8);
        previewView.setPadding(pp, pp, pp, pp);
        root.addView(previewView);

        root.addView(button("导出到“下载”目录", v -> doExport()));
        root.addView(button("分享最新导出文件", v -> shareLatestExport()));
        root.addView(button("清空采集数据", v -> confirmClear()));

        root.addView(bodyText(
                "导出后文件在“文件管理 → 下载”里，文件名 jianzhang_probe_日期_时间.txt，把它发回即可。",
                13, Color.parseColor("#666666")));

        return scroll;
    }

    // ---------- 刷新 ----------

    private void refresh() {
        boolean a11y = isAccessibilityEnabled();
        statusA11y.setText("无障碍服务：" + (a11y ? "已开启" : "未开启"));
        statusA11y.setTextColor(a11y ? Color.parseColor("#2E7D32") : Color.parseColor("#C62828"));

        boolean notif = isNotificationListenerEnabled();
        statusNotif.setText("通知使用权：" + (notif ? "已开启" : "未开启"));
        statusNotif.setTextColor(notif ? Color.parseColor("#2E7D32") : Color.parseColor("#C62828"));

        ProbeScenarios.Scenario s = ProbeScenarios.find(store.getScenarioId());
        scenarioLabel.setText("当前场景：" + s.label);
        scenarioHint.setText("操作提示：" + s.hint);

        long a11yCount = store.getA11yCount();
        long notifCount = store.getNotifCount();
        long diagCount = store.getDiagCount();
        countsView.setText("已采集：页面 " + a11yCount + " 条 · 通知 " + notifCount
                + " 条 · 跳过诊断 " + diagCount + " 条");
        previewView.setText(store.getPreview(4, 180));
    }

    // ---------- 权限跳转 ----------

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            toast("在“已下载的应用”里找到“简账探针”并开启");
        } catch (Exception e) {
            toast("无法打开无障碍设置：" + e.getMessage());
        }
    }

    private void openNotificationListenerSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            toast("找到“简账探针”并允许通知使用权");
        } catch (Exception e) {
            toast("无法打开通知使用权设置：" + e.getMessage());
        }
    }

    private boolean isAccessibilityEnabled() {
        try {
            AccessibilityManager am = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
            if (am != null) {
                List<AccessibilityServiceInfo> list =
                        am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
                if (list != null) {
                    for (AccessibilityServiceInfo info : list) {
                        String id = info.getId();
                        if (id != null && id.contains(getPackageName())) {
                            return true;
                        }
                    }
                }
            }
            String flat = Settings.Secure.getString(
                    getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return flat != null && flat.contains(getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isNotificationListenerEnabled() {
        try {
            String flat = Settings.Secure.getString(
                    getContentResolver(), "enabled_notification_listeners");
            return flat != null && flat.contains(getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- 场景 / 打开 App ----------

    private void showScenarioPicker() {
        List<ProbeScenarios.Scenario> all = ProbeScenarios.ALL;
        String[] labels = new String[all.size()];
        int checked = 0;
        String currentId = store.getScenarioId();
        for (int i = 0; i < all.size(); i++) {
            labels[i] = all.get(i).label;
            if (all.get(i).id.equals(currentId)) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("选择当前测试场景")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    store.setScenarioId(all.get(which).id);
                    refresh();
                    toast("已切换：" + all.get(which).label);
                    dialog.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void launchPackage(String pkg, String name) {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent == null) {
                toast("未找到" + name + "，请确认已安装");
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            toast("无法打开" + name + "：" + e.getMessage());
        }
    }

    // ---------- 导出 / 分享 / 清空 ----------

    private void doExport() {
        try {
            String name = store.exportToDownloads();
            refresh();
            new AlertDialog.Builder(this)
                    .setTitle("已导出")
                    .setMessage("已保存到：\n下载/" + name + "\n\n把该文件发回给开发方即可。")
                    .setPositiveButton("分享", (d, w) -> shareLatestExport())
                    .setNegativeButton("好", null)
                    .show();
        } catch (Exception e) {
            toast("导出失败：" + e.getMessage());
        }
    }

    private void shareLatestExport() {
        String uriStr = store.getLastExportUri();
        if (uriStr == null) {
            toast("请先点“导出到下载目录”");
            return;
        }
        try {
            Uri uri = Uri.parse(uriStr);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(ClipData.newRawUri("probe", uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "分享探针数据"));
        } catch (Exception e) {
            toast("分享失败，请到“文件管理 → 下载”里找文件：" + e.getMessage());
        }
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("清空采集数据？")
                .setMessage("会删除本机已经采集到的全部页面与通知样本，无法恢复。")
                .setPositiveButton("清空", (d, w) -> {
                    store.clearAll();
                    refresh();
                    toast("已清空");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------- 小工具 ----------

    private TextView sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(16);
        tv.setTextColor(Color.parseColor("#1565C0"));
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, dp(18), 0, dp(6));
        return tv;
    }

    private TextView bodyText(String text, int sizeSp, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        tv.setLineSpacing(0, 1.15f);
        tv.setPadding(0, dp(4), 0, dp(4));
        return tv;
    }

    private Button button(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(listener);
        return b;
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
