package com.jianji.ledger.probe;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 探针无障碍服务：只读取微信、支付宝页面上的文字并落盘，不做任何记账或判断。 */
public class ProbeAccessibilityService extends AccessibilityService {

    private static final int MAX_TEXTS = 300;
    private static final int MAX_CHARS_PER_TEXT = 500;
    private static final int MAX_NODES = 800;
    private static final long SAME_SNAPSHOT_DEBOUNCE_MS = 2500;
    private static final long CONTENT_THROTTLE_MS = 300;

    private long lastContentRunAt = 0;
    private long lastSnapshotAt = 0;
    private String lastFingerprint = "";

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        // 运行时再强调一次关注范围，避免被其它设置覆盖
        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED;
            info.packageNames = new String[]{CaptureStore.PKG_WECHAT, CaptureStore.PKG_ALIPAY};
            info.flags = info.flags
                    | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                    | AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
            info.notificationTimeout = 20;
            setServiceInfo(info);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) {
            return;
        }
        String pkg = event.getPackageName().toString();
        if (!CaptureStore.isTargetPackage(pkg)) {
            return;
        }
        int type = event.getEventType();
        boolean stateChanged = type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        if (!stateChanged && type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!stateChanged && now - lastContentRunAt < CONTENT_THROTTLE_MS) {
            return;
        }
        lastContentRunAt = now;

        List<String> texts = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int[] nodeCounter = {0};
        boolean[] truncated = {false};
        boolean[] passwordNodeFound = {false};

        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo w : windows) {
                    AccessibilityNodeInfo root = w.getRoot();
                    if (root == null) {
                        continue;
                    }
                    CharSequence rootPkg = root.getPackageName();
                    if (rootPkg == null || !pkg.contentEquals(rootPkg)) {
                        continue;
                    }
                    collect(root, texts, seen, nodeCounter, truncated, passwordNodeFound);
                }
            }
        } catch (Exception ignored) {
            // 个别窗口取不到内容时忽略本次
        }

        if (texts.isEmpty()) {
            return;
        }
        // 隐私过滤：密码页、普通聊天页、非支付相关页面一律不落盘
        if (!shouldKeepSnapshot(texts, passwordNodeFound[0])) {
            return;
        }

        String fingerprint = pkg + "|" + String.join("\u0001", texts);
        if (fingerprint.equals(lastFingerprint) && now - lastSnapshotAt < SAME_SNAPSHOT_DEBOUNCE_MS) {
            return;
        }
        lastFingerprint = fingerprint;
        lastSnapshotAt = now;

        String className = event.getClassName() == null ? "" : event.getClassName().toString();
        CaptureStore.get(this).appendA11y(
                pkg,
                stateChanged ? "windowStateChanged" : "windowContentChanged",
                className,
                texts,
                truncated[0]);
    }

    /**
     * 隐私过滤：
     * 1) 任何节点声明为密码输入框，或页面出现“支付密码/请输入密码”等字样 → 整页跳过；
     * 2) 聊天界面（底部有“按住说话/发送+表情”）→ 整页跳过，避免收集聊天记录；
     * 3) 只保留支付/转账/红包/退款/账单详情相关的页面。
     */
    static boolean shouldKeepSnapshot(List<String> texts, boolean passwordNodeFound) {
        if (passwordNodeFound) {
            return false;
        }
        String all = String.join("\n", texts);
        String[] passwordMarkers = {
                "支付密码", "请输入密码", "输入密码", "验证密码", "密码输入",
                "安全键盘", "忘记密码", "设置密码", "修改密码"
        };
        for (String k : passwordMarkers) {
            if (all.contains(k)) {
                return false;
            }
        }
        // 纯数字键盘页（密码键盘可能不暴露密码标记，额外兜底跳过）
        int digitKeys = 0;
        int digitLike = 0;
        for (String t : texts) {
            if (t.matches("[0-9]")) {
                digitKeys++;
            }
            if (t.length() <= 2) {
                digitLike++;
            }
        }
        if (digitKeys >= 5) {
            return false;
        }
        // 聊天界面：跳过
        boolean chatUi = all.contains("按住 说话") || all.contains("按住说话")
                || all.contains("按住语音") || all.contains("按住 语音")
                || (all.contains("表情") && (all.contains("发送") || all.contains("更多")));
        if (chatUi) {
            return false;
        }
        String[] payKeywords = {
                "支付成功", "付款成功", "交易成功", "已支付", "支付凭证", "已付款",
                "待对方收款", "已转账", "转账给", "转账详情", "已被接收", "已收款",
                "群收款", "发起收款", "红包", "已领取", "退款", "账单详情",
                "交易单号", "商户全称", "收款方", "收款商户", "支付方式", "付款码",
                "收款到账", "零钱提现", "信用卡还款", "理财通"
        };
        for (String k : payKeywords) {
            if (all.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private void collect(AccessibilityNodeInfo node, List<String> out, Set<String> seen,
                         int[] nodeCounter, boolean[] truncated, boolean[] passwordNodeFound) {
        if (node == null) {
            return;
        }
        if (node.isPassword()) {
            passwordNodeFound[0] = true;
            return;
        }
        if (nodeCounter[0] >= MAX_NODES) {
            truncated[0] = true;
            return;
        }
        if (out.size() >= MAX_TEXTS) {
            truncated[0] = true;
            return;
        }
        nodeCounter[0]++;

        CharSequence textCs = node.getText();
        CharSequence descCs = node.getContentDescription();
        String text = textCs == null ? "" : textCs.toString().trim();
        String desc = descCs == null ? "" : descCs.toString().trim();
        StringBuilder sb = new StringBuilder();
        if (!text.isEmpty()) {
            sb.append(text);
        }
        if (!desc.isEmpty() && !desc.equals(text)) {
            if (sb.length() > 0) {
                sb.append(" [desc] ");
            } else {
                sb.append("[desc] ");
            }
            sb.append(desc);
        }
        if (sb.length() > 0) {
            String line = sb.toString();
            if (line.length() > MAX_CHARS_PER_TEXT) {
                line = line.substring(0, MAX_CHARS_PER_TEXT) + "…";
                truncated[0] = true;
            }
            if (seen.add(line)) {
                out.add(line);
            }
        }

        int childCount = node.getChildCount();
        for (int i = 0; i < childCount; i++) {
            AccessibilityNodeInfo child = null;
            try {
                child = node.getChild(i);
                if (child != null) {
                    collect(child, out, seen, nodeCounter, truncated, passwordNodeFound);
                }
            } catch (Exception ignored) {
            } finally {
                // 兼容旧系统；新系统 recycle 已废弃但调用无害
                if (child != null) {
                    try {
                        child.recycle();
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    @Override
    public void onInterrupt() {
        // 无需处理
    }
}
