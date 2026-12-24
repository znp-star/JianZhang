package com.jianji.ledger.probe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 探针采集场景清单：用户选择一个场景后去操作，采集到的每条记录都会带上场景标签。 */
public final class ProbeScenarios {

    public static final class Scenario {
        public final String id;
        public final String label;
        public final String hint;

        Scenario(String id, String label, String hint) {
            this.id = id;
            this.label = label;
            this.hint = hint;
        }
    }

    public static final String DEFAULT_ID = "wx_pay";

    public static final List<Scenario> ALL = Arrays.asList(
            new Scenario("wx_pay", "微信 · 付款", "扫码 / 付款码 / 小程序付一笔，停在“支付成功”页 2~3 秒，再返回。"),
            new Scenario("wx_transfer_out", "微信 · 我发起的转账", "给好友转一点钱，停在“待对方收款”页；对方收款后再看一次转账详情页。"),
            new Scenario("wx_transfer_in", "微信 · 我收到的转账", "让好友给你转一点钱，打开收款 / 到账页面。"),
            new Scenario("wx_group_pay", "微信 · 群收款（我付款）", "参与一次群收款并支付自己那份，停在成功页。"),
            new Scenario("wx_group_collect", "微信 · 群收款（我发起收款）", "发起一次群收款，打开收款详情页（或让好友支付后打开）。"),
            new Scenario("wx_redpacket_out", "微信 · 我发红包", "给好友或群发一个红包，停在发送成功 / 红包详情页。"),
            new Scenario("wx_redpacket_in", "微信 · 我领红包", "领取一个红包，停在领取成功 / 红包详情页。"),
            new Scenario("wx_refund", "微信 · 退款", "找一笔刚支付的小额订单申请退款，停在“退款成功”页面或通知。"),
            new Scenario("wx_bill_detail", "微信 · 账单详情", "先看一笔刚支付的账单详情；再翻看一条上周的旧账单详情（两者都要）。"),
            new Scenario("wx_other_app_pay", "微信 · 其他 App 唤起支付", "在美团 / 京东等 App 内选微信支付完成一笔，留意跳转前后的页面。"),

            new Scenario("ali_pay", "支付宝 · 付款", "扫码 / 付款码 / 小程序付一笔，停在“支付成功”页 2~3 秒，再返回。"),
            new Scenario("ali_transfer_out", "支付宝 · 我发起的转账", "给好友转一点钱，停在转账成功页；对方收款后再看一次详情。"),
            new Scenario("ali_transfer_in", "支付宝 · 我收到的转账", "让好友给你转一点钱，打开收款 / 到账页面。"),
            new Scenario("ali_group_pay", "支付宝 · 群收款（我付款）", "参与一次群收款并支付自己那份。"),
            new Scenario("ali_group_collect", "支付宝 · 群收款（我发起收款）", "发起一次群收款，打开收款详情页。"),
            new Scenario("ali_redpacket_out", "支付宝 · 我发红包", "发一个红包，停在发送成功 / 红包详情页。"),
            new Scenario("ali_redpacket_in", "支付宝 · 我领红包", "领取一个红包，停在领取成功 / 红包详情页。"),
            new Scenario("ali_refund", "支付宝 · 退款", "找一笔刚支付的小额订单申请退款，停在“退款成功”页面或通知；也试一笔淘宝部分退款。"),
            new Scenario("ali_bill_detail", "支付宝 · 账单详情", "先看一笔刚支付的账单详情；再翻看一条上周的旧账单详情（两者都要）。"),
            new Scenario("ali_other_app_pay", "支付宝 · 淘宝等 App 唤起支付", "在淘宝 / 饿了么等 App 内选支付宝完成一笔，留意跳转前后的页面。"),

            new Scenario("other", "其他 / 临时", "不属于以上场景的补充观察，或者只想随手记一条。")
    );

    private ProbeScenarios() {
    }

    public static Scenario find(String id) {
        for (Scenario s : ALL) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return ALL.get(0);
    }

    public static String labelOf(String id) {
        return find(id).label;
    }

    public static List<String> labels() {
        List<String> out = new ArrayList<>();
        for (Scenario s : ALL) {
            out.add(s.label);
        }
        return out;
    }
}
