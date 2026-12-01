package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.CoupleInvite
import com.example.data.model.CoupleInviteMode
import com.example.data.model.CoupleInviteStatus
import com.example.data.model.CoupleLink
import com.example.data.model.PartnerDetailMode
import com.example.data.model.PartnerMonthlySummary
import com.example.data.model.PartnerPrivacySettings
import com.example.data.model.SharedTransactionEntry
import com.example.domain.CoupleAnalyticsHelper
import com.example.domain.PreparedMirrorData
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CoupleRepository(private val db: FirebaseFirestore) {

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private fun normalizeDisplayName(raw: String?): String =
        raw?.trim()?.ifBlank { "Pengguna CatatKas" }?.take(80) ?: "Pengguna CatatKas"

    fun observeActiveCouple(userId: String): Flow<CoupleLink?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "couples"
        emitAll(
            db.collection("couples")
                .whereArrayContains("memberUids", userId)
                .whereEqualTo("status", "ACTIVE")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CoupleLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                        .firstOrNull()
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSentInvites(userId: String): Flow<List<CoupleInvite>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "couple_invites"
        emitAll(
            db.collection("couple_invites")
                .whereEqualTo("inviterUid", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CoupleInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.parsedStatus == CoupleInviteStatus.PENDING }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeIncomingEmailInvites(userId: String, userEmail: String): Flow<List<CoupleInvite>> = flow {
        val normalizedEmail = userEmail.trim().lowercase()
        if (userId.isBlank() || normalizedEmail.length < 3) {
            emit(emptyList())
            return@flow
        }
        val path = "couple_invites"
        emitAll(
            db.collection("couple_invites")
                .whereEqualTo("mode", CoupleInviteMode.EMAIL.name)
                .whereEqualTo("targetEmailLower", normalizedEmail)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CoupleInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter {
                            it.parsedStatus == CoupleInviteStatus.PENDING &&
                                it.inviterUid != userId
                        }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMemberPrivacy(coupleId: String, userId: String): Flow<List<PartnerPrivacySettings>> = flow {
        if (coupleId.isBlank() || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "couples/$coupleId/member_privacy"
        emitAll(
            db.collection("couples")
                .document(coupleId)
                .collection("member_privacy")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        PartnerPrivacySettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMonthlySummaries(coupleId: String, userId: String): Flow<List<PartnerMonthlySummary>> = flow {
        if (coupleId.isBlank() || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "couples/$coupleId/monthly_summaries"
        emitAll(
            db.collection("couples")
                .document(coupleId)
                .collection("monthly_summaries")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        PartnerMonthlySummary::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSharedEntries(coupleId: String, userId: String): Flow<List<SharedTransactionEntry>> = flow {
        if (coupleId.isBlank() || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "couples/$coupleId/shared_entries"
        emitAll(
            db.collection("couples")
                .document(coupleId)
                .collection("shared_entries")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SharedTransactionEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCodeInvite(inviterName: String): Result<String> {
        var docPath = "couple_invites"
        return try {
            val uid = requireUserId()
            val code = CoupleAnalyticsHelper.generateInviteCode(6)
            val docRef = db.collection("couple_invites").document(code)
            docPath = docRef.path
            val payload = mapOf(
                "inviterUid" to uid,
                "inviterName" to normalizeDisplayName(inviterName),
                "mode" to CoupleInviteMode.CODE.name,
                "status" to CoupleInviteStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createEmailInvite(inviterName: String, targetEmail: String): Result<Unit> {
        var docPath = "couple_invites"
        return try {
            val uid = requireUserId()
            val cleanEmail = targetEmail.trim().lowercase()
            require(cleanEmail.length in 3..160 && cleanEmail.contains("@") && cleanEmail.contains(".")) {
                "Masukkan alamat email Google yang valid."
            }
            val myEmail = auth.currentUser?.email?.trim()?.lowercase()
            require(cleanEmail != myEmail) {
                "Anda tidak dapat mengundang email akun Anda sendiri."
            }
            val docRef = db.collection("couple_invites").document()
            docPath = docRef.path
            val payload = mapOf(
                "inviterUid" to uid,
                "inviterName" to normalizeDisplayName(inviterName),
                "mode" to CoupleInviteMode.EMAIL.name,
                "targetEmailLower" to cleanEmail,
                "status" to CoupleInviteStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelOrDeclineInvite(inviteId: String): Result<Unit> {
        val docPath = "couple_invites/$inviteId"
        return try {
            requireUserId()
            require(inviteId.isNotBlank()) { "ID undangan tidak valid." }
            db.collection("couple_invites").document(inviteId).update(
                mapOf(
                    "status" to CoupleInviteStatus.CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun acceptInviteByCode(rawCode: String, acceptorName: String): Result<CoupleLink> {
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length < 4 || code.length > 16) {
            return Result.failure(IllegalArgumentException("Kode undangan tidak valid."))
        }
        val docPath = "couple_invites/$code"
        return try {
            val snap = db.collection("couple_invites").document(code).get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Kode undangan \"$code\" tidak ditemukan."))
            }
            val invite = snap.toObject(CoupleInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Format undangan tidak valid."))
            acceptInvite(invite, acceptorName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun acceptInvite(invite: CoupleInvite, acceptorName: String): Result<CoupleLink> {
        var docPath = "couple_invites/${invite.id}"
        return try {
            val uid = requireUserId()
            if (invite.parsedStatus != CoupleInviteStatus.PENDING) {
                return Result.failure(IllegalStateException("Undangan ini sudah digunakan atau dibatalkan."))
            }
            if (invite.inviterUid == uid) {
                return Result.failure(IllegalArgumentException("Anda tidak dapat menautkan akun dengan diri sendiri."))
            }

            val cleanAcceptorName = normalizeDisplayName(acceptorName)
            val cleanInviterName = normalizeDisplayName(invite.inviterName)
            val members = listOf(invite.inviterUid, uid)
            val coupleRef = db.collection("couples").document()
            val coupleId = coupleRef.id
            docPath = coupleRef.path

            val batch = db.batch()
            batch.set(
                coupleRef,
                mapOf(
                    "memberUids" to members,
                    "uid1" to invite.inviterUid,
                    "uid1Name" to cleanInviterName,
                    "uid2" to uid,
                    "uid2Name" to cleanAcceptorName,
                    "status" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val privacyRef = coupleRef.collection("member_privacy").document(uid)
            batch.set(
                privacyRef,
                mapOf(
                    "ownerUid" to uid,
                    "coupleId" to coupleId,
                    "memberUids" to members,
                    "displayName" to cleanAcceptorName,
                    "detailMode" to PartnerDetailMode.SUMMARY_AND_TRANSACTIONS.name,
                    "shareIncome" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val inviteRef = db.collection("couple_invites").document(invite.id)
            batch.update(
                inviteRef,
                mapOf(
                    "status" to CoupleInviteStatus.ACCEPTED.name,
                    "acceptedByUid" to uid,
                    "acceptedByName" to cleanAcceptorName,
                    "coupleId" to coupleId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                CoupleLink(
                    id = coupleId,
                    memberUids = members,
                    uid1 = invite.inviterUid,
                    uid1Name = cleanInviterName,
                    uid2 = uid,
                    uid2Name = cleanAcceptorName,
                    status = "ACTIVE"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertMyPrivacy(
        couple: CoupleLink,
        displayName: String,
        detailMode: PartnerDetailMode,
        shareIncome: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("couples")
            .document(couple.id)
            .collection("member_privacy")
            .document(uid)
        val docPath = docRef.path
        return try {
            val cleanName = normalizeDisplayName(displayName)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "detailMode" to detailMode.name,
                        "shareIncome" to shareIncome,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "coupleId" to couple.id,
                        "memberUids" to couple.memberUids,
                        "displayName" to cleanName,
                        "detailMode" to detailMode.name,
                        "shareIncome" to shareIncome,
                        "createdAt" to FieldValue.serverTimestamp(),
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

    suspend fun syncOwnerMirror(
        couple: CoupleLink,
        prepared: PreparedMirrorData
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val coupleRef = db.collection("couples").document(couple.id)
        val path = "couples/${couple.id}/monthly_summaries"
        return try {
            // 1. Read existing owner summaries & shared entries to compute minimal diff
            val existingSummariesSnap = coupleRef.collection("monthly_summaries")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val existingSummaryIds = existingSummariesSnap.documents
                .filter { it.getString("ownerUid") == uid }
                .map { it.id }
                .toSet()

            val existingEntriesSnap = coupleRef.collection("shared_entries")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val existingEntryIds = existingEntriesSnap.documents
                .filter { it.getString("ownerUid") == uid }
                .map { it.id }
                .toSet()

            val desiredSummaryIds = prepared.monthlySummaries.map { it.id }.toSet()
            val desiredEntryIds = prepared.sharedEntries.map { it.id }.toSet()

            val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

            // Delete stale summaries
            (existingSummaryIds - desiredSummaryIds).forEach { staleId ->
                val ref = coupleRef.collection("monthly_summaries").document(staleId)
                ops += { b -> b.delete(ref) }
            }

            // Upsert current summaries
            prepared.monthlySummaries.forEach { summary ->
                val ref = coupleRef.collection("monthly_summaries").document(summary.id)
                if (existingSummaryIds.contains(summary.id)) {
                    ops += { b ->
                        b.update(
                            ref,
                            mapOf(
                                "totalExpense" to summary.totalExpense,
                                "totalIncome" to summary.totalIncome,
                                "incomeShared" to summary.incomeShared,
                                "detailShared" to summary.detailShared,
                                "transactionCount" to summary.transactionCount,
                                "categoryTotals" to summary.categoryTotals,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    ops += { b ->
                        b.set(
                            ref,
                            mapOf(
                                "ownerUid" to uid,
                                "coupleId" to couple.id,
                                "memberUids" to couple.memberUids,
                                "year" to summary.year,
                                "month" to summary.month,
                                "totalExpense" to summary.totalExpense,
                                "totalIncome" to summary.totalIncome,
                                "incomeShared" to summary.incomeShared,
                                "detailShared" to summary.detailShared,
                                "transactionCount" to summary.transactionCount,
                                "categoryTotals" to summary.categoryTotals,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }

            // Delete stale / hidden entries (e.g. switched to SUMMARY_ONLY or shareIncome=false)
            (existingEntryIds - desiredEntryIds).forEach { staleId ->
                val ref = coupleRef.collection("shared_entries").document(staleId)
                ops += { b -> b.delete(ref) }
            }

            // Upsert visible shared entries
            prepared.sharedEntries.forEach { entry ->
                val ref = coupleRef.collection("shared_entries").document(entry.id)
                if (existingEntryIds.contains(entry.id)) {
                    ops += { b ->
                        b.update(
                            ref,
                            mapOf(
                                "type" to entry.type,
                                "amount" to entry.amount,
                                "category" to entry.category,
                                "note" to entry.note,
                                "paymentMethod" to entry.paymentMethod,
                                "occurredAtMillis" to entry.occurredAtMillis,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    ops += { b ->
                        b.set(
                            ref,
                            mapOf(
                                "ownerUid" to uid,
                                "coupleId" to couple.id,
                                "memberUids" to couple.memberUids,
                                "sourceTxId" to entry.sourceTxId,
                                "type" to entry.type,
                                "amount" to entry.amount,
                                "category" to entry.category,
                                "note" to entry.note,
                                "paymentMethod" to entry.paymentMethod,
                                "occurredAtMillis" to entry.occurredAtMillis,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }

            // Commit in safe Firestore batch chunks (max 400 ops per batch)
            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { apply -> apply(batch) }
                batch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unlinkCouple(couple: CoupleLink): Result<Unit> {
        val docPath = "couples/${couple.id}"
        return try {
            requireUserId()
            // Clean up our own shared mirrors before marking UNLINKED
            syncOwnerMirror(couple, PreparedMirrorData(emptyList(), emptyList()))
            db.collection("couples").document(couple.id).update(
                mapOf(
                    "status" to "UNLINKED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
