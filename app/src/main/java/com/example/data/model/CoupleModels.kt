package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DashboardPerspective(val labelId: String) {
    SELF("Saya"),
    PARTNER("Pasangan")
}

enum class CoupleInviteMode(val labelId: String) {
    CODE("Kode Undangan"),
    EMAIL("Email Google");

    companion object {
        fun fromRaw(raw: String?): CoupleInviteMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CODE
    }
}

enum class CoupleInviteStatus {
    PENDING,
    ACCEPTED,
    CANCELLED;

    companion object {
        fun fromRaw(raw: String?): CoupleInviteStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class PartnerDetailMode(val labelId: String, val descriptionId: String) {
    SUMMARY_AND_TRANSACTIONS(
        labelId = "Ringkasan & Transaksi",
        descriptionId = "Pasangan melihat total kategori dan daftar transaksi (hanya baca)"
    ),
    SUMMARY_ONLY(
        labelId = "Ringkasan Saja",
        descriptionId = "Pasangan hanya melihat total pengeluaran & komposisi kategori"
    );

    companion object {
        fun fromRaw(raw: String?): PartnerDetailMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: SUMMARY_AND_TRANSACTIONS
    }
}

@Keep
@IgnoreExtraProperties
data class CoupleInvite(
    @DocumentId val id: String = "",
    val inviterUid: String = "",
    val inviterName: String = "",
    val mode: String = CoupleInviteMode.CODE.name,
    val targetEmailLower: String? = null,
    val status: String = CoupleInviteStatus.PENDING.name,
    val acceptedByUid: String? = null,
    val acceptedByName: String? = null,
    val coupleId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedMode: CoupleInviteMode get() = CoupleInviteMode.fromRaw(mode)
    val parsedStatus: CoupleInviteStatus get() = CoupleInviteStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class CoupleLink(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val uid1: String = "",
    val uid1Name: String = "",
    val uid2: String = "",
    val uid2Name: String = "",
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun partnerUid(myUid: String): String = if (uid1 == myUid) uid2 else uid1
    fun partnerName(myUid: String): String =
        (if (uid1 == myUid) uid2Name else uid1Name).ifBlank { "Pasangan" }
}

@Keep
@IgnoreExtraProperties
data class PartnerPrivacySettings(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val displayName: String = "",
    val detailMode: String = PartnerDetailMode.SUMMARY_AND_TRANSACTIONS.name,
    val shareIncome: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedDetailMode: PartnerDetailMode get() = PartnerDetailMode.fromRaw(detailMode)
}

@Keep
@IgnoreExtraProperties
data class PartnerMonthlySummary(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val year: Int = 2026,
    val month: Int = 1,
    val totalExpense: Long = 0L,
    val totalIncome: Long = 0L,
    val incomeShared: Boolean = false,
    val detailShared: Boolean = true,
    val transactionCount: Int = 0,
    val categoryTotals: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedTransactionEntry(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val coupleId: String = "",
    val memberUids: List<String> = emptyList(),
    val sourceTxId: String = "",
    val type: String = TransactionType.EXPENSE.name,
    val amount: Long = 0L,
    val category: String = "Lainnya",
    val note: String = "",
    val paymentMethod: String = "Tunai",
    val occurredAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toReadOnlyTransactionRecord(): TransactionRecord = TransactionRecord(
        id = sourceTxId.ifBlank { id },
        userId = ownerUid,
        type = type,
        amount = amount,
        category = category,
        note = note,
        paymentMethod = paymentMethod,
        categorizationMode = CategorizationMode.MANUAL.name,
        occurredAtMillis = occurredAtMillis,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

data class PartnerDashboardState(
    val isConnected: Boolean = false,
    val coupleLink: CoupleLink? = null,
    val partnerName: String = "Pasangan",
    val myPrivacy: PartnerPrivacySettings? = null,
    val partnerPrivacy: PartnerPrivacySettings? = null,
    val partnerMonthlyReport: MonthlyReport? = null,
    val partnerFilteredTransactions: List<TransactionRecord> = emptyList(),
    val partnerSharesIncome: Boolean = false,
    val partnerSharesDetails: Boolean = true,
    val incomingInvites: List<CoupleInvite> = emptyList(),
    val sentInvites: List<CoupleInvite> = emptyList()
)
