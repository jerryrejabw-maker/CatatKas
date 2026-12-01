package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.core.net.toUri
import com.example.R
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.findActivity
import com.example.data.firebase.signOutUser
import com.example.data.model.DashboardPerspective
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserPreferences
import com.example.data.repository.AiFinanceRepository
import com.example.data.repository.CoupleRepository
import com.example.data.repository.FinanceRepository
import com.example.data.repository.UserPreferencesRepository
import com.example.service.WorkScheduler
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.components.TransactionSheet
import com.example.ui.theme.CatatKasTheme
import com.example.ui.viewmodel.AiAdvisorViewModel
import com.example.ui.viewmodel.CoupleViewModel
import com.example.ui.viewmodel.ExportEvent
import com.example.ui.viewmodel.FinanceViewModel
import com.example.ui.viewmodel.SettingsExportViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    STATS(R.string.nav_stats, Icons.Filled.BarChart, Icons.Outlined.BarChart),
    AI(R.string.nav_ai, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    BILLS(R.string.nav_bills, Icons.Filled.Notifications, Icons.Outlined.Notifications),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun CatatKasRoot() {
    val context = LocalContext.current

    // Tahan inisialisasi Firebase Auth & DataStore hingga setelah frame pertama dirender
    // agar SurfaceSyncGroup MainActivity selesai instan tanpa timeout 1000ms.
    val initializedAuth by produceState<FirebaseAuth?>(initialValue = null) {
        withFrameNanos { }
        value = withContext(Dispatchers.IO) { Firebase.auth }
    }

    val prefsRepo = remember(context) { UserPreferencesRepository(context.applicationContext) }
    val preferences by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())

    CatatKasTheme(themeMode = preferences.themeMode) {
        val auth = initializedAuth
        if (auth == null) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            return@CatatKasTheme
        }

        val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = { })
        } else {
            key(user.uid) {
                AuthenticatedAppGate(
                    currentUserId = user.uid,
                    userDisplayName = user.displayName.orEmpty(),
                    userEmail = user.email.orEmpty(),
                    preferences = preferences
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAppGate(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    preferences: UserPreferences
) {
    val context = LocalContext.current
    var sessionUnlocked by rememberSaveable(currentUserId) { mutableStateOf(false) }
    val isLocked = preferences.biometricEnabled && !sessionUnlocked

    if (isLocked) {
        BiometricLockOverlay(onUnlocked = { sessionUnlocked = true })
        return
    }

    // Inisialisasi Firestore (named database) di Dispatchers.IO agar tidak memblokir UI thread
    val firestore by produceState<FirebaseFirestore?>(initialValue = null, key1 = currentUserId) {
        value = withContext(Dispatchers.IO) {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }
    }

    val db = firestore
    if (db == null) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        return
    }

    AuthenticatedAppShell(
        currentUserId = currentUserId,
        userDisplayName = userDisplayName,
        userEmail = userEmail,
        preferences = preferences,
        firestore = db
    )
}

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    preferences: UserPreferences,
    firestore: FirebaseFirestore
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val financeViewModel: FinanceViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                FinanceViewModel(
                    repository = FinanceRepository(firestore),
                    aiRepository = AiFinanceRepository(),
                    currentUserId = currentUserId,
                    prefsRepository = UserPreferencesRepository(app.applicationContext)
                )
            }
        }
    )

    val aiViewModel: AiAdvisorViewModel = viewModel(
        key = "ai_$currentUserId",
        factory = viewModelFactory {
            initializer { AiAdvisorViewModel(AiFinanceRepository()) }
        }
    )

    val settingsViewModel: SettingsExportViewModel = viewModel(
        key = "settings_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                SettingsExportViewModel(
                    prefsRepository = UserPreferencesRepository(app.applicationContext),
                    financeRepository = FinanceRepository(firestore),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val coupleViewModel: CoupleViewModel = viewModel(
        key = "couple_$currentUserId",
        factory = viewModelFactory {
            initializer {
                CoupleViewModel(
                    repository = CoupleRepository(firestore),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail
                )
            }
        }
    )

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withContext(Dispatchers.IO) {
            WorkScheduler.ensureBillReminderSchedule(context)
        }
    }

    LaunchedEffect(preferences.dailyBackupEnabled) {
        withFrameNanos { }
        withContext(Dispatchers.IO) {
            WorkScheduler.syncDailyBackupSchedule(context, preferences.dailyBackupEnabled)
        }
    }

    val transactionsState by financeViewModel.transactionsState.collectAsStateWithLifecycle()
    val filteredTransactions by financeViewModel.filteredMonthTransactions.collectAsStateWithLifecycle()
    val billsState by financeViewModel.billsState.collectAsStateWithLifecycle()
    val rulesState by financeViewModel.rulesState.collectAsStateWithLifecycle()
    val selectedMonth by financeViewModel.selectedMonth.collectAsStateWithLifecycle()
    val monthlyReport by financeViewModel.monthlyReport.collectAsStateWithLifecycle()
    val searchQuery by financeViewModel.searchQuery.collectAsStateWithLifecycle()
    val filterType by financeViewModel.filterType.collectAsStateWithLifecycle()
    val aiSuggestionState by financeViewModel.aiSuggestionState.collectAsStateWithLifecycle()
    val transactionDraft by financeViewModel.transactionDraft.collectAsStateWithLifecycle()

    val evaluationState by aiViewModel.evaluationState.collectAsStateWithLifecycle()
    val chatMessages by aiViewModel.chatMessages.collectAsStateWithLifecycle()
    val isChatStreaming by aiViewModel.isChatStreaming.collectAsStateWithLifecycle()
    val chatError by aiViewModel.chatError.collectAsStateWithLifecycle()

    val isExportBusy by settingsViewModel.isBusy.collectAsStateWithLifecycle()

    val perspective by coupleViewModel.perspective.collectAsStateWithLifecycle()
    val partnerState by coupleViewModel.partnerState.collectAsStateWithLifecycle()
    val isCoupleBusy by coupleViewModel.isBusy.collectAsStateWithLifecycle()
    val latestGeneratedCode by coupleViewModel.latestGeneratedCode.collectAsStateWithLifecycle()

    val ownerAllTransactions = (transactionsState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(selectedMonth, searchQuery, filterType, ownerAllTransactions) {
        coupleViewModel.syncFiltersFromFinance(
            selectedMonth = selectedMonth,
            searchQuery = searchQuery,
            filterType = filterType,
            ownerTransactions = ownerAllTransactions
        )
    }

    val isPartnerMode = perspective == DashboardPerspective.PARTNER && partnerState.isConnected
    LaunchedEffect(isPartnerMode, partnerState.partnerSharesIncome, filterType) {
        if (isPartnerMode && !partnerState.partnerSharesIncome && filterType == TransactionType.INCOME) {
            financeViewModel.setFilterType(null)
        }
    }

    var activeTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var openCoupleSheetTrigger by rememberSaveable { mutableStateOf(0) }
    var showTransactionSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionRecord?>(null) }
    var createdSheetsInfo by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var pendingSaveBytes by remember { mutableStateOf<ByteArray?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        val bytes = pendingSaveBytes
        pendingSaveBytes = null
        if (uri != null && bytes != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val outputStream = context.contentResolver.openOutputStream(uri)
                    if (outputStream != null) {
                        outputStream.use { it.write(bytes) }
                        settingsViewModel.emitMessage("File laporan berhasil disimpan ke perangkat.")
                    } else {
                        settingsViewModel.emitMessage("Gagal membuka lokasi penyimpanan file.")
                    }
                } catch (e: Exception) {
                    settingsViewModel.emitMessage("Gagal menyimpan file: ${e.localizedMessage}")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        financeViewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        coupleViewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        settingsViewModel.events.collect { event ->
            when (event) {
                is ExportEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is ExportEvent.GoogleSheetsCreated -> {
                    createdSheetsInfo = event.url to event.wasUpdatedExisting
                }
                is ExportEvent.PromptSaveDocument -> {
                    pendingSaveBytes = event.bytes
                    createDocumentLauncher.launch(event.fileName)
                }
                is ExportEvent.ShareFile -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        context.startActivity(Intent.createChooser(shareIntent, event.title))
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar("Tidak ada aplikasi yang tersedia untuk membagikan file.")
                    }
                }
            }
        }
    }

    if (activeTab != AppTab.HOME) {
        BackHandler { activeTab = AppTab.HOME }
    }

    val windowSizeClass = context.findActivity()?.let { calculateWindowSizeClass(it) }
    val useRail = windowSizeClass != null &&
        windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val showBottomBar = !useRail && !(activeTab == AppTab.AI && isImeVisible)

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(windowInsets = WindowInsets.navigationBars) {
                    AppTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(id = tab.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(id = tab.labelRes),
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if ((activeTab == AppTab.HOME || activeTab == AppTab.STATS) && !isPartnerMode) {
                FloatingActionButton(
                    onClick = {
                        editingTransaction = null
                        showTransactionSheet = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_add_transaction")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Catat transaksi baru"
                    )
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            if (useRail) {
                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                    AppTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(id = tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(id = tab.labelRes)) }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopCenter
            ) {
                val contentModifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)

                val allBills = (billsState as? UiState.Success)?.data.orEmpty()
                val totalTxCount = ownerAllTransactions.size
                val effectiveReport = if (isPartnerMode) {
                    partnerState.partnerMonthlyReport ?: monthlyReport
                } else {
                    monthlyReport
                }
                val effectiveTransactionsState = if (isPartnerMode) {
                    UiState.Success(partnerState.partnerFilteredTransactions)
                } else {
                    transactionsState
                }
                val effectiveFilteredTransactions = if (isPartnerMode) {
                    partnerState.partnerFilteredTransactions
                } else {
                    filteredTransactions
                }

                when (activeTab) {
                    AppTab.HOME -> HomeScreen(
                        userDisplayName = userDisplayName,
                        selectedMonth = selectedMonth,
                        report = effectiveReport,
                        transactionsUiState = effectiveTransactionsState,
                        filteredTransactions = effectiveFilteredTransactions,
                        billsUiState = billsState,
                        searchQuery = searchQuery,
                        filterType = filterType,
                        onPrevMonth = financeViewModel::previousMonth,
                        onNextMonth = financeViewModel::nextMonth,
                        onSearchChange = financeViewModel::setSearchQuery,
                        onFilterTypeChange = financeViewModel::setFilterType,
                        onEditTransaction = { tx ->
                            if (!isPartnerMode) {
                                editingTransaction = tx
                                showTransactionSheet = true
                            }
                        },
                        onOpenBillsTab = { activeTab = AppTab.BILLS },
                        onOpenSavingsTab = { activeTab = AppTab.STATS },
                        perspective = perspective,
                        partnerState = partnerState,
                        onPerspectiveChange = coupleViewModel::setPerspective,
                        onOpenCoupleSettings = {
                            activeTab = AppTab.SETTINGS
                            openCoupleSheetTrigger += 1
                        },
                        onAcceptIncomingInvite = coupleViewModel::acceptIncomingInvite,
                        modifier = contentModifier
                    )

                    AppTab.STATS -> StatsAndSavingsScreen(
                        selectedMonth = selectedMonth,
                        report = effectiveReport,
                        onPrevMonth = financeViewModel::previousMonth,
                        onNextMonth = financeViewModel::nextMonth,
                        onSaveSavingsGoal = financeViewModel::upsertSavingsGoal,
                        perspective = perspective,
                        partnerState = partnerState,
                        onPerspectiveChange = coupleViewModel::setPerspective,
                        modifier = contentModifier
                    )

                    AppTab.AI -> AiAdvisorScreen(
                        report = monthlyReport,
                        bills = allBills,
                        totalTransactionCount = totalTxCount,
                        evaluationState = evaluationState,
                        chatMessages = chatMessages,
                        isChatStreaming = isChatStreaming,
                        chatError = chatError,
                        onEvaluateClick = {
                            aiViewModel.evaluateMonthlyFinances(
                                report = monthlyReport,
                                bills = allBills,
                                totalTransactionCount = totalTxCount
                            )
                        },
                        onSendMessage = { question ->
                            aiViewModel.sendChatMessage(
                                question = question,
                                report = monthlyReport,
                                bills = allBills,
                                totalTransactionCount = totalTxCount
                            )
                        },
                        onClearChat = aiViewModel::clearChat,
                        modifier = contentModifier
                    )

                    AppTab.BILLS -> BillsScreen(
                        billsUiState = billsState,
                        onSaveBill = { id, title, amt, cat, due, rec ->
                            financeViewModel.saveBill(id, title, amt, cat, due, rec)
                        },
                        onMarkBillPaid = financeViewModel::markBillPaid,
                        onDeleteBill = financeViewModel::deleteBill,
                        modifier = contentModifier
                    )

                    AppTab.SETTINGS -> SettingsExportScreen(
                        userEmail = userEmail,
                        preferences = preferences,
                        allTransactions = ownerAllTransactions,
                        monthlyReport = monthlyReport,
                        rulesUiState = rulesState,
                        isBusy = isExportBusy,
                        onThemeModeChange = settingsViewModel::setThemeMode,
                        onBiometricToggle = settingsViewModel::setBiometricEnabled,
                        onDefaultModeChange = settingsViewModel::setDefaultCategorizationMode,
                        onSaveCategoryRule = { kw, type, cat ->
                            financeViewModel.saveCategoryRule(kw, type, cat)
                        },
                        onDeleteCategoryRule = financeViewModel::deleteCategoryRule,
                        onDailyBackupToggle = { enabled ->
                            settingsViewModel.setDailyBackupEnabled(context, enabled)
                        },
                        onRunBackupNow = { settingsViewModel.runBackupNow(context) },
                        onShareLatestBackup = { settingsViewModel.shareLatestBackup(context) },
                        onExportPdf = { data, save -> settingsViewModel.exportPdf(context, data, save) },
                        onExportXlsx = { data, save -> settingsViewModel.exportXlsx(context, data, save) },
                        onExportCsv = { data, save -> settingsViewModel.exportCsv(context, data, save) },
                        onExportGoogleSheetsWithToken = { token, data, mode ->
                            settingsViewModel.exportToGoogleSheets(token, data, mode)
                        },
                        onNotifyMessage = settingsViewModel::emitMessage,
                        onSignOutClick = {
                            signOutUser(CredentialManager.create(context), scope)
                        },
                        currentUserId = currentUserId,
                        partnerState = partnerState,
                        isCoupleBusy = isCoupleBusy,
                        latestGeneratedCode = latestGeneratedCode,
                        onGenerateInviteCode = coupleViewModel::generateInviteCode,
                        onSendEmailInvite = coupleViewModel::sendEmailInvite,
                        onJoinWithCode = coupleViewModel::joinWithCode,
                        onAcceptIncomingInvite = coupleViewModel::acceptIncomingInvite,
                        onCancelOrDeclineInvite = coupleViewModel::cancelOrDeclineInvite,
                        onUpdateMyPrivacy = coupleViewModel::updateMyPrivacy,
                        onUnlinkPartner = coupleViewModel::unlinkPartner,
                        openCoupleSheetTrigger = openCoupleSheetTrigger,
                        onCoupleSheetOpened = { openCoupleSheetTrigger = 0 },
                        modifier = contentModifier
                    )
                }
            }
        }
    }

    if (showTransactionSheet) {
        TransactionSheet(
            editingTransaction = editingTransaction,
            defaultMode = preferences.defaultCategorizationMode,
            aiSuggestionState = aiSuggestionState,
            onSuggestFromRules = financeViewModel::suggestFromLocalRules,
            onDetectWithAi = financeViewModel::detectCategoryWithAi,
            onAutoDetectWithAi = financeViewModel::autoDetectCategoryWithAi,
            onClearAiSuggestion = financeViewModel::clearAiSuggestion,
            savedDraft = transactionDraft,
            onDraftChange = financeViewModel::updateTransactionDraft,
            onDiscardDraft = financeViewModel::clearTransactionDraft,
            onSave = { id, type, amt, cat, note, method, mode, occurredAt ->
                financeViewModel.saveTransaction(
                    existingId = id,
                    type = type,
                    amount = amt,
                    category = cat,
                    note = note,
                    paymentMethod = method,
                    mode = mode,
                    occurredAtMillis = occurredAt,
                    onComplete = { showTransactionSheet = false }
                )
            },
            onDelete = if (editingTransaction != null) {
                { txId ->
                    financeViewModel.deleteTransaction(txId)
                    showTransactionSheet = false
                }
            } else null,
            onDismiss = { showTransactionSheet = false }
        )
    }

    createdSheetsInfo?.let { (url, wasUpdated) ->
        AlertDialog(
            onDismissRequest = { createdSheetsInfo = null },
            title = {
                Text(
                    if (wasUpdated) "Spreadsheet Utama Diperbarui"
                    else "Berhasil Diekspor ke Google Sheets"
                )
            },
            text = {
                Text(
                    if (wasUpdated) {
                        "Data terbaru telah ditulis ulang ke file utama CatatKas Anda di Google Sheets."
                    } else {
                        "Spreadsheet laporan Anda telah dibuat dan diisi otomatis."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        createdSheetsInfo = null
                        val viewIntent = Intent(Intent.ACTION_VIEW, url.toUri())
                        try {
                            context.startActivity(viewIntent)
                        } catch (_: Exception) {
                            settingsViewModel.emitMessage("Tidak ada aplikasi untuk membuka tautan Google Sheets.")
                        }
                    }
                ) {
                    Text("Buka Google Sheets")
                }
            },
            dismissButton = {
                TextButton(onClick = { createdSheetsInfo = null }) {
                    Text("Tutup")
                }
            }
        )
    }
}
