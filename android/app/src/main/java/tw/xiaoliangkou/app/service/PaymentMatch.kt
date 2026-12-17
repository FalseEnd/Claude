package tw.xiaoliangkou.app.service

import tw.xiaoliangkou.app.core.PaymentMethods
import tw.xiaoliangkou.app.core.PaymentParser
import tw.xiaoliangkou.app.data.MerchantMemory
import java.security.MessageDigest
import kotlin.math.abs

/** 一筆實際支出可能同時觸發銀行、電子支付、LINE 三個通知。不可單靠金額合併。 */
internal object PaymentMatch {
    private const val SHORT_MS = 120_000L
    private val reference = Regex(
        """(?:交易(?:序號|編號|單號|代碼)|訂單(?:編號|號碼|號)|付款編號|支付單號|transaction\s*(?:id|no\.?)|order\s*(?:id|no\.?))\s*[:#]?\s*([A-Z0-9][A-Z0-9_-]{3,63})""",
        RegexOption.IGNORE_CASE,
    )
    private val clock = Regex("""(?:^|\D)([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?(?!\d)""")
    private val card = Regex("""(?:卡(?:號)?末(?:四碼|4碼|碼)?|末[4四]碼|卡號後[4四]碼|尾號|ending\s*(?:in)?|[•*●]{2,})\s*[:#]?\s*(\d{4})(?!\d)""", RegexOption.IGNORE_CASE)

    fun digest(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        val hex = "0123456789abcdef"
        return buildString(32) {
            for (i in 0..15) {
                val value = bytes[i].toInt() and 255
                append(hex[value ushr 4])
                append(hex[value and 15])
            }
        }
    }

    /** 只留雜湊供本機比對。序號及卡號不會進入帳本、紀錄或錯誤訊息。 */
    fun reference(text: String) = reference.find(text)?.groupValues?.get(1)?.uppercase()?.let(::digest)
    fun card(text: String) = card.find(text)?.groupValues?.get(1)?.let(::digest)
    fun time(text: String) = clock.find(text)?.groupValues?.let { it[1].toInt() * 60 + it[2].toInt() }

    private fun key(name: String) = MerchantMemory.key(PaymentParser.cleanMerchant(PaymentMethods.normalize(name).uppercase()))
        .replace("統一超商", "7eleven").replace("711", "7eleven")
        .replace("全家便利商店", "全家").replace("全聯福利中心", "全聯")
        .replace("臺", "台").replace("台灣高鐵", "高鐵")

    private fun sameShop(a: String?, b: String?): Boolean {
        val x = key(a ?: return false)
        val y = key(b ?: return false)
        return x.isNotBlank() && y.isNotBlank() && (x == y ||
            (minOf(x.length, y.length) >= 2 && (x.startsWith(y) || y.startsWith(x))))
    }

    fun sameNotice(a: AutoBookkeeping.Entry, b: AutoBookkeeping.Entry): Boolean {
        if (a.hash != b.hash || a.owner != b.owner) return false
        if (a.messageTime != null && b.messageTime != null) return a.messageTime == b.messageTime
        if (a.notificationKey != null && b.notificationKey != null && a.notificationKey != b.notificationKey && a.reference == null) return false
        return abs(a.at - b.at) <= AutoBookkeeping.SAME_PURCHASE_MS
    }

    private val bankMethods = setOf("bank", "card", "debit")

    /** 銀行與錢包可能報同一筆交易。兩個不同的錢包各自付款時則不能只因為同店同額就合併。 */
    private fun walletFamily(source: String?): String? = when (source) {
        null, "bank", "card", "debit", "other", "twqr" -> null
        "linepay", "linepaymoney", "ipass" -> "linepay"
        "pxpay", "pxmart" -> "pxpay"
        "pluspay", "famipay" -> "pluspay"
        "icashpay", "openwallet" -> "icashpay"
        else -> source
    }

    fun samePurchase(a: AutoBookkeeping.Entry, b: AutoBookkeeping.Entry): Boolean {
        if (a.owner != b.owner || a.amount != b.amount || a.amount == null || !(a.recorded || a.pending || a.duplicate)) return false
        val age = abs(a.at - b.at)
        if (age > AutoBookkeeping.SAME_PURCHASE_MS) return false
        val sameApp = a.origin == b.origin && a.origin != null
        val sameRef = a.reference != null && a.reference == b.reference
        if (a.knownMerchant && b.knownMerchant && !sameShop(a.merchant, b.merchant)) return false
        // 感應支付可能顯示虛擬卡尾碼，只有兩個銀行來源或同一個 App 的尾碼適合互相比對。
        val bankPair = a.source in bankMethods && b.source in bankMethods
        if ((sameApp || bankPair) && a.card != null && b.card != null && a.card != b.card) return false
        if (sameRef) return true
        if (sameApp && a.reference != null && b.reference != null) return false
        val firstWallet = walletFamily(a.source)
        val secondWallet = walletFamily(b.source)
        if (firstWallet != null && secondWallet != null && firstWallet != secondWallet) return false
        if (sameApp) {
            // 同一錢包的兩個不同訊息、不同通知通常是兩次消費。只合併同一則通知的更新。
            if (a.messageTime != null && b.messageTime != null) return a.messageTime == b.messageTime
            if (a.minute != null && b.minute != null && a.minute != b.minute) return false
            return a.notificationKey != null && a.notificationKey == b.notificationKey && age < 15_000
        }
        // 沒有店名的跨來源通知只在很短的時間內合併，避免半小時內多筆等額搭車費被吃掉。
        if (a.minute != null && b.minute != null && abs(a.minute - b.minute) !in listOf(0, 1, 1439)) return false
        return (a.knownMerchant && b.knownMerchant) || age <= SHORT_MS
    }
}
