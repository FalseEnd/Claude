package tw.xiaoliangkou.app.core

/** 測試用的虛構消費。帶入發送 App 和標題，才能重現有些錢包只有「店名 / 金額」的通知。 */
internal data class PaymentExample(
    val group: String,
    val method: String,
    val pkg: String,
    val title: String,
    val body: String,
    val label: String = PaymentMethods.names.getValue(method),
) {
    fun notice() = PaymentParser.Notice(pkg, title, listOf(body), PaymentMethods.label(pkg))
}

internal val paymentExamples = listOf(
    PaymentExample("常用支付", "linepay", PaymentParser.LINE_APP, "LINE錢包",
        "付款\nNT$ 24\n付款完成。\n2026.10.16 12:22 (GMT+0800)\n商店名稱\nOK超商\n付款後餘額\nNT$ 111"),
    PaymentExample("常用支付", "linepaymoney", "com.linepaytw.upay", "LINE Pay Money", "支付成功，商店名稱：路易莎 台大店，實付金額：NT$85"),
    PaymentExample("常用支付", "jkopay", "com.jkos.app", "街口支付", "您已付款 65 元給 全家便利商店 松仁店"),
    PaymentExample("常用支付", "ipass", "com.ipass.ipassmoney", "iPASS MONEY", "交易成功｜特店名稱：台北捷運｜扣款金額 35 元｜可用餘額 721 元"),
    PaymentExample("常用支付", "easywallet", "com.easycard.wallet", "悠遊付", "已於 YouBike 扣款成功，金額 NT$ 10，付款後餘額 NT$ 215"),
    PaymentExample("常用支付", "taiwanpay", "tw.com.twmp.twhcewallet", "台灣行動支付", "台灣Pay 交易成功 TWD 180，收款商店：春水堂"),
    PaymentExample("常用支付", "googlepay", "com.google.android.apps.walletnfcrel", "Starbucks", "NT$135.00 · Visa •••• 1234"),
    PaymentExample("常用支付", "samsungpay", "com.samsung.android.spay", "台灣高鐵", "NT$1,490 · Mastercard •••• 1234"),

    PaymentExample("超商賣場", "pxpay", "com.pxpayplus.app", "全支付", "付款成功｜交易金額 245 元｜折抵 20 元｜實付 225 元｜商店名稱 全聯 民生店"),
    PaymentExample("超商賣場", "pxmart", "com.pxmart.android", "PX Pay", "付款成功，付款金額：NT$319，商店：全聯 信義店，點數 35 點"),
    PaymentExample("超商賣場", "pluspay", "tw.com.pluspay.oneapp", "全盈+PAY", "支付完成，實付金額 89 元，收款方：全家便利商店 復興店"),
    PaymentExample("超商賣場", "icashpay", "tw.com.icash.a.icashpay", "icash Pay", "您已於 7-ELEVEN 中山門市 支付 NT$70"),
    PaymentExample("超商賣場", "famipay", "grasea.familife", "FamiPay", "付款完成 NT$50（全家 忠孝店）"),
    PaymentExample("超商賣場", "openwallet", "tw.net.pic.m.openpoint", "OPEN 錢包", "付款成功，實付 NT$75，特店名稱 統一超商"),

    PaymentExample("銀行刷卡", "card", "com.cathaybk.mymobibank.android", "國泰世華", "您的卡片末四碼1234於10/15 12:03消費新台幣1,280元，商店：UNIQLO 微風南山店", "信用卡"),
    PaymentExample("銀行刷卡", "debit", "com.linebank.tw", "LINE Bank", "簽帳金融卡消費通知，交易金額：NT$390，交易商店：NETFLIX.COM"),
    PaymentExample("銀行刷卡", "twqr", "com.bot.ibank", "臺灣銀行", "TWQR 掃碼支付成功\n收款商家：八方雲集\n交易金額：新臺幣 ９５ 元"),
    PaymentExample("銀行刷卡", "applepay", "com.esunbank", "玉山銀行", "Apple Pay 刷卡通知，消費金額 NT$350，特約商店名稱：好市多", "Apple Pay 卡訊"),
    PaymentExample("銀行刷卡", "bank", "com.chinatrust.mobilebank", "中國信託", "扣款通知，交易金額：新臺幣 550 元，付款對象：中華電信"),

    PaymentExample("銀行刷卡", "taishinpay", "com.tsb.mcss", "台新Pay", "交易成功，店家名稱：7-11 台大門市，本次支付 NT$65"),
    PaymentExample("其他支付", "pipay", "tw.com.pchome.android.pi", "Pi 拍錢包", "支付完成 NT$89 商店名稱 迷客夏"),
    PaymentExample("其他支付", "opay", "com.allpay.tw", "歐付寶", "付款成功 NT$150，店家：台灣大車隊"),
    PaymentExample("其他支付", "gamapay", "com.gashpay.personal", "橘子支付", "交易成功 NT$250，商戶名稱：威秀影城"),
    PaymentExample("其他支付", "ecpay", "tw.com.ecpay.app.gwpay", "綠界Pay", "實付金額 150 元，特店名稱：好丘"),
    PaymentExample("其他支付", "ezpay", "com.pay2go.pay2go_app", "ezPay 簡單付", "交易完成，金額：380 TWD，商店名稱：誠品生活"),

    PaymentExample("略過範例", "linepay", PaymentParser.LINE_APP, "LINE錢包", "儲值完成 NT$ 300，餘額 NT$ 350", "儲值"),
    PaymentExample("略過範例", "card", "com.esunbank", "玉山銀行", "本期信用卡費自動扣繳成功，扣款金額 5,280 元", "繳卡費"),
    PaymentExample("略過範例", "jkopay", "com.jkos.app", "街口支付", "退款完成，交易金額 NT$145", "退款"),
    PaymentExample("略過範例", "ipass", "com.ipass.ipassmoney", "iPASS MONEY", "轉帳成功，交易金額 NT$300", "轉帳"),
    PaymentExample("略過範例", "pxpay", "com.pxpayplus.app", "全支付", "限時活動，消費滿 500 元送 50 元回饋金", "優惠"),
)
