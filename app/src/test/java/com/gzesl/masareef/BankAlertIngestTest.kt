package com.gzesl.masareef

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.gzesl.masareef.data.local.MizanDatabase
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.repository.AlertIngestResult
import com.gzesl.masareef.data.repository.MizanRepository
import com.gzesl.masareef.domain.IgnoreReason
import com.gzesl.masareef.domain.IncomeKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BankAlertIngestTest {

    private lateinit var db: MizanDatabase
    private lateinit var repo: MizanRepository
    private val bank = "com.alrajhiretailapp"
    private val sms = "com.google.android.apps.messaging"
    private val t0 = 1_765_000_000_000L

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MizanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = MizanRepository(db.mizanDao())
        repo.ensureSeeded()
        repo.updateSettings { it.copy(autoSaveParsedNotifications = true) }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun expenses() = db.mizanDao().getAllExpensesOnce()

    @Test
    fun `stores the original notification details with the expense`() = runBlocking {
        val result = repo.recordIncomingBankAlert(bank, "الراجحي", "شراء بمبلغ 22.00 ر.س لدى STARBUCKS عبر مدى", postedAtMillis = t0)
        assertTrue(result is AlertIngestResult.Recorded)
        val saved = expenses().single()
        assertEquals(22.0, saved.amount, 0.001)
        assertEquals("Starbucks", saved.merchant)
        assertEquals(ExpenseCategory.DINING_COFFEE.name, saved.category)
        assertEquals("الراجحي", saved.notificationTitle)
        assertEquals(bank, saved.sourcePackage)
        assertEquals("شراء بمبلغ 22.00 ر.س لدى STARBUCKS عبر مدى", saved.rawMessage)
        assertEquals(t0, saved.timestampMillis)
    }

    @Test
    fun `re-posted identical notification is recorded once`() = runBlocking {
        val body = "شراء بمبلغ 64.50 ر.س من بنده عبر بطاقة *4821 الرصيد 900 ر.س"
        repo.recordIncomingBankAlert(bank, "الراجحي", body, postedAtMillis = t0)
        val second = repo.recordIncomingBankAlert(bank, "الراجحي", body, postedAtMillis = t0 + 3 * 60 * 60 * 1000L)
        assertEquals(AlertIngestResult.Duplicate, second)
        assertEquals(1, expenses().size)
    }

    @Test
    fun `same purchase reported by bank app and SMS app is recorded once`() = runBlocking {
        repo.recordIncomingBankAlert(bank, "الراجحي", "شراء بمبلغ 89.00 ر.س لدى HUNGERSTATION*ORDER 7781", postedAtMillis = t0)
        val sms1 = repo.recordIncomingBankAlert(sms, "AlRajhiBank", "Purchase SAR 89.00 at HUNGERSTATION RIYADH SA", postedAtMillis = t0 + 90_000)
        assertEquals(AlertIngestResult.Duplicate, sms1)
        assertEquals(1, expenses().size)
    }

    @Test
    fun `same amount at the same merchant later on is a new purchase`() = runBlocking {
        repo.recordIncomingBankAlert(bank, "الراجحي", "شراء بمبلغ 18 ر.س لدى Starbucks الساعة 09:10", postedAtMillis = t0)
        repo.recordIncomingBankAlert(bank, "الراجحي", "شراء بمبلغ 18 ر.س لدى Starbucks الساعة 15:40", postedAtMillis = t0 + 6 * 60 * 60 * 1000L)
        assertEquals(2, expenses().size)
    }

    @Test
    fun `declined alerts never become expenses`() = runBlocking {
        val r1 = repo.recordIncomingBankAlert(bank, "الراجحي", "عملية شراء مرفوضة بمبلغ 120 ر.س لدى نون", postedAtMillis = t0)
        val r2 = repo.recordIncomingBankAlert(bank, "Transaction declined", "Purchase SAR 55.00 at JARIR", postedAtMillis = t0)
        val r3 = repo.recordIncomingBankAlert(bank, "الراجحي", "شراء بمبلغ 40 ر.س لدى كودو", extraText = "عملية غير ناجحة", postedAtMillis = t0)
        listOf(r1, r2, r3).forEach { assertEquals(AlertIngestResult.Ignored(IgnoreReason.DECLINED), it) }
        assertTrue(expenses().isEmpty())
    }

    @Test
    fun `manual re-categorization is remembered for the merchant`() = runBlocking {
        repo.recordIncomingBankAlert(bank, "الراجحي", "شراء بمبلغ 40 ر.س لدى ABU FAHAD TRADING", postedAtMillis = t0)
        val first = expenses().single()
        assertEquals(ExpenseCategory.OTHER.name, first.category)

        repo.updateExpenseCategory(first, ExpenseCategory.DINING_COFFEE)
        repo.recordIncomingBankAlert(bank, "الراجحي", "شراء بمبلغ 55 ر.س لدى ABU FAHAD TRADING 3", postedAtMillis = t0 + 86_400_000L)
        val all = expenses()
        assertEquals(2, all.size)
        assertTrue(all.all { it.category == ExpenseCategory.DINING_COFFEE.name })
    }

    @Test
    fun `pending alerts are deduplicated too`() = runBlocking {
        repo.updateSettings { it.copy(autoSaveParsedNotifications = false) }
        val body = "شراء بمبلغ 12 ر.س لدى Kudu"
        assertTrue(repo.recordIncomingBankAlert(bank, "الراجحي", body, postedAtMillis = t0) is AlertIngestResult.Queued)
        assertEquals(AlertIngestResult.Duplicate, repo.recordIncomingBankAlert(bank, "الراجحي", body, postedAtMillis = t0 + 1000))
        val alert = db.mizanDao().getPendingAlertsOnce().single()
        repo.acceptPendingAlert(alert, ExpenseCategory.GROCERIES)
        val saved = expenses().single()
        assertEquals("الراجحي", saved.notificationTitle)
        assertEquals(body, saved.rawMessage)
        // The choice made while accepting is remembered for this merchant.
        assertEquals(ExpenseCategory.GROCERIES, repo.learnedRules()["kudu"])
    }

    @Test
    fun `clean-up removes declined and duplicate entries saved by older versions`() = runBlocking {
        val dao = db.mizanDao()
        fun notif(id: Long, raw: String, at: Long) = ExpenseEntity(
            id = id, amount = 50.0, category = "OTHER", merchant = "Panda", cycleKey = "2026-11-25",
            timestampMillis = at, source = "NOTIFICATION", rawMessage = raw
        )
        dao.insertExpense(notif(1, "شراء بمبلغ 50 ر.س لدى بنده", t0))
        dao.insertExpense(notif(2, "شراء بمبلغ 50 ر.س لدى بنده", t0 + 30_000))
        dao.insertExpense(notif(3, "عملية مرفوضة: شراء بمبلغ 50 ر.س لدى بنده", t0 + 10 * 60_000))
        dao.insertExpense(notif(4, "شراء بمبلغ 50 ر.س لدى بنده", t0 + 2 * 60 * 60_000))
        val removed = repo.cleanUpNotificationEntries()
        assertEquals(2, removed)
        assertEquals(listOf(1L, 4L), dao.getAllExpensesOnce().map { it.id }.sorted())
    }

    @Test
    fun `backup round-trip keeps learned merchant rules`() = runBlocking {
        repo.learnMerchantCategory("Abu Fahad Trading", ExpenseCategory.DINING_COFFEE)
        val json = repo.exportBackupJson()
        db.mizanDao().clearMerchantRules()
        assertTrue(repo.importBackupJson(json).isSuccess)
        assertEquals(ExpenseCategory.DINING_COFFEE, repo.learnedRules()["abu fahad trading"])
    }

    @Test
    fun `added funds are stored apart from expenses and survive a backup`() = runBlocking {
        repo.addExpense(50.0, ExpenseCategory.GROCERIES, "Panda", "", timestampMillis = t0)
        val id = repo.addIncome(200.0, "هدية", timestampMillis = t0)
        repo.addIncome(100.0, "تحويل", timestampMillis = t0 + 60_000)
        val dao = db.mizanDao()
        val cycleKey = expenses().single().cycleKey

        assertEquals(300.0, repo.totalIncomeForCycle(cycleKey), 0.01)
        assertEquals(listOf(50.0), expenses().map { it.amount })

        repo.updateIncome(id, 250.0, "هدية — العيد")
        val edited = dao.getIncomeById(id)!!
        assertEquals(250.0, edited.amount, 0.01)
        assertEquals("هدية — العيد", edited.note)
        assertEquals(cycleKey, edited.cycleKey)

        val json = repo.exportBackupJson()
        dao.clearIncomes()
        assertTrue(repo.importBackupJson(json).isSuccess)
        assertEquals(350.0, repo.totalIncomeForCycle(cycleKey), 0.01)

        repo.deleteIncome(id)
        assertEquals(100.0, repo.totalIncomeForCycle(cycleKey), 0.01)
        assertEquals(listOf(50.0), expenses().map { it.amount })
    }

    @Test
    fun `incoming credit SMS are sorted into salary, extra and per-diem without touching expenses`() = runBlocking {
        repo.updateSettings { it.copy(monthlySalary = 9000.0, paydayDay = 25) }
        fun at(day: Int, hour: Int = 9) = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, day, hour, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dao = db.mizanDao()

        // Salary by amount, arriving a day early, with no salary wording.
        val salary = repo.recordIncomingSms("AlRajhiBank", "حوالة محلية واردة\nبـSAR 9,050\nمن: HR DEPT\nإلى: *1234", at(24))
        assertTrue(salary is AlertIngestResult.IncomeRecorded)
        assertEquals(IncomeKind.SALARY, (salary as AlertIngestResult.IncomeRecorded).kind)

        // A per-diem payout that looks like a normal transfer.
        val transfer = "حوالة محلية واردة\nبـSAR 1,500\nمن: MINISTRY OF DEFENSE\nإلى: *1234"
        val first = repo.recordIncomingSms("AlRajhiBank", transfer, at(10)) as AlertIngestResult.IncomeRecorded
        assertEquals(IncomeKind.EXTRA, first.kind)
        // The same message delivered twice is stored once.
        assertEquals(AlertIngestResult.Duplicate, repo.recordIncomingSms("AlRajhiBank", transfer, at(10) + 30_000))

        val cycleKey = dao.getIncomeById(first.incomeId)!!.cycleKey
        assertEquals(1500.0, repo.totalIncomeForCycle(cycleKey), 0.01)

        // One tap moves it to الانتدابات; the balance total stays the same (no double counting).
        repo.setIncomeKind(first.incomeId, IncomeKind.PER_DIEM)
        assertEquals(IncomeKind.PER_DIEM.name, dao.getIncomeById(first.incomeId)!!.kind)
        assertEquals(1500.0, repo.totalIncomeForCycle(cycleKey), 0.01)

        // The next transfer from the same payer goes to الانتدابات by itself.
        val next = repo.recordIncomingSms(
            "AlRajhiBank", "حوالة محلية واردة\nبـSAR 750\nمن: MINISTRY OF DEFENSE\nإلى: *1234", at(12)
        ) as AlertIngestResult.IncomeRecorded
        assertEquals(IncomeKind.PER_DIEM, next.kind)
        assertEquals(2250.0, repo.totalIncomeForCycle(cycleKey), 0.01)

        // Learned income rules never leak into expense categorisation, and nothing became an expense.
        assertTrue(repo.learnedRules().keys.none { it.startsWith(MizanRepository.INCOME_RULE_PREFIX) })
        assertTrue(expenses().isEmpty())
        assertEquals(3, dao.getAllIncomesOnce().size)
        assertEquals("حوالة محلية واردة\nبـSAR 1,500\nمن: MINISTRY OF DEFENSE\nإلى: *1234", dao.getIncomeById(first.incomeId)!!.rawMessage)
    }

    @Test
    fun `receipt expenses are not doubled by the bank SMS for the same purchase`() = runBlocking {
        val receipt = "ALBAIK\nTOTAL   48.00\n14/12/2026 21:40"
        val scan = repo.scanReceiptText(receipt)
        assertEquals(48.0, scan.amount!!, 0.001)
        assertEquals(ExpenseCategory.DINING_COFFEE, scan.category)

        // Paid by card: the SMS was already recorded, so the receipt review finds it.
        repo.recordIncomingSms("AlRajhiBank", "شراء PoS\nبـSAR 48\nمن ALBAIK 12\nمدى *1234", t0)
        assertEquals(48.0, repo.findMatchingExpense(48.0, t0 + 20 * 60_000, hasTime = true)!!.amount, 0.001)
        assertEquals(null, repo.findMatchingExpense(48.0, t0 + 5 * 3_600_000L, hasTime = true))
        assertEquals(null, repo.findMatchingExpense(49.0, t0, hasTime = true))

        // Cash receipt saved first; a later SMS for the same amount is treated as the same spend.
        val later = t0 + 10 * 3_600_000L
        repo.addReceiptExpense(75.5, ExpenseCategory.FUEL_CAR, "Aldrees", "", later, "ALDREES\nTOTAL 75.50")
        assertEquals(AlertIngestResult.Duplicate, repo.recordIncomingSms("AlRajhiBank", "شراء PoS\nبـSAR 75.50\nمن ALDREES 4410", later + 5 * 60_000))
        assertEquals(2, expenses().size)

        // Scanning the same receipt photo again is recognised.
        assertEquals(75.5, repo.findSavedReceipt("ALDREES\nTOTAL 75.50")!!.amount, 0.001)
        assertEquals(MizanRepository.SOURCE_RECEIPT, expenses().first { it.amount == 75.5 }.source)
    }

    @Test
    fun `Al Rajhi PoS notifications are recorded and counted`() = runBlocking {
        repo.recordIncomingBankAlert(bank, "شراء PoS", "بـSAR 18\nمن THAMER BR\nمدى-ابل باي *1234\nفي 08/12/26 09:15", postedAtMillis = t0)
        repo.recordIncomingBankAlert(bank, "شراء PoS", "عبر:*1234;مدى-ابل باي\nبـSAR 18.50\nلدى:Yazeed re\nفي:2026-12-08 13:02", postedAtMillis = t0 + 4 * 3_600_000L)
        repo.recordIncomingBankAlert(bank, "شراء PoS", "بـ\u200FSAR\u200F 79\nمن ALDREES 4410\nمدى *1234", postedAtMillis = t0 + 6 * 3_600_000L)

        val all = expenses().sortedBy { it.timestampMillis }
        assertEquals(listOf(18.0, 18.5, 79.0), all.map { it.amount })
        assertEquals(listOf("Thamer Br", "Yazeed re", "Aldrees"), all.map { it.merchant })
        assertEquals(ExpenseCategory.FUEL_CAR.name, all.last().category)
    }

    @Test
    fun `same amount at different merchants a minute apart are two purchases`() = runBlocking {
        repo.recordIncomingBankAlert(bank, "شراء PoS", "بـSAR 18\nمن THAMER BR", postedAtMillis = t0)
        repo.recordIncomingBankAlert(bank, "شراء PoS", "بـSAR 18\nمن Yazeed re", postedAtMillis = t0 + 60_000)
        assertEquals(2, expenses().size)
    }

    @Test
    fun `purchases without a merchant name a few minutes apart are both kept`() = runBlocking {
        repo.recordIncomingBankAlert(bank, "شراء PoS", "بـSAR 25 مدى *1234 09:10", postedAtMillis = t0)
        repo.recordIncomingBankAlert(bank, "شراء PoS", "بـSAR 25 مدى *1234 09:14", postedAtMillis = t0 + 4 * 60_000)
        assertEquals(2, expenses().size)
    }

    @Test
    fun `new installs record bank notifications automatically`() {
        assertTrue(com.gzesl.masareef.data.model.BudgetSettingsEntity().autoSaveParsedNotifications)
    }

    @Test
    fun `bank SMS purchase is recorded with sender and full message`() = runBlocking {
        val body = "شراء PoS\nبـSAR 18.50\nمن THAMER BR\nمدى-ابل باي *1234"
        val result = repo.recordIncomingSms("AlRajhiBank", body, t0)
        assertTrue(result is AlertIngestResult.Recorded)
        val saved = expenses().single()
        assertEquals(18.5, saved.amount, 0.001)
        assertEquals("sms:AlRajhiBank", saved.sourcePackage)
        assertEquals(body, saved.rawMessage)
        // The same SMS delivered again is not counted twice.
        assertEquals(AlertIngestResult.Duplicate, repo.recordIncomingSms("AlRajhiBank", body, t0 + 30_000))
        assertEquals(1, expenses().size)
    }

    @Test
    fun `ads, reminders and personal numbers are never recorded`() = runBlocking {
        val results = listOf(
            repo.recordIncomingSms("Noon", "خصم 30% على كل الطلبات فوق 100 ريال", t0),
            repo.recordIncomingSms("SEC", "تذكير: موعد سداد فاتورة الكهرباء 320 ر.س", t0),
            repo.recordIncomingSms("+966501234567", "شراء PoS\nبـSAR 18\nمن THAMER BR", t0),
            repo.recordIncomingSms("AlRajhiBank", "شراء PoS مرفوضة\nبـSAR 18\nمن THAMER BR", t0)
        )
        assertEquals(
            listOf(IgnoreReason.PROMO, IgnoreReason.REMINDER, IgnoreReason.UNTRUSTED_SENDER, IgnoreReason.DECLINED),
            results.map { (it as AlertIngestResult.Ignored).reason }
        )
        assertTrue(expenses().isEmpty())
    }

    @Test
    fun `clean-up removes ads recorded by older versions`() = runBlocking {
        val dao = db.mizanDao()
        dao.insertExpense(
            ExpenseEntity(
                amount = 100.0, category = ExpenseCategory.SHOPPING.name, merchant = "Noon",
                cycleKey = "2026-11-25", timestampMillis = t0, source = "NOTIFICATION",
                rawMessage = "عروض الجمعة البيضاء: وفر 100 ريال"
            )
        )
        repo.recordIncomingSms("AlRajhiBank", "شراء PoS\nبـSAR 18\nمن THAMER BR", t0)
        repo.cleanUpNotificationEntries()
        assertEquals(listOf("Thamer Br"), expenses().map { it.merchant })
    }
}
