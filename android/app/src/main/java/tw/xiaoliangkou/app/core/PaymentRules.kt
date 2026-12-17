package tw.xiaoliangkou.app.core

/** 先判斷是否是已完成的支出。付款 App 也會發廣告、儲值、轉帳、驗證碼和帳單。 */
internal object PaymentRules {
    private val sensitive = Regex(
        """驗[證証]|認[證証]碼|識別碼|身分認證|安全碼|一次性|密碼|通行碼|簡訊碼|授權碼|確認碼|交易碼|動態碼|核准碼|檢核碼|取款碼|取件碼|登入碼|安全代碼|""" +
            """OTP|one[ -]?time|passcode|password|verification\s*code|security\s*code|authentication\s*code|\bCV[VDC]2?\b|\bPIN\b|3D\s*Secure""",
        RegexOption.IGNORE_CASE,
    )
    private val reversal = Regex(
        """退款|退費|退刷|刷退|退回|退貨|退訂|交易退匯|交易不成功|沖正|沖銷|撤銷|撤回|取消(?:付款|支付|交易|訂單|成功|完成|通知)|(?:交易|付款|支付|訂單|已)取消|取消本次|取消[^。,\n]{0,6}消費|作廢|拒絕|失敗|未成功|不成功|未完成|未通過|""" +
            """未核准|未授權|未扣款|異常交易|交易異常|餘額不足|額度不足|交易不成立|交易遭拒|授權拒絕|declined|denied|failed|refund(?:ed)?|reversal|reversed|cancelled|canceled|voided""",
        RegexOption.IGNORE_CASE,
    )
    private val notExpense = Regex(
        """儲值|加值|提領|提現|提款|提取現金|預借現金|轉帳|轉賬|轉出|轉入|匯款|匯入|匯出|跨轉|存入|存款通知|入金|薪資|紅包|收款(?!方|對象|商店|商家|店家|機構|單位)|收到款項|""" +
            """繳(?:信用)?卡費|信用卡款|卡費(?:繳款|入帳|扣款|自動扣繳)|繳款(?:成功|完成|截止|通知|提醒|金額)|信用卡(?:帳單|自動扣繳|費扣繳)|帳單(?:金額|通知|已出|提醒|繳款|結帳)|""" +
            """本期帳單|本期應繳|應繳金額|信用卡費|繳卡款|卡費繳納|還款|卡費入帳|最低應繳|帳單分期|分期(?:申請|核准|成功|成立)|繳款期限|待付款|待支付|尚未付款|請(?:於[^\n]{1,36}前|盡快|立即)?(?:完成)?(?:付款|繳費)|""" +
            """付款期限|付款連結|付款請求|到店付款|貨到付款|取貨付款|未付款|未支付|未付清|尚待付款|請款中|付款碼|預(?:先)?授權|預扣款|驗卡|綁卡(?:測試|授權)|卡片測試|測試(?:刷卡|授權|交易)|暫時(?:扣款|保留)|預約(?:交易|扣款|付款)|(?:即將|預計|將於)[^\n。]{0,18}(?:扣款|支付|付款|扣繳)|授權中|處理中|待確認|待扣款|待繳|(?:本|上|當)個?(?:月|日|週)(?:已消費|已支出|消費總額|累計)|累計消費|消費彙總|""" +
            """交易彙整|消費總覽|代收轉付通知|開立發票|電子發票|中獎|發票通知|top[ -]?up|withdrawal|transfer(?:red)?|pending|received|payment\s+due|pre[- ]?auth""",
        RegexOption.IGNORE_CASE,
    )
    private val promotion = Regex(
        """(?:滿|累積|任刷|單筆達|消費達|刷滿|每筆滿)\s*(?:NT\$?|新?[台臺]幣|TWD|\$)?\s*[\d,]+|優惠|活動|抽獎|登錄|訂單成立|訂單確認|好禮|加碼|限時|領取|折價券|優惠券|""" +
            """儲金|點數到期|回饋通知|到期提醒|刷卡金(?!額)|回饋金|現金回饋|紅利點數|可享|獨享|送你|折扣碼|賺取|折抵券|coupon|cashback|reward|promotion|bonus""",
        RegexOption.IGNORE_CASE,
    )
    private val outgoing = Regex(
        """付款|消費|交易|扣款|刷卡|(?<!行動)(?<!街口)(?<!全)(?<!橘子)(?<!電子)支付|結帳|購買|支出|付訖|扣抵金額|實付|實扣|扣繳成功|車資|票價|搭乘|扣費|扣除款項|""" +
            """簽帳|授權成功|已授權|授權金額|授權通知|\b(?:purchase|paid|spent|debited|transaction|charged|payment)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val confirmed = Regex(
        """(?:付款|支付|交易|消費|扣款|刷卡|結帳|授權|扣繳|扣費)(?:完成|成功|通知|提醒)|已(?:完成)?(?:於|在|向|付款|消費|支出|扣款|支付|刷卡|扣除)|您於|實付|實扣|實際(?:支付|付款|扣款)|""" +
            """付款金額|消費金額|刷卡金額|paid\s+|you\s+spent|purchase\s+(?:of|at)|payment\s+(?:made|complete|successful)""",
        RegexOption.IGNORE_CASE,
    )
    private val credit = Regex("""入帳|入賬|存入|收取款項|退款入帳|餘額通知|獲贈|獲得回饋|獲得點數|獲得紅利|已獲得|已收到|credited|deposit""", RegexOption.IGNORE_CASE)
    private val adOnly = Regex("""^\s*(?:【.*?】)?(?:刷卡滿|消費滿|回饋(?:金|入帳|通知)|優惠|點數入帳|儲值|領取)|(?:累積|消費|儲值|刷卡|支付|付款|交易)滿\s*(?:NT|新?[台臺]幣|\$|\d)""", RegexOption.IGNORE_CASE)
    private val paidBeforeReward = Regex(
        """(?:付款|支付|交易|消費|扣款|刷卡)(?:完成|成功)|已(?:付款|支付|扣款)|實付|(?:於|在|向)[^\n]{1,40}?(?:消費|刷卡|扣款|支付|付款)\s*(?:新?[台臺]幣|NT|\$|TWD|\d)|(?:刷卡|付款|交易|消費)金額""",
        RegexOption.IGNORE_CASE,
    )
    private val paymentCard = Regex("""(?:visa|mastercard|master card|jcb|amex|debit|[•●*]{2,}|末[四4]碼|尾號|卡號)""", RegexOption.IGNORE_CASE)

    fun sensitive(text: String) = sensitive.containsMatchIn(text)
    fun aboutMoney(text: String) = outgoing.containsMatchIn(text) || notExpense.containsMatchIn(text) ||
        reversal.containsMatchIn(text) || credit.containsMatchIn(text)
    fun hasPayment(text: String) = outgoing.containsMatchIn(text)

    /** 回傳可以直接顯示的原因，絕不把密碼、付款代碼或交易序號放在原因裡。 */
    fun rejection(n: PaymentParser.Notice, all: String, wallet: String?, storeTitle: String?): String? {
        if (!PaymentMethods.isPaymentSender(n)) return if (n.packageName == PaymentParser.LINE_APP) "LINE 的聊天訊息" else "私人訊息"
        if (sensitive(all)) return "含驗證資訊，已忽略"
        if (reversal.containsMatchIn(all)) return "交易失敗、已取消或已退款"
        notExpense.find(all)?.let {
            return when (it.value) {
                "儲值", "加值", "提領", "轉帳", "繳卡費", "提款", "收款" -> "有「${it.value}」，不列入支出"
                else -> "轉帳、帳單或非消費通知"
            }
        }
        val paid = paidBeforeReward.containsMatchIn(all)
        val done = paid || confirmed.containsMatchIn(all)
        if (adOnly.containsMatchIn(all) || (!paid && promotion.containsMatchIn(all))) return "優惠或回饋通知"
        if (credit.containsMatchIn(all) && !paid) return "入帳或獎勵通知"
        val cardWallet = wallet == "googlepay" || wallet == "samsungpay"
        // Google、三星可以只有「店名 / NT$120 · Visa」。商店會員 App 的價格、集點和折價券不適用。
        val walletCharge = cardWallet && (storeTitle != null || paymentCard.containsMatchIn(all))
        if (!hasPayment(all) && !walletCharge) return "沒有消費或扣款資訊"
        if (!done && wallet == null && !PaymentMethods.isBank(n) && n.packageName.isNotEmpty() &&
            !PaymentMethods.isMessageApp(n.packageName) && !paymentCard.containsMatchIn(all) &&
            PaymentMethods.method(all) == null && !all.contains("商店") && !all.contains("商家") && !all.contains("店家") && !all.contains("特店") && !all.contains("商戶")) return "無法確認付款來源"
        return null
    }
}
