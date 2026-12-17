package tw.xiaoliangkou.app.core

/** 新台幣的通知。比對整個數字，再檢查兩側欄位，避免把尾碼、餘額或 1,280 裡的 280 當消費。 */
internal object PaymentAmounts {
    const val CUR = """(?:新?[台臺]幣\s*\$?|TWD\s*\$?|NT[.]?\s*(?:D\s*\$?|\$)?|\$)"""
    private val number = Regex("""(?<!\d)(?<!\d[.,])(?:\d{1,3}(?:,\d{3}){1,2}|\d{1,7})(?:\.\d{1,2})?(?!\d|[.,]\d)""")
    private val currencyBefore = Regex("""(?:[-−]\s*)?($CUR)\s*(?:[:=\-−]\s*)?$""", RegexOption.IGNORE_CASE)
    private val currencyAfter = Regex("""^\s*(元|圓|TWD|NTD|新?[台臺]幣)""", RegexOption.IGNORE_CASE)
    private val labelBefore = Regex(
        """(實際(?:支付|扣款|付款|消費|刷卡)|實付|實扣|實刷|折抵後(?:支付|扣款|付款)?|(?:付款|支付|扣款)(?:已)?(?:成功|完成)|已付|本次(?:付款|扣款|交易|消費)|(?:刷卡|支付|交易|消費|扣款|訂單|付款|請款|結帳|支出|授權|扣繳|合計|總計)|金額|amount|total)\s*(?:總?金額|金|款項)?\s*[:=]?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val notAmount = Regex(
        """(?:餘額|餘款|餘錢|結餘|存款|額度|累計|累積|回饋|點數|紅利|積分|折抵|折扣|折價|優惠|福利點|line\s*points?|抵用|折讓|現折|已省|省下|贈送|獲得|手續費|服務費|運費|原價|市價|""" +
            """上限|下限|門檻|最少|最高|最低|可用|尚餘|剩餘|尚可|賺取|每滿|滿|未滿|超過|可享|可獲|balance|reward|discount|limit|cashback)\s*(?:可用|可消費|消費|交易|付款|款項|金額|總額|點數|金|券|額|為|共|有|約|剩餘|福利點|[=:]){0,4}\s*[:=]?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val foreign = Regex(
        """(?:US\$|HK\$|CA\$|AU\$|SG\$|NZ\$|S\$|RMB|USD|EUR|GBP|AUD|CNY|JPY|HKD|SGD|KRW|CAD|THB|VND|IDR|MYR|PHP|美金|美元|日圓|日元|日幣|歐元|港幣|港元|人民幣|韓元|韓圜|英鎊|泰銖|外幣|[¥€£₩])""",
        RegexOption.IGNORE_CASE,
    )
    private val units = Regex("""^\s*(?:點(?:數)?|points?\b|%|倍|元(?:回饋|折價)券|期(?:分期)?|筆|年|月|日|時|分|秒|[/:]\d)""", RegexOption.IGNORE_CASE)
    private val returned = Regex("""^\s*(?:元|圓)?\s*(?:回饋金|優惠券|購物金|折價券|抵用券|贈品|現金回饋|點數入帳|刷卡金入帳)""")

    private data class Candidate(val value: Double, val weight: Int)

    /** 已先正規化。只有外幣金額時不猜匯率，明列台幣實付金額才取用。 */
    fun read(text: String): Double? {
        val multiCurrency = foreign.containsMatchIn(text)
        var best: Candidate? = null
        var ambiguous = false
        for (match in number.findAll(text)) {
            val head = text.substring((match.range.first - 64).coerceAtLeast(0), match.range.first)
            val tail = text.substring(match.range.last + 1, (match.range.last + 24).coerceAtMost(text.length))
            val prefix = currencyBefore.find(head)
            val suffix = currencyAfter.find(tail)?.groupValues?.get(1)
            val context = prefix?.let { head.substring(0, it.range.first) } ?: head
            val label = labelBefore.find(context)
            val kind = label?.groupValues?.get(1).orEmpty()
            if (prefix == null && suffix == null && (label == null || !label.value.contains("金額") &&
                    kind !in listOf("實付", "實扣", "實刷", "實際刷卡", "實際支付", "實際付款", "實際扣款", "合計", "總計") &&
                    !kind.equals("amount", true))) continue
            if (multiCurrency && prefix?.groupValues?.get(1).orEmpty().length < 2 && suffix.orEmpty().length < 2) continue
            if (units.containsMatchIn(tail) || returned.containsMatchIn(tail) || context.trimEnd().endsWith('+')) continue
            val beforeLabel = label?.let { context.substring(0, it.range.first) } ?: context
            if (notAmount.containsMatchIn(context) || notAmount.containsMatchIn(beforeLabel)) continue
            val value = match.value.replace(",", "").toDoubleOrNull() ?: continue
            val weight = when {
                kind.startsWith("實") || kind.startsWith("已付") || kind.startsWith("折抵後") -> 5
                kind.startsWith("本次") || kind.endsWith("完成") || kind.endsWith("成功") || kind in listOf("付款", "扣款", "支付", "刷卡") -> 4
                label != null -> 3
                prefix != null || suffix.orEmpty().length > 1 -> 2
                else -> 1
            }
            val previous = best
            if (previous == null || weight > previous.weight) {
                best = Candidate(value, weight)
                ambiguous = false
            } else if (weight == previous.weight && value != previous.value) {
                ambiguous = true
            }
        }
        return best?.value?.takeIf { !ambiguous && it > 0 && it < 10_000_000 }
    }

    fun foreignOnly(text: String) = foreign.containsMatchIn(text) && read(text) == null
}
