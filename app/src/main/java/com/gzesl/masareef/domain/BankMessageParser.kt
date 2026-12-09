package com.gzesl.masareef.domain

import com.gzesl.masareef.data.model.ExpenseCategory
import java.security.MessageDigest
import java.util.Locale

data class ParsedBankAlert(
    val amount: Double,
    val merchant: String,
    val suggestedCategory: ExpenseCategory,
    val isExpenseTransaction: Boolean,
    val rawText: String
)

/** Why a bank message was not turned into an expense. */
enum class IgnoreReason(val arabicLabel: String) {
    EMPTY("الرسالة فارغة"),
    OTP("رسالة رمز تحقق وليست عملية مالية"),
    DECLINED("عملية مرفوضة أو فاشلة أو مسترجعة، لا تُحتسب كمصروف"),
    NO_AMOUNT("لم يتم العثور على مبلغ مالي صالح في النص")
}

sealed interface BankAlertAnalysis {
    data class Parsed(val alert: ParsedBankAlert) : BankAlertAnalysis
    data class Ignored(val reason: IgnoreReason) : BankAlertAnalysis
}

object BankMessageParser {

    /** Merchant names used when no real merchant could be extracted. Never learned as rules. */
    const val GENERIC_PURCHASE = "عملية شراء بنكية"
    const val GENERIC_TRANSFER = "حوالة صادرة"
    const val GENERIC_BILL = "فاتورة سداد"
    private val genericMerchants = setOf(GENERIC_PURCHASE, GENERIC_TRANSFER, GENERIC_BILL)

    private val otpKeywords = listOf(
        "رمز التحقق", "كود التحقق", "كلمة المرور", "رمز التاكيد", "رمز الدخول",
        "verification code", "otp", "passcode", "one-time", "one time password"
    )

    private val depositKeywords = listOf(
        "حواله وارده", "ايداع", "راتب", "تم ايداع", "استلام حواله", "اضافه الي حسابك",
        "credit:", "credited", "salary", "incoming transfer", "deposit"
    )

    /** Keywords that mean the transaction did not go through or was undone (normalized form). */
    private val declinedKeywords = listOf(
        "مرفوض", "رفض", "رفضت", "فشل", "فشلت", "غير ناجح", "لم تنجح", "لم تتم", "لم يتم تنفيذ",
        "تعذر", "ملغاه", "ملغي", "تم الغاء", "الغاء العمليه", "استرجاع", "مسترجع", "استرداد",
        "مسترد", "عكس العمليه", "عكس مبلغ", "رصيد غير كاف", "الرصيد غير كاف", "الرصيد لا يكفي",
        "declined", "decline", "rejected", "failed", "failure", "unsuccessful", "insufficient",
        "reversed", "reversal", "refund", "refunded", "cancelled", "canceled", "not completed",
        "voided"
    )

    /**
     * Standard footer clauses ("if you did not make this transaction, call us to reject it")
     * contain words like "رفض" without meaning the transaction itself was declined.
     */
    private val boilerplateClauses = listOf(
        Regex("""(?:اذا|ان|في حال|لو)\s+لم\s+(?:تقم|تكن|يكن)[^\n.]*"""),
        Regex("""ل(?:لاعتراض|رفض|الغاء|ايقاف|التبليغ)[^\n.]*"""),
        Regex("""if\s+(?:you\s+did\s*n[o']t|this\s+(?:was|is)\s+not|not\s+done)[^\n.]*""", RegexOption.IGNORE_CASE),
        Regex("""to\s+(?:dispute|report|block|cancel|decline)[^\n.]*""", RegexOption.IGNORE_CASE)
    )

    private const val NUMBER = """([0-9]+(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)"""

    /**
     * Currency/amount word followed by a number ("SAR 18", "بمبلغ 18", "بـSAR 18.50") or a number
     * followed by a currency ("18.50 SAR", "18 ر.س"). The Arabic preposition "بـ" may be glued to
     * the currency word, as in Al Rajhi "شراء PoS" alerts.
     */
    private val amountPatterns = listOf(
        Regex("""(?:(?<![\p{L}])|(?<=ب))(?:بمبلغ|مبلغ|بقيمة|قيمة|amount|sar|sr|ر\.س|ريال|رس)[:\s]*$NUMBER""", RegexOption.IGNORE_CASE),
        Regex("""$NUMBER\s*(?:ر\.س|ريال|(?:sar|sr|رس)(?![\p{L}]))""", RegexOption.IGNORE_CASE)
    )

    /** Invisible direction marks, zero-width characters and tatweel that banks put inside SMS text. */
    private val invisibleChars = Regex("""[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF\u0640]""")

    /** Digits unified, invisible marks and tatweel removed, non-breaking spaces made plain. */
    fun prepareForParsing(input: String): String =
        invisibleChars.replace(normalizeDigits(input), "").replace('\u00A0', ' ').replace('\u202F', ' ')

    private val amountWords = listOf("بمبلغ", "مبلغ", "بقيمه", "قيمه", "amount")

    private val balanceWords = listOf("رصيد", "الرصيد", "المتاح", "balance", "bal", "available", "avl")

    private val merchantLinePattern = Regex(
        """(?m)^\s*(?:لدى|من|المتجر|التاجر|اسم التاجر|الجهة|merchant|at|from)\s*[:：]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val merchantInlinePattern = Regex(
        """(?<![\p{L}])(?:لدى|من متجر|في متجر|من|في|الى|إلى|لـ|at|to)[:\s]+([^\n\r،,؛;]+?)(?=\s+(?:عبر|بطاقة|البطاقة|ببطاقة|فيزا|مدى|الرصيد|رصيد|بتاريخ|في|الساعة|card|bal|on|via|using)|$|[\n\r])""",
        RegexOption.IGNORE_CASE
    )

    private val notMerchantWords = setOf(
        "حسابك", "حساب", "بطاقتك", "البطاقه", "بطاقه", "رصيدك", "الحساب", "account", "your account", "card"
    )

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                '٫' -> sb.append('.')
                '٬' -> sb.append(',')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** Lowercases and unifies Arabic letter variants so keyword matching is spelling-tolerant. */
    fun normalizeForMatch(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in normalizeDigits(input).lowercase(Locale.ROOT)) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ة' -> sb.append('ه')
                'ى' -> sb.append('ي')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                'ـ', 'ً', 'ٌ', 'ٍ', 'َ', 'ُ', 'ِ', 'ّ', 'ْ' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** True when the message reports a declined, failed, cancelled, reversed or refunded transaction. */
    fun isDeclinedOrFailed(text: String): Boolean {
        var normalized = normalizeForMatch(prepareForParsing(text))
        boilerplateClauses.forEach { normalized = it.replace(normalized, " ") }
        return declinedKeywords.any { normalized.contains(it) }
    }

    fun analyze(
        rawInput: String,
        learnedRules: Map<String, ExpenseCategory> = emptyMap()
    ): BankAlertAnalysis {
        val text = prepareForParsing(rawInput).trim()
        if (text.isBlank()) return BankAlertAnalysis.Ignored(IgnoreReason.EMPTY)

        val match = normalizeForMatch(text)
        if (otpKeywords.any { match.contains(it) }) return BankAlertAnalysis.Ignored(IgnoreReason.OTP)
        if (isDeclinedOrFailed(text)) return BankAlertAnalysis.Ignored(IgnoreReason.DECLINED)

        val amount = extractAmount(text) ?: return BankAlertAnalysis.Ignored(IgnoreReason.NO_AMOUNT)

        val merchant = extractMerchant(text).ifBlank {
            when {
                match.contains("سداد") || match.contains("sadad") -> GENERIC_BILL
                match.contains("حواله") || match.contains("transfer") -> GENERIC_TRANSFER
                else -> GENERIC_PURCHASE
            }
        }

        val isDeposit = depositKeywords.any { match.contains(it) } &&
            !match.contains("صادره") && !match.contains("شراء") && !match.contains("خصم")

        return BankAlertAnalysis.Parsed(
            ParsedBankAlert(
                amount = amount,
                merchant = merchant,
                suggestedCategory = suggestCategory(text, merchant, learnedRules),
                isExpenseTransaction = !isDeposit,
                rawText = rawInput.trim()
            )
        )
    }

    /** Returns the parsed alert, or null for OTP, declined/failed, or amount-less messages. */
    fun parse(
        rawInput: String,
        learnedRules: Map<String, ExpenseCategory> = emptyMap()
    ): ParsedBankAlert? = (analyze(rawInput, learnedRules) as? BankAlertAnalysis.Parsed)?.alert

    /** True when the text contains a transaction amount (balance figures don't count). */
    fun containsAmount(text: String): Boolean = extractAmount(prepareForParsing(text)) != null

    private fun extractAmount(text: String): Double? {
        val candidates = amountPatterns
            .flatMap { pattern -> pattern.findAll(text).toList() }
            .sortedBy { it.range.first }
        for (m in candidates) {
            val lineStart = text.lastIndexOf('\n', (m.range.first - 1).coerceAtLeast(0)) + 1
            val windowStart = maxOf(lineStart, m.range.first - 20).coerceAtMost(m.range.first)
            val before = normalizeForMatch(text.substring(windowStart, m.range.first))
            val leadsWithAmountWord = amountWords.any { normalizeForMatch(m.value).startsWith(it) }
            if (!leadsWithAmountWord && balanceWords.any { before.contains(it) }) continue
            val value = m.groupValues[1].replace(",", "").toDoubleOrNull()
            if (value != null && value > 0.0) return value
        }
        return null
    }

    private fun extractMerchant(text: String): String {
        merchantLinePattern.findAll(text).forEach { m ->
            val cleaned = cleanMerchant(m.groupValues[1])
            if (isUsableMerchant(cleaned)) return cleaned
        }
        merchantInlinePattern.findAll(text).forEach { m ->
            val cleaned = cleanMerchant(m.groupValues[1])
            if (isUsableMerchant(cleaned)) return cleaned
        }
        return ""
    }

    private fun isUsableMerchant(value: String): Boolean =
        value.length >= 2 && value.any { it.isLetter() } &&
            normalizeForMatch(value) !in notMerchantWords

    private val cutAfterMarkers = Regex(
        """\s+(?:عبر|بواسطة|ببطاقة|بطاقة|بطاقه|البطاقة|البطاقه|مدى|مدي|فيزا|ماستر|الرصيد|رصيد|بتاريخ|تاريخ|الساعة|الساعه|card|via|using|bal|balance|apple\s*pay|mada|visa|mastercard|on\s+\d)(?=[\s:*]|$).*$""",
        RegexOption.IGNORE_CASE
    )
    private val boilerplateWords = setOf(
        "order", "promo", "promotion", "delivery", "online", "ecom", "e-commerce", "pos", "purchase",
        "payment", "توصيل", "عرض", "عروض", "طلب", "رقم", "اونلاين", "نقاط", "البيع", "شراء", "عمليه"
    )
    private val citySuffix = Regex(
        """[\s\-,/]+(?:riyadh|jeddah|jiddah|dammam|khobar|al\s*khobar|makkah|mecca|madinah|medina|taif|abha|tabuk|buraydah|qassim|jubail|الرياض|جدة|جده|الدمام|الخبر|مكة|مكه|المدينة|المدينه|الطائف|أبها|ابها|تبوك)(?![\p{L}]).*$""",
        RegexOption.IGNORE_CASE
    )
    private val countrySuffix = Regex("""[\s\-,.]+(?:sa|ksa|sau|saudi arabia|السعودية)\s*$""", RegexOption.IGNORE_CASE)

    /** Turns a raw merchant fragment such as "HUNGERSTATION*ORDER 8812 RIYADH SA" into "Hungerstation". */
    fun cleanMerchant(raw: String): String {
        var s = normalizeDigits(raw).lineSequence().firstOrNull().orEmpty().trim()
        // Drop a trailing sentence such as ". If you did not make this transaction..."
        Regex("""\.\s+|\s(?:إذا|اذا|يرجى|يرجي|للاستفسار|لمزيد)\s""").find(s)?.let { m ->
            if (m.range.first >= 4) s = s.substring(0, m.range.first)
        }
        s = cutAfterMarkers.replace(s, "")
        if (s.contains('*')) {
            val head = s.substringBefore('*').trim()
            if (head.length >= 2) s = head
        }
        s = s.replace(Regex("""\*+\s*\d+"""), " ")
            .replace(Regex("""#\S*"""), " ")
            .replace(Regex("""[0-9]+(?:[.,:/\-][0-9]+)*"""), " ")
            .replace(Regex("""(?:ر\.س|ريال|\bsar\b)""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""فرع\s+\S+"""), " ")
        s = s.split(Regex("""\s+""")).filterNot { normalizeForMatch(it) in boilerplateWords }.joinToString(" ")
        s = citySuffix.replace(s, "")
        s = countrySuffix.replace(s, "")
        s = s.replace(Regex("""\s+"""), " ").trim().trim(':', '-', '*', '"', '\'', '.', ',', '،', '/', '|', ' ')
        if (s.isNotEmpty() && s.none { it in '؀'..'ۿ' } && s == s.uppercase(Locale.ROOT)) {
            s = s.lowercase(Locale.ROOT).split(' ').joinToString(" ") { w ->
                w.replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
        }
        return s.take(40).trim()
    }

    /** Stable lookup key for a merchant: case, spelling variants, digits and punctuation removed. */
    fun merchantKey(merchant: String): String {
        if (merchant in genericMerchants) return ""
        return normalizeForMatch(merchant)
            .replace(Regex("""[^\p{L}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun isGenericMerchant(merchant: String): Boolean = merchant.isBlank() || merchant in genericMerchants

    private val categoryKeywords: List<Pair<ExpenseCategory, List<String>>> = listOf(
        ExpenseCategory.PHARMACY to listOf(
            "صيدليه", "صيدليات", "الدواء", "دواء", "النهدي", "nahdi", "dawaa", "pharmacy", "boots", "whites", "وايتس"
        ),
        ExpenseCategory.FUEL_CAR to listOf(
            "بنزين", "محطه", "محطات", "الدريس", "aldrees", "ساسكو", "sasco", "نفط", "naft", "بترومين", "petromin",
            "ارامكو", "aramco", "وقود", "fuel", "petrol", "gas station", "غسيل", "car wash", "تشحيم", "زيوت",
            "قطع غيار", "اوبر", "uber", "كريم", "careem", "bolt", "بولت", "jeeny", "جيني", "مواقف", "parking",
            "yelo", "يلو", "تاجير سيارات", "سياره", "mahatta", "mahattah", "petrol station", "waqood",
            "gas", "fuel station"
        ),
        ExpenseCategory.DINING_COFFEE to listOf(
            "ستاربكس", "starbucks", "دانكن", "dunkin", "قهوه", "كوفي", "coffee", "كافيه", "cafe", "café",
            "tim hortons", "تيم هورتنز", "بارنز", "barns", "dr.cafe", "دكتور كيف", "هاف مليون", "half million",
            "مطعم", "مطاعم", "restaurant", "برجر", "burger", "بيتزا", "pizza", "شاورما", "shawarma", "شاورمر",
            "كنتاكي", "kfc", "ماكدونالدز", "mcdonald", "البيك", "albaik", "هرفي", "herfy", "كودو", "kudu",
            "دومينوز", "domino", "صب واي", "subway", "maestro", "جاهز", "jahez", "هنقرستيشن", "hungerstation",
            "مرسول", "mrsool", "ذا شفز", "the chefz", "chefz", "كيتا", "keeta", "حلويات", "مخبز", "bakery",
            "rest", "resto", "rstrnt", "restaurnt", "grill", "kitchen", "broast", "بروستد", "mataam", "matam",
            "مقهي", "محمصه", "roastery", "roasters", "brew", "juice", "عصير", "عصيرات", "مندي", "mandi",
            "الرومانسيه", "romansiah", "شاورمر", "shawarmer", "فطاير", "fatayer", "كبسه", "حنيذ", "food", "foods"
        ),
        ExpenseCategory.GROCERIES to listOf(
            "بنده", "panda", "العثيم", "othaim", "التميمي", "tamimi", "الدانوب", "دانوب", "danube", "لولو", "lulu",
            "كارفور", "carrefour", "نستو", "nesto", "المزرعه", "farm superstores", "بن داود", "bin dawood",
            "مانويل", "manuel", "الرايه", "سوبرماركت", "supermarket", "هايبر", "hyper", "بقاله", "grocery",
            "مقاضي", "تموينات", "نينجا", "ninja", "اسواق", "خضار", "لحوم", "ملحمه", "market", "mart",
            "minimart", "baqala", "bakala", "tamween", "tamweenat", "سوق", "souq"
        ),
        ExpenseCategory.OBLIGATIONS to listOf(
            "سداد", "sadad", "فاتوره", "bill", "كهرباء", "electricity", "مياه", "nwc", "stc", "موبايلي", "mobily",
            "زين", "zain", "فيرجن", "virgin", "ايجار", "rent", "تامين", "insurance", "حواله", "transfer"
        ),
        ExpenseCategory.SHOPPING to listOf(
            "امازون", "amazon", "نون", "noon", "جرير", "jarir", "اكسترا", "extra", "شي ان", "shein", "ايكيا", "ikea",
            "apple", "ابل", "سنتربوينت", "centrepoint", "زارا", "zara", "h&m", "نمشي", "namshi", "ماكس", "max",
            "مول", "mall", "ملابس", "عطور", "perfume", "نايس ون", "nice one", "trendyol", "temu", "تيمو",
            "aliexpress", "متجر", "store", "ملبوسات", "mlbos", "malabis", "fashion", "boutique", "بوتيك"
        )
    )

    /**
     * Picks a category. A rule the user taught (by re-categorizing a merchant) wins over
     * the built-in keywords; [ExpenseCategory.OTHER] is only used when nothing matches.
     */
    fun suggestCategory(
        text: String,
        merchant: String = "",
        learnedRules: Map<String, ExpenseCategory> = emptyMap()
    ): ExpenseCategory {
        learnedCategoryFor(merchant, learnedRules)?.let { return it }

        val merchantNorm = normalizeForMatch(merchant)
        // Payment-method brand names ("Apple Pay", "STC Pay") say nothing about what was bought.
        val textNorm = paymentBrands.fold(normalizeForMatch(text)) { acc, brand -> acc.replace(brand, " ") }
        // Merchant name is the strongest signal, then the rest of the message.
        for (haystack in listOf(merchantNorm, "$textNorm $merchantNorm")) {
            if (haystack.isBlank()) continue
            val tokens = haystack.split(Regex("""[^\p{L}\p{N}&.]+""")).filter { it.isNotEmpty() }.toSet()
            for ((category, keywords) in categoryKeywords) {
                if (keywords.any { kw -> keywordMatches(haystack, tokens, normalizeForMatch(kw)) }) return category
            }
        }
        return ExpenseCategory.OTHER
    }

    private val paymentBrands = listOf(
        "apple pay", "google pay", "samsung pay", "stc pay", "stcpay", "stc bank", "mada pay", "ابل باي", "اس تي سي باي"
    )

    fun learnedCategoryFor(merchant: String, learnedRules: Map<String, ExpenseCategory>): ExpenseCategory? {
        if (learnedRules.isEmpty()) return null
        val key = merchantKey(merchant)
        if (key.isBlank()) return null
        learnedRules[key]?.let { return it }
        return learnedRules.entries
            .filter { (ruleKey, _) -> ruleKey.length >= 4 && (key.contains(ruleKey) || ruleKey.contains(key) && key.length >= 4) }
            .maxByOrNull { it.key.length }
            ?.value
    }

    /** Short keywords must match a whole word (optionally with the Arabic "ال" prefix) to avoid false hits. */
    private fun keywordMatches(haystack: String, tokens: Set<String>, kw: String): Boolean =
        if (kw.length >= 5 || kw.contains(' ')) {
            haystack.contains(kw)
        } else {
            kw in tokens || "ال$kw" in tokens
        }

    /** Signature of a notification's content; identical re-posts produce the same value. */
    fun notificationSignature(packageName: String, text: String): String {
        val normalized = normalizeForMatch(text).replace(Regex("""\s+"""), " ").trim()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$packageName|$normalized".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun isLikelyBankNotification(packageName: String, title: String, text: String): Boolean {
        val knownPackages = listOf(
            "alrajhi", "alahli", "snb", "riyad", "alinma", "albilad", "anb", "aljazira", "saib",
            "stcpay", "stcbank", "urpay", "barq", "d360", "bsf", "sab", "sabb", "tamara", "tabby",
            "messages", "messaging", "mms", "sms"
        )
        val pkgLower = packageName.lowercase(Locale.ROOT)
        val combined = normalizeForMatch(prepareForParsing("$title $text"))
        val hasCurrency = combined.contains("ر.س") || combined.contains("ريال") || combined.contains("sar") ||
            Regex("""(?<![\p{L}])رس(?![\p{L}])""").containsMatchIn(combined)
        val hasTxWord = listOf(
            "شراء", "خصم", "حواله", "سداد", "مدفوعات", "دفع", "مشتريات", "نقاط البيع", "مدي",
            "purchase", "pos", "transfer", "debit", "spent", "payment", "paid"
        ).any { combined.contains(it) }
        return (knownPackages.any { pkgLower.contains(it) } || hasTxWord) && hasCurrency
    }
}
