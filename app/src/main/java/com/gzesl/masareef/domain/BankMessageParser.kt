package com.gzesl.masareef.domain

import com.gzesl.masareef.data.model.ExpenseCategory

data class ParsedBankAlert(
    val amount: Double,
    val merchant: String,
    val suggestedCategory: ExpenseCategory,
    val isExpenseTransaction: Boolean,
    val rawText: String
)

object BankMessageParser {

    private val otpKeywords = listOf(
        "رمز التحقق", "كود التحقق", "كلمة المرور", "رمز التأكيد",
        "verification code", "otp", "passcode", "one-time"
    )

    private val depositKeywords = listOf(
        "حوالة واردة", "إيداع", "راتب", "تم إيداع", "استلام حوالة",
        "credit:", "credited", "salary", "incoming transfer"
    )

    private val amountPatterns = listOf(
        Regex("""(?:بمبلغ|مبلغ|بقيمة|قيمة|amount|sar|ر\.س|ريال)[:\s]*([0-9]+(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE),
        Regex("""([0-9]+(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)\s*(?:ر\.س|ريال|sar)""", RegexOption.IGNORE_CASE)
    )

    private val merchantPatterns = listOf(
        Regex("""(?:لدى|من متجر|في متجر|من|في|إلى|لـ|at|to)[:\s]+([^\n\r،,؛;]+?)(?=\s+(?:عبر|بطاقة|فيزا|مدى|الرصيد|بتاريخ|في|الساعة|card|bal|on|via)|$|[\n\r])""", RegexOption.IGNORE_CASE)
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

    fun parse(rawInput: String): ParsedBankAlert? {
        val text = normalizeDigits(rawInput).trim()
        if (text.isBlank()) return null

        val lower = text.lowercase()
        if (otpKeywords.any { lower.contains(it) }) {
            return null
        }

        var extractedAmount: Double? = null
        for (pattern in amountPatterns) {
            val match = pattern.find(text)
            if (match != null) {
                val rawNum = match.groupValues[1].replace(",", "")
                val parsed = rawNum.toDoubleOrNull()
                if (parsed != null && parsed > 0.0) {
                    extractedAmount = parsed
                    break
                }
            }
        }

        val amount = extractedAmount ?: return null

        var merchant = ""
        for (pattern in merchantPatterns) {
            val match = pattern.find(text)
            if (match != null) {
                val candidate = match.groupValues[1]
                    .trim()
                    .trim(':', '-', '*', '"', '\'')
                if (candidate.isNotBlank() && candidate.length >= 2) {
                    merchant = candidate.take(48)
                    break
                }
            }
        }

        if (merchant.isBlank()) {
            merchant = when {
                lower.contains("سداد") || lower.contains("sadad") -> "فاتورة سداد"
                lower.contains("حوالة") || lower.contains("transfer") -> "حوالة صادرة"
                else -> "عملية شراء بنكية"
            }
        }

        val isDeposit = depositKeywords.any { lower.contains(it) } &&
            !lower.contains("صادرة") && !lower.contains("شراء") && !lower.contains("خصم")

        val category = suggestCategory(text, merchant)

        return ParsedBankAlert(
            amount = amount,
            merchant = merchant,
            suggestedCategory = category,
            isExpenseTransaction = !isDeposit,
            rawText = rawInput.trim()
        )
    }

    fun suggestCategory(text: String, merchant: String = ""): ExpenseCategory {
        val combined = "${text.lowercase()} ${merchant.lowercase()}"
        return when {
            containsAny(combined, "صيدلية", "الدواء", "النهدي", "فوندايو", "دواء", "pharmacy", "dawaa", "nahdi", "boots") ->
                ExpenseCategory.PHARMACY
            containsAny(combined, "بنزين", "الدريس", "أرامكو", "محطة", "نفط", "وقود", "سيارة", "غسيل", "petrol", "fuel", "aldrees", "aramco", "sasco", "uber", "careem") ->
                ExpenseCategory.FUEL_CAR
            containsAny(combined, "ستاربكس", "دانكن", "قهوة", "كافيه", "مطعم", "برجر", "شاورما", "ماكدونالدز", "البيك", "هرفي", "جاهز", "هنقرستيشن", "starbucks", "coffee", "cafe", "restaurant", "albaik", "hungerstation", "jahez", "kudu") ->
                ExpenseCategory.DINING_COFFEE
            containsAny(combined, "بنده", "العثيم", "التميمي", "دانوب", "لولو", "كارفور", "سوبرماركت", "بقالة", "مقاضي", "panda", "othaim", "tamimi", "danube", "carrefour", "lulu", "grocery") ->
                ExpenseCategory.GROCERIES
            containsAny(combined, "سداد", "فاتورة", "كهرباء", "مياه", "اتصالات", "stc", "mobily", "zain", "حوالة", "ايجار", "إيجار", "لطفيه", "لطيفة", "مجدي", "sadad", "bill") ->
                ExpenseCategory.OBLIGATIONS
            containsAny(combined, "أمازون", "نون", "جرير", "إكسترا", "شي إن", "ايكيا", "ملابس", "متجر", "amazon", "noon", "jarir", "extra", "shein", "ikea", "apple", "mall") ->
                ExpenseCategory.SHOPPING
            else -> ExpenseCategory.OTHER
        }
    }

    fun isLikelyBankNotification(packageName: String, title: String, text: String): Boolean {
        val knownPackages = listOf(
            "alrajhi", "alahli", "snb", "riyad", "alinma", "albilad", "anb",
            "stcpay", "stcbank", "urpay", "barq", "d360", "bsf", "sab", "sabb",
            "messages", "messaging", "mms"
        )
        val pkgLower = packageName.lowercase()
        val combined = "$title $text".lowercase()
        val hasCurrency = combined.contains("ر.س") || combined.contains("ريال") || combined.contains("sar")
        val hasTxWord = containsAny(combined, "شراء", "خصم", "حوالة", "سداد", "purchase", "pos", "transfer", "debit", "spent")
        return (knownPackages.any { pkgLower.contains(it) } || hasTxWord) && hasCurrency
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
