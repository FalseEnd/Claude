package tw.xiaoliangkou.app.core

/**
 * 自動記帳：從付款通知找出金額、商家、付款方式和類別。
 *
 * 各家通知的寫法不一樣、也常改版（例如 LINE Pay 的通知現在是「LINE錢包」官方帳號在 LINE 裡發的），
 * 所以不靠單一格式：
 * - 金額：「金額：」標籤，或 NT$、新台幣、TWD、$ 後面的數字、「… 元」；跳過餘額、額度、回饋這種不是付款的金額
 * - 商家：「商店：」「店家名稱：」這類標籤 → 「交易：X」→「給 X」→「於／在 X 付款」→ 金額後面括號裡的店名
 *   → 金額旁邊單獨一行的店名
 * - 找不到店名（LINE 官方說明：直接刷卡的消費，通知不一定有店名）就記成「LINE Pay 消費」這類名字，之後可以自己改
 */
object PaymentParser {
    /** [knownMerchant] 為 false：通知裡沒有店名，[merchant] 是用付款方式代替的 */
    data class Parsed(
        val amount: Double,
        val merchant: String,
        val source: String,
        val category: String,
        val knownMerchant: Boolean = true,
    )

    /** 一則系統通知：哪個 App（[appLabel] 是 App 的名字）、標題，以及內文（展開後的全文、每一行、聊天訊息） */
    data class Notice(val packageName: String, val title: String?, val lines: List<String>, val appLabel: String? = null)

    sealed interface Result {
        data class Payment(val parsed: Parsed) : Result
        data class Skipped(val reason: String) : Result
    }

    const val LINE_APP = "jp.naver.line.android"

    /**
     * 商家關鍵字（小寫比對）。同一個名字對到好幾個時用最長的那個：「uber eats」是餐飲、「uber」是交通，
     * 「apple music」是娛樂、「apple」是購物。悠遊卡、一卡通也是付款方式，不拿來判斷類別
     */
    private val categoryWords = linkedMapOf(
        "drink" to listOf(
            "星巴克", "starbucks", "路易莎", "louisa", "cama", "85度c", "85°c", "伯朗", "丹堤", "怡客", "西雅圖", "金鑛", "黑沃",
            "咖啡", "coffee", "cafe", "café", "costa", "%arabica", "blue bottle", "藍瓶",
            "50嵐", "五十嵐", "coco都可", "coco 都可", "清心福全", "清心", "可不可", "迷客夏", "milksha", "茶湯會", "一沐日", "得正",
            "麻古", "鮮茶道", "大苑子", "春水堂", "珍煮丹", "龜記", "先喝道", "老虎堂", "天仁茗茶", "歇腳亭", "日出茶太", "chatime",
            "貢茶", "茶聚", "康青龍", "再睡5分鐘", "萬波", "鶴茶樓", "圓石", "樺達", "吃茶三千", "布萊恩紅茶", "烏弄", "水巷茶弄",
            "上宇林", "茶的魔手", "comebuy", "老賴茶棧", "大茗", "八曜和茶", "teatop", "台茶", "cupetit", "yifang", "一芳",
            "珍珠奶茶", "奶茶", "紅茶", "綠茶", "果汁", "冰沙", "飲料", "手搖", "茶飲", "茶坊", "茶舖", "茶屋", "茶棧", "茶行",
        ),
        "food" to listOf(
            "麥當勞", "mcdonald", "摩斯", "mos burger", "肯德基", "kfc", "漢堡王", "burger king", "必勝客", "pizza hut",
            "達美樂", "domino", "拿坡里", "21世紀", "頂呱呱", "丹丹漢堡", "胖老爹", "拉亞", "麥味登", "美而美", "弘爺", "q burger",
            "晨間廚房", "早安美芝城", "呷尚寶", "爭鮮", "壽司郎", "sushiro", "藏壽司", "kura", "合點壽司", "鼎泰豐", "王品", "瓦城",
            "西堤", "陶板屋", "夏慕尼", "原燒", "聚北海道", "石二鍋", "12mini", "築間", "老四川", "海底撈", "千葉火鍋", "這一鍋",
            "馬辣", "乾杯", "胡同", "八方雲集", "四海遊龍", "三商巧福", "鬍鬚張", "大戶屋", "吉野家", "松屋", "すき家", "sukiya",
            "一蘭", "一風堂", "屯京", "鼎王", "繼光香香雞", "起家雞", "貴族世家", "我家牛排", "孫東寶", "饗食天堂", "饗饗", "漢來",
            "欣葉", "添好運", "點點心", "勝博殿", "銀座杏子", "薩莉亞", "saizeriya", "subway", "賽百味", "開丼", "牛角",
            "斑鳩的窩", "好丘", "鬥牛士", "悟饕", "池上便當", "金仙蝦捲", "阿宗麵線", "微熱山丘", "聖瑪莉", "mister donut",
            "krispy", "哈根達斯", "häagen", "cold stone", "31冰淇淋", "baskin", "uber eats", "ubereats", "foodpanda", "熊貓外送",
            "外送", "餐廳", "餐飲", "便當", "拉麵", "火鍋", "小吃", "食堂", "料理", "廚房", "早餐", "早午餐", "燒肉", "牛排", "丼",
            "披薩", "pizza", "burger", "漢堡", "甜點", "蛋糕", "麵包", "烘焙", "吐司", "甜甜圈", "冰淇淋", "雪花冰", "豆花", "剉冰",
            "炸雞", "雞排", "鹹酥雞", "滷味", "臭豆腐", "牛肉麵", "麵線", "水餃", "鍋貼", "湯包", "小籠包", "滷肉飯", "雞肉飯",
            "壽司", "居酒屋", "鐵板燒", "熱炒", "快炒", "自助餐", "buffet", "restaurant", "bistro", "kitchen", "bakery",
        ),
        "transport" to listOf(
            "高鐵", "thsr", "台鐵", "臺鐵", "捷運", "mrt", "metro", "北捷", "高捷", "中捷", "桃捷", "機捷", "uber", "計程車",
            "taxi", "大車隊", "55688", "yoxi", "linego", "line taxi", "中油", "cpc", "台塑石油", "全國加油", "統一精工", "福懋",
            "加油", "停車", "嘟嘟房", "俥亭", "台灣聯通", "城市車旅", "parking", "youbike", "irent", "goshare", "wemo", "客運",
            "國光", "統聯", "和欣", "葛瑪蘭", "阿羅哈", "航空", "機票", "airline", "airways", "長榮航空", "eva air", "中華航空",
            "華航", "china airlines", "星宇", "starlux", "虎航", "tigerair", "立榮", "etag", "遠通電收", "高速公路", "租車",
            "和運", "格上", "渡輪", "船票", "公車", "巴士",
        ),
        "daily" to listOf(
            "7-eleven", "7-11", "7eleven", "統一超商", "全家", "familymart", "family mart", "萊爾富", "hi-life", "hilife", "ok超商",
            "ok mart", "okmart", "美廉社", "全聯", "pxmart", "家樂福", "carrefour", "大潤發", "愛買", "好市多", "costco", "頂好",
            "wellcome", "楓康", "美聯社", "屈臣氏", "watsons", "康是美", "cosmed", "寶雅", "poya", "大創", "daiso", "小北百貨",
            "光南", "大樹藥局", "杏一", "丁丁藥局", "啄木鳥", "日藥本舖", "松本清", "matsukiyo", "唐吉訶德", "don don donki",
            "藥局", "藥妝", "超市", "超商", "便利商店", "量販", "生鮮", "市場", "中華電信", "台灣大哥大", "遠傳", "台灣之星",
            "亞太電信", "電信", "台電", "台灣電力", "自來水", "瓦斯", "天然氣", "水費", "電費", "診所", "醫院", "牙醫", "眼科",
            "醫療", "掛號", "動物醫院", "寵物", "洗衣", "理髮", "美髮", "剪髮", "快剪", "管理費",
        ),
        "shopping" to listOf(
            "uniqlo", "zara", "h&m", "lativ", "net服飾", "nike", "adidas", "new balance", "puma", "decathlon", "迪卡儂", "momo",
            "蝦皮", "shopee", "pchome", "yahoo購物", "yahoo奇摩購物", "露天", "博客來", "誠品", "金石堂", "無印良品", "muji",
            "ikea", "宜得利", "nitori", "特力屋", "hola", "新光三越", "sogo", "遠百", "遠東百貨", "微風", "京站", "統一時代", "漢神",
            "環球購物", "outlet", "三井", "百貨", "燦坤", "全國電子", "順發", "3c", "apple", "小米", "寶島眼鏡", "小林眼鏡",
            "眼鏡", "服飾", "鞋", "購物", "商城", "網購", "淘寶", "taobao", "amazon", "樂天市場", "東森購物", "生活工場",
            "家電", "書店", "文具", "玩具", "反斗城", "toys", "studio a", "神腦",
        ),
        "fun" to listOf(
            "威秀", "vieshow", "秀泰", "showtime", "國賓", "美麗華", "影城", "電影", "cinema", "netflix", "spotify", "disney",
            "kkbox", "youtube", "apple music", "icloud", "chatgpt", "openai", "steam", "playstation", "psn", "nintendo", "xbox",
            "app store", "google play", "遊戲", "ktv", "好樂迪", "錢櫃", "星聚點", "樂園", "六福村", "義大世界", "義大遊樂", "劍湖山", "麗寶樂園",
            "門票", "展覽", "博物館", "美術館", "動物園", "水族館", "健身", "運動中心", "world gym", "健身工廠", "按摩", "芳療",
            "溫泉", "飯店", "旅館", "民宿", "hotel", "klook", "kkday", "agoda", "booking.com", "airbnb", "旅行社", "演唱會",
            "kktix", "拓元", "tixcraft", "年代售票", "寬宏", "ibon售票",
        ),
        "gift" to listOf(
            "花店", "花藝", "花坊", "花束", "禮品", "禮物", "禮盒", "喜餅", "精品", "珠寶", "金飾", "周大福", "周生生", "pandora",
            "swarovski", "tiffany", "卡片",
        ),
    )

    /** 名字裡有這些字、清單上又找不到時的猜測（只看店名，不看整則通知） */
    private val nameHints = listOf(
        "drink" to Regex("茶$|飲$|咖啡|茶飲|奶茶|果汁"),
        "food" to Regex("麵|飯|鍋|餐|食|雞|粥|餃|堡|壽司|燒|丼|饅頭|包子|豆漿|早點|小館|廚|烤|炸|鴨|牛肉|排骨|羹|丸|湯|滷|串|炒|麻辣"),
        "transport" to Regex("加油站|停車場|車站|客運"),
        "daily" to Regex("藥|超市|商店|雜貨|五金|洗衣|診所|醫院"),
        "shopping" to Regex("百貨|服飾|鞋|眼鏡|書局|書店|電器|3C|購物", RegexOption.IGNORE_CASE),
        "gift" to Regex("花|禮"),
    )

    /** 缺少店名時只顯示付款方式，這類文字不拿來學習商家或配對同一筆交易。 */
    private val unnamed = PaymentMethods.names.mapValues { (id, name) ->
        when (id) {
            "card" -> "信用卡消費"
            "bank" -> "銀行扣款"
            else -> name + (if (name.last().code < 128) " 消費" else "消費")
        }
    }

    fun isPlaceholder(name: String) = name in unnamed.values || name == "未知商家" || name == "行動支付消費"

    private const val CUR = PaymentAmounts.CUR
    private val currencyAmount = Regex("""$CUR\s*[\d,]+(?:\.\d+)?|[\d,]+(?:\.\d+)?\s*(?:元|圓|TWD|NTD)""", RegexOption.IGNORE_CASE)

    private const val NAME = """[^\n，,。；;｜|【】「」]"""
    // 「商店名稱 OK超商」：完整的標籤後面空一格就是店名（LINE錢包的付款訊息就是這樣）；
    // 「商店」這種短標籤可能出現在店名裡（全家便利商店），一定要接冒號或換行
    private val labeledMerchant = Regex(
        """(?:^|[\s｜|】:：()，,。;；\]])(?:(?:商店名稱|店家名稱|店舖名稱|店鋪名稱|特約商店名稱|特約商店|特店名稱|商家名稱|商戶名稱|消費店家|消費商家|消費商店|""" +
            """消費地點|消費通路|消費特店|交易店家|交易商店|交易商家|交易特店|交易地點|交易摘要|交易對象|收款商店|收款商家|收款店家|收款方|收款單位|收款對象|付款對象|付款店家|付款商店|付款商家|merchant name)\s*(?:為\s*)?[:：]?|""" +
            """(?:商店|店家|特店|商家|商戶|通路|merchant|store|店名|地點)(?:\s*[:：]|\s+))\s*($NAME{1,60})""",
        RegexOption.IGNORE_CASE,
    )
    private val nextField = Regex(
        """\s*(?:付款後餘額|餘額|付款方式|付款工具|支付方式|付款來源|扣款帳號|卡號|卡別|卡片末|末四碼|末4碼|末碼|可用額度|交易時間|付款時間|交易日期|日期|時間|""" +
            """(?:(?:交易|消費|刷卡|本次|扣款|付款|支付|實付|實際付款)?金額)|訂單編號|交易序號|交易編號|授權編號|訂單號|實付|瞭解更多|查看更多|查看明細|line\s*pay|[。;]|""" +
            """(?:交易|付款|支付|消費|刷卡|扣款)(?:成功|完成|通知)|\s+(?:amount|date|time|reference|card\s+ending)\b).*$""", RegexOption.IGNORE_CASE,
    )
    private val tradeMerchant = Regex("""交易[:：]\s*([^\n，,。$]+?)\s*(?:$CUR|$)""", RegexOption.IGNORE_CASE)
    private val toMerchant = Regex("""(?:付款給|支付給|給)\s*($NAME{1,40})""")
    // 店名的第一個字不能是於、在、向（「於 10/27 在 全家 消費」拿掉日期後是「於 在 全家 消費」）
    private val atMerchant = Regex("""(?:於|在|向)\s*([^\s\n，,。；;｜|【】「」於在向]$NAME{0,29}?)\s*(?:(?:以|使用)(?:信用卡|簽帳金融卡|金融卡|卡片)|的)?(?:完成)?(?:付款|消費|支付|刷卡|購買|交易|結帳|扣款|扣費|簽帳|支出)""")
    private val englishMerchant = Regex("""\bat\s+([^\n,;|]{2,45}?)(?=\s+(?:for|on|with|using|amount|TWD|NT\$|card)\b|[,\n;|.]|$)""", RegexOption.IGNORE_CASE)
    /** 「您已於「八方雲集」完成付款」：引號裡的店名 */
    private val quotedMerchant = Regex("""[「『]([^」』\n]{2,30})[」』]""")
    /** 「消費新台幣120元 國內 統一超商」：金額後面接著的店名（前面可能有國內、國外） */
    private val afterAmount = Regex("""(?:$CUR\s*[\d,]+(?:\.\d+)?\s*元?|[\d,]+(?:\.\d+)?\s*元)\s*[，,]?\s*(?:於|在)?\s*(?:國內|國外|海外)?\s*($NAME{2,30})""", RegexOption.IGNORE_CASE)
    /** 找店名前先拿掉日期、時間（「於10/27 12:34在 全家 消費」） */
    private val dateTime = Regex("""(?:\d{2,4}年)?\d{1,2}月\d{1,2}日|\d{2,4}[/\-.]\d{1,2}[/\-.]\d{1,2}|\d{1,2}/\d{1,2}(?:/\d{2,4})?|\d{1,2}:\d{2}(?::\d{2})?|上午|下午|\(GMT[+\-]\d{4}\)""", RegexOption.IGNORE_CASE)
    private val bracketMerchant = Regex("""(?:$CUR\s*[\d,]+(?:\.\d+)?|[\d,]+(?:\.\d+)?\s*元)\s*[（(]\s*([^）)\n]{2,30}?)\s*[）)]""", RegexOption.IGNORE_CASE)

    /** 單獨一行時不是店名的字 */
    private val noise = Regex(
        """【[^】]*】|\[[^\]]*\]|line\s*錢包|line\s*pay(?:\s*money)?|付款完成|付款成功|消費完成|付款|授權成功|刷卡成功|支付成功|支付完成|交易成功|交易完成|消費成功|""" +
            """已付款|付款通知|消費通知|交易通知|扣款通知|刷卡通知|通知|付款|消費|$CUR\s*[\d,]+(?:\.\d+)?|[\d,]+(?:\.\d+)?\s*元|""" +
            """(?:with\s+)?(?:visa|mastercard|master|jcb|amex|銀聯)\b|[•●*·]+\s*\d{0,4}""",
        RegexOption.IGNORE_CASE,
    )
    private val notAStore = Regex(
        """您|你的|請|已|於|^在|金額|消費|付款|交易|扣款|扣費|刷卡|支出|成功|完成|用卡|愉快|留意|本月|累計|累積|異常|^元[,。 ]|^元$|^本次|^今日|^昨天|^您的|^商店$|^結帳|^款項|時間|日期|卡號|卡片|卡友|金融卡|信用卡|末[四4]碼|帳[戶號]|尾號|方式|工具|收款|可用|實付|^NT[ $\d.-]|^[-+]\d|^[\d,. ]+元|[=:]|新[台臺]幣|台幣|臺幣|餘額|點數|""" +
            """折抵|抵用|折扣|紅利|福利點|line\s*points?|^歡迎|下次再來|持卡人|聯絡客服|載具|交易後|消費後|帳單|額度|回饋|優惠|手續費|查看|明細|感謝|謝謝|銀行|序號|編號|提醒|通知|綁定|訂單|發票|驗證|授權|扣費|支付|^國[內外]$|^海外$|^國內外$|""" +
            """\d{1,2}[/:]\d{2}|\d{7,}|[•●*]{2}|[<>{}@=]|https?://|visa\b|mastercard|card ending|^line\s*(?:pay|錢包|wallet)\b|TWD\b|NTD\b|\b(?:paid|spent|purchase|transaction|amount)\b""",
        RegexOption.IGNORE_CASE,
    )
    /** 金額旁邊那一行裡，從這些欄位開始就不是店名了 */
    private val fields = Regex("""(?:付款後餘額|餘額|付款方式|付款工具|交易時間|付款時間|交易日期|日期|時間|訂單編號|交易序號|交易編號)\s*[:：]?.*$""")
    private val dateLike = Regex("""^\d{1,4}[/\-.]\d{1,2}|^[\d/\-.: ]+$""")

    /** 看商家（或整則通知）的關鍵字判斷類別：對到好幾個時用最長的那個；都沒有是 other */
    fun categorize(text: String): String {
        val m = text.lowercase()
        var best: String? = null
        var bestLen = 0
        for ((cat, words) in categoryWords) for (w in words) if (w.length > bestLen && m.contains(w)) { best = cat; bestLen = w.length }
        return best ?: "other"
    }

    /** 店名的類別：先看關鍵字，沒有的話看名字裡的字（「老王牛肉麵」→ 餐飲） */
    fun categorizeMerchant(name: String): String =
        categorize(name).takeIf { it != "other" } ?: nameHints.firstOrNull { it.second.containsMatchIn(name) }?.first ?: "other"

    fun amountOf(text: String): Double? = PaymentAmounts.read(PaymentMethods.normalize(text))

    /** 店名後面常接著金額或時間，一起切掉 */
    private fun tidy(name: String): String? =
        name.replace(nextField, "")
            .replace(Regex("""\s*(?:$CUR\s*[\d,]|[\d,]+(?:\.\d+)?\s*元|\d{1,2}:\d{2}).*$""", RegexOption.IGNORE_CASE), "")
            .trim(' ', '　', '：', ':', '-', '·', '•', '。', '.', ',', '(', ')')
            .takeIf { it.isNotEmpty() && (!dateLike.containsMatchIn(it) || it.startsWith("7-11")) }

    fun merchantOf(text: String): String? = merchantRaw(PaymentMethods.normalize(text))?.let(::cleanMerchant)?.takeIf(::looksLikeStore)

    private fun merchantRaw(text: String): String? {
        // 有標籤的最可靠；「給 X」「於 X 付款」可能抓到「給您」「於您的帳戶」，要再檢查
        for (m in labeledMerchant.findAll(text)) tidy(m.groupValues[1])?.takeIf(::looksLikeStore)?.let { return it }
        val t = text.replace(dateTime, " ")
        for (re in listOf(tradeMerchant, quotedMerchant, toMerchant, atMerchant, bracketMerchant, englishMerchant)) {
            for (m in re.findAll(t)) tidy(m.groupValues[1])?.takeIf { plausible(it) && looksLikeStore(it) }?.let { return it }
        }
        for (m in afterAmount.findAll(t)) {
            m.groupValues[1].replace(noise, " ").replace(Regex("""\s+"""), " ").let(::tidy)?.takeIf { plausible(it) && looksLikeStore(it) }?.let { return it }
        }
        return nearAmount(t)
    }

    /** 抓到的不是店名：「您」「你的帳戶」、卡號、銀行名稱這種 */
    private fun plausible(s: String) = !s.startsWith("您") && !s.startsWith("你") && !Regex("""^(?:卡號|末四碼|末4碼|帳戶|帳號|以|使用)""").containsMatchIn(s)

    /**
     * 整理店名：拿掉公司字尾（股份有限公司）、門市代號（#1234）、金流前綴（PAYPAL *、LINEPAY*），
     * 刷卡通知常見的英文代號換成大家習慣的名字（PXMART → 全聯、FAMILYMART → 全家）；中文的店名（含分店）照原樣
     */
    fun cleanMerchant(raw: String): String {
        var n = raw.trim()
        n = n.replace(Regex("""^(?:paypal|linepay|line pay|jkopay|google|apple pay|icash pay|pxpay|pluspay|ecpay|sq|sp|tst)\s*\*\s*""", RegexOption.IGNORE_CASE), "")
        n = n.replace(Regex("""\s*\*\s*"""), " ")
        n = n.replace(Regex("""\s*(?:股份有限公司|有限公司|企業社|台灣分公司|臺灣分公司|分公司)"""), " ")
        n = n.replace(Regex("""\s*#\s*\d+|\s+\d{4,}$"""), "")
        n = n.replace(Regex("""\s+"""), " ").trim(' ', '-', '_', '.', '·')
        // 只換刷卡帳單那種全大寫的代號；錢包 App 已經寫好的「Starbucks」照原樣
        if (n.none(Char::isLowerCase)) {
            val lower = n.lowercase()
            for ((codes, name) in aliases) {
                val code = codes.firstOrNull { lower.startsWith(it) } ?: continue
                // 後面接著中文的分店名就留著（「7-ELEVEN 民生門市」），英文的地名、代號就不要了
                val rest = n.substring(code.length).trim(' ', '-', '_', '.')
                return if (rest.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }) "$name $rest" else name
            }
        }
        return n
    }

    /** 刷卡通知常見的英文代號 → 中文名字 */
    private val aliases = listOf(
        listOf("pxmart", "px mart") to "全聯",
        listOf("louisa coffee") to "路易莎",
        listOf("taiwan railway") to "台鐵",
        listOf("taiwan taxi") to "台灣大車隊",
        listOf("shopee") to "蝦皮購物",
        listOf("momo shopping") to "momo 購物",
        listOf("ok mart", "okmart") to "OK超商",
        listOf("familymart", "family mart") to "全家",
        listOf("7-eleven", "7eleven", "president chain") to "7-ELEVEN",
        listOf("hi-life", "hilife") to "萊爾富",
        listOf("mcdonald") to "麥當勞",
        listOf("starbucks") to "星巴克",
        listOf("uber eats", "ubereats", "uber *eats") to "Uber Eats",
        listOf("foodpanda") to "foodpanda",
        listOf("carrefour") to "家樂福",
        listOf("costco") to "好市多",
        listOf("watsons") to "屈臣氏",
        listOf("cosmed") to "康是美",
        listOf("taipei metro", "taipei rapid") to "台北捷運",
        listOf("thsr", "taiwan high speed") to "台灣高鐵",
        listOf("netflix") to "Netflix",
        listOf("spotify") to "Spotify",
    )

    /** 沒有標籤的格式（例如「付款完成／NT$65／全家便利商店」）：金額那一行或前後一行剩下的字 */
    private fun nearAmount(text: String): String? {
        val lines = text.split('\n', '｜', '|').map { it.trim() }.filter { it.isNotEmpty() }
        val i = lines.indexOfFirst { currencyAmount.containsMatchIn(it) }
        if (i < 0) return null
        return listOfNotNull(lines[i], lines.getOrNull(i + 1), lines.getOrNull(i - 1))
            .map { it.replace(fields, "").replace(noise, " ").replace(Regex("""\s+"""), " ").trim(' ', '：', ':', '-', '·', '•') }
            .firstOrNull(::looksLikeStore)
    }

    // 交易單號、分段卡號及聯絡資料即使出現在商家欄也不作為店名。
    private val accountNumber = Regex("""(?:\d[ \-]?){9,}|[A-Z]{0,5}\d[A-Z0-9_-]{10,}""", RegexOption.IGNORE_CASE)
    private val funding = Regex("""(?:信用)?卡片|信用卡|電子支付|卡友|簽帳金融卡|付款方式|綁定卡|刷卡|金融卡|交易通知""")

    private fun looksLikeStore(s: String) = s.length in 2..60 && (s == "7-11" || s.any(Char::isLetter)) &&
        s.none { it.isISOControl() } && !notAStore.containsMatchIn(s) && !accountNumber.containsMatchIn(s) && !isPlaceholder(s) && !PaymentMethods.isBank(s) &&
        !PaymentMethods.names.values.any { it.equals(s, ignoreCase = true) }

    fun parse(text: String, hintSource: String? = null): Parsed? {
        val value = PaymentMethods.normalize(text)
        return parse(value, PaymentMethods.method(value) ?: hintSource, merchantOf(value))
    }

    private fun parse(all: String, hintSource: String?, merchant: String?): Parsed? {
        val amount = PaymentAmounts.read(all) ?: return null
        val source = hintSource ?: "other"
        return Parsed(
            amount = amount,
            merchant = merchant ?: unnamed[source] ?: "未知商家",
            source = source,
            category = merchant?.let(::categorize)?.takeIf { it != "other" } ?: categorize(all.replace(funding, "")).takeIf { it != "other" }
                ?: merchant?.let(::categorizeMerchant) ?: "other",
            knownMerchant = merchant != null,
        )
    }

    /** 解析與實際監聽共用同一條路徑，測試頁也能還原只有標題與金額的電子錢包。 */
    fun parseNotification(n: Notice): Result {
        val title = PaymentMethods.normalize(n.title.orEmpty()).take(200)
        val body = n.lines.asSequence().take(24).map(PaymentMethods::normalize)
            .filter { it.isNotEmpty() && it != title }.distinct().joinToString("\n").take(4096)
        val all = if (title.isEmpty()) body else if (body.isEmpty()) title else "$title\n$body"
        val wallet = PaymentMethods.wallet(n)
        val storeTitle = title.takeIf { wallet != null && it != n.appLabel && it !in listOf("全聯福利中心", "OPENPOINT", "有OPENPOINT真好") && !PaymentRules.hasPayment(it) &&
            !currencyAmount.containsMatchIn(it) && PaymentMethods.method(it) == null && looksLikeStore(it) }?.let(::cleanMerchant)
        PaymentRules.rejection(n, all, wallet, storeTitle)?.let { return Result.Skipped(it) }
        val source = PaymentMethods.source(n, all)
        val merchant = merchantOf(body.ifEmpty { all }) ?: storeTitle?.takeIf(::looksLikeStore)
        val p = parse(all, source, merchant) ?: return Result.Skipped(
            if (PaymentAmounts.foreignOnly(all)) "沒有明確的新台幣實付金額" else "找不到可確認的付款金額",
        )
        return Result.Payment(p)
    }

    /** 私人訊息、驗證碼不留紀錄。只保留辨識付款所需的資訊。 */
    fun looksPaymentRelated(n: Notice): Boolean {
        if (!PaymentMethods.isPaymentSender(n)) return false
        val all = PaymentMethods.normalize((listOfNotNull(n.title) + n.lines.take(24)).joinToString("\n"))
        if (PaymentRules.sensitive(all)) return false
        return PaymentMethods.wallet(n) != null || (PaymentRules.aboutMoney(all) &&
            (PaymentMethods.isMessageApp(n.packageName) || PaymentMethods.isBank(n) || currencyAmount.containsMatchIn(all)))
    }

    /** 從系統通知判斷是不是付款通知（只有標題和內文時） */
    fun parsePaymentNotification(title: String?, text: String?): Parsed? =
        (parseNotification(Notice("", title, listOfNotNull(text))) as? Result.Payment)?.parsed
}
