package com.example.domain

import com.example.data.model.AutoCategorySuggestion
import com.example.data.model.BillReminder
import com.example.data.model.CategoryBreakdown
import com.example.data.model.CategoryRule
import com.example.data.model.CategorySavingsStatus
import com.example.data.model.DailyFlowPoint
import com.example.data.model.ExportReportData
import com.example.data.model.ExportScope
import com.example.data.model.FinanceCategories
import com.example.data.model.MonthlyReport
import com.example.data.model.SavingsGoal
import com.example.data.model.SavingsStatusLevel
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import java.util.Calendar
import kotlin.math.roundToInt

data class YearMonthKey(val year: Int, val month: Int) {
    fun previous(): YearMonthKey =
        if (month == 1) YearMonthKey(year - 1, 12) else YearMonthKey(year, month - 1)

    fun next(): YearMonthKey =
        if (month == 12) YearMonthKey(year + 1, 1) else YearMonthKey(year, month + 1)

    companion object {
        fun current(): YearMonthKey {
            val cal = Calendar.getInstance()
            return YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        }

        fun fromMillis(millis: Long): YearMonthKey {
            val cal = Calendar.getInstance().apply { timeInMillis = millis }
            return YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        }
    }
}

object AutoCategorizer {
    private val builtInExpenseKeywords = listOf(
        listOf(
            "kopi", "kenangan", "janji jiwa", "fore", "tuku", "tomoro", "starbucks", "mixue", "haus",
            "chatime", "boba", "makan", "minum", "nasi", "warteg", "padang", "soto", "sate", "bakso",
            "mie", "gacoan", "ayam", "geprek", "bebek", "seafood", "ramen", "sushi", "pizza", "burger",
            "restoran", "resto", "warung", "cafe", "kafe", "gofood", "grabfood", "shopeefood",
            "kfc", "mcd", "hokben", "solaria", "richeese", "sarapan", "snack", "jajan", "cemilan",
            "roti", "bakery", "holland", "teh", "jus", "es krim", "angkringan", "pecel", "seblak",
            "dimsum", "martabak", "kuliner", "kantin"
        ) to "Makan & Minum",
        listOf(
            "bensin", "pertamina", "pertalite", "pertamax", "shell", "spbu", "ojol", "gojek", "gocar",
            "goride", "grab", "grabcar", "grabbike", "maxim", "indrive", "bluebird", "taksi", "taxi",
            "tol", "e-toll", "flazz", "brizzi", "parkir", "kereta", "kai", "krl", "commuter", "mrt",
            "lrt", "transjakarta", "jaklingko", "whoosh", "tiket", "bus", "travel", "pesawat",
            "garuda", "lion air", "citilink", "airasia", "servis motor", "servis mobil", "bengkel",
            "oli", "tambal ban", "cuci motor", "cuci mobil"
        ) to "Transportasi",
        listOf(
            "pln", "listrik", "token", "pdam", "air pdam", "tagihan air", "wifi", "internet",
            "indihome", "biznet", "myrepublic", "firstmedia", "iconnet", "telkom", "telkomsel",
            "xl", "axis", "indosat", "im3", "smartfren", "by.u", "pulsa", "kuota", "paket data",
            "bpjs", "pajak", "pbb", "stnk", "samsat", "iuran", "ipl", "sewa", "kos", "kost",
            "kontrakan", "cicilan", "angsuran", "kpr", "paylater", "spaylater", "kredivo",
            "akulaku", "asuransi"
        ) to "Tagihan & Utilitas",
        listOf(
            "shopee", "tokopedia", "tokped", "lazada", "blibli", "tiktok shop", "zalora",
            "indomaret", "alfamart", "alfamidi", "familymart", "lawson", "circle k", "superindo",
            "hypermart", "lotte", "transmart", "ranch market", "supermarket", "minimarket", "mall",
            "baju", "celana", "jaket", "sepatu", "sandal", "tas", "skincare", "kosmetik", "makeup",
            "parfum", "sociolla", "guardian", "watsons", "uniqlo", "ikea", "informa", "ace hardware",
            "mr diy", "belanja", "pasar", "elektronik", "charger", "kabel"
        ) to "Belanja",
        listOf(
            "apotek", "apotik", "k24", "kimia farma", "century", "dokter", "klinik", "puskesmas",
            "rumah sakit", "rs", "prodia", "obat", "vitamin", "suplemen", "halodoc", "alodokter",
            "gigi", "dental", "kacamata", "optik", "gym", "fitness", "olahraga", "pijat", "refleksi"
        ) to "Kesehatan",
        listOf(
            "bioskop", "xxi", "cgv", "cinepolis", "tix id", "netflix", "spotify", "youtube",
            "disney", "vidio", "viu", "apple music", "icloud", "chatgpt", "game", "steam",
            "playstation", "nintendo", "topup game", "mlbb", "valorant", "liburan", "wisata",
            "staycation", "hotel", "reddoorz", "oyo", "traveloka", "tiket.com", "agoda", "konser",
            "karaoke", "biliar", "bowling", "nongkrong", "hobi"
        ) to "Hiburan",
        listOf(
            "buku", "gramedia", "alat tulis", "atk", "fotokopi", "print", "kursus", "les", "bimbel",
            "udemy", "coursera", "kuliah", "ukt", "sekolah", "spp", "ujian", "pelatihan",
            "bootcamp", "seminar", "workshop", "sertifikasi"
        ) to "Pendidikan",
        listOf(
            "keluarga", "orang tua", "ortu", "mama", "papa", "ibu", "ayah", "anak", "istri", "suami",
            "popok", "pampers", "susu", "mainan", "perabot", "furniture", "sabun", "sampo", "shampo",
            "pasta gigi", "deterjen", "pewangi", "tisu", "galon", "aqua", "le minerale", "gas lpg",
            "elpiji", "laundry", "londri", "renovasi", "tukang", "cukur", "barbershop", "salon",
            "potong rambut", "sedekah", "infaq", "zakat", "donasi", "sumbangan", "kondangan"
        ) to "Keluarga & Rumah"
    )

    private val builtInIncomeKeywords = listOf(
        listOf("gaji", "salary", "payroll", "tunjangan", "thr", "upah") to "Gaji",
        listOf("bonus", "komisi", "insentif", "cashback", "referral") to "Bonus & Komisi",
        listOf(
            "proyek", "project", "freelance", "jasa", "jualan", "penjualan", "omzet",
            "klien", "client", "invoice", "honor", "fee"
        ) to "Usaha & Freelance",
        listOf(
            "dividen", "bunga bank", "bunga deposito", "bunga tabungan", "deposito", "reksadana",
            "bibit", "bareksa", "saham", "stockbit", "ajaib", "obligasi", "sbn", "return", "profit", "cuan"
        ) to "Investasi",
        listOf("hadiah", "angpao", "kado", "transfer masuk", "pemberian", "refund", "reimburse", "arisan") to "Hadiah"
    )

    private fun matchesKeyword(lowerNote: String, keyword: String): Boolean {
        val kw = keyword.trim().lowercase()
        if (kw.isEmpty()) return false
        return if (kw.length <= 3 && !kw.contains(' ')) {
            Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(lowerNote)
        } else {
            lowerNote.contains(kw)
        }
    }

    fun suggestFromRules(
        note: String,
        customRules: List<CategoryRule>,
        recentTransactions: List<TransactionRecord> = emptyList()
    ): AutoCategorySuggestion? {
        val lower = note.trim().lowercase()
        if (lower.length < 2) return null

        // 1. Cek aturan kustom pengguna terlebih dahulu (prioritaskan kata kunci terpanjang/terspesifik)
        val customMatch = customRules
            .filter { it.keyword.isNotBlank() }
            .sortedByDescending { it.keyword.trim().length }
            .firstOrNull { rule -> matchesKeyword(lower, rule.keyword) }
        if (customMatch != null) {
            return AutoCategorySuggestion(
                type = customMatch.parsedType,
                category = customMatch.category,
                paymentMethod = detectPaymentHint(lower),
                sourceLabel = "Instan • Aturan (${customMatch.keyword})"
            )
        }

        // 2. Cek riwayat transaksi pribadi pengguna (pembelajaran instan offline < 5 ms)
        if (recentTransactions.isNotEmpty()) {
            val historySuggestion = matchFromHistory(lower, recentTransactions)
            if (historySuggestion != null) {
                return historySuggestion
            }
        }

        // 3. Cek kamus kata kunci pemasukan
        for ((keywords, category) in builtInIncomeKeywords) {
            if (keywords.any { matchesKeyword(lower, it) }) {
                return AutoCategorySuggestion(
                    type = TransactionType.INCOME,
                    category = category,
                    paymentMethod = detectPaymentHint(lower),
                    sourceLabel = "Instan • Kamus Otomatis"
                )
            }
        }

        // 4. Cek kamus kata kunci pengeluaran
        for ((keywords, category) in builtInExpenseKeywords) {
            if (keywords.any { matchesKeyword(lower, it) }) {
                return AutoCategorySuggestion(
                    type = TransactionType.EXPENSE,
                    category = category,
                    paymentMethod = detectPaymentHint(lower),
                    sourceLabel = "Instan • Kamus Otomatis"
                )
            }
        }
        return null
    }

    private fun matchFromHistory(
        lowerQuery: String,
        recentTransactions: List<TransactionRecord>
    ): AutoCategorySuggestion? {
        val candidates = recentTransactions.asSequence()
            .filter { it.note.trim().length >= 3 && it.category.isNotBlank() }
            .take(300)
            .toList()
        if (candidates.isEmpty()) return null

        // 2a. Kecocokan persis dengan catatan transaksi sebelumnya
        val exact = candidates.firstOrNull { it.note.trim().lowercase() == lowerQuery }
        if (exact != null) {
            return AutoCategorySuggestion(
                type = exact.parsedType,
                category = exact.category,
                paymentMethod = detectPaymentHint(lowerQuery) ?: exact.paymentMethod.takeIf { it.isNotBlank() },
                sourceLabel = "Instan • Riwayat Anda"
            )
        }

        // 2b. Kecocokan nama merchant / frasa signifikan (>= 4 karakter)
        if (lowerQuery.length >= 4) {
            val phraseMatch = candidates
                .filter { tx ->
                    val histNote = tx.note.trim().lowercase()
                    histNote.length >= 4 && (lowerQuery.contains(histNote) || histNote.contains(lowerQuery))
                }
                .maxByOrNull { it.note.trim().length }
            if (phraseMatch != null) {
                return AutoCategorySuggestion(
                    type = phraseMatch.parsedType,
                    category = phraseMatch.category,
                    paymentMethod = detectPaymentHint(lowerQuery) ?: phraseMatch.paymentMethod.takeIf { it.isNotBlank() },
                    sourceLabel = "Instan • Mirip Riwayat Anda"
                )
            }
        }
        return null
    }

    private fun detectPaymentHint(lower: String): String? = when {
        matchesKeyword(lower, "qris") -> "QRIS"
        listOf("gopay", "ovo", "dana", "shopeepay", "linkaja").any { matchesKeyword(lower, it) } -> "E-Wallet"
        listOf("transfer", "bca", "mandiri", "bri", "bni", "bsi", "cimb", "jago", "seabank").any { matchesKeyword(lower, it) } -> "Transfer Bank"
        listOf("kartu", "debit", "kredit", "cc", "visa", "mastercard").any { matchesKeyword(lower, it) } -> "Kartu Kredit/Debit"
        listOf("tunai", "cash").any { matchesKeyword(lower, it) } -> "Tunai"
        else -> null
    }
}

object FinanceAnalyticsEngine {

    fun buildMonthlyReport(
        transactions: List<TransactionRecord>,
        savingsGoals: List<SavingsGoal>,
        targetMonth: YearMonthKey
    ): MonthlyReport {
        val prevMonth = targetMonth.previous()

        val monthTx = transactions.filter { isInYearMonth(it.occurredAtMillis, targetMonth) }
            .sortedByDescending { it.occurredAtMillis }
        val prevTx = transactions.filter { isInYearMonth(it.occurredAtMillis, prevMonth) }

        val totalIncome = monthTx.filter { it.parsedType == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = monthTx.filter { it.parsedType == TransactionType.EXPENSE }.sumOf { it.amount }
        val netCashflow = totalIncome - totalExpense
        val savingsRate = if (totalIncome > 0L) {
            ((totalIncome - totalExpense).toFloat() / totalIncome.toFloat() * 100f).coerceIn(-100f, 100f)
        } else {
            0f
        }

        val prevIncome = prevTx.filter { it.parsedType == TransactionType.INCOME }.sumOf { it.amount }
        val prevExpense = prevTx.filter { it.parsedType == TransactionType.EXPENSE }.sumOf { it.amount }
        val expenseChangePct = if (prevExpense > 0L) {
            ((totalExpense - prevExpense).toFloat() / prevExpense.toFloat()) * 100f
        } else null
        val totalSavedVsPrev = if (prevExpense > 0L) prevExpense - totalExpense else 0L

        val expensesThisMonth = monthTx.filter { it.parsedType == TransactionType.EXPENSE }
        val categoryBreakdowns = expensesThisMonth
            .groupBy { it.category }
            .map { (category, list) ->
                val sum = list.sumOf { it.amount }
                val pct = if (totalExpense > 0L) (sum.toFloat() / totalExpense.toFloat()) * 100f else 0f
                CategoryBreakdown(
                    category = category,
                    amount = sum,
                    percentage = pct,
                    transactionCount = list.size
                )
            }
            .sortedByDescending { it.amount }

        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, targetMonth.year)
            set(Calendar.MONTH, targetMonth.month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val byDay = monthTx.groupBy { dayOfMonth(it.occurredAtMillis) }
        val dailyFlows = (1..maxDay).map { day ->
            val dayList = byDay[day].orEmpty()
            DailyFlowPoint(
                dayOfMonth = day,
                income = dayList.filter { it.parsedType == TransactionType.INCOME }.sumOf { it.amount },
                expense = dayList.filter { it.parsedType == TransactionType.EXPENSE }.sumOf { it.amount }
            )
        }

        val prevByCat = prevTx.filter { it.parsedType == TransactionType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
        val currentByCat = expensesThisMonth
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
        val goalsByCat = savingsGoals.associateBy { it.category }

        val allRelevantCategories = (FinanceCategories.expenseCategories + prevByCat.keys + currentByCat.keys + goalsByCat.keys)
            .distinct()
            .filter { cat ->
                (prevByCat[cat] ?: 0L) > 0L || (currentByCat[cat] ?: 0L) > 0L || goalsByCat.containsKey(cat)
            }

        val savingsStatuses = allRelevantCategories.map { cat ->
            val currAmt = currentByCat[cat] ?: 0L
            val prevAmt = prevByCat[cat] ?: 0L
            val goal = goalsByCat[cat]
            val targetPct = (goal?.targetReductionPercent ?: 10L).toInt().coerceIn(0, 90)
            val customCap = goal?.customMonthlyCap

            val recommendedLimit = when {
                customCap != null && customCap > 0L -> customCap
                prevAmt > 0L -> ((prevAmt * (100 - targetPct)) / 100.0).toLong().coerceAtLeast(1L)
                else -> 0L
            }

            val remaining = if (recommendedLimit > 0L) recommendedLimit - currAmt else 0L
            val savedVsPrev = if (prevAmt > 0L) prevAmt - currAmt else 0L

            val status = when {
                recommendedLimit == 0L -> SavingsStatusLevel.TANPA_PEMBANDING
                currAmt > recommendedLimit -> SavingsStatusLevel.MELEBIHI
                currAmt >= (recommendedLimit * 0.8f).toLong() -> SavingsStatusLevel.MENDEKATI_BATAS
                else -> SavingsStatusLevel.HEMAT
            }

            CategorySavingsStatus(
                category = cat,
                currentMonthExpense = currAmt,
                prevMonthExpense = prevAmt,
                targetReductionPercent = targetPct,
                customMonthlyCap = customCap,
                recommendedLimit = recommendedLimit,
                remainingQuota = remaining,
                savedVsPrevMonth = savedVsPrev,
                status = status
            )
        }.sortedByDescending { maxOf(it.prevMonthExpense, it.currentMonthExpense) }

        return MonthlyReport(
            year = targetMonth.year,
            month = targetMonth.month,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            netCashflow = netCashflow,
            savingsRatePercent = savingsRate,
            prevMonthIncome = prevIncome,
            prevMonthExpense = prevExpense,
            expenseChangePercent = expenseChangePct,
            totalSavedVsPrevMonth = totalSavedVsPrev,
            categoryBreakdowns = categoryBreakdowns,
            dailyFlows = dailyFlows,
            savingsStatuses = savingsStatuses,
            monthTransactions = monthTx
        )
    }

    fun buildExportReport(
        allTransactions: List<TransactionRecord>,
        monthlyReport: MonthlyReport,
        scope: ExportScope,
        customStartMillis: Long,
        customEndMillis: Long
    ): ExportReportData {
        if (scope == ExportScope.SELECTED_MONTH) {
            val label = formatMonthYear(monthlyReport.year, monthlyReport.month)
            return ExportReportData(
                periodLabel = label,
                fileSlug = label.replace(" ", "_"),
                totalIncome = monthlyReport.totalIncome,
                totalExpense = monthlyReport.totalExpense,
                netCashflow = monthlyReport.netCashflow,
                savingsRatePercent = monthlyReport.savingsRatePercent,
                isMonthlyComparisonAvailable = true,
                prevMonthExpense = monthlyReport.prevMonthExpense,
                totalSavedVsPrevMonth = monthlyReport.totalSavedVsPrevMonth,
                categoryBreakdowns = monthlyReport.categoryBreakdowns,
                savingsStatuses = monthlyReport.savingsStatuses,
                transactions = monthlyReport.monthTransactions
            )
        }

        val filtered = when (scope) {
            ExportScope.ALL_TIME -> allTransactions.sortedByDescending { it.occurredAtMillis }
            ExportScope.CUSTOM_RANGE -> {
                val start = startOfDayMillis(minOf(customStartMillis, customEndMillis))
                val end = endOfDayMillis(maxOf(customStartMillis, customEndMillis))
                allTransactions
                    .filter { it.occurredAtMillis in start..end }
                    .sortedByDescending { it.occurredAtMillis }
            }
            ExportScope.SELECTED_MONTH -> monthlyReport.monthTransactions
        }

        val totalIncome = filtered.filter { it.parsedType == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = filtered.filter { it.parsedType == TransactionType.EXPENSE }.sumOf { it.amount }
        val netCashflow = totalIncome - totalExpense
        val savingsRate = if (totalIncome > 0L) {
            ((totalIncome - totalExpense).toFloat() / totalIncome.toFloat() * 100f).coerceIn(-100f, 100f)
        } else 0f

        val breakdowns = filtered
            .filter { it.parsedType == TransactionType.EXPENSE }
            .groupBy { it.category }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amount }
                val pct = if (totalExpense > 0L) (sum.toFloat() / totalExpense.toFloat()) * 100f else 0f
                CategoryBreakdown(
                    category = cat,
                    amount = sum,
                    percentage = pct,
                    transactionCount = list.size
                )
            }
            .sortedByDescending { it.amount }

        val periodLabel = when (scope) {
            ExportScope.ALL_TIME -> "Semua Data"
            ExportScope.CUSTOM_RANGE -> {
                val s = minOf(customStartMillis, customEndMillis)
                val e = maxOf(customStartMillis, customEndMillis)
                "${formatDateShort(s)} - ${formatDateShort(e)}"
            }
            ExportScope.SELECTED_MONTH -> formatMonthYear(monthlyReport.year, monthlyReport.month)
        }

        val fileSlug = when (scope) {
            ExportScope.ALL_TIME -> "Semua_Data"
            ExportScope.CUSTOM_RANGE -> {
                val s = minOf(customStartMillis, customEndMillis)
                val e = maxOf(customStartMillis, customEndMillis)
                "${dayKey(s)}_sd_${dayKey(e)}"
            }
            ExportScope.SELECTED_MONTH -> formatMonthYear(monthlyReport.year, monthlyReport.month).replace(" ", "_")
        }

        return ExportReportData(
            periodLabel = periodLabel,
            fileSlug = fileSlug,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            netCashflow = netCashflow,
            savingsRatePercent = savingsRate,
            isMonthlyComparisonAvailable = false,
            prevMonthExpense = 0L,
            totalSavedVsPrevMonth = 0L,
            categoryBreakdowns = breakdowns,
            savingsStatuses = emptyList(),
            transactions = filtered
        )
    }

    fun buildAiContext(
        report: MonthlyReport,
        bills: List<BillReminder>,
        allTransactionsCount: Int
    ): String = buildString {
        appendLine("Periode Laporan: ${formatMonthYear(report.year, report.month)}")
        appendLine("Total Transaksi Tercatat (Keseluruhan): $allTransactionsCount transaksi")
        appendLine("Total Pemasukan Bulan Ini: ${formatRupiah(report.totalIncome)}")
        appendLine("Total Pengeluaran Bulan Ini: ${formatRupiah(report.totalExpense)}")
        appendLine("Arus Kas Bersih Bulan Ini: ${formatRupiah(report.netCashflow)}")
        appendLine("Rasio Tabungan: ${report.savingsRatePercent.roundToInt()}%")
        appendLine("Total Pemasukan Bulan Lalu: ${formatRupiah(report.prevMonthIncome)}")
        appendLine("Total Pengeluaran Bulan Lalu: ${formatRupiah(report.prevMonthExpense)}")
        if (report.prevMonthExpense > 0L) {
            val deltaLabel = if (report.totalSavedVsPrevMonth >= 0L) {
                "Lebih hemat ${formatRupiah(report.totalSavedVsPrevMonth)} dibanding bulan lalu"
            } else {
                "Lebih boros ${formatRupiah(-report.totalSavedVsPrevMonth)} dibanding bulan lalu"
            }
            appendLine("Perbandingan Pengeluaran vs Bulan Lalu: $deltaLabel")
        }
        appendLine()
        appendLine("Rincian Kategori Pengeluaran Bulan Ini:")
        if (report.categoryBreakdowns.isEmpty()) {
            appendLine("- Belum ada pengeluaran di bulan ini.")
        } else {
            report.categoryBreakdowns.forEach { cat ->
                appendLine("- ${cat.category}: ${formatRupiah(cat.amount)} (${cat.percentage.roundToInt()}%, ${cat.transactionCount}x)")
            }
        }
        appendLine()
        appendLine("Status Target Hemat Per Kategori (vs Bulan Lalu):")
        if (report.savingsStatuses.isEmpty()) {
            appendLine("- Belum ada data pembanding.")
        } else {
            report.savingsStatuses.forEach { st ->
                appendLine("- ${st.category}: Bulan ini ${formatRupiah(st.currentMonthExpense)}, Bulan lalu ${formatRupiah(st.prevMonthExpense)}, Target hemat ${st.targetReductionPercent}% (Batas ${formatRupiah(st.recommendedLimit)}), Status: ${st.status.labelId}")
            }
        }
        appendLine()
        appendLine("Daftar Pengingat Tagihan Aktif:")
        val activeBills = bills.filter { !it.paid }
        if (activeBills.isEmpty()) {
            appendLine("- Tidak ada tagihan yang belum dibayar.")
        } else {
            activeBills.take(10).forEach { b ->
                val days = daysUntil(b.nextDueMillis)
                appendLine("- ${b.title}: ${formatRupiah(b.amount)}, jatuh tempo ${formatDateShort(b.nextDueMillis)} (${if (days < 0) "terlambat ${-days} hari" else "$days hari lagi"}), kategori ${b.category}")
            }
        }
        appendLine()
        appendLine("Transaksi Terbaru Bulan Ini (Maks 15):")
        if (report.monthTransactions.isEmpty()) {
            appendLine("- Tidak ada transaksi.")
        } else {
            report.monthTransactions.take(15).forEach { tx ->
                appendLine("- [${formatDateShort(tx.occurredAtMillis)}] ${tx.parsedType.labelId} | ${tx.category} | ${formatRupiah(tx.amount)} | ${tx.note.ifBlank { "-" }} (${tx.paymentMethod})")
            }
        }
    }

    private fun isInYearMonth(millis: Long, key: YearMonthKey): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.YEAR) == key.year && (cal.get(Calendar.MONTH) + 1) == key.month
    }

    private fun dayOfMonth(millis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.DAY_OF_MONTH)
    }
}
