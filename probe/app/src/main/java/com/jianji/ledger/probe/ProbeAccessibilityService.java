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

/**
 * 探针无障碍服务：只读取微信、支付宝的支付相关页面文字并落盘。
 * v0.3.0 新增：
 *  - 依次尝试 getWindows()、getRootInActiveWindow()、event.getSource() 三种方式取节点，避免某一种拿不到根节点时漏采；
 *  - 被过滤/文本为空的页面只记录“不含页面内容”的诊断元数据（kind=diag），用于判断是没收到事件还是被过滤；
 *  - 隐私过滤保持不变：密码页、聊天页、非支付页一律不保存文字。
 */
public class ProbeAccessibilityService extends AccessibilityService {

    private static final int MAX_TEXTS = 300;
    private static final int MAX_CHARS_PER_TEXT = 500;
    private static final int MAX_NODES = 800;
    private static final long SAME_SNAPSHOT_DEBOUNCE_MS = 2500;
    private static final long CONTENT_THROTTLE_MS = 300;
    private static final long DIAG_THROTTLE_MS = 1500;

    private long lastContentRunAt = 0;
    private long lastSnapshotAt = 0;
    private String lastFingerprint = "";
    private String lastDiagKey = "";
    private long lastDiagAt = 0;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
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

        String eventTypeName = stateChanged ? "windowStateChanged" : "windowContentChanged";
        String className = event.getClassName() == null ? "" : event.getClassName().toString();

        List<String> texts = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int[] nodeCounter = {0};
        boolean[] truncated = {false};
        boolean[] passwordNodeFound = {false};
        int windowsRoots = 0;
        boolean activeRootOk = false;
        boolean sourceRootOk = false;

        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo w : windows) {
                    AccessibilityNodeInfo root = w.getRoot();
                    if (root == null || !samePackage(root, pkg)) {
                        continue;
                    }
                    windowsRoots++;
                    collect(root, texts, seen, nodeCounter, truncated, passwordNodeFound);
                }
            }
        } catch (Exception ignored) {
        }

        try {
            AccessibilityNodeInfo activeRoot = getRootInActiveWindow();
            if (activeRoot != null && samePackage(activeRoot, pkg)) {
                activeRootOk = true;
                collect(activeRoot, texts, seen, nodeCounter, truncated, passwordNodeFound);
            }
        } catch (Exception ignored) {
        }

        try {
            AccessibilityNodeInfo source = event.getSource();
            if (source != null && samePackage(source, pkg)) {
                sourceRootOk = true;
                collect(source, texts, seen, nodeCounter, truncated, passwordNodeFound);
            }
        } catch (Exception ignored) {
        }

        if (texts.isEmpty()) {
            // 只记录元数据，不记录任何页面文字
            logDiag(pkg, eventTypeName, className, 0, "empty_text",
                    windowsRoots, activeRootOk, sourceRootOk);
            return;
        }

        String reason = checkSnapshot(texts, passwordNodeFound[0]);
        if (!"ok".equals(reason)) {
            // 隐私过滤命中：只记录元数据与跳过原因，不保存文本
            logDiag(pkg, eventTypeName, className, texts.size(), reason,
                    windowsRoots, activeRootOk, sourceRootOk);
            return;
        }

        String fingerprint = pkg + "|" + String.join("\u0001", texts);
        if (fingerprint.equals(lastFingerprint) && now - lastSnapshotAt < SAME_SNAPSHOT_DEBOUNCE_MS) {
            return;
        }
        lastFingerprint = fingerprint;
        lastSnapshotAt = now;

        CaptureStore.get(this).appendA11y(pkg, eventTypeName, className, texts, truncated[0]);
    }

    private void logDiag(String pkg, String eventType, String className, int textCount,
                         String reason, int windowsRoots, boolean activeRootOk, boolean sourceRootOk) {
        long now = System.currentTimeMillis();
        String key = pkg + "|" + eventType + "|" + className + "|" + textCount + "|" + reason
                + "|" + windowsRoots + "|" + activeRootOk + "|" + sourceRootOk;
        if (key.equals(lastDiagKey) && now - lastDiagAt < DIAG_THROTTLE_MS) {
            return;
        }
        lastDiagKey = key;
        lastDiagAt = now;
        CaptureStore.get(this).appendDiag(pkg, eventType, className, textCount, reason,
                windowsRoots, activeRootOk, sourceRootOk);
    }

    private static boolean samePackage(AccessibilityNodeInfo node, String pkg) {
        CharSequence p = node.getPackageName();
        return p != null && pkg.contentEquals(p);
    }

    /**
     * 隐私过滤并判断页面类型：
     * 1) 密码输入框节点 / “支付密码/请输入密码”等字样 / 纯数字键盘 → 跳过；
     * 2) 聊天界面（“按住说话”或“表情+发送/更多”）→ 跳过；
     * 3) 只保留支付/转账/红包/退款/账单详情相关页面。
     *
     * @return "ok" 表示可以保存，其余值为跳过原因
     */
    static String checkSnapshot(List<String> texts, boolean passwordNodeFound) {
        if (passwordNodeFound) {
            return "password_node";
        }
        String all = String.join("\n", texts);
        String[] passwordMarkers = {
                "支付密码", "请输入密码", "输入密码", "验证密码", "密码输入",
                "安全键盘", "忘记密码", "设置密码", "修改密码"
        };
        for (String k : passwordMarkers) {
            if (all.contains(k)) {
                return "password_text";
            }
        }
        int digitKeys = 0;
        for (String t : texts) {
            if (t.matches("[0-9]")) {
                digitKeys++;
            }
        }
        if (digitKeys >= 5) {
            return "keypad";
        }
        boolean chatUi = all.contains("按住 说话") || all.contains("按住说话")
                || all.contains("按住语音") || all.contains("按住 语音")
                || (all.contains("表情") && (all.contains("发送") || all.contains("更多")));
        if (chatUi) {
            return "chat";
        }
        String[] payKeywords = {
                "支付成功", "付款成功", "交易成功", "已支付", "支付凭证", "已付款",
                "待对方收款", "已转账", "转账给", "转账详情", "已被接收", "已收款",
                "群收款", "发起收款", "红包", "已领取", "退款", "账单详情",
                "交易单号", "商户全称", "收款方", "收款商户", "支付方式", "付款码",
                "收款到账", "零钱提现", "信用卡还款", "理财通",
                "¥", "￥", "向商家付钱", "交易详情", "账单管理", "余额明细", "收款时间",
                "转账成功", "付款方式"
        };
        for (String k : payKeywords) {
            if (all.contains(k)) {
                return "ok";
            }
        }
        return "not_payment";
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
    }
}
