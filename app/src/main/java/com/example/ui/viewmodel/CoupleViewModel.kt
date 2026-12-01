package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CoupleInvite
import com.example.data.model.CoupleLink
import com.example.data.model.DashboardPerspective
import com.example.data.model.PartnerDashboardState
import com.example.data.model.PartnerDetailMode
import com.example.data.model.PartnerMonthlySummary
import com.example.data.model.PartnerPrivacySettings
import com.example.data.model.SharedTransactionEntry
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.repository.CoupleRepository
import com.example.domain.CoupleAnalyticsHelper
import com.example.domain.YearMonthKey
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CoupleViewModel(
    private val repository: CoupleRepository,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val userEmail: String
) : ViewModel() {

    private val _perspective = MutableStateFlow(DashboardPerspective.SELF)
    val perspective: StateFlow<DashboardPerspective> = _perspective.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _latestGeneratedCode = MutableStateFlow<String?>(null)
    val latestGeneratedCode: StateFlow<String?> = _latestGeneratedCode.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _selectedMonth = MutableStateFlow(YearMonthKey.current())
    private val _searchQuery = MutableStateFlow("")
    private val _filterType = MutableStateFlow<TransactionType?>(null)
    private val _ownerTransactions = MutableStateFlow<List<TransactionRecord>>(emptyList())

    private var lastSyncedSignature: String? = null

    val activeCouple: StateFlow<CoupleLink?> = repository.observeActiveCouple(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val sentInvites: StateFlow<List<CoupleInvite>> = repository.observeSentInvites(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val incomingInvites: StateFlow<List<CoupleInvite>> =
        repository.observeIncomingEmailInvites(currentUserId, userEmail)
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val privacyList: StateFlow<List<PartnerPrivacySettings>> = activeCouple
        .flatMapLatest { couple ->
            if (couple == null) flowOf(emptyList())
            else repository.observeMemberPrivacy(couple.id, currentUserId)
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val monthlySummaries: StateFlow<List<PartnerMonthlySummary>> = activeCouple
        .flatMapLatest { couple ->
            if (couple == null) flowOf(emptyList())
            else repository.observeMonthlySummaries(couple.id, currentUserId)
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val sharedEntries: StateFlow<List<SharedTransactionEntry>> = activeCouple
        .flatMapLatest { couple ->
            if (couple == null) flowOf(emptyList())
            else repository.observeSharedEntries(couple.id, currentUserId)
        }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private data class PartnerFeedSnapshot(
        val couple: CoupleLink?,
        val privacies: List<PartnerPrivacySettings>,
        val summaries: List<PartnerMonthlySummary>,
        val entries: List<SharedTransactionEntry>,
        val incoming: List<CoupleInvite>,
        val sent: List<CoupleInvite>
    )

    private val feedSnapshot = combine(
        activeCouple,
        privacyList,
        monthlySummaries,
        sharedEntries,
        incomingInvites
    ) { couple, privacies, summaries, entries, incoming ->
        PartnerFeedSnapshot(couple, privacies, summaries, entries, incoming, emptyList())
    }.combine(sentInvites) { base, sent ->
        base.copy(sent = sent)
    }

    val partnerState: StateFlow<PartnerDashboardState> = combine(
        feedSnapshot,
        _selectedMonth,
        _searchQuery,
        _filterType
    ) { feed, month, query, typeFilter ->
        val couple = feed.couple
        if (couple == null) {
            if (_perspective.value == DashboardPerspective.PARTNER) {
                _perspective.value = DashboardPerspective.SELF
            }
            return@combine PartnerDashboardState(
                isConnected = false,
                incomingInvites = feed.incoming,
                sentInvites = feed.sent
            )
        }

        val partnerUid = couple.partnerUid(currentUserId)
        val myPrivacy = feed.privacies.firstOrNull { it.ownerUid == currentUserId }
        val partnerPrivacy = feed.privacies.firstOrNull { it.ownerUid == partnerUid }

        val partnerSummaries = feed.summaries.filter { it.ownerUid == partnerUid }
        val partnerEntries = feed.entries.filter { it.ownerUid == partnerUid }

        val report = CoupleAnalyticsHelper.buildPartnerMonthlyReport(
            selectedMonth = month,
            partnerSummaries = partnerSummaries,
            partnerEntries = partnerEntries,
            partnerPrivacy = partnerPrivacy
        )

        val sharesIncome = partnerPrivacy?.shareIncome
            ?: partnerSummaries.firstOrNull { it.year == month.year && it.month == month.month }?.incomeShared
            ?: false
        val sharesDetails = (partnerPrivacy?.parsedDetailMode ?: PartnerDetailMode.SUMMARY_AND_TRANSACTIONS) ==
            PartnerDetailMode.SUMMARY_AND_TRANSACTIONS

        val q = query.trim().lowercase()
        val filtered = report.monthTransactions.filter { tx ->
            val typeOk = typeFilter == null || tx.parsedType == typeFilter
            val queryOk = q.isEmpty() ||
                tx.category.lowercase().contains(q) ||
                tx.note.lowercase().contains(q) ||
                tx.paymentMethod.lowercase().contains(q)
            typeOk && queryOk
        }

        PartnerDashboardState(
            isConnected = true,
            coupleLink = couple,
            partnerName = partnerPrivacy?.displayName?.ifBlank { couple.partnerName(currentUserId) }
                ?: couple.partnerName(currentUserId),
            myPrivacy = myPrivacy,
            partnerPrivacy = partnerPrivacy,
            partnerMonthlyReport = report,
            partnerFilteredTransactions = filtered,
            partnerSharesIncome = sharesIncome,
            partnerSharesDetails = sharesDetails,
            incomingInvites = feed.incoming,
            sentInvites = feed.sent
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PartnerDashboardState())

    init {
        // Automatically ensure owner privacy doc exists & mirror owner transactions whenever transactions or privacy change
        viewModelScope.launch {
            combine(
                activeCouple,
                privacyList,
                _ownerTransactions
            ) { couple, privacies, txs ->
                Triple(couple, privacies, txs)
            }.collect { (couple, privacies, txs) ->
                if (couple == null) {
                    lastSyncedSignature = null
                    return@collect
                }
                val myPrivacy = privacies.firstOrNull { it.ownerUid == currentUserId }
                if (myPrivacy == null) {
                    repository.upsertMyPrivacy(
                        couple = couple,
                        displayName = userDisplayName,
                        detailMode = PartnerDetailMode.SUMMARY_AND_TRANSACTIONS,
                        shareIncome = false
                    )
                    return@collect
                }

                val detailMode = myPrivacy.parsedDetailMode
                val shareIncome = myPrivacy.shareIncome
                val sig = buildString {
                    append(couple.id).append('|')
                    append(detailMode.name).append('|')
                    append(shareIncome).append('|')
                    append(txs.size).append('|')
                    txs.take(300).forEach { tx ->
                        append(tx.id).append(':')
                        append(tx.amount).append(':')
                        append(tx.type).append(':')
                        append(tx.category).append(':')
                        append(tx.note.hashCode()).append(':')
                        append(tx.occurredAtMillis).append(';')
                    }
                }
                if (sig == lastSyncedSignature) return@collect
                lastSyncedSignature = sig

                val prepared = CoupleAnalyticsHelper.prepareOwnerMirrorData(
                    ownerUid = currentUserId,
                    coupleId = couple.id,
                    memberUids = couple.memberUids,
                    allTransactions = txs,
                    detailMode = detailMode,
                    shareIncome = shareIncome
                )
                repository.syncOwnerMirror(couple, prepared)
            }
        }
    }

    fun syncFiltersFromFinance(
        selectedMonth: YearMonthKey,
        searchQuery: String,
        filterType: TransactionType?,
        ownerTransactions: List<TransactionRecord>
    ) {
        _selectedMonth.value = selectedMonth
        _searchQuery.value = searchQuery
        _filterType.value = filterType
        _ownerTransactions.value = ownerTransactions
    }

    fun setPerspective(perspective: DashboardPerspective) {
        if (perspective == DashboardPerspective.PARTNER && activeCouple.value == null) {
            _perspective.value = DashboardPerspective.SELF
            return
        }
        _perspective.value = perspective
    }

    fun generateInviteCode() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repository.createCodeInvite(userDisplayName)
                res.onSuccess { code ->
                    _latestGeneratedCode.value = code
                    _messages.tryEmit("Kode undangan $code siap dibagikan ke pasangan.")
                }.onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Gagal membuat kode undangan.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun sendEmailInvite(email: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repository.createEmailInvite(userDisplayName, email)
                res.onSuccess {
                    _messages.tryEmit("Undangan pasangan dikirim ke ${email.trim().lowercase()}.")
                }.onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Gagal mengirim undangan email.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun joinWithCode(code: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repository.acceptInviteByCode(code, userDisplayName)
                res.onSuccess { link ->
                    _messages.tryEmit("Berhasil terhubung dengan ${link.partnerName(currentUserId)}!")
                }.onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Gagal menautkan kode undangan.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun acceptIncomingInvite(invite: CoupleInvite) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repository.acceptInvite(invite, userDisplayName)
                res.onSuccess { link ->
                    _messages.tryEmit("Terhubung sebagai pasangan dengan ${link.partnerName(currentUserId)}!")
                }.onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Gagal menerima undangan.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun cancelOrDeclineInvite(inviteId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repository.cancelOrDeclineInvite(inviteId)
                res.onSuccess {
                    _messages.tryEmit("Undangan pasangan dibatalkan.")
                }.onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Gagal membatalkan undangan.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateMyPrivacy(detailMode: PartnerDetailMode, shareIncome: Boolean) {
        val couple = activeCouple.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repository.upsertMyPrivacy(
                    couple = couple,
                    displayName = userDisplayName,
                    detailMode = detailMode,
                    shareIncome = shareIncome
                )
                res.onSuccess {
                    lastSyncedSignature = null // Force mirror refresh
                    _messages.tryEmit("Pengaturan privasi pasangan diperbarui.")
                }.onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Gagal memperbarui privasi.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun unlinkPartner() {
        val couple = activeCouple.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repository.unlinkCouple(couple)
                res.onSuccess {
                    _perspective.value = DashboardPerspective.SELF
                    lastSyncedSignature = null
                    _messages.tryEmit("Hubungan pasangan diputus. Data kembali 100% pribadi.")
                }.onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Gagal memutuskan hubungan pasangan.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }
}
