package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TransactionType(val labelId: String) {
    EXPENSE("Pengeluaran"),
    INCOME("Pemasukan");

    companion object {
        fun fromRaw(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class CategorizationMode(val labelId: String) {
    MANUAL("Manual"),
    AUTO("Otomatis");

    companion object {
        fun fromRaw(raw: String?): CategorizationMode =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class BillRecurrence(val labelId: String) {
    MONTHLY("Bulanan"),
    WEEKLY("Mingguan"),
    ONCE("Sekali Bayar");

    companion object {
        fun fromRaw(raw: String?): BillRecurrence =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class ThemeMode(val labelId: String) {
    SYSTEM("Ikuti Sistem"),
    LIGHT("Mode Terang"),
    DARK("Mode Gelap");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

object FinanceCategories {
    val expenseCategories = listOf(
        "Makan & Minum",
        "Transportasi",
        "Tagihan & Utilitas",
        "Belanja",
        "Kesehatan",
        "Hiburan",
        "Pendidikan",
        "Keluarga & Rumah",
        "Lainnya"
    )

    val incomeCategories = listOf(
        "Gaji",
        "Bonus & Komisi",
        "Usaha & Freelance",
        "Investasi",
        "Hadiah",
        "Lainnya"
    )

    val paymentMethods = listOf(
        "Tunai",
        "Transfer Bank",
        "E-Wallet",
        "QRIS",
        "Kartu Kredit/Debit"
    )
}

@Keep
@IgnoreExtraProperties
data class TransactionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amount: Long = 0L,
    val category: String = "Lainnya",
    val note: String = "",
    val paymentMethod: String = "Tunai",
    val categorizationMode: String = CategorizationMode.MANUAL.name,
    val occurredAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: TransactionType get() = TransactionType.fromRaw(type)
    val parsedMode: CategorizationMode get() = CategorizationMode.fromRaw(categorizationMode)
}

@Keep
@IgnoreExtraProperties
data class BillReminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Long = 0L,
    val category: String = "Tagihan & Utilitas",
    val nextDueMillis: Long = 0L,
    val recurrence: String = BillRecurrence.MONTHLY.name,
    val paid: Boolean = false,
    val lastPaidAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRecurrence: BillRecurrence get() = BillRecurrence.fromRaw(recurrence)
}

@Keep
@IgnoreExtraProperties
data class CategoryRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val keyword: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val category: String = "Lainnya",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: TransactionType get() = TransactionType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class SavingsGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "",
    val targetReductionPercent: Long = 10L,
    val customMonthlyCap: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CategoryBreakdown(
    val category: String,
    val amount: Long,
    val percentage: Float,
    val transactionCount: Int
)

data class DailyFlowPoint(
    val dayOfMonth: Int,
    val income: Long,
    val expense: Long
)

enum class SavingsStatusLevel(val labelId: String) {
    HEMAT("Sesuai Target Hemat"),
    MENDEKATI_BATAS("Mendekati Batas"),
    MELEBIHI("Melebihi Batas"),
    TANPA_PEMBANDING("Belum Ada Data Bulan Lalu")
}

data class CategorySavingsStatus(
    val category: String,
    val currentMonthExpense: Long,
    val prevMonthExpense: Long,
    val targetReductionPercent: Int,
    val customMonthlyCap: Long?,
    val recommendedLimit: Long,
    val remainingQuota: Long,
    val savedVsPrevMonth: Long,
    val status: SavingsStatusLevel
)

data class MonthlyReport(
    val year: Int,
    val month: Int, // 1..12
    val totalIncome: Long,
    val totalExpense: Long,
    val netCashflow: Long,
    val savingsRatePercent: Float,
    val prevMonthIncome: Long,
    val prevMonthExpense: Long,
    val expenseChangePercent: Float?,
    val totalSavedVsPrevMonth: Long,
    val categoryBreakdowns: List<CategoryBreakdown>,
    val dailyFlows: List<DailyFlowPoint>,
    val savingsStatuses: List<CategorySavingsStatus>,
    val monthTransactions: List<TransactionRecord>
)

enum class ExportScope(val labelId: String) {
    SELECTED_MONTH("Bulan Ini"),
    ALL_TIME("Semua Data"),
    CUSTOM_RANGE("Rentang")
}

enum class ExportFormat(val labelId: String, val subtitleId: String) {
    PDF("PDF", "Laporan siap cetak"),
    XLSX("Excel (.xlsx)", "Workbook 2 sheet"),
    CSV("CSV", "Tabel universal"),
    GOOGLE_SHEETS("Google Sheets", "Langsung ke Drive")
}

enum class GoogleSheetsExportMode(val labelId: String) {
    UPDATE_MASTER("Perbarui Utama"),
    CREATE_NEW("Buat File Baru")
}

data class GoogleSheetsExportResult(
    val spreadsheetId: String,
    val spreadsheetUrl: String,
    val wasUpdatedExisting: Boolean
)

data class ExportReportData(
    val periodLabel: String,
    val fileSlug: String,
    val totalIncome: Long,
    val totalExpense: Long,
    val netCashflow: Long,
    val savingsRatePercent: Float,
    val isMonthlyComparisonAvailable: Boolean,
    val prevMonthExpense: Long,
    val totalSavedVsPrevMonth: Long,
    val categoryBreakdowns: List<CategoryBreakdown>,
    val savingsStatuses: List<CategorySavingsStatus>,
    val transactions: List<TransactionRecord>
)

data class AutoCategorySuggestion(
    val type: TransactionType,
    val category: String,
    val paymentMethod: String?,
    val sourceLabel: String
)

data class AiEvaluationResult(
    val healthScore: Int,
    val headline: String,
    val summary: String,
    val leakageHighlights: List<String>,
    val savingTips: List<String>,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val biometricEnabled: Boolean = false,
    val defaultCategorizationMode: CategorizationMode = CategorizationMode.MANUAL,
    val dailyBackupEnabled: Boolean = true,
    val lastBackupAtMillis: Long = 0L,
    val lastBackupPath: String = "",
    val lastBackupStatus: String = "Belum pernah dicadangkan",
    val masterSheetId: String = "",
    val masterSheetUrl: String = "",
    val masterSheetUpdatedAtMillis: Long = 0L,
    val masterSheetOwnerUid: String = ""
)

data class TransactionDraft(
    val ownerUid: String = "",
    val mode: CategorizationMode = CategorizationMode.MANUAL,
    val type: TransactionType = TransactionType.EXPENSE,
    val amountText: String = "",
    val noteText: String = "",
    val category: String = "",
    val paymentMethod: String = "",
    val updatedAtMillis: Long = 0L
) {
    val hasMeaningfulContent: Boolean
        get() = amountText.isNotBlank() || noteText.isNotBlank()
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
