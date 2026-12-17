package tw.xiaoliangkou.app

import org.junit.Assert.*
import org.junit.Test
import tw.xiaoliangkou.app.core.PaymentMethods
import tw.xiaoliangkou.app.core.PaymentParser
import tw.xiaoliangkou.app.core.PaymentParser.Notice
import tw.xiaoliangkou.app.core.PaymentParser.Result
import tw.xiaoliangkou.app.core.paymentExamples

/** 用合成的交易格式驗證，沒有真實帳戶或交易資料。 */
class PaymentTaiwanTest {
    private fun check(n: Notice, amount: Double, merchant: String, method: String? = null) {
        val r = PaymentParser.parseNotification(n)
        assertTrue("$n $r", r is Result.Payment)
        val p = (r as Result.Payment).parsed
        assertEquals(n.toString(), amount, p.amount, 0.001)
        assertEquals(n.toString(), merchant, p.merchant)
        if (method != null) assertEquals(n.toString(), method, p.source)
    }

    private fun skip(n: Notice) {
        val r = PaymentParser.parseNotification(n)
        assertTrue("$n $r", r is Result.Skipped)
    }

    @Test fun everyOnDeviceExampleUsesTheRealParser() {
        val expected = listOf(
            24 to "OK超商", 85 to "路易莎 台大店", 65 to "全家便利商店 松仁店", 35 to "台北捷運",
            10 to "YouBike", 180 to "春水堂", 135 to "Starbucks", 1490 to "台灣高鐵",
            225 to "全聯 民生店", 319 to "全聯 信義店", 89 to "全家便利商店 復興店",
            70 to "7-ELEVEN 中山門市", 50 to "全家 忠孝店", 75 to "統一超商",
            1280 to "UNIQLO 微風南山店", 390 to "Netflix", 95 to "八方雲集", 350 to "好市多", 550 to "中華電信", 65 to "7-11 台大門市",
            89 to "迷客夏", 150 to "台灣大車隊", 250 to "威秀影城", 150 to "好丘", 380 to "誠品生活",
        )
        val examples = paymentExamples.filterNot { it.group == "略過範例" }
        assertEquals(expected.size, examples.size)
        examples.zip(expected).forEach { (sample, result) ->
            check(sample.notice(), result.first.toDouble(), result.second, sample.method)
        }
        paymentExamples.filter { it.group == "略過範例" }.forEach { skip(it.notice()) }
        assertTrue(examples.map { PaymentMethods.names[it.method] }.containsAll(PaymentMethods.wallets))
    }

    @Test fun recognizesPackageEvenWithoutVisibleAppNameAndIgnoresPoints() {
        val examples = paymentExamples.filterNot { it.group == "略過範例" }
        for (example in examples) {
            val n = example.notice()
            if (n.packageName == PaymentParser.LINE_APP) continue
            val name = PaymentMethods.label(n.packageName)
            assertNotNull(n.packageName, name)
            val purchase = if (example.method in listOf("googlepay", "samsungpay")) n.copy(appLabel = null)
                else Notice(n.packageName, "款項提醒", listOf("付款成功，NT$55，特店名稱：星巴克"))
            val r = PaymentParser.parseNotification(purchase)
            assertTrue("$n $r", r is Result.Payment)
            if (example.label in PaymentMethods.wallets && example.method !in setOf("linepaymoney", "twqr")) {
                assertEquals(n.toString(), example.method, (r as Result.Payment).parsed.source)
            }
            listOf("本月會員點數 1,200 點，價值 120 元", "消費滿 NT$600 享加碼回饋", "付款失敗 NT$300",
                "交易驗證碼：123456，交易金額：新台幣600元", "可用餘額 NT$200", "本期帳單自動扣款成功 NT$2,300"
            ).forEach { skip(Notice(n.packageName, name, listOf(it))) }
        }
    }

    @Test fun preferPaidAmountToDiscountsRewardsLimitsAndFees() {
        listOf(
            "折價金額：100元，原價 NT$350，實付金額：２５０ 元" to 250.0,
            "回饋金額 NT$100，您已付款 NT$2,100，獲得 300 點" to 2100.0,
            "餘額 9,500 元，可用額度 NT$29,999，實際扣款 NT$-299" to 299.0,
            "消費金額 1000，已折抵金額 100，實際支付 900" to 900.0,
            "交易時間：2026/12/17 13:25\n卡片末四碼 1111\n扣款金額 ＴＷＤ＄１，２３４．５０\n手續費 10 元" to 1234.50,
            "本次扣款 123元，餘額399元，可用點數 250" to 123.0,
            "消費通知，餘額: NT$700 本次付款金額 NT$123.45" to 123.45,
            "付款金額：NTD\u00a0\u200b399，消費回饋 20 元" to 399.0,
            "商品原價 600 元，實付 -NT$365，折扣 235 元" to 365.0,
            "刷卡金額 新臺幣 １，２００ 元，獲得 100 點" to 1200.0,
            "交易成功，支付金額 TWD$28，可用餘額：NT$180" to 28.0,
            "付款 110 TWD，店家：OK超商" to 110.0,
        ).forEach { (value, expected) -> assertEquals(value, expected, PaymentParser.amountOf(value)) }
        listOf(
            "付款後餘額 NT$ 1200", "可用額度為新台幣 30,000 元", "交易金額 NT$0，回饋金 50 元",
            "支付金額 12,34元", "NT$3.456", "TWD 50000000", "NT$1,200，NT$1,500",
            "消費回饋金額：100", "已付款 120 點", "交易金額：2026/1/2", "卡片末四碼1234",
            "實付 0 元，原價 NT$50", "儲值後餘額：$3,800", "消費金額 888 點", "付款金額: 25%",
        ).forEach { assertNull(it, PaymentParser.amountOf(it)) }
    }

    private fun bank(text: String) = Notice("com.cathaybk.mymobibank.android", "國泰世華 CUBE", listOf(text))

    @Test fun cardsAndWalletsWithRewardTailsAndMultipleLanguages() {
        check(bank("您於2026年12月17日 12:31在 星巴克 刷卡消費 NT$120，信用卡可用額度 NT$33,221"), 120.0, "星巴克", "card")
        check(bank("在 星巴克 消費 129元，您獲得回饋3點"), 129.0, "星巴克")
        check(bank("信用卡授權通知： 2026/10/18 12:42 授權新臺幣1,200元 特約商店名稱：誠品生活"), 1200.0, "誠品生活")
        check(bank("TWD 49.99 spent at NETFLIX.COM with card ending 1234"), 49.99, "Netflix", "card")
        check(bank("支付完成，交易商家：蝦皮購物。實際支付 550元，回饋金將於次月入帳"), 550.0, "蝦皮購物")
        check(Notice("com.pxmart.android", "全聯福利中心", listOf("付款成功 NT$-100，可用餘額NT$4909")), 100.0, "PX Pay 消費", "pxmart")
        check(Notice("jp.naver.line.android", "LINE錢包", listOf("付款完成 NT$80 付款方式：一卡通MONEY")), 80.0, "iPASS MONEY 消費", "ipass")
    }

    @Test fun merchantCannotBeTheCardNumberTheBalanceOrABankingGreeting() {
        check(bank("您在好市多以信用卡消費 NT$780，用卡愉快"), 780.0, "好市多")
        check(bank("您使用信用卡於12/11在uber eats的消費金額是NT$111"), 111.0, "uber eats")
        check(bank("消費金額 NT$500 餘額 NT$1,289 交易摘要：路易莎"), 500.0, "路易莎")
        check(bank("付款完成 TWD 150 元，收款單位：台灣大車隊"), 150.0, "台灣大車隊")
        check(bank("交易成功 新臺幣200元，商店 7-ELEVEN"), 200.0, "7-ELEVEN")
        val raw = listOf(
            "您的卡片末四碼1234於12/18 13:55 刷卡成功 NT$600，請確認本次消費",
            "消費交易成功 新臺幣100元，交易序號：ABCD1234 電支帳戶 3333 2222 1111 9999",
            "付款完成，特店名稱：商家 4111 1234 1234 9999。交易金額120元",
            "消費成功，交易金額：NT$200，商家名稱：會員 0912-345-678",
        )
        raw.forEach {
            val result = (PaymentParser.parseNotification(bank(it)) as Result.Payment).parsed
            assertFalse("$it $result", result.knownMerchant)
            assertNotEquals("gift", result.category)
        }
        skip(bank("本月已消費 NT$2,345，請留意額度"))
    }

    @Test fun chargedAmountBeatsTheTotalBeforePointsAndRewardTextIsNotAMerchant() {
        check(Notice(PaymentParser.LINE_APP, "LINE錢包", listOf(
            "付款完成 NT$215，使用 LINE POINTS 10 點，消費金額 NT$225，交易商家：麥當勞",
        )), 215.0, "麥當勞", "linepay")
        check(Notice("com.pxpayplus.app", "全支付", listOf(
            "付款成功｜全聯 民生店｜NT$300，折抵福利點30元",
        )), 300.0, "全聯 民生店", "pxpay")
        check(Notice("tw.com.twmp.twhcewallet", "台灣Pay", listOf(
            "您已成功支付新臺幣 250 元，收款方為台北捷運。",
        )), 250.0, "台北捷運", "taiwanpay")
        check(bank("信用卡消費完成 100 元，紅利折抵 NT$20，實際刷卡 NT$80"), 80.0, "信用卡消費")
        check(bank("刷卡金額 220元，折抵後付款 NT$165，店家：7-11"), 165.0, "7-11")
        check(bank("信用卡付款完成 NT$50，歡迎下次再來。"), 50.0, "信用卡消費")
        check(bank("信用卡付款完成 NT$99，LINE POINTS 折抵 20 元"), 99.0, "信用卡消費")
    }

    @Test fun excludeCardValidationHoldsButKeepAnActualSmallCharge() {
        listOf("信用卡預先授權", "電子支付綁卡測試交易", "驗卡", "暫時扣款", "預扣款", "綁卡授權成功")
            .forEach { skip(bank("交易成功，$it NT$1")) }
        check(bank("您的信用卡已授權新臺幣 1 元，特約商店：統一超商。"), 1.0, "統一超商", "card")
    }

    @Test fun neverInventAnExchangeRate() {
        listOf("US$ 35.50", "USD 500", "日幣 23,000 元", "美金50元", "JPY 3000", "人民幣 500 元",
            "HK$450", "SGD $55", "€ 350", "JPY 1,200，海外手續費 NT$10"
        ).forEach { skip(bank("您的信用卡成功消費，交易金額 $it")) }
        check(bank("刷卡成功 USD 20.00，折合新臺幣 652.80 元，商家：Steam"), 652.80, "Steam")
    }

    @Test fun neverLogCredentialsOrPersonalMessages() {
        listOf("驗證碼", "認證碼", "安全碼", "一次性密碼", "OTP", "oＴp", "verification code", "3D Secure", "授權碼").forEach {
            val n = bank("交易金額 NT$1,234，$it 654321")
            skip(n)
            assertFalse(PaymentParser.looksPaymentRelated(n))
        }
        listOf("com.instagram.android", "com.whatsapp", "org.telegram.messenger", PaymentParser.LINE_APP,
            "com.facebook.orca", "com.google.android.apps.messaging").forEach {
            val n = Notice(it, "一起用玉山銀行的朋友們", listOf("我今天付款成功 NT$880 商家：好丘"))
            skip(n)
            assertFalse(PaymentParser.looksPaymentRelated(n))
        }
        check(Notice("com.google.android.apps.messaging", "808", listOf("【玉山銀行】您的信用卡於全聯消費 NT$120")), 120.0, "全聯", "card")
        check(Notice(PaymentParser.LINE_APP, "LINE", listOf("中國信託銀行：信用卡通知 於全家消費 NT$85")), 85.0, "全家", "card")
    }

    @Test fun skipNonPurchasesEvenWhenTheyContainTransactionLanguage() {
        listOf(
            "已取消", "退款完成", "交易失敗", "未成功", "未核准", "扣款失敗", "退刷", "刷退", "交易沖正", "交易遭拒",
            "預授權", "付款請求", "請立即付款", "發票通知", "轉帳成功", "提領成功", "提現完成", "自動加值",
            "紅包", "轉入成功", "薪資入帳", "刷卡金回饋", "本期應繳", "帳單繳款", "信用卡款", "信用卡費扣繳",
            "本月累計", "刷卡滿200元送紅利", "存入", "會員點數到期", "繳款截止日", "即將自動扣款",
            "payment pending", "Transaction declined", "payment failed", "Refund", "Transfer", "Card payment reversed",
        ).forEach { skip(bank("交易通知 $it NT$ 300")) }
    }
}
