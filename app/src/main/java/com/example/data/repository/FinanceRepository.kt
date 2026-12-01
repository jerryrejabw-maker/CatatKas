package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.BillRecurrence
import com.example.data.model.BillReminder
import com.example.data.model.CategorizationMode
import com.example.data.model.CategoryRule
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar

data class BackupSnapshotBundle(
    val userId: String,
    val transactions: List<TransactionRecord>,
    val bills: List<BillReminder>,
    val rules: List<CategoryRule>,
    val savingsGoals: List<SavingsGoal>
)

class FinanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireMatchingUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
        check(uid == expectedUserId) { "Sesi pengguna berubah; operasi dibatalkan demi keamanan." }
        return uid
    }

    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> = flow {
        val path = "users/$userId/transactions"
        emitAll(
            db.collection("users").document(userId).collection("transactions")
                .orderBy("occurredAtMillis", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TransactionRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBills(userId: String): Flow<List<BillReminder>> = flow {
        val path = "users/$userId/bills"
        emitAll(
            db.collection("users").document(userId).collection("bills")
                .orderBy("nextDueMillis", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BillReminder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCategoryRules(userId: String): Flow<List<CategoryRule>> = flow {
        val path = "users/$userId/category_rules"
        emitAll(
            db.collection("users").document(userId).collection("category_rules")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CategoryRule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSavingsGoals(userId: String): Flow<List<SavingsGoal>> = flow {
        val path = "users/$userId/savings_goals"
        emitAll(
            db.collection("users").document(userId).collection("savings_goals")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavingsGoal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTransaction(
        userId: String,
        existingId: String?,
        type: TransactionType,
        amount: Long,
        category: String,
        note: String,
        paymentMethod: String,
        mode: CategorizationMode,
        occurredAtMillis: Long
    ): Result<Unit> {
        val cleanCategory = category.trim().take(50)
        val cleanNote = note.trim().take(200)
        val cleanPayment = paymentMethod.trim().take(40)
        val basePath = "users/$userId/transactions"
        var docPath = basePath

        return try {
            val uid = requireMatchingUserId(userId)
            require(amount in 1L..1_000_000_000_000L) { "Nominal harus antara Rp 1 hingga Rp 1 triliun." }
            require(cleanCategory.isNotEmpty()) { "Kategori tidak boleh kosong." }
            require(cleanPayment.isNotEmpty()) { "Metode pembayaran tidak boleh kosong." }
            require(occurredAtMillis > 0L) { "Waktu transaksi tidak valid." }

            val colRef = db.collection("users").document(uid).collection("transactions")
            if (existingId.isNullOrBlank()) {
                val docRef = colRef.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "type" to type.name,
                    "amount" to amount,
                    "category" to cleanCategory,
                    "note" to cleanNote,
                    "paymentMethod" to cleanPayment,
                    "categorizationMode" to mode.name,
                    "occurredAtMillis" to occurredAtMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val docRef = colRef.document(existingId)
                docPath = docRef.path
                val updates = mapOf(
                    "type" to type.name,
                    "amount" to amount,
                    "category" to cleanCategory,
                    "note" to cleanNote,
                    "paymentMethod" to cleanPayment,
                    "categorizationMode" to mode.name,
                    "occurredAtMillis" to occurredAtMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(userId: String, transactionId: String): Result<Unit> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(transactionId.isNotBlank()) { "ID transaksi kosong." }
            db.collection("users").document(uid).collection("transactions")
                .document(transactionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveBill(
        userId: String,
        existingId: String?,
        title: String,
        amount: Long,
        category: String,
        nextDueMillis: Long,
        recurrence: BillRecurrence
    ): Result<Unit> {
        val cleanTitle = title.trim().take(80)
        val cleanCategory = category.trim().take(50)
        var docPath = "users/$userId/bills"

        return try {
            val uid = requireMatchingUserId(userId)
            require(cleanTitle.isNotEmpty()) { "Judul tagihan tidak boleh kosong." }
            require(amount in 1L..1_000_000_000_000L) { "Nominal tagihan tidak valid." }
            require(cleanCategory.isNotEmpty()) { "Kategori tagihan wajib diisi." }
            require(nextDueMillis > 0L) { "Tanggal jatuh tempo tidak valid." }

            val colRef = db.collection("users").document(uid).collection("bills")
            if (existingId.isNullOrBlank()) {
                val docRef = colRef.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "amount" to amount,
                    "category" to cleanCategory,
                    "nextDueMillis" to nextDueMillis,
                    "recurrence" to recurrence.name,
                    "paid" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val docRef = colRef.document(existingId)
                docPath = docRef.path
                val updates = mapOf(
                    "title" to cleanTitle,
                    "amount" to amount,
                    "category" to cleanCategory,
                    "nextDueMillis" to nextDueMillis,
                    "recurrence" to recurrence.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun markBillPaid(
        userId: String,
        bill: BillReminder,
        alsoRecordExpense: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/bills/${bill.id}"
        return try {
            val uid = requireMatchingUserId(userId)
            require(bill.id.isNotBlank()) { "ID tagihan kosong." }
            val nowMillis = System.currentTimeMillis()
            val billRef = db.collection("users").document(uid).collection("bills").document(bill.id)

            val updates = when (bill.parsedRecurrence) {
                BillRecurrence.ONCE -> mapOf(
                    "paid" to true,
                    "lastPaidAtMillis" to nowMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                BillRecurrence.WEEKLY -> {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = bill.nextDueMillis
                        add(Calendar.DAY_OF_YEAR, 7)
                    }
                    mapOf(
                        "paid" to false,
                        "lastPaidAtMillis" to nowMillis,
                        "nextDueMillis" to cal.timeInMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                }
                BillRecurrence.MONTHLY -> {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = bill.nextDueMillis
                        add(Calendar.MONTH, 1)
                    }
                    mapOf(
                        "paid" to false,
                        "lastPaidAtMillis" to nowMillis,
                        "nextDueMillis" to cal.timeInMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                }
            }
            billRef.update(updates).await()

            if (alsoRecordExpense) {
                saveTransaction(
                    userId = uid,
                    existingId = null,
                    type = TransactionType.EXPENSE,
                    amount = bill.amount,
                    category = bill.category,
                    note = "Bayar tagihan: ${bill.title}".take(200),
                    paymentMethod = "Transfer Bank",
                    mode = CategorizationMode.AUTO,
                    occurredAtMillis = nowMillis
                ).getOrThrow()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBill(userId: String, billId: String): Result<Unit> {
        val docPath = "users/$userId/bills/$billId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(billId.isNotBlank()) { "ID tagihan kosong." }
            db.collection("users").document(uid).collection("bills")
                .document(billId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCategoryRule(
        userId: String,
        keyword: String,
        type: TransactionType,
        category: String
    ): Result<Unit> {
        val cleanKeyword = keyword.trim().lowercase().take(60)
        val cleanCategory = category.trim().take(50)
        var docPath = "users/$userId/category_rules"

        return try {
            val uid = requireMatchingUserId(userId)
            require(cleanKeyword.isNotEmpty()) { "Kata kunci aturan tidak boleh kosong." }
            require(cleanCategory.isNotEmpty()) { "Kategori aturan wajib dipilih." }

            val ruleId = "rule_" + cleanKeyword.replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "kustom" }
            val docRef = db.collection("users").document(uid).collection("category_rules").document(ruleId)
            docPath = docRef.path
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "keyword" to cleanKeyword,
                        "type" to type.name,
                        "category" to cleanCategory,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "keyword" to cleanKeyword,
                        "type" to type.name,
                        "category" to cleanCategory,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCategoryRule(userId: String, ruleId: String): Result<Unit> {
        val docPath = "users/$userId/category_rules/$ruleId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(ruleId.isNotBlank()) { "ID aturan kosong." }
            db.collection("users").document(uid).collection("category_rules")
                .document(ruleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertSavingsGoal(
        userId: String,
        category: String,
        targetReductionPercent: Long,
        customMonthlyCap: Long?
    ): Result<Unit> {
        val cleanCategory = category.trim().take(50)
        val goalId = "goal_" + cleanCategory.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "kustom" }
        val docPath = "users/$userId/savings_goals/$goalId"

        return try {
            val uid = requireMatchingUserId(userId)
            require(cleanCategory.isNotEmpty()) { "Kategori target hemat wajib diisi." }
            require(targetReductionPercent in 0L..90L) { "Persentase hemat harus 0% - 90%." }
            if (customMonthlyCap != null) {
                require(customMonthlyCap in 1L..1_000_000_000_000L) { "Batas nominal tidak valid." }
            }

            val docRef = db.collection("users").document(uid).collection("savings_goals").document(goalId)
            val exists = docRef.get().await().exists()

            if (!exists) {
                val payload = mapOf(
                    "userId" to uid,
                    "category" to cleanCategory,
                    "targetReductionPercent" to targetReductionPercent,
                    "customMonthlyCap" to customMonthlyCap,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "category" to cleanCategory,
                    "targetReductionPercent" to targetReductionPercent,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (customMonthlyCap != null) {
                    updates["customMonthlyCap"] = customMonthlyCap
                } else {
                    updates["customMonthlyCap"] = FieldValue.delete()
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchBackupBundle(userId: String): Result<BackupSnapshotBundle> {
        return try {
            val uid = requireMatchingUserId(userId)
            val userDoc = db.collection("users").document(uid)
            val txSnap = userDoc.collection("transactions").get().await()
            val billSnap = userDoc.collection("bills").get().await()
            val ruleSnap = userDoc.collection("category_rules").get().await()
            val goalSnap = userDoc.collection("savings_goals").get().await()

            Result.success(
                BackupSnapshotBundle(
                    userId = uid,
                    transactions = txSnap.toObjects(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    bills = billSnap.toObjects(BillReminder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    rules = ruleSnap.toObjects(CategoryRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    savingsGoals = goalSnap.toObjects(SavingsGoal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId")
            Result.failure(e)
        }
    }
}
