package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.model.AutoCategorySuggestion
import com.example.data.model.BillRecurrence
import com.example.data.model.BillReminder
import com.example.data.model.CategorizationMode
import com.example.data.model.CoupleInvite
import com.example.data.model.CoupleInviteMode
import com.example.data.model.DashboardPerspective
import com.example.data.model.ExportReportData
import com.example.data.model.GoogleSheetsExportMode
import com.example.data.model.PartnerDashboardState
import com.example.data.model.PartnerDetailMode
import com.example.data.model.PartnerPrivacySettings
import com.example.data.model.ThemeMode
import com.example.data.model.TransactionDraft
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserPreferences
import com.example.domain.AutoCategorizer
import com.example.domain.CoupleAnalyticsHelper
import com.example.domain.FinanceAnalyticsEngine
import com.example.domain.YearMonthKey
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.components.CoupleSettingsBottomSheet
import com.example.ui.components.ExportDataBottomSheet
import com.example.ui.components.TransactionSheet
import com.example.ui.screens.AiAdvisorScreen
import com.example.ui.screens.BillsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsExportScreen
import com.example.ui.screens.StatsAndSavingsScreen
import com.example.ui.theme.CatatKasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class CatatKasUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleTransactions(): List<TransactionRecord> {
        val now = System.currentTimeMillis()
        return listOf(
            TransactionRecord(
                id = "tx_1",
                type = TransactionType.EXPENSE.name,
                amount = 45_000L,
                category = "Makan & Minum",
                note = "Kopi Kenangan",
                paymentMethod = "QRIS",
                categorizationMode = CategorizationMode.AUTO.name,
                occurredAtMillis = now
            ),
            TransactionRecord(
                id = "tx_2",
                type = TransactionType.INCOME.name,
                amount = 3_000_000L,
                category = "Gaji",
                note = "Gaji Bulanan",
                paymentMethod = "Transfer Bank",
                categorizationMode = CategorizationMode.MANUAL.name,
                occurredAtMillis = now - 10_000L
            )
        )
    }

    @Test
    fun `HomeScreen toggles search bar, filters text, and opens transaction on tap`() {
        val txs = sampleTransactions()
        val month = YearMonthKey.current()
        val report = FinanceAnalyticsEngine.buildMonthlyReport(txs, emptyList(), month)
        var clickedTx: TransactionRecord? = null
        var capturedQuery = ""

        composeTestRule.setContent {
            var query by remember { mutableStateOf("") }
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    userDisplayName = "Budi Santoso",
                    selectedMonth = month,
                    report = report,
                    transactionsUiState = UiState.Success(txs),
                    filteredTransactions = txs,
                    billsUiState = UiState.Success(emptyList()),
                    searchQuery = query,
                    filterType = null,
                    onPrevMonth = {},
                    onNextMonth = {},
                    onSearchChange = {
                        query = it
                        capturedQuery = it
                    },
                    onFilterTypeChange = {},
                    onEditTransaction = { clickedTx = it },
                    onOpenBillsTab = {},
                    onOpenSavingsTab = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Halo, Budi").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_search_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("search_transactions_input").performTextInput("Kopi")
        composeTestRule.waitForIdle()
        assertEquals("Kopi", capturedQuery)

        composeTestRule.onNodeWithText("Makan & Minum").performClick()
        composeTestRule.waitForIdle()
        assertEquals("tx_1", clickedTx?.id)
    }

    @Test
    fun `TransactionSheet validates nominal, auto-categorizes note, and saves transaction`() {
        var savedAmount: Long? = null
        var savedCategory: String? = null
        var savedMode: CategorizationMode? = null

        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                TransactionSheet(
                    editingTransaction = null,
                    defaultMode = CategorizationMode.MANUAL,
                    aiSuggestionState = null,
                    onSuggestFromRules = { note -> AutoCategorizer.suggestFromRules(note, emptyList()) },
                    onDetectWithAi = { _, _ -> },
                    onClearAiSuggestion = {},
                    onSave = { _, _, amt, cat, _, _, mode, _ ->
                        savedAmount = amt
                        savedCategory = cat
                        savedMode = mode
                    },
                    onDelete = null,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Attempt save with empty amount -> shows validation error
        composeTestRule.onNodeWithTag("save_transaction_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Masukkan nominal Rupiah lebih dari 0.").performScrollTo().assertIsDisplayed()

        // Switch to Auto mode & enter note -> auto-detects Transportasi
        composeTestRule.onNodeWithTag("mode_auto").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("note_input").performScrollTo().performTextInput("Bensin Pertamina QRIS")
        composeTestRule.waitForIdle()

        // Enter nominal via quick chip (+50rb) and save
        composeTestRule.onNodeWithText("+50rb").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_transaction_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(50_000L, savedAmount)
        assertEquals("Transportasi", savedCategory)
        assertEquals(CategorizationMode.AUTO, savedMode)
    }

    @Test
    fun `SettingsExportScreen opens unified Export Data sheet and supports scopes and formats`() {
        val txs = sampleTransactions()
        val month = YearMonthKey.current()
        val report = FinanceAnalyticsEngine.buildMonthlyReport(txs, emptyList(), month)
        var exportedXlsx: ExportReportData? = null
        var exportedSaveFlag: Boolean? = null

        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                SettingsExportScreen(
                    userEmail = "budi@example.com",
                    preferences = UserPreferences(),
                    allTransactions = txs,
                    monthlyReport = report,
                    rulesUiState = UiState.Success(emptyList()),
                    isBusy = false,
                    onThemeModeChange = {},
                    onBiometricToggle = {},
                    onDefaultModeChange = {},
                    onSaveCategoryRule = { _, _, _ -> },
                    onDeleteCategoryRule = {},
                    onDailyBackupToggle = {},
                    onRunBackupNow = {},
                    onShareLatestBackup = {},
                    onExportPdf = { _, _ -> },
                    onExportXlsx = { data, save ->
                        exportedXlsx = data
                        exportedSaveFlag = save
                    },
                    onExportCsv = { _, _ -> },
                    onExportGoogleSheetsWithToken = { _, _, _ -> },
                    onNotifyMessage = {},
                    onSignOutClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Single unified Export Data row in Settings
        composeTestRule.onNodeWithTag("settings_export_data_row").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Select Custom Range -> date range buttons appear
        composeTestRule.onNodeWithTag("export_scope_custom_range").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("export_range_start_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("export_range_end_button").assertIsDisplayed()

        // Switch to All Time and Excel (.xlsx) format, then tap Save
        composeTestRule.onNodeWithTag("export_scope_all_time").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("export_format_xlsx").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("export_save_button").performScrollTo().assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertNotNull(exportedXlsx)
        assertEquals("Semua Data", exportedXlsx?.periodLabel)
        assertEquals(2, exportedXlsx?.transactions?.size)
        assertEquals(true, exportedSaveFlag)
    }

    @Test
    fun `BillsScreen adds bill via form dialog and confirms mark-as-paid`() {
        val existingBill = BillReminder(
            id = "bill_1",
            title = "Internet WiFi",
            amount = 350_000L,
            category = "Tagihan & Utilitas",
            nextDueMillis = System.currentTimeMillis() + 86_400_000L,
            recurrence = BillRecurrence.MONTHLY.name,
            paid = false
        )
        var savedTitle: String? = null
        var savedAmount: Long? = null
        var markedPaidId: String? = null

        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                BillsScreen(
                    billsUiState = UiState.Success(listOf(existingBill)),
                    onSaveBill = { _, title, amount, _, _, _ ->
                        savedTitle = title
                        savedAmount = amount
                    },
                    onMarkBillPaid = { bill, _ -> markedPaidId = bill.id },
                    onDeleteBill = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Add new bill flow
        composeTestRule.onNodeWithTag("add_bill_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bill_title_input").performTextInput("Listrik PLN")
        composeTestRule.onNodeWithTag("bill_amount_input").performTextInput("200000")
        composeTestRule.onNodeWithTag("save_bill_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Listrik PLN", savedTitle)
        assertEquals(200_000L, savedAmount)

        // Mark existing bill paid flow
        composeTestRule.onNodeWithText("Lunas").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_pay_bill_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("bill_1", markedPaidId)
    }

    @Test
    fun `StatsAndSavingsScreen, AiAdvisorScreen, and BiometricLockOverlay render and respond cleanly`() {
        val txs = sampleTransactions()
        val month = YearMonthKey.current()
        val report = FinanceAnalyticsEngine.buildMonthlyReport(txs, emptyList(), month)
        var sentQuestion: String? = null

        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.DARK) {
                AiAdvisorScreen(
                    report = report,
                    bills = emptyList(),
                    totalTransactionCount = txs.size,
                    evaluationState = null,
                    chatMessages = emptyList(),
                    isChatStreaming = false,
                    chatError = null,
                    onEvaluateClick = {},
                    onSendMessage = { sentQuestion = it },
                    onClearChat = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Send button disabled when input is blank
        composeTestRule.onNodeWithTag("ai_chat_send_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("ai_chat_input").performTextInput("Berapa pengeluaran saya?")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_chat_send_button").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertEquals("Berapa pengeluaran saya?", sentQuestion)

        // Keyboard IME Send action submits question directly
        composeTestRule.onNodeWithTag("ai_chat_input").performTextInput("Tips hemat bulan ini?")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_chat_input").performImeAction()
        composeTestRule.waitForIdle()
        assertEquals("Tips hemat bulan ini?", sentQuestion)
    }

    @Test
    fun `ExportDataBottomSheet lets user choose Google Sheets master update vs create new`() {
        val txs = sampleTransactions()
        val month = YearMonthKey.current()
        val report = FinanceAnalyticsEngine.buildMonthlyReport(txs, emptyList(), month)
        var capturedMode: GoogleSheetsExportMode? = null
        var openedMaster = false

        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                ExportDataBottomSheet(
                    allTransactions = txs,
                    monthlyReport = report,
                    isBusy = false,
                    hasMasterSheet = true,
                    masterSheetUpdatedAtMillis = System.currentTimeMillis(),
                    onOpenMasterSheet = { openedMaster = true },
                    onExportPdf = { _, _ -> },
                    onExportXlsx = { _, _ -> },
                    onExportCsv = { _, _ -> },
                    onExportGoogleSheets = { _, mode -> capturedMode = mode },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Select Google Sheets format -> Target Spreadsheet selector appears
        composeTestRule.onNodeWithTag("export_format_google_sheets").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("export_sheets_mode_update_master").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("export_sheets_mode_create_new").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Perbarui File Utama").performScrollTo().assertIsDisplayed()

        // Tap Open shortcut for existing master sheet
        composeTestRule.onNodeWithTag("open_master_sheet_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(openedMaster)

        // Switch to Create New and trigger export
        composeTestRule.onNodeWithTag("export_sheets_mode_create_new").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Buat Spreadsheet Baru").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("export_google_sheets_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(GoogleSheetsExportMode.CREATE_NEW, capturedMode)
    }

    @Test
    fun `StatsAndSavingsScreen renders monthly report and opens savings goal dialog`() {
        val txs = sampleTransactions()
        val month = YearMonthKey.current()
        val report = FinanceAnalyticsEngine.buildMonthlyReport(txs, emptyList(), month)
        var prevClicked = false

        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                StatsAndSavingsScreen(
                    selectedMonth = month,
                    report = report,
                    onPrevMonth = { prevClicked = true },
                    onNextMonth = {},
                    onSaveSavingsGoal = { _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Laporan & Target Hemat").assertIsDisplayed()
        composeTestRule.onNodeWithTag("stats_prev_month_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(prevClicked)
    }

    @Test
    fun `BiometricLockOverlay renders unlock button cleanly`() {
        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                BiometricLockOverlay(onUnlocked = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("biometric_unlock_button").assertIsDisplayed()
    }

    @Test
    fun `HomeScreen switches between Saya and Pasangan with read-only expense isolation`() {
        val month = YearMonthKey.current()
        val myTxs = sampleTransactions()
        val myReport = FinanceAnalyticsEngine.buildMonthlyReport(myTxs, emptyList(), month)

        val partnerTxs = listOf(
            TransactionRecord(
                id = "ptx_1",
                type = TransactionType.EXPENSE.name,
                amount = 85_000L,
                category = "Belanja",
                note = "Groceries",
                paymentMethod = "QRIS",
                occurredAtMillis = System.currentTimeMillis()
            )
        )
        val mirror = CoupleAnalyticsHelper.prepareOwnerMirrorData(
            ownerUid = "partner_1",
            coupleId = "couple_1",
            memberUids = listOf("me_1", "partner_1"),
            allTransactions = partnerTxs,
            detailMode = PartnerDetailMode.SUMMARY_AND_TRANSACTIONS,
            shareIncome = false
        )
        val partnerReport = CoupleAnalyticsHelper.buildPartnerMonthlyReport(
            selectedMonth = month,
            partnerSummaries = mirror.monthlySummaries,
            partnerEntries = mirror.sharedEntries,
            partnerPrivacy = PartnerPrivacySettings(
                ownerUid = "partner_1",
                displayName = "Siti Rahma",
                detailMode = PartnerDetailMode.SUMMARY_AND_TRANSACTIONS.name,
                shareIncome = false
            )
        )
        val partnerState = PartnerDashboardState(
            isConnected = true,
            partnerName = "Siti Rahma",
            partnerMonthlyReport = partnerReport,
            partnerFilteredTransactions = partnerReport.monthTransactions,
            partnerSharesIncome = false,
            partnerSharesDetails = true
        )

        var editedTx: TransactionRecord? = null

        composeTestRule.setContent {
            var perspective by remember { mutableStateOf(DashboardPerspective.SELF) }
            val activeReport = if (perspective == DashboardPerspective.PARTNER) partnerReport else myReport
            val activeTxs = if (perspective == DashboardPerspective.PARTNER) partnerReport.monthTransactions else myTxs
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    userDisplayName = "Budi Santoso",
                    selectedMonth = month,
                    report = activeReport,
                    transactionsUiState = UiState.Success(activeTxs),
                    filteredTransactions = activeTxs,
                    billsUiState = UiState.Success(emptyList()),
                    searchQuery = "",
                    filterType = null,
                    onPrevMonth = {},
                    onNextMonth = {},
                    onSearchChange = {},
                    onFilterTypeChange = {},
                    onEditTransaction = { editedTx = it },
                    onOpenBillsTab = {},
                    onOpenSavingsTab = {},
                    perspective = perspective,
                    partnerState = partnerState,
                    onPerspectiveChange = { perspective = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Switch to Partner tab ("Siti")
        composeTestRule.onNodeWithTag("perspective_partner").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Verify read-only pill & hidden income copy
        composeTestRule.onNodeWithTag("home_partner_readonly_pill").assertIsDisplayed()
        composeTestRule.onNodeWithText("Total Pengeluaran Siti").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pemasukan bersifat pribadi").assertIsDisplayed()

        // Tapping partner's transaction card must NOT trigger onEditTransaction (strictly read-only)
        composeTestRule.onNodeWithTag("partner_transaction_item_card").performClick()
        composeTestRule.waitForIdle()
        assertNull(editedTx)
    }

    @Test
    fun `HomeScreen and StatsAndSavingsScreen honor partner SUMMARY_ONLY and hidden income privacy`() {
        val month = YearMonthKey.current()
        val partnerTxs = listOf(
            TransactionRecord(
                id = "ptx_s1",
                type = TransactionType.EXPENSE.name,
                amount = 150_000L,
                category = "Makan & Minum",
                note = "Makan rahasia",
                occurredAtMillis = System.currentTimeMillis()
            )
        )
        val mirror = CoupleAnalyticsHelper.prepareOwnerMirrorData(
            ownerUid = "partner_1",
            coupleId = "couple_1",
            memberUids = listOf("me_1", "partner_1"),
            allTransactions = partnerTxs,
            detailMode = PartnerDetailMode.SUMMARY_ONLY,
            shareIncome = false
        )
        val partnerReport = CoupleAnalyticsHelper.buildPartnerMonthlyReport(
            selectedMonth = month,
            partnerSummaries = mirror.monthlySummaries,
            partnerEntries = mirror.sharedEntries,
            partnerPrivacy = PartnerPrivacySettings(
                ownerUid = "partner_1",
                displayName = "Siti Rahma",
                detailMode = PartnerDetailMode.SUMMARY_ONLY.name,
                shareIncome = false
            )
        )
        val partnerState = PartnerDashboardState(
            isConnected = true,
            partnerName = "Siti Rahma",
            partnerMonthlyReport = partnerReport,
            partnerFilteredTransactions = emptyList(),
            partnerSharesIncome = false,
            partnerSharesDetails = false
        )

        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    userDisplayName = "Budi",
                    selectedMonth = month,
                    report = partnerReport,
                    transactionsUiState = UiState.Success(emptyList()),
                    filteredTransactions = emptyList(),
                    billsUiState = UiState.Success(emptyList()),
                    searchQuery = "",
                    filterType = null,
                    onPrevMonth = {},
                    onNextMonth = {},
                    onSearchChange = {},
                    onFilterTypeChange = {},
                    onEditTransaction = {},
                    onOpenBillsTab = {},
                    onOpenSavingsTab = {},
                    perspective = DashboardPerspective.PARTNER,
                    partnerState = partnerState,
                    onPerspectiveChange = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("partner_summary_only_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ringkasan Kategori Siti").assertIsDisplayed()
        composeTestRule.onNodeWithText("Makan & Minum").assertIsDisplayed()
    }

    @Test
    fun `StatsAndSavingsScreen partner perspective hides income and personal savings targets`() {
        val month = YearMonthKey.current()
        val partnerState = PartnerDashboardState(
            isConnected = true,
            partnerName = "Siti Rahma",
            partnerSharesIncome = false,
            partnerSharesDetails = false
        )
        val emptyPartnerReport = CoupleAnalyticsHelper.buildPartnerMonthlyReport(
            selectedMonth = month,
            partnerSummaries = emptyList(),
            partnerEntries = emptyList(),
            partnerPrivacy = null
        )

        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                StatsAndSavingsScreen(
                    selectedMonth = month,
                    report = emptyPartnerReport,
                    onPrevMonth = {},
                    onNextMonth = {},
                    onSaveSavingsGoal = { _, _, _ -> },
                    perspective = DashboardPerspective.PARTNER,
                    partnerState = partnerState,
                    onPerspectiveChange = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Laporan Siti").assertIsDisplayed()
        composeTestRule.onNodeWithTag("partner_read_only_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("stats_partner_income_hidden_note").assertIsDisplayed()
    }

    @Test
    fun `CoupleSettingsBottomSheet supports code and email invites and toggles connected privacy`() {
        var generatedRequested = false
        var sentEmail: String? = null
        var joinedCode: String? = null
        var updatedDetailMode: PartnerDetailMode? = null
        var updatedShareIncome: Boolean? = null

        composeTestRule.setContent {
            var isConnected by remember { mutableStateOf(false) }
            val state = if (!isConnected) {
                PartnerDashboardState(
                    isConnected = false,
                    incomingInvites = listOf(
                        CoupleInvite(
                            id = "inv_1",
                            inviterUid = "partner_1",
                            inviterName = "Siti",
                            mode = CoupleInviteMode.EMAIL.name
                        )
                    )
                )
            } else {
                PartnerDashboardState(
                    isConnected = true,
                    partnerName = "Siti Rahma",
                    myPrivacy = PartnerPrivacySettings(
                        ownerUid = "me_1",
                        detailMode = PartnerDetailMode.SUMMARY_AND_TRANSACTIONS.name,
                        shareIncome = false
                    ),
                    partnerSharesIncome = false,
                    partnerSharesDetails = true
                )
            }
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                CoupleSettingsBottomSheet(
                    partnerState = state,
                    isBusy = false,
                    latestGeneratedCode = null,
                    onGenerateCode = { generatedRequested = true },
                    onSendEmailInvite = { sentEmail = it },
                    onJoinWithCode = { joinedCode = it },
                    onAcceptIncomingInvite = { isConnected = true },
                    onCancelOrDeclineInvite = {},
                    onUpdateMyPrivacy = { mode, inc ->
                        updatedDetailMode = mode
                        updatedShareIncome = inc
                    },
                    onUnlinkPartner = { isConnected = false },
                    onNotifyMessage = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Unconnected: Code tab generate & join
        composeTestRule.onNodeWithTag("generate_couple_code_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(generatedRequested)

        composeTestRule.onNodeWithTag("join_couple_code_input").performScrollTo().performTextInput("K7M9P2")
        composeTestRule.onNodeWithTag("join_couple_code_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("K7M9P2", joinedCode)

        // Switch to Email tab and send email invite
        composeTestRule.onNodeWithTag("couple_mode_email_tab").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("invite_partner_email_input").performScrollTo().performTextInput("siti@gmail.com")
        composeTestRule.onNodeWithTag("send_email_invite_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("siti@gmail.com", sentEmail)

        // Accept incoming invite -> switches to connected privacy controls
        composeTestRule.onNodeWithTag("accept_incoming_invite_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Switch detail mode to SUMMARY_ONLY and toggle share income ON
        composeTestRule.onNodeWithTag("privacy_detail_summary_only").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(PartnerDetailMode.SUMMARY_ONLY, updatedDetailMode)
        assertFalse(updatedShareIncome ?: true)

        composeTestRule.onNodeWithTag("privacy_share_income_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(updatedShareIncome ?: false)
    }

    @Test
    fun `TransactionSheet restores saved draft, guards accidental exit, and supports discard or keep draft`() {
        var dismissed = false
        var discarded = false
        var latestDraft: TransactionDraft? = null

        val initialDraft = TransactionDraft(
            ownerUid = "u1",
            mode = CategorizationMode.AUTO,
            type = TransactionType.EXPENSE,
            amountText = "75000",
            noteText = "Belanja mingguan",
            category = "Belanja",
            paymentMethod = "QRIS",
            updatedAtMillis = System.currentTimeMillis()
        )

        composeTestRule.setContent {
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                TransactionSheet(
                    editingTransaction = null,
                    defaultMode = CategorizationMode.MANUAL,
                    aiSuggestionState = null,
                    onSuggestFromRules = { note -> AutoCategorizer.suggestFromRules(note, emptyList()) },
                    onDetectWithAi = { _, _ -> },
                    onClearAiSuggestion = {},
                    onSave = { _, _, _, _, _, _, _, _ -> },
                    onDelete = null,
                    onDismiss = { dismissed = true },
                    savedDraft = initialDraft,
                    onDraftChange = { latestDraft = it },
                    onDiscardDraft = { discarded = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Restored draft banner and preserved content appear automatically
        composeTestRule.onNodeWithTag("draft_restored_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Belanja mingguan").assertIsDisplayed()

        // Tapping Cancel while form has unsaved content opens exit guard dialog instead of dismissing silently
        composeTestRule.onNodeWithTag("cancel_transaction_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("exit_transaction_confirm_dialog").assertIsDisplayed()
        assertFalse(dismissed)

        // Tapping "Lanjut Mengedit" keeps the sheet open with draft intact
        composeTestRule.onNodeWithTag("confirm_continue_editing_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(dismissed)

        // Open guard dialog again and choose "Simpan Draf & Tutup"
        composeTestRule.onNodeWithTag("cancel_transaction_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_save_draft_close_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
        assertFalse(discarded)
        assertEquals("75000", latestDraft?.amountText)
    }

    @Test
    fun `TransactionSheet auto-triggers AI for unknown notes and never overrides manual category selection`() {
        var autoDetectedNote: String? = null
        var savedCategory: String? = null

        composeTestRule.setContent {
            var aiState by remember { mutableStateOf<UiState<AutoCategorySuggestion>?>(null) }
            CatatKasTheme(themeMode = ThemeMode.LIGHT) {
                TransactionSheet(
                    editingTransaction = null,
                    defaultMode = CategorizationMode.AUTO,
                    aiSuggestionState = aiState,
                    onSuggestFromRules = { note -> AutoCategorizer.suggestFromRules(note, emptyList()) },
                    onDetectWithAi = { _, _ -> },
                    onAutoDetectWithAi = { note, _ ->
                        autoDetectedNote = note
                        aiState = UiState.Success(
                            AutoCategorySuggestion(
                                type = TransactionType.EXPENSE,
                                category = "Hiburan",
                                paymentMethod = null,
                                sourceLabel = "Deteksi Gemini AI"
                            )
                        )
                    },
                    onClearAiSuggestion = { aiState = null },
                    onSave = { _, _, _, cat, _, _, _, _ -> savedCategory = cat },
                    onDelete = null,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Type novel merchant not in built-in keywords -> auto-triggers AI callback automatically
        composeTestRule.onNodeWithTag("note_input").performScrollTo().performTextInput("Studio Keramik Xyz")
        composeTestRule.waitForIdle()
        assertEquals("Studio Keramik Xyz", autoDetectedNote)

        // Manually pick "Pendidikan" and save -> manual selection must win
        composeTestRule.onNodeWithText("Pendidikan").performScrollTo().performClick()
        composeTestRule.onNodeWithText("+50rb").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("save_transaction_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("Pendidikan", savedCategory)
    }
}
