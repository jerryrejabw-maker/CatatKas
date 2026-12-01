package com.example

import com.example.data.model.BillRecurrence
import com.example.data.model.BillReminder
import com.example.data.model.CategorizationMode
import com.example.data.model.CategoryRule
import com.example.data.model.ExportScope
import com.example.data.model.PartnerDetailMode
import com.example.data.model.PartnerPrivacySettings
import com.example.data.model.SavingsGoal
import com.example.data.model.SavingsStatusLevel
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.domain.AutoCategorizer
import com.example.domain.CoupleAnalyticsHelper
import com.example.domain.FinanceAnalyticsEngine
import com.example.domain.YearMonthKey
import com.example.domain.dayKey
import com.example.domain.daysUntil
import com.example.domain.endOfDayMillis
import com.example.domain.formatCompactRupiah
import com.example.domain.formatDateGroupLabel
import com.example.domain.formatDateShort
import com.example.domain.formatMonthYear
import com.example.domain.formatRupiah
import com.example.domain.startOfDayMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class FinanceDomainUnitTest {

    private fun millisAt(year: Int, month: Int, day: Int, hour: Int = 10, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `formatRupiah handles positive, negative, zero, and plus sign`() {
        assertEquals("Rp 0", formatRupiah(0L))
        assertEquals("Rp 0", formatRupiah(0L, showPlusSign = true))
        assertEquals("Rp 150.000", formatRupiah(150_000L))
        assertEquals("+Rp 150.000", formatRupiah(150_000L, showPlusSign = true))
        assertEquals("-Rp 25.000", formatRupiah(-25_000L))
        assertEquals("-Rp 25.000", formatRupiah(-25_000L, showPlusSign = true))
    }

    @Test
    fun `formatCompactRupiah formats thousands, millions, and billions cleanly`() {
        assertEquals("Rp 750", formatCompactRupiah(750L))
        assertEquals("Rp 50 Rb", formatCompactRupiah(50_000L))
        assertEquals("Rp 2,5 Jt", formatCompactRupiah(2_500_000L))
        assertEquals("-Rp 1,2 M", formatCompactRupiah(-1_200_000_000L))
    }

    @Test
    fun `date formatters and YearMonthKey handle boundaries and DST transitions`() {
        assertEquals("-", formatDateShort(0L))
        assertEquals("0000-00-00", dayKey(0L))
        assertEquals("Tanpa Tanggal", formatDateGroupLabel(0L))
        assertEquals("Januari 2026", formatMonthYear(2026, 1))
        assertEquals(YearMonthKey(2025, 12), YearMonthKey(2026, 1).previous())
        assertEquals(YearMonthKey(2027, 1), YearMonthKey(2026, 12).next())

        val today = millisAt(2026, 11, 19, 14, 0)
        val yesterday = millisAt(2026, 11, 18, 9, 0)
        val tomorrow = millisAt(2026, 11, 20, 8, 0)
        assertEquals(0, daysUntil(today, today))
        assertEquals(-1, daysUntil(yesterday, today))
        assertEquals(1, daysUntil(tomorrow, today))
        assertEquals("Hari Ini", formatDateGroupLabel(today, today))
        assertEquals("Kemarin", formatDateGroupLabel(yesterday, today))

        // Verify DST spring-forward day (23-hour day in America/Los_Angeles) still returns 1 day
        val originalTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val beforeDst = millisAt(2026, 3, 8, 1, 0)
            val afterDst = millisAt(2026, 3, 9, 1, 0)
            assertEquals(1, daysUntil(afterDst, beforeDst))
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun `AutoCategorizer prioritizes longest custom rule and avoids short-word false positives`() {
        val customRules = listOf(
            CategoryRule(id = "r1", keyword = "kopi", type = TransactionType.EXPENSE.name, category = "Makan & Minum"),
            CategoryRule(id = "r2", keyword = "kopi kantor", type = TransactionType.EXPENSE.name, category = "Pendidikan")
        )

        val specific = AutoCategorizer.suggestFromRules("Beli Kopi Kantor via QRIS", customRules)
        assertNotNull(specific)
        assertEquals("Pendidikan", specific?.category)
        assertEquals("QRIS", specific?.paymentMethod)

        val builtInIncome = AutoCategorizer.suggestFromRules("Gaji Bulanan Transfer BCA", emptyList())
        assertEquals(TransactionType.INCOME, builtInIncome?.type)
        assertEquals("Gaji", builtInIncome?.category)
        assertEquals("Transfer Bank", builtInIncome?.paymentMethod)

        // Anti-false-positive checks:
        // "botol" must NOT match "tol" (Transportasi), "bunga mawar" must NOT match Investasi income
        assertNull(AutoCategorizer.suggestFromRules("Beli botol kaca", emptyList()))
        assertNull(AutoCategorizer.suggestFromRules("Beli bunga mawar", emptyList()))

        // Exact short word "tol" and "rs" still match cleanly
        val tolMatch = AutoCategorizer.suggestFromRules("Bayar tol jagorawi e-money", emptyList())
        assertEquals("Transportasi", tolMatch?.category)
        val rsMatch = AutoCategorizer.suggestFromRules("Kontrol ke RS harapan", emptyList())
        assertEquals("Kesehatan", rsMatch?.category)

        // Expanded Indonesian merchants match instantly offline
        val mixue = AutoCategorizer.suggestFromRules("Es krim Mixue via QRIS", emptyList())
        assertEquals("Makan & Minum", mixue?.category)
        assertEquals("QRIS", mixue?.paymentMethod)
        val laundry = AutoCategorizer.suggestFromRules("Bayar Laundry Kiloan", emptyList())
        assertEquals("Keluarga & Rumah", laundry?.category)

        // Personal transaction history learns custom merchants offline (< 5ms)
        val history = listOf(
            TransactionRecord(
                id = "h1",
                type = TransactionType.EXPENSE.name,
                amount = 35_000L,
                category = "Makan & Minum",
                note = "Depot Pak Kumis",
                paymentMethod = "QRIS",
                occurredAtMillis = millisAt(2026, 11, 10)
            )
        )
        val learnedExact = AutoCategorizer.suggestFromRules("depot pak kumis", emptyList(), history)
        assertNotNull(learnedExact)
        assertEquals("Makan & Minum", learnedExact?.category)
        assertEquals("QRIS", learnedExact?.paymentMethod)
        assertTrue(learnedExact?.sourceLabel?.contains("Riwayat") == true)

        val learnedSimilar = AutoCategorizer.suggestFromRules("Maksi di Depot Pak Kumis bareng tim", emptyList(), history)
        assertEquals("Makan & Minum", learnedSimilar?.category)
    }

    @Test
    fun `buildMonthlyReport computes cashflow, breakdowns, daily flows, and savings statuses`() {
        val target = YearMonthKey(2026, 2) // Feb 2026 (28 days)
        val transactions = listOf(
            // Prev month (Jan 2026): Makan 1_000_000, Belanja 500_000
            TransactionRecord(
                id = "p1", type = TransactionType.EXPENSE.name, amount = 1_000_000L,
                category = "Makan & Minum", occurredAtMillis = millisAt(2026, 1, 10)
            ),
            TransactionRecord(
                id = "p2", type = TransactionType.EXPENSE.name, amount = 500_000L,
                category = "Belanja", occurredAtMillis = millisAt(2026, 1, 15)
            ),
            // Current month (Feb 2026): Income 5_000_000, Makan 600_000, Belanja 480_000, Hiburan 200_000
            TransactionRecord(
                id = "c1", type = TransactionType.INCOME.name, amount = 5_000_000L,
                category = "Gaji", occurredAtMillis = millisAt(2026, 2, 1)
            ),
            TransactionRecord(
                id = "c2", type = TransactionType.EXPENSE.name, amount = 600_000L,
                category = "Makan & Minum", occurredAtMillis = millisAt(2026, 2, 5)
            ),
            TransactionRecord(
                id = "c3", type = TransactionType.EXPENSE.name, amount = 480_000L,
                category = "Belanja", occurredAtMillis = millisAt(2026, 2, 12)
            ),
            TransactionRecord(
                id = "c4", type = TransactionType.EXPENSE.name, amount = 200_000L,
                category = "Hiburan", occurredAtMillis = millisAt(2026, 2, 18)
            )
        )
        val goals = listOf(
            SavingsGoal(id = "g1", category = "Makan & Minum", targetReductionPercent = 20L), // limit 800k -> 600k = HEMAT
            SavingsGoal(id = "g2", category = "Belanja", targetReductionPercent = 10L) // limit 450k -> 480k = MELEBIHI
        )

        val report = FinanceAnalyticsEngine.buildMonthlyReport(transactions, goals, target)

        assertEquals(5_000_000L, report.totalIncome)
        assertEquals(1_280_000L, report.totalExpense)
        assertEquals(3_720_000L, report.netCashflow)
        assertEquals(1_500_000L, report.prevMonthExpense)
        assertEquals(220_000L, report.totalSavedVsPrevMonth)
        assertEquals(28, report.dailyFlows.size)
        assertEquals(5_000_000L, report.dailyFlows[0].income)
        assertEquals(600_000L, report.dailyFlows[4].expense)
        assertEquals("Makan & Minum", report.categoryBreakdowns.first().category)

        val makanStatus = report.savingsStatuses.first { it.category == "Makan & Minum" }
        assertEquals(800_000L, makanStatus.recommendedLimit)
        assertEquals(SavingsStatusLevel.HEMAT, makanStatus.status)

        val belanjaStatus = report.savingsStatuses.first { it.category == "Belanja" }
        assertEquals(450_000L, belanjaStatus.recommendedLimit)
        assertEquals(SavingsStatusLevel.MELEBIHI, belanjaStatus.status)

        val hiburanStatus = report.savingsStatuses.first { it.category == "Hiburan" }
        assertEquals(SavingsStatusLevel.TANPA_PEMBANDING, hiburanStatus.status)
    }

    @Test
    fun `buildExportReport supports SELECTED_MONTH, ALL_TIME, and swapped CUSTOM_RANGE inclusively`() {
        val janTx = TransactionRecord(
            id = "t1", type = TransactionType.EXPENSE.name, amount = 100_000L,
            category = "Transportasi", note = "Bensin", occurredAtMillis = millisAt(2026, 1, 10, 23, 55)
        )
        val febTx = TransactionRecord(
            id = "t2", type = TransactionType.INCOME.name, amount = 2_000_000L,
            category = "Gaji", note = "Gaji", occurredAtMillis = millisAt(2026, 2, 1, 0, 5)
        )
        val marTx = TransactionRecord(
            id = "t3", type = TransactionType.EXPENSE.name, amount = 250_000L,
            category = "Belanja", note = "Sepatu", occurredAtMillis = millisAt(2026, 3, 20, 18, 0)
        )
        val all = listOf(janTx, febTx, marTx)
        val febReport = FinanceAnalyticsEngine.buildMonthlyReport(all, emptyList(), YearMonthKey(2026, 2))

        val monthExport = FinanceAnalyticsEngine.buildExportReport(
            allTransactions = all,
            monthlyReport = febReport,
            scope = ExportScope.SELECTED_MONTH,
            customStartMillis = 0L,
            customEndMillis = 0L
        )
        assertEquals(1, monthExport.transactions.size)
        assertTrue(monthExport.isMonthlyComparisonAvailable)

        val allExport = FinanceAnalyticsEngine.buildExportReport(
            allTransactions = all,
            monthlyReport = febReport,
            scope = ExportScope.ALL_TIME,
            customStartMillis = 0L,
            customEndMillis = 0L
        )
        assertEquals(3, allExport.transactions.size)
        assertEquals("Semua Data", allExport.periodLabel)
        assertEquals(2_000_000L, allExport.totalIncome)
        assertEquals(350_000L, allExport.totalExpense)

        // Swapped start > end must still include both Jan 10 (23:55) and Feb 1 (00:05)
        val rangeExport = FinanceAnalyticsEngine.buildExportReport(
            allTransactions = all,
            monthlyReport = febReport,
            scope = ExportScope.CUSTOM_RANGE,
            customStartMillis = millisAt(2026, 2, 1, 12, 0),
            customEndMillis = millisAt(2026, 1, 10, 12, 0)
        )
        assertEquals(2, rangeExport.transactions.size)
        assertTrue(startOfDayMillis(janTx.occurredAtMillis) <= janTx.occurredAtMillis)
        assertTrue(endOfDayMillis(janTx.occurredAtMillis) >= janTx.occurredAtMillis)

        // Verify AI context includes real figures & active bills
        val aiCtx = FinanceAnalyticsEngine.buildAiContext(
            report = febReport,
            bills = listOf(
                BillReminder(
                    id = "b1", title = "WiFi Indihome", amount = 350_000L,
                    category = "Tagihan & Utilitas", nextDueMillis = millisAt(2026, 2, 25),
                    recurrence = BillRecurrence.MONTHLY.name, paid = false
                )
            ),
            allTransactionsCount = all.size
        )
        assertTrue(aiCtx.contains("Rp 2.000.000"))
        assertTrue(aiCtx.contains("WiFi Indihome"))
    }

    @Test
    fun `CoupleAnalyticsHelper prepareOwnerMirrorData strictly enforces shareIncome and SUMMARY_ONLY privacy`() {
        val txs = listOf(
            TransactionRecord(
                id = "tx_inc", type = TransactionType.INCOME.name, amount = 8_000_000L,
                category = "Gaji", note = "Gaji Rahasia", occurredAtMillis = millisAt(2026, 11, 1)
            ),
            TransactionRecord(
                id = "tx_exp1", type = TransactionType.EXPENSE.name, amount = 120_000L,
                category = "Makan & Minum", note = "Makan siang", occurredAtMillis = millisAt(2026, 11, 3)
            ),
            TransactionRecord(
                id = "tx_exp2", type = TransactionType.EXPENSE.name, amount = 80_000L,
                category = "Transportasi", note = "Bensin", occurredAtMillis = millisAt(2026, 11, 4)
            )
        )

        // Case 1: Default (SUMMARY_AND_TRANSACTIONS + shareIncome=false) -> ZERO income leaked
        val expenseOnlyMirror = CoupleAnalyticsHelper.prepareOwnerMirrorData(
            ownerUid = "alice",
            coupleId = "couple_1",
            memberUids = listOf("alice", "bob"),
            allTransactions = txs,
            detailMode = PartnerDetailMode.SUMMARY_AND_TRANSACTIONS,
            shareIncome = false
        )
        assertEquals(1, expenseOnlyMirror.monthlySummaries.size)
        assertEquals(200_000L, expenseOnlyMirror.monthlySummaries.first().totalExpense)
        assertEquals(0L, expenseOnlyMirror.monthlySummaries.first().totalIncome)
        assertEquals(false, expenseOnlyMirror.monthlySummaries.first().incomeShared)
        assertEquals(2, expenseOnlyMirror.sharedEntries.size)
        assertTrue(expenseOnlyMirror.sharedEntries.none { it.type == TransactionType.INCOME.name })

        // Case 2: SUMMARY_ONLY + shareIncome=true -> summaries include income, ZERO individual entries exported
        val summaryOnlyMirror = CoupleAnalyticsHelper.prepareOwnerMirrorData(
            ownerUid = "alice",
            coupleId = "couple_1",
            memberUids = listOf("alice", "bob"),
            allTransactions = txs,
            detailMode = PartnerDetailMode.SUMMARY_ONLY,
            shareIncome = true
        )
        assertEquals(1, summaryOnlyMirror.monthlySummaries.size)
        assertEquals(8_000_000L, summaryOnlyMirror.monthlySummaries.first().totalIncome)
        assertEquals(false, summaryOnlyMirror.monthlySummaries.first().detailShared)
        assertTrue(summaryOnlyMirror.sharedEntries.isEmpty())

        // Invite code generator always produces clean 6-char uppercase code
        val code = CoupleAnalyticsHelper.generateInviteCode()
        assertEquals(6, code.length)
        assertTrue(code.all { it in 'A'..'Z' || it in '2'..'9' })
    }

    @Test
    fun `CoupleAnalyticsHelper buildPartnerMonthlyReport computes breakdowns and respects partner privacy`() {
        val month = YearMonthKey(2026, 11)
        val txs = listOf(
            TransactionRecord(
                id = "p1", type = TransactionType.EXPENSE.name, amount = 500_000L,
                category = "Belanja", occurredAtMillis = millisAt(2026, 10, 12)
            ),
            TransactionRecord(
                id = "c1", type = TransactionType.EXPENSE.name, amount = 300_000L,
                category = "Makan & Minum", note = "Kopi", occurredAtMillis = millisAt(2026, 11, 5)
            ),
            TransactionRecord(
                id = "c2", type = TransactionType.INCOME.name, amount = 5_000_000L,
                category = "Gaji", occurredAtMillis = millisAt(2026, 11, 1)
            )
        )
        val prepared = CoupleAnalyticsHelper.prepareOwnerMirrorData(
            ownerUid = "alice",
            coupleId = "couple_1",
            memberUids = listOf("alice", "bob"),
            allTransactions = txs,
            detailMode = PartnerDetailMode.SUMMARY_AND_TRANSACTIONS,
            shareIncome = false
        )
        val partnerPrivacy = PartnerPrivacySettings(
            ownerUid = "alice",
            coupleId = "couple_1",
            memberUids = listOf("alice", "bob"),
            displayName = "Alice",
            detailMode = PartnerDetailMode.SUMMARY_AND_TRANSACTIONS.name,
            shareIncome = false
        )

        val report = CoupleAnalyticsHelper.buildPartnerMonthlyReport(
            selectedMonth = month,
            partnerSummaries = prepared.monthlySummaries,
            partnerEntries = prepared.sharedEntries,
            partnerPrivacy = partnerPrivacy
        )
        assertEquals(0L, report.totalIncome)
        assertEquals(300_000L, report.totalExpense)
        assertEquals(500_000L, report.prevMonthExpense)
        assertEquals(200_000L, report.totalSavedVsPrevMonth)
        assertEquals(1, report.monthTransactions.size)
        assertEquals("Makan & Minum", report.categoryBreakdowns.first().category)
    }
}
