package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AutoCategorySuggestion
import com.example.data.model.BillRecurrence
import com.example.data.model.BillReminder
import com.example.data.model.CategorizationMode
import com.example.data.model.CategoryRule
import com.example.data.model.MonthlyReport
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionDraft
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.repository.AiFinanceRepository
import com.example.data.repository.FinanceRepository
import com.example.data.repository.UserPreferencesRepository
import com.example.domain.AutoCategorizer
import com.example.domain.FinanceAnalyticsEngine
import com.example.domain.YearMonthKey
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "FinanceVM"
private const val STOP_TIMEOUT_MS = 5000L
private const val AUTO_AI_DEBOUNCE_MS = 450L

class FinanceViewModel(
    private val repository: FinanceRepository,
    private val aiRepository: AiFinanceRepository,
    private val currentUserId: String,
    private val prefsRepository: UserPreferencesRepository? = null
) : ViewModel() {

    val transactionsState: StateFlow<UiState<List<TransactionRecord>>> =
        repository.observeTransactions(currentUserId)
            .map<List<TransactionRecord>, UiState<List<TransactionRecord>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing transactions", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat transaksi."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val billsState: StateFlow<UiState<List<BillReminder>>> =
        repository.observeBills(currentUserId)
            .map<List<BillReminder>, UiState<List<BillReminder>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing bills", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat pengingat tagihan."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val rulesState: StateFlow<UiState<List<CategoryRule>>> =
        repository.observeCategoryRules(currentUserId)
            .map<List<CategoryRule>, UiState<List<CategoryRule>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing category rules", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat aturan kategori."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val goalsState: StateFlow<UiState<List<SavingsGoal>>> =
        repository.observeSavingsGoals(currentUserId)
            .map<List<SavingsGoal>, UiState<List<SavingsGoal>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing savings goals", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat target hemat."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    private val _selectedMonth = MutableStateFlow(YearMonthKey.current())
    val selectedMonth: StateFlow<YearMonthKey> = _selectedMonth.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterType = MutableStateFlow<TransactionType?>(null)
    val filterType: StateFlow<TransactionType?> = _filterType.asStateFlow()

    private val _aiSuggestionState = MutableStateFlow<UiState<AutoCategorySuggestion>?>(null)
    val aiSuggestionState: StateFlow<UiState<AutoCategorySuggestion>?> = _aiSuggestionState.asStateFlow()

    private val _transactionDraft = MutableStateFlow(TransactionDraft())
    val transactionDraft: StateFlow<TransactionDraft> = _transactionDraft.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var aiDetectJob: Job? = null
    private var draftSaveJob: Job? = null

    init {
        if (prefsRepository != null) {
            viewModelScope.launch {
                prefsRepository.transactionDraftFlow.collect { stored ->
                    if (stored.ownerUid == currentUserId && stored.hasMeaningfulContent) {
                        if (!_transactionDraft.value.hasMeaningfulContent) {
                            _transactionDraft.value = stored
                        }
                    } else if (stored.ownerUid.isNotBlank() && stored.ownerUid != currentUserId) {
                        _transactionDraft.value = TransactionDraft()
                    }
                }
            }
        }
    }

    val monthlyReport: StateFlow<MonthlyReport> = combine(
        transactionsState,
        goalsState,
        selectedMonth
    ) { txUi, goalUi, month ->
        val txs = (txUi as? UiState.Success)?.data.orEmpty()
        val goals = (goalUi as? UiState.Success)?.data.orEmpty()
        FinanceAnalyticsEngine.buildMonthlyReport(txs, goals, month)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = MonthlyReport(
            year = _selectedMonth.value.year,
            month = _selectedMonth.value.month,
            totalIncome = 0L,
            totalExpense = 0L,
            netCashflow = 0L,
            savingsRatePercent = 0f,
            prevMonthIncome = 0L,
            prevMonthExpense = 0L,
            expenseChangePercent = null,
            totalSavedVsPrevMonth = 0L,
            categoryBreakdowns = emptyList(),
            dailyFlows = emptyList(),
            savingsStatuses = emptyList(),
            monthTransactions = emptyList()
        )
    )

    val filteredMonthTransactions: StateFlow<List<TransactionRecord>> = combine(
        monthlyReport,
        searchQuery,
        filterType
    ) { report, query, typeFilter ->
        val q = query.trim().lowercase()
        report.monthTransactions.filter { tx ->
            val matchesType = typeFilter == null || tx.parsedType == typeFilter
            val matchesQuery = q.isEmpty() ||
                tx.category.lowercase().contains(q) ||
                tx.note.lowercase().contains(q) ||
                tx.paymentMethod.lowercase().contains(q)
            matchesType && matchesQuery
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList()
    )

    fun previousMonth() {
        _selectedMonth.value = _selectedMonth.value.previous()
    }

    fun nextMonth() {
        _selectedMonth.value = _selectedMonth.value.next()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilterType(type: TransactionType?) {
        _filterType.value = type
    }

    fun updateTransactionDraft(draft: TransactionDraft) {
        val scoped = draft.copy(
            ownerUid = currentUserId,
            updatedAtMillis = System.currentTimeMillis()
        )
        _transactionDraft.value = if (scoped.hasMeaningfulContent) scoped else TransactionDraft()
        if (prefsRepository != null) {
            draftSaveJob?.cancel()
            draftSaveJob = viewModelScope.launch(Dispatchers.IO) {
                if (scoped.hasMeaningfulContent) {
                    prefsRepository.saveTransactionDraft(scoped)
                } else {
                    prefsRepository.clearTransactionDraft()
                }
            }
        }
    }

    fun clearTransactionDraft() {
        _transactionDraft.value = TransactionDraft()
        if (prefsRepository != null) {
            draftSaveJob?.cancel()
            draftSaveJob = viewModelScope.launch(Dispatchers.IO) {
                prefsRepository.clearTransactionDraft()
            }
        }
    }

    fun suggestFromLocalRules(note: String): AutoCategorySuggestion? {
        val rules = (rulesState.value as? UiState.Success)?.data.orEmpty()
        val recentTransactions = (transactionsState.value as? UiState.Success)?.data.orEmpty()
        return AutoCategorizer.suggestFromRules(note, rules, recentTransactions)
            ?: aiRepository.getCachedClassification(note)
    }

    fun autoDetectCategoryWithAi(note: String, amount: Long?) {
        val clean = note.trim()
        aiDetectJob?.cancel()
        if (clean.length < 3) {
            if (_aiSuggestionState.value is UiState.Loading) {
                _aiSuggestionState.value = null
            }
            return
        }
        // Cek cepat lokal & cache sebelum memulai timer
        val instant = suggestFromLocalRules(clean)
        if (instant != null) {
            _aiSuggestionState.value = UiState.Success(instant)
            return
        }
        aiDetectJob = viewModelScope.launch {
            delay(AUTO_AI_DEBOUNCE_MS)
            _aiSuggestionState.value = UiState.Loading
            val res = aiRepository.classifyTransaction(clean, amount)
            res.onSuccess { suggestion ->
                _aiSuggestionState.value = UiState.Success(suggestion)
            }.onFailure { err ->
                _aiSuggestionState.value = UiState.Error(err.localizedMessage ?: "Gagal mendeteksi kategori.")
            }
        }
    }

    fun detectCategoryWithAi(note: String, amount: Long?) {
        val clean = note.trim()
        aiDetectJob?.cancel()
        if (clean.isEmpty()) return
        val cached = aiRepository.getCachedClassification(clean)
        if (cached != null) {
            _aiSuggestionState.value = UiState.Success(cached)
            return
        }
        aiDetectJob = viewModelScope.launch {
            _aiSuggestionState.value = UiState.Loading
            val res = aiRepository.classifyTransaction(clean, amount)
            res.onSuccess { suggestion ->
                _aiSuggestionState.value = UiState.Success(suggestion)
            }.onFailure { err ->
                _aiSuggestionState.value = UiState.Error(err.localizedMessage ?: "Gagal mendeteksi kategori.")
            }
        }
    }

    fun clearAiSuggestion() {
        aiDetectJob?.cancel()
        aiDetectJob = null
        _aiSuggestionState.value = null
    }

    fun saveTransaction(
        existingId: String?,
        type: TransactionType,
        amount: Long,
        category: String,
        note: String,
        paymentMethod: String,
        mode: CategorizationMode,
        occurredAtMillis: Long,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.saveTransaction(
                userId = currentUserId,
                existingId = existingId,
                type = type,
                amount = amount,
                category = category,
                note = note,
                paymentMethod = paymentMethod,
                mode = mode,
                occurredAtMillis = occurredAtMillis
            )
            res.onSuccess {
                if (existingId == null) {
                    clearTransactionDraft()
                }
                _messages.tryEmit(
                    if (existingId == null) "Transaksi berhasil dicatat & disinkronkan."
                    else "Transaksi berhasil diperbarui."
                )
                onComplete()
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyimpan transaksi.")
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(currentUserId, transactionId)
                .onSuccess { _messages.tryEmit("Transaksi dihapus.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Gagal menghapus transaksi.") }
        }
    }

    fun saveBill(
        existingId: String?,
        title: String,
        amount: Long,
        category: String,
        nextDueMillis: Long,
        recurrence: BillRecurrence,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.saveBill(
                userId = currentUserId,
                existingId = existingId,
                title = title,
                amount = amount,
                category = category,
                nextDueMillis = nextDueMillis,
                recurrence = recurrence
            ).onSuccess {
                _messages.tryEmit("Pengingat tagihan tersimpan.")
                onComplete()
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "Gagal menyimpan tagihan.")
            }
        }
    }

    fun markBillPaid(bill: BillReminder, alsoRecordExpense: Boolean) {
        viewModelScope.launch {
            repository.markBillPaid(currentUserId, bill, alsoRecordExpense)
                .onSuccess {
                    val msg = if (alsoRecordExpense) {
                        "Tagihan lunas & dicatat sebagai pengeluaran."
                    } else {
                        "Status tagihan diperbarui."
                    }
                    _messages.tryEmit(msg)
                }
                .onFailure {
                    _messages.tryEmit(it.localizedMessage ?: "Gagal memperbarui tagihan.")
                }
        }
    }

    fun deleteBill(billId: String) {
        viewModelScope.launch {
            repository.deleteBill(currentUserId, billId)
                .onSuccess { _messages.tryEmit("Pengingat tagihan dihapus.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Gagal menghapus tagihan.") }
        }
    }

    fun saveCategoryRule(keyword: String, type: TransactionType, category: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveCategoryRule(currentUserId, keyword, type, category)
                .onSuccess {
                    _messages.tryEmit("Aturan otomatisasi \"$keyword\" disimpan.")
                    onComplete()
                }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Gagal menyimpan aturan.") }
        }
    }

    fun deleteCategoryRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteCategoryRule(currentUserId, ruleId)
                .onSuccess { _messages.tryEmit("Aturan dihapus.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Gagal menghapus aturan.") }
        }
    }

    fun upsertSavingsGoal(category: String, reductionPercent: Long, customCap: Long?) {
        viewModelScope.launch {
            repository.upsertSavingsGoal(currentUserId, category, reductionPercent, customCap)
                .onSuccess { _messages.tryEmit("Target hemat $category diperbarui.") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Gagal memperbarui target hemat.") }
        }
    }
}
