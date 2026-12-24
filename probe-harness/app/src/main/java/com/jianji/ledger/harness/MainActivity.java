package com.jianji.ledger.harness;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 仅用于在模拟器里冒充微信/支付宝，产生假页面和假通知，验证探针 APK 的采集链路。 */
public class MainActivity extends Activity {

    private boolean wechat;
    private TextView pageTitle;
    private TextView amountView;
    private TextView merchantView;
    private TextView orderView;
    private int seq = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wechat = "com.tencent.mm".equals(getPackageName());
        setContentView(buildUi());
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.WHITE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        final int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(pad, pad + top, pad, pad + bottom);
            return insets;
        });
        scroll.addView(root);

        TextView head = new TextView(this);
        head.setText(wechat ? "探针测试替身（冒充微信 com.tencent.mm）" : "探针测试替身（冒充支付宝 com.eg.android.AlipayGphone）");
        head.setTextSize(16);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setTextColor(Color.BLACK);
        root.addView(head);

        TextView note = new TextView(this);
        note.setText("这个 App 只用于模拟器自测，不要装到真实手机上。");
        note.setTextSize(13);
        note.setTextColor(Color.parseColor("#666666"));
        root.addView(note);

        pageTitle = addText(root, "支付成功", 24, true);
        amountView = addText(root, "¥25.00", 32, true);
        merchantView = addText(root, "收款方：美团外卖", 16, false);
        addText(root, "支付方式：零钱", 16, false);
        orderView = addText(root, "交易单号：4200001234202612240001", 14, false);

        Button change = new Button(this);
        change.setText("换成“转账给张三”假页面（金额 0.50）");
        change.setAllCaps(false);
        change.setOnClickListener(v -> {
            pageTitle.setText("转账给张三");
            amountView.setText("¥0.50");
            merchantView.setText("对方：张三");
            orderView.setText("转账单号：1000050001202612240002");
            Toast.makeText(this, "已切换假页面", Toast.LENGTH_SHORT).show();
        });
        root.addView(change);

        Button toChat = new Button(this);
        toChat.setText("切换到模拟页 A（应被跳过，不写日志）");
        toChat.setAllCaps(false);
        toChat.setOnClickListener(v -> {
            pageTitle.setText("张三");
            amountView.setText("在吗，今晚一起吃饭吗？");
            merchantView.setText("按住 说话");
            orderView.setText("发送 表情 转账消息");
            Toast.makeText(this, "已切换假聊天页", Toast.LENGTH_SHORT).show();
        });
        root.addView(toChat);

        Button toPassword = new Button(this);
        toPassword.setText("切换到模拟页 B（应被跳过，不写日志）");
        toPassword.setAllCaps(false);
        toPassword.setOnClickListener(v -> {
            pageTitle.setText("请输入支付密码");
            amountView.setText("¥25.00");
            merchantView.setText("收款方：美团外卖");
            orderView.setText("1 2 3 4 5 6 7 8 9 0 退格");
            Toast.makeText(this, "已切换假密码页", Toast.LENGTH_SHORT).show();
        });
        root.addView(toPassword);

        Button notif = new Button(this);
        notif.setText("发一条假支付通知");
        notif.setAllCaps(false);
        notif.setOnClickListener(v -> sendFakeNotification());
        root.addView(notif);

        Button chatNotif = new Button(this);
        chatNotif.setText("发一条模拟通知 C（应被跳过）");
        chatNotif.setAllCaps(false);
        chatNotif.setOnClickListener(v -> sendFakeNotification("张三", "在吗，今晚一起吃饭吗？", "在吗，今晚一起吃饭吗？"));
        root.addView(chatNotif);

        return scroll;
    }

    private TextView addText(LinearLayout root, String text, int sizeSp, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sizeSp);
        tv.setTextColor(Color.BLACK);
        if (bold) {
            tv.setTypeface(Typeface.DEFAULT_BOLD);
        }
        tv.setPadding(0, dp(6), 0, dp(6));
        root.addView(tv);
        return tv;
    }

    private void sendFakeNotification() {
        String title = wechat ? "微信支付" : "支付宝";
        String text = (wechat ? "已支付¥25.00" : "付款成功 ¥25.00") + "（模拟" + seq + "）";
        String big = (wechat ? "美团外卖 已支付¥25.00" : "美团外卖 付款成功 ¥25.00") + "（模拟" + seq + "）";
        sendFakeNotification(title, text, big);
    }

    private void sendFakeNotification(String title, String text, String big) {
        seq++;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            String channelId = "probe_pay";
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(channelId, "支付通知", NotificationManager.IMPORTANCE_HIGH);
                nm.createNotificationChannel(ch);
            }
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, channelId)
                    : new Notification.Builder(this);
            b.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(big))
                    .setAutoCancel(true);
            nm.notify(1000 + seq, b.build());
            Toast.makeText(this, "已发送假通知", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "发通知失败：" + e, Toast.LENGTH_LONG).show();
        }
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }
}
