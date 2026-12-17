package tw.xiaoliangkou.app.core

import java.text.Normalizer

/** 一份清單供通知、收支明細和本機測試共用。套件名可直接由通知取得，不需列舉已安裝的 App。 */
internal object PaymentMethods {
    private class Method(val id: String, val name: String, pattern: String, vararg val packages: String) {
        val words = Regex(pattern, RegexOption.IGNORE_CASE)
    }

    // 有些支付方式共用入口。長的、比較明確的名字要優先，例如全支付 PXPay Plus 和全聯 PX Pay。
    private val methods = listOf(
        Method("linepaymoney", "LINE Pay Money", """line\s*pay\s*money"""),
        Method("ipass", "iPASS MONEY", """i\s*pass\s*money|一卡通\s*(?:i\s*pass\s*)?money|一卡通電子支付""", "com.ipass.ipassmoney"),
        Method("linepay", "LINE Pay", """line\s*(?:pay|錢包|wallet)""", "com.linepaytw.upay"),
        Method("jkopay", "街口支付", """街口(?:支付)?|jko\s*pay""", "com.jkos.app"),
        Method("easywallet", "悠遊付", """悠遊付|easy\s*wallet""", "com.easycard.wallet"),
        Method("pxpay", "全支付", """全支付|px\s*pay\s*(?:plus|\+)""", "com.pxpayplus.app"),
        Method("pxmart", "PX Pay", """px\s*pay|全聯支付""", "com.pxmart.android"),
        Method("pluspay", "全盈+PAY", """全盈\s*\+?\s*(?:pay|支付)|\bplus\s*pay\b""", "tw.com.pluspay.oneapp"),
        Method("icashpay", "icash Pay", """icash\s*pay|愛金卡支付""", "tw.com.icash.a.icashpay"),
        Method("taiwanpay", "台灣Pay", """(?:台灣|臺灣|taiwan)\s*(?:pay|行動支付)""", "tw.com.twmp.twhcewallet"),
        Method("taishinpay", "台新Pay", """[台臺]新\s*(?:pay|手付)""", "com.tsb.mcss"),
        Method("twqr", "TWQR", """tw\s*qr"""),
        Method("pipay", "Pi 拍錢包", """(?:pi\s*)?拍錢包|\bpi\s*pay\b""", "tw.com.pchome.android.pi"),
        Method("famipay", "FamiPay", """fami\s*pay|全家支付""", "grasea.familife"),
        Method("openwallet", "OPEN 錢包", """open\s*(?:錢包|wallet|支付)""", "tw.net.pic.m.openpoint"),
        Method("opay", "歐付寶", """歐付寶|\bo'pay\b""", "com.allpay.tw"),
        Method("gamapay", "橘子支付", """橘子支(?:付)?|gama\s*pay""", "com.gashpay.personal"),
        Method("ecpay", "綠界Pay", """綠界\s*pay|\becpay\b""", "tw.com.ecpay.app.gwpay"),
        Method("ezpay", "ezPay 簡單付", """ez\s*pay|簡單付""", "com.pay2go.pay2go_app"),
        Method("googlepay", "Google 錢包", """google\s*(?:pay|錢包|wallet)""", "com.google.android.apps.walletnfcrel"),
        Method("samsungpay", "Samsung Wallet", """samsung\s*(?:pay|wallet|錢包)""", "com.samsung.android.spay", "com.samsung.android.samsungpay.gear"),
        // Android 沒有 Apple 錢包，只能從銀行的刷卡通知辨認。
        Method("applepay", "Apple Pay", """apple\s*pay"""),
        Method("easycard", "悠遊卡", """悠遊卡|easy\s*card"""),
        Method("ipasscard", "一卡通", """一卡通|i\s*pass卡"""),
        Method("icash", "icash", """icash(?:\s*2[.]0)?|愛金卡"""),
        Method("debit", "簽帳金融卡", """簽帳(?:金融)?卡|金融卡消費|debit(?:\s*card)?"""),
        Method("card", "信用卡通知", """信用卡|簽帳|卡片|刷卡|末四碼|末4碼|卡號|卡末|卡友|卡消費|卡尾|信用咭|card\s+ending|visa|mastercard|jcb|amex"""),
    )
    private val byPackage = methods.flatMap { m -> m.packages.map { it to m.id } }.toMap()
    val names = methods.associate { it.id to it.name } + ("bank" to "銀行扣款")
    val wallets = methods.filter { it.packages.isNotEmpty() || it.id in setOf("linepaymoney", "twqr") }.map { it.name }

    private val bankApps = mapOf(
        "com.chinatrust.mobilebank" to "中國信託", "com.cathaybk.mymobibank.android" to "國泰世華 CUBE",
        "com.esunbank" to "玉山銀行", "com.esunbank.ESUNWALLET" to "玉山 Wallet",
        "tw.com.taishinbank.mobile" to "台新銀行", "tw.com.taishinbank.ccapp" to "Richart Life",
        "tw.com.taishinbank.richart" to "Richart", "com.fubon.aibank" to "台北富邦",
        "com.sionpac.app.SinoPac" to "永豐銀行", "com.sinopac.DaCard" to "永豐大咖",
        "com.linebank.tw" to "LINE Bank", "com.firstbank.mbanklite" to "第一銀行 iLEO",
        "com.bot.ibank" to "臺灣銀行", "com.landbank.newrelease.android" to "土地銀行",
        "com.mitake.android.bk.tcb" to "合作金庫", "tw.com.hncb.nmbank" to "華南銀行",
        "tw.com.megabank.mobilebank.pre" to "兆豐銀行", "com.chb.mobile.pmb" to "彰化銀行",
        "com.dbs.cardplus.tw" to "星展 Card+", "wbank.ubot.com.tw" to "聯邦銀行",
        "com.yuantabank.bankinginyour.superapp.personal" to "元大銀行", "com.tbb.mb.prod" to "臺灣企銀",
        "com.obank.tw.eb" to "王道銀行", "com.nextbank.ncbportal" to "將來銀行",
        "com.kgib.maib.prod" to "凱基銀行", "tw.com.rakuten.card_app.android" to "樂天信用卡",
        "tw.com.hsbctaiwancreditcard" to "滙豐信用卡", "tw.gov.post.mpost" to "行動郵局",
    )
    private val bank = Regex(
        """銀行|信用卡|卡友|中信|中國信託|國泰世華|玉山(?:wallet|卡)|台新|臺新|富邦|永豐|聯邦銀|第一銀|一銀|華南銀|兆豐|合庫|合作金庫|""" +
            """彰銀|土銀|臺銀|台銀|上海商銀|遠東商銀|元大銀|星展|滙豐|匯豐|渣打|新光銀|凱基|王道|樂天卡|行動郵局|中華郵政|""" +
            """line\s*bank|ctbc|richart|cube卡|hsbc|sinopac|fubon|dbs\s*card|ile[oO]|dacard""",
        RegexOption.IGNORE_CASE,
    )
    private val official = Regex(
        """^(?:line\s*(?:錢包|wallet|pay(?:\s*money)?|bank(?:\s*taiwan)?)|街口支付|悠遊付|全支付|全盈\+?pay|一卡通(?:\s*i?pass)?(?:\s*money)?|i?pass\s*money|icash\s*pay|""" +
            """(?:中國信託|中信|國泰世華|玉山|台新|臺新|台北富邦|臺北富邦|富邦|永豐|聯邦|第一|華南|兆豐|彰化|土地|臺灣|台灣|上海|遠東|元大|星展|""" +
            """[滙匯]豐|渣打|新光|凱基|王道|將來|樂天|合作金庫|連線|台中|臺中|台灣企銀|臺灣企銀|高雄|安泰|台北星展)(?:國際|商業|商|信託)?(?:銀行|信用卡|銀)?|""" +
            """中華郵政|台灣樂天信用卡|臺灣樂天信用卡|richart(?:\s*life)?|ctbc\s*bank|hsbc(?:\s*taiwan)?)""" +
            """(?:\s*(?:官方帳號|生活通|小幫手|智能客服|信用卡|卡友|數位客服|快易通|行動銀行|CUBE|iLEO|通知|支付|臺灣|台灣|TW|[（(]\d+[）)]))*$""",
        RegexOption.IGNORE_CASE,
    )
    private val smsApps = setOf("com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging", "com.android.messaging")
    private val privateApps = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "com.instagram.android", "com.facebook.orca", "com.facebook.katana",
        "com.tencent.mm", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.discord", "com.viber.voip",
        "com.google.android.gm", "com.microsoft.office.outlook", "com.google.android.apps.dynamite", "com.Slack",
    )
    private val invisible = Regex("""[\u200B-\u200F\u202A-\u202E\u2060-\u206F\uFEFF]""")
    private val spaces = Regex("""[\t\p{Zs}]+""")
    fun normalize(text: String) = Normalizer.normalize(text.take(4096), Normalizer.Form.NFKC)
        .replace(invisible, "").replace(spaces, " ").replace("\r\n", "\n").replace('\r', '\n').trim()

    fun label(pkg: String): String? = if (pkg == PaymentParser.LINE_APP) "LINE" else bankApps[pkg] ?: names[byPackage[pkg]]
    fun isBank(text: String) = bank.containsMatchIn(text)
    fun isBank(n: PaymentParser.Notice) = n.packageName in bankApps || isBank(n.appLabel.orEmpty()) || isBank(n.title.orEmpty())
    fun isMessageApp(pkg: String) = pkg in smsApps || pkg == PaymentParser.LINE_APP
    fun isPrivateApp(pkg: String) = pkg in privateApps
    fun isPaymentSender(n: PaymentParser.Notice): Boolean {
        if (isPrivateApp(n.packageName)) return false
        if (!isMessageApp(n.packageName)) return true
        val title = normalize(n.title.orEmpty())
        val first = normalize(n.lines.firstOrNull().orEmpty()).substringBefore('\n')
        val prefix = first.substringBefore(':').trim().removePrefix("【").substringBefore('】').removePrefix("[").substringBefore(']').trim()
        return if (n.packageName == PaymentParser.LINE_APP) {
            val from = if (title.isEmpty() || title.equals("LINE", true)) prefix else title
            from.length in 2..60 && official.matches(from)
        } else {
            // 只處理銀行署名的簡訊通知，不讀 SMS 資料庫，也不把私人對話當成交易。
            official.matches(title) || ((first.startsWith("【") || first.startsWith('[')) && official.matches(prefix))
        }
    }

    fun method(text: String): String? = methods.firstOrNull { it.words.containsMatchIn(text) }?.id
    fun wallet(n: PaymentParser.Notice): String? {
        byPackage[n.packageName]?.let { return it }
        if (n.packageName in bankApps || isMessageApp(n.packageName)) return null
        val label = normalize(n.appLabel.orEmpty())
        if (label.isEmpty() || isBank(label)) return null
        return method(label)?.takeIf { it in byPackage.values || it == "linepaymoney" }
    }

    fun source(n: PaymentParser.Notice, all: String): String? {
        val via = wallet(n)
        val named = method(all)
        // 會員 App 可以用另一個錢包結帳。付款方式比會員 App 名稱、綁定卡別更準。
        if (named != null && named !in setOf("debit", "card")) {
            if (via == null || via in setOf("pxmart", "famipay", "openwallet", "linepay") || named == via) return named
        }
        return via ?: named ?: if (isBank(n)) "bank" else null
    }
}
