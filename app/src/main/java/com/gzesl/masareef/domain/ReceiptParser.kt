package com.gzesl.masareef.domain

import com.gzesl.masareef.data.model.ExpenseCategory
import java.util.Calendar
import java.util.Locale

/** What was read from a receipt photo. Every field can be corrected before saving. */
data class ReceiptScan(
    /** Total paid, or null when no total could be found. */
    val amount: Double?,
    val merchant: String,
    /** Date/time printed on the receipt, or null when none was found. */
    val timestampMillis: Long?,
    /** True when a time of day (not just a date) was printed. */
    val hasTime: Boolean,
    val category: ExpenseCategory,
    /** True when the amount came from a line labelled as the total (not a best guess). */
    val amountFromTotalLine: Boolean,
    val rawText: String
)

/**
 * Pulls the total, store name, date and a category out of a receipt's recognised text.
 * Works on text whose lines follow the receipt's printed rows ("TOTAL   45.00").
 */
object ReceiptParser {

    /** Labels of the final amount, strongest first. */
    private val totalLabels: List<Pair<Int, List<String>>> = listOf(
        3 to listOf(
            "grand total", "total amount", "total due", "amount due", "total payable", "net amount",
            "net total", "total incl", "total including", "total (incl", "total with vat", "total inc",
            "الاجمالي شامل", "المجموع شامل", "المبلغ المستحق", "الاجمالي المستحق", "صافي المبلغ",
            "المبلغ الاجمالي", "اجمالي المبلغ", "الصافي"
        ),
        2 to listOf("الاجمالي", "اجمالي", "المجموع", "total", "amount", "المبلغ", "balance due"),
        1 to listOf("paid", "card", "mada", "مدى", "visa", "mastercard", "المدفوع")
    )

    /** Lines that carry an amount which is not what was paid. */
    private val notTotalWords = listOf(
        "subtotal", "sub total", "sub-total", "قبل الضريبه", "before vat", "excl", "excluding",
        "vat", "tax", "ضريبه", "الضريبه", "discount", "خصم", "change", "الباقي", "المتبقي", "cash",
        "tendered", "نقدا", "items", "item count", "qty", "quantity", "الكميه", "عدد", "points", "نقاط",
        "saving", "you saved", "وفرت"
    )

    /** Words that override [notTotalWords] ("Total incl. VAT" is the total). */
    private val inclusiveWords = listOf("incl", "including", "inclusive", "شامل", "with vat")

    /** Header lines that are never the store name. */
    private val headerNoise = listOf(
        "tax invoice", "simplified", "invoice", "receipt", "فاتوره", "ضريبيه", "مبسطه", "welcome", "اهلا",
        "مرحبا", "vat", "tax", "الرقم الضريبي", "ضريبه", "tel", "phone", "هاتف", "جوال", "mobile", "cr ",
        "c.r", "سجل تجاري", "www", "http", ".com", "@", "date", "التاريخ", "time", "الوقت", "cashier",
        "الكاشير", "order", "طلب", "table", "طاوله", "branch", "فرع", "رقم", "no.", "#", "copy", "نسخه"
    )

    private val fuelWords = listOf(
        "litre", "liter", "ltr", "unleaded", "gasoline", "petrol", "diesel", "pump", "nozzle",
        "بنزين", "وقود", "ديزل", "لتر", "مضخه"
    )

    private val amountPattern =
        Regex("""(?<![\d.,/:])(\d{1,3}(?:,\d{3})+|\d{1,6})(?:[.,](\d{1,2}))?(?![\d/:])""")

    private val datePatterns = listOf(
        // 2026-12-14, 2026/12/14
        Regex("""(?<!\d)(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})(?!\d)""") to "ymd",
        // 14/12/2026, 14-12-26, 14.12.2026
        Regex("""(?<!\d)(\d{1,2})[-/.](\d{1,2})[-/.](\d{4}|\d{2})(?!\d)""") to "dmy"
    )
    private val timePattern =
        Regex("""(?<!\d)(\d{1,2}):(\d{2})(?::\d{2})?\s*(am|pm|a\.m\.|p\.m\.|ص|م)?""", RegexOption.IGNORE_CASE)

    fun parse(
        rawText: String,
        learnedRules: Map<String, ExpenseCategory> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ): ReceiptScan {
        val text = BankMessageParser.normalizeDigits(rawText).replace(' ', ' ')
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val (amount, fromTotal) = findTotal(lines)
        val merchant = findMerchant(lines)
        val (timestamp, hasTime) = findDateTime(lines, nowMillis)
        val category = categorize(text, merchant, learnedRules)

        return ReceiptScan(
            amount = amount,
            merchant = merchant,
            timestampMillis = timestamp,
            hasTime = hasTime,
            category = category,
            amountFromTotalLine = fromTotal,
            rawText = rawText.trim()
        )
    }

    private val maskedCardNumber = Regex("""[*xX#•]{2,}\s*\d+""")
    private val longNumber = Regex("""\d{7,}""")

    /** Amounts on a line; with [requireCents], only ones printed with two decimals (prices). */
    private fun amountsIn(line: String, requireCents: Boolean = false): List<Double> {
        // Dates, times, masked card numbers, phone and VAT numbers are not amounts.
        val withoutDates = datePatterns.fold(line) { acc, (p, _) -> p.replace(acc, " ") }
        val cleaned = longNumber.replace(maskedCardNumber.replace(timePattern.replace(withoutDates, " "), " "), " ")
        return amountPattern.findAll(cleaned).mapNotNull { m ->
            val whole = m.groupValues[1].replace(",", "")
            val fraction = m.groupValues[2]
            if (requireCents && fraction.length != 2) return@mapNotNull null
            (if (fraction.isEmpty()) whole else "$whole.$fraction").toDoubleOrNull()
        }.filter { it > 0.0 && it < 100_000.0 }.toList()
    }

    private fun isExcluded(norm: String): Boolean =
        notTotalWords.any { norm.contains(it) } && inclusiveWords.none { norm.contains(it) }

    /** The total: the largest amount on the strongest total line; else the largest priced amount. */
    private fun findTotal(lines: List<String>): Pair<Double?, Boolean> {
        val norms = lines.map { BankMessageParser.normalizeForMatch(it) }
        for ((_, labels) in totalLabels) {
            val found = mutableListOf<Double>()
            norms.forEachIndexed { i, norm ->
                if (labels.none { norm.contains(it) } || isExcluded(norm)) return@forEachIndexed
                val here = amountsIn(lines[i])
                when {
                    here.isNotEmpty() -> found += here.last()
                    // The value is sometimes printed on the line under its label.
                    i + 1 < lines.size && !isExcluded(norms[i + 1]) -> amountsIn(lines[i + 1]).lastOrNull()?.let { found += it }
                }
            }
            if (found.isNotEmpty()) return found.max() to true
        }
        val priced = lines.indices
            .filterNot { isExcluded(norms[it]) }
            .flatMap { amountsIn(lines[it], requireCents = true) }
        return priced.maxOrNull() to false
    }

    private fun findMerchant(lines: List<String>): String {
        for (line in lines.take(8)) {
            val norm = BankMessageParser.normalizeForMatch(line)
            val letters = line.count { it.isLetter() }
            if (letters < 3) continue
            if (line.count { it.isDigit() } > letters) continue
            if (headerNoise.any { norm.contains(it) }) continue
            return tidyName(line)
        }
        return ""
    }

    private fun tidyName(line: String): String {
        val trimmed = line.trim(' ', '-', '*', '=', '.', ':', '|').replace(Regex("""\s{2,}"""), " ")
        val latinLetters = trimmed.filter { it in 'A'..'Z' || it in 'a'..'z' }
        val shouted = latinLetters.isNotEmpty() && latinLetters.all { it.isUpperCase() }
        val name = if (shouted) {
            trimmed.lowercase(Locale.ROOT).split(' ').joinToString(" ") { w ->
                w.replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
        } else trimmed
        return name.take(40).trim()
    }

    /** Date (and time, when printed) within the last 400 days and not in the future. */
    private fun findDateTime(lines: List<String>, nowMillis: Long): Pair<Long?, Boolean> {
        for (line in lines) {
            for ((pattern, order) in datePatterns) {
                val m = pattern.find(line) ?: continue
                val (a, b, c) = m.destructured
                var year: Int
                var month: Int
                var day: Int
                if (order == "ymd") {
                    year = a.toInt(); month = b.toInt(); day = c.toInt()
                } else {
                    day = a.toInt(); month = b.toInt(); year = c.toInt()
                    if (year < 100) year += 2000
                    // Day/month order is the norm; swap only when it cannot be right.
                    if (month > 12 && day <= 12) { val t = day; day = month; month = t }
                }
                if (month !in 1..12 || day !in 1..31 || year !in 2000..2100) continue
                val cal = Calendar.getInstance().apply {
                    clear()
                    set(year, month - 1, day, 12, 0, 0)
                }
                if (cal.get(Calendar.DAY_OF_MONTH) != day) continue
                val time = timePattern.find(line) ?: lines.firstNotNullOfOrNull { timePattern.find(it) }
                var hasTime = false
                if (time != null) {
                    var hour = time.groupValues[1].toInt()
                    val minute = time.groupValues[2].toInt()
                    val suffix = time.groupValues[3].lowercase(Locale.ROOT)
                    val pm = suffix.startsWith("p") || suffix == "م"
                    val am = suffix.startsWith("a") || suffix == "ص"
                    if (pm && hour < 12) hour += 12
                    if (am && hour == 12) hour = 0
                    if (hour in 0..23 && minute in 0..59) {
                        cal.set(Calendar.HOUR_OF_DAY, hour)
                        cal.set(Calendar.MINUTE, minute)
                        hasTime = true
                    }
                }
                val millis = cal.timeInMillis
                val endOfToday = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59)
                }.timeInMillis
                if (millis > endOfToday || millis < nowMillis - 400L * 86_400_000L) continue
                return millis to hasTime
            }
        }
        return null to false
    }

    private fun categorize(
        text: String,
        merchant: String,
        learnedRules: Map<String, ExpenseCategory>
    ): ExpenseCategory {
        val suggested = BankMessageParser.suggestCategory(text, merchant, learnedRules)
        if (suggested != ExpenseCategory.OTHER) return suggested
        val norm = BankMessageParser.normalizeForMatch(text)
        return if (fuelWords.any { norm.contains(it) }) ExpenseCategory.FUEL_CAR else ExpenseCategory.OTHER
    }
}
