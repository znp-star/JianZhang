package com.jianji.ledger.probe;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.Arrays;
import java.util.Iterator;

/** 探针通知监听：只记录微信、支付宝的通知原文，用于确认通知里是否包含金额/商户/单号。 */
public class ProbeNotificationService extends NotificationListenerService {

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getPackageName() == null) {
            return;
        }
        String pkg = sbn.getPackageName();
        if (!CaptureStore.isTargetPackage(pkg)) {
            return;
        }
        try {
            Notification n = sbn.getNotification();
            Bundle extras = n.extras;
            String title = text(extras, Notification.EXTRA_TITLE);
            String text = text(extras, Notification.EXTRA_TEXT);
            String bigText = text(extras, Notification.EXTRA_BIG_TEXT);
            String subText = text(extras, Notification.EXTRA_SUB_TEXT);
            String textLines = "";
            CharSequence[] lines = extras == null ? null : extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null) {
                textLines = joinLines(lines);
            }
            String ticker = n.tickerText == null ? "" : n.tickerText.toString();
            // 隐私过滤：只保留官方支付类通知，普通聊天消息通知一律丢弃
            if (!shouldKeepNotification(pkg, title, text, bigText, textLines, ticker)) {
                return;
            }
            String channelId = "";
            try {
                channelId = n.getChannelId();
            } catch (Exception ignored) {
            }
            String extrasSummary = summarizeExtras(extras);
            CaptureStore.get(this).appendNotif(
                    pkg,
                    sbn.getKey(),
                    title,
                    text,
                    bigText,
                    subText,
                    textLines,
                    ticker,
                    extrasSummary,
                    sbn.getPostTime(),
                    channelId);
        } catch (Exception ignored) {
        }
    }

    /**
     * 只保留官方支付/交易类通知：标题必须是官方号（微信支付/支付宝/服务通知等），
     * 且内容带支付相关词；好友聊天消息通知（标题是联系人昵称）会被过滤掉。
     */
    static boolean shouldKeepNotification(String pkg, String title, String text,
                                          String bigText, String textLines, String ticker) {
        String t = title == null ? "" : title;
        String all = t + " " + safe(text) + " " + safe(bigText) + " " + safe(textLines) + " " + safe(ticker);
        boolean officialTitle = t.contains("微信支付") || t.contains("支付宝")
                || t.contains("服务通知") || t.contains("交易提醒")
                || t.contains("支付助手") || t.contains("账户通知");
        if (!officialTitle) {
            return false;
        }
        String[] payWords = {
                "已支付", "支付成功", "付款成功", "收款", "退款", "转账", "红包",
                "付款", "支付", "提现", "还款", "账单"
        };
        for (String k : payWords) {
            if (all.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static String text(Bundle extras, String key) {
        if (extras == null) {
            return "";
        }
        CharSequence cs = extras.getCharSequence(key);
        return cs == null ? "" : cs.toString();
    }

    private static String joinLines(CharSequence[] lines) {
        StringBuilder sb = new StringBuilder();
        for (CharSequence cs : lines) {
            if (cs != null && cs.length() > 0) {
                if (sb.length() > 0) {
                    sb.append(" | ");
                }
                sb.append(cs);
            }
        }
        return sb.toString();
    }

    /** 把 extras 里可读的键值都拼出来，避免漏掉某些字段放在不常见 key 的情况。 */
    private static String summarizeExtras(Bundle extras) {
        if (extras == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        Iterator<String> it = extras.keySet().iterator();
        while (it.hasNext()) {
            String key = it.next();
            Object v = extras.get(key);
            String value;
            if (v == null) {
                continue;
            } else if (v instanceof CharSequence) {
                value = v.toString();
            } else if (v instanceof CharSequence[]) {
                value = joinLines((CharSequence[]) v);
            } else if (v instanceof Object[]) {
                value = Arrays.toString((Object[]) v);
            } else if (v instanceof Bundle) {
                value = "[Bundle]";
            } else if (v instanceof Number || v instanceof Boolean) {
                value = v.toString();
            } else {
                continue;
            }
            if (value.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(" ; ");
            }
            sb.append(key).append('=').append(value);
        }
        return sb.toString();
    }
}
