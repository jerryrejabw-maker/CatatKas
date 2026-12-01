package com.example.domain

import com.example.data.model.CategoryBreakdown
import com.example.data.model.MonthlyReport
import com.example.data.model.PartnerDetailMode
import com.example.data.model.PartnerMonthlySummary
import com.example.data.model.PartnerPrivacySettings
import com.example.data.model.SharedTransactionEntry
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType

data class PreparedMirrorData(
    val monthlySummaries: List<PartnerMonthlySummary>,
    val sharedEntries: List<SharedTransactionEntry>
)

object CoupleAnalyticsHelper {

    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generateInviteCode(length: Int = 6): String {
        val random = java.security.SecureRandom()
        return buildString(length) {
            repeat(length) {
                append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)])
            }
        }
    }

    /**
     * Prepares the exact privacy-filtered read-only mirror payload owned by [ownerUid].
     * - When [shareIncome] is false: INCOME transactions are NEVER included in entries and totalIncome is 0.
     * - When [detailMode] is SUMMARY_ONLY: [sharedEntries] is empty so zero individual notes leave the private ledger.
     */
    fun prepareOwnerMirrorData(
        ownerUid: String,
        coupleId: String,
        memberUids: List<String>,
        allTransactions: List<TransactionRecord>,
        detailMode: PartnerDetailMode,
        shareIncome: Boolean,
        maxMonths: Int = 12
    ): PreparedMirrorData {
        val visibleTransactions = if (shareIncome) {
            allTransactions
        } else {
            allTransactions.filter { it.parsedType == TransactionType.EXPENSE }
        }

        val groupedByMonth = visibleTransactions.groupBy { YearMonthKey.fromMillis(it.occurredAtMillis) }
        val sortedMonthKeys = groupedByMonth.keys
            .sortedWith(compareByDescending<YearMonthKey> { it.year }.thenByDescending { it.month })
            .take(maxMonths)

        val summaries = sortedMonthKeys.map { ym ->
            val monthTxs = groupedByMonth[ym].orEmpty()
            val expenseTxs = monthTxs.filter { it.parsedType == TransactionType.EXPENSE }
            val totalExpense = expenseTxs.sumOf { it.amount }
            val totalIncome = if (shareIncome) {
                monthTxs.filter { it.parsedType == TransactionType.INCOME }.sumOf { it.amount }
            } else {
                0L
            }
            val categoryTotals = expenseTxs
                .groupBy { it.category.ifBlank { "Lainnya" }.take(50) }
                .entries
                .sortedByDescending { entry -> entry.value.sumOf { it.amount } }
                .take(20)
                .associate { (cat, list) -> cat to list.sumOf { it.amount } }

            PartnerMonthlySummary(
                id = "${ownerUid}_${ym.year}_${ym.month}",
                ownerUid = ownerUid,
                coupleId = coupleId,
                memberUids = memberUids,
                year = ym.year,
                month = ym.month,
                totalExpense = totalExpense,
                totalIncome = totalIncome,
                incomeShared = shareIncome,
                detailShared = detailMode == PartnerDetailMode.SUMMARY_AND_TRANSACTIONS,
                transactionCount = monthTxs.size,
                categoryTotals = categoryTotals
            )
        }

        val entries = if (detailMode == PartnerDetailMode.SUMMARY_AND_TRANSACTIONS) {
            visibleTransactions
                .sortedByDescending { it.occurredAtMillis }
                .take(250)
                .filter { it.id.isNotBlank() }
                .map { tx ->
                    SharedTransactionEntry(
                        id = "${ownerUid}_${tx.id}",
                        ownerUid = ownerUid,
                        coupleId = coupleId,
                        memberUids = memberUids,
                        sourceTxId = tx.id,
                        type = tx.parsedType.name,
                        amount = tx.amount,
                        category = tx.category.ifBlank { "Lainnya" }.take(50),
                        note = tx.note.take(200),
                        paymentMethod = tx.paymentMethod.ifBlank { "Tunai" }.take(40),
                        occurredAtMillis = tx.occurredAtMillis
                    )
                }
        } else {
            emptyList()
        }

        return PreparedMirrorData(
            monthlySummaries = summaries,
            sharedEntries = entries
        )
    }

    /**
     * Builds a [MonthlyReport] for the partner from their read-only summaries and optional shared entries.
     * Respects partner's privacy settings at all times.
     */
    fun buildPartnerMonthlyReport(
        selectedMonth: YearMonthKey,
        partnerSummaries: List<PartnerMonthlySummary>,
        partnerEntries: List<SharedTransactionEntry>,
        partnerPrivacy: PartnerPrivacySettings?
    ): MonthlyReport {
        val prevMonth = selectedMonth.previous()
        val currentSummary = partnerSummaries.firstOrNull {
            it.year == selectedMonth.year && it.month == selectedMonth.month
        }
        val prevSummary = partnerSummaries.firstOrNull {
            it.year == prevMonth.year && it.month == prevMonth.month
        }

        val sharesIncome = partnerPrivacy?.shareIncome ?: currentSummary?.incomeShared ?: false
        val sharesDetails = (partnerPrivacy?.parsedDetailMode ?: if (currentSummary?.detailShared != false) {
            PartnerDetailMode.SUMMARY_AND_TRANSACTIONS
        } else {
            PartnerDetailMode.SUMMARY_ONLY
        }) == PartnerDetailMode.SUMMARY_AND_TRANSACTIONS

        val monthRecords = if (sharesDetails) {
            partnerEntries
                .map { it.toReadOnlyTransactionRecord() }
                .filter { tx ->
                    YearMonthKey.fromMillis(tx.occurredAtMillis) == selectedMonth &&
                        (sharesIncome || tx.parsedType == TransactionType.EXPENSE)
                }
                .sortedByDescending { it.occurredAtMillis }
        } else {
            emptyList()
        }

        val totalExpense = currentSummary?.totalExpense
            ?: monthRecords.filter { it.parsedType == TransactionType.EXPENSE }.sumOf { it.amount }
        val totalIncome = if (sharesIncome) {
            currentSummary?.totalIncome
                ?: monthRecords.filter { it.parsedType == TransactionType.INCOME }.sumOf { it.amount }
        } else {
            0L
        }
        val prevExpense = prevSummary?.totalExpense ?: 0L

        val breakdowns = if (currentSummary != null && currentSummary.categoryTotals.isNotEmpty()) {
            val totalForPct = totalExpense.coerceAtLeast(1L)
            currentSummary.categoryTotals.entries
                .sortedByDescending { it.value }
                .map { (cat, amt) ->
                    val count = if (sharesDetails) {
                        monthRecords.count { it.parsedType == TransactionType.EXPENSE && it.category == cat }
                            .coerceAtLeast(1)
                    } else {
                        1
                    }
                    CategoryBreakdown(
                        category = cat,
                        amount = amt,
                        percentage = (amt.toFloat() / totalForPct.toFloat()) * 100f,
                        transactionCount = count
                    )
                }
        } else {
            val exp = monthRecords.filter { it.parsedType == TransactionType.EXPENSE }
            val totalForPct = totalExpense.coerceAtLeast(1L)
            exp.groupBy { it.category }
                .entries
                .sortedByDescending { entry -> entry.value.sumOf { it.amount } }
                .map { (cat, list) ->
                    val amt = list.sumOf { it.amount }
                    CategoryBreakdown(
                        category = cat,
                        amount = amt,
                        percentage = (amt.toFloat() / totalForPct.toFloat()) * 100f,
                        transactionCount = list.size
                    )
                }
        }

        val net = totalIncome - totalExpense
        val savingsRate = if (sharesIncome && totalIncome > 0L) {
            ((net.toFloat() / totalIncome.toFloat()) * 100f).coerceIn(-100f, 100f)
        } else {
            0f
        }

        val prevIncome = if (sharesIncome) (prevSummary?.totalIncome ?: 0L) else 0L
        val expenseChangePct = if (prevExpense > 0L) {
            ((totalExpense - prevExpense).toFloat() / prevExpense.toFloat()) * 100f
        } else {
            null
        }

        val dailyFlows = if (sharesDetails && monthRecords.isNotEmpty()) {
            val cal = java.util.Calendar.getInstance()
            monthRecords.groupBy { tx ->
                cal.timeInMillis = tx.occurredAtMillis
                cal.get(java.util.Calendar.DAY_OF_MONTH)
            }.entries
                .sortedBy { it.key }
                .map { (day, list) ->
                    com.example.data.model.DailyFlowPoint(
                        dayOfMonth = day,
                        income = if (sharesIncome) {
                            list.filter { it.parsedType == TransactionType.INCOME }.sumOf { it.amount }
                        } else 0L,
                        expense = list.filter { it.parsedType == TransactionType.EXPENSE }.sumOf { it.amount }
                    )
                }
        } else {
            emptyList()
        }

        return MonthlyReport(
            year = selectedMonth.year,
            month = selectedMonth.month,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            netCashflow = net,
            savingsRatePercent = savingsRate,
            prevMonthIncome = prevIncome,
            prevMonthExpense = prevExpense,
            expenseChangePercent = expenseChangePct,
            totalSavedVsPrevMonth = prevExpense - totalExpense,
            categoryBreakdowns = breakdowns,
            dailyFlows = dailyFlows,
            savingsStatuses = emptyList(),
            monthTransactions = monthRecords
        )
    }
}
