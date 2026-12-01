package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.firebase.findActivity
import com.example.data.model.CategorizationMode
import com.example.data.model.CategoryRule
import com.example.data.model.CoupleInvite
import com.example.data.model.ExportReportData
import android.content.Intent
import androidx.core.net.toUri
import com.example.data.model.FinanceCategories
import com.example.data.model.GoogleSheetsExportMode
import com.example.data.model.MonthlyReport
import com.example.data.model.PartnerDashboardState
import com.example.data.model.PartnerDetailMode
import com.example.data.model.ThemeMode
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserPreferences
import com.example.domain.formatDateTime
import com.example.service.BiometricHelper
import com.example.ui.components.CoupleSettingsBottomSheet
import com.example.ui.components.ExportDataBottomSheet
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

private const val SHEETS_SCOPE = "https://www.googleapis.com/auth/spreadsheets"

private enum class ActiveSettingsSheet {
    COUPLE,
    EXPORT,
    BACKUP,
    CATEGORIZATION_MODE,
    CATEGORY_RULES,
    THEME
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsExportScreen(
    userEmail: String,
    preferences: UserPreferences,
    allTransactions: List<TransactionRecord>,
    monthlyReport: MonthlyReport,
    rulesUiState: UiState<List<CategoryRule>>,
    isBusy: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onBiometricToggle: (Boolean) -> Unit,
    onDefaultModeChange: (CategorizationMode) -> Unit,
    onSaveCategoryRule: (String, TransactionType, String) -> Unit,
    onDeleteCategoryRule: (String) -> Unit,
    onDailyBackupToggle: (Boolean) -> Unit,
    onRunBackupNow: () -> Unit,
    onShareLatestBackup: () -> Unit,
    onExportPdf: (ExportReportData, Boolean) -> Unit,
    onExportXlsx: (ExportReportData, Boolean) -> Unit,
    onExportCsv: (ExportReportData, Boolean) -> Unit,
    onExportGoogleSheetsWithToken: (String, ExportReportData, GoogleSheetsExportMode) -> Unit,
    onNotifyMessage: (String) -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier,
    currentUserId: String = "",
    partnerState: PartnerDashboardState = PartnerDashboardState(),
    isCoupleBusy: Boolean = false,
    latestGeneratedCode: String? = null,
    onGenerateInviteCode: () -> Unit = {},
    onSendEmailInvite: (String) -> Unit = {},
    onJoinWithCode: (String) -> Unit = {},
    onAcceptIncomingInvite: (CoupleInvite) -> Unit = {},
    onCancelOrDeclineInvite: (String) -> Unit = {},
    onUpdateMyPrivacy: (PartnerDetailMode, Boolean) -> Unit = { _, _ -> },
    onUnlinkPartner: () -> Unit = {},
    openCoupleSheetTrigger: Int = 0,
    onCoupleSheetOpened: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context.findActivity()

    var activeSheet by remember { mutableStateOf<ActiveSettingsSheet?>(null) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var pendingSheetsRequest by remember { mutableStateOf<Pair<ExportReportData, GoogleSheetsExportMode>?>(null) }

    LaunchedEffect(openCoupleSheetTrigger) {
        if (openCoupleSheetTrigger > 0) {
            activeSheet = ActiveSettingsSheet.COUPLE
            onCoupleSheetOpened()
        }
    }

    val hasLinkedMasterSheet = preferences.masterSheetId.isNotBlank() &&
        (currentUserId.isBlank() || preferences.masterSheetOwnerUid == currentUserId)

    val authConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingSheetsRequest
        pendingSheetsRequest = null
        if (result.resultCode == Activity.RESULT_OK && result.data != null && pending != null) {
            try {
                val authResult = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(result.data)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    onExportGoogleSheetsWithToken(token, pending.first, pending.second)
                } else {
                    onNotifyMessage("Token akses Google Sheets tidak tersedia.")
                }
            } catch (e: Exception) {
                onNotifyMessage("Otorisasi Google Sheets gagal: ${e.localizedMessage}")
            }
        } else {
            onNotifyMessage("Izin akses Google Sheets dibatalkan.")
        }
    }

    fun startGoogleSheetsExport(exportReport: ExportReportData, mode: GoogleSheetsExportMode) {
        if (activity == null) {
            onNotifyMessage("Activity tidak tersedia untuk otorisasi Google Sheets.")
            return
        }
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SHEETS_SCOPE)))
            .build()

        Identity.getAuthorizationClient(activity)
            .authorize(request)
            .addOnSuccessListener { authResult ->
                if (authResult.hasResolution()) {
                    val pendingIntent = authResult.pendingIntent
                    if (pendingIntent != null) {
                        pendingSheetsRequest = exportReport to mode
                        authConsentLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    } else {
                        onNotifyMessage("Dialog izin Google Sheets tidak tersedia.")
                    }
                } else {
                    val token = authResult.accessToken
                    if (!token.isNullOrBlank()) {
                        onExportGoogleSheetsWithToken(token, exportReport, mode)
                    } else {
                        onNotifyMessage("Gagal mendapatkan token akses Google Sheets.")
                    }
                }
            }
            .addOnFailureListener { e ->
                onNotifyMessage("Gagal terhubung ke layanan otorisasi Google: ${e.localizedMessage}")
            }
    }

    val rules = (rulesUiState as? UiState.Success)?.data.orEmpty()
    val backupSubtitle = buildString {
        append(if (preferences.dailyBackupEnabled) "Aktif setiap hari" else "Nonaktif")
        if (preferences.lastBackupAtMillis > 0L) {
            append(" • ")
            append(formatDateTime(preferences.lastBackupAtMillis))
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pengaturan",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (isBusy || isCoupleBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Seksi 0: Mode Pasangan (Couple Mode)
        item {
            val coupleSubtitle = when {
                partnerState.isConnected -> "Terhubung dengan ${partnerState.partnerName} • Hanya baca"
                partnerState.incomingInvites.isNotEmpty() ->
                    "${partnerState.incomingInvites.size} undangan masuk menunggu konfirmasi"
                else -> "Hubungkan via kode atau email Google tanpa mencampuri data"
            }
            SettingsGroupSection(title = "Pasangan") {
                SettingsActionRow(
                    icon = Icons.Filled.Favorite,
                    title = "Mode Pasangan",
                    subtitle = coupleSubtitle,
                    onClick = { activeSheet = ActiveSettingsSheet.COUPLE },
                    testTag = "settings_couple_mode_row"
                )
            }
        }

        // Seksi 1: Data & Cadangan
        item {
            SettingsGroupSection(title = "Data & Cadangan") {
                SettingsActionRow(
                    icon = Icons.Filled.FileDownload,
                    title = "Ekspor Data",
                    subtitle = "PDF, Excel (.xlsx), CSV, atau Google Sheets",
                    onClick = { activeSheet = ActiveSettingsSheet.EXPORT },
                    testTag = "settings_export_data_row"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                ListItem(
                    headlineContent = {
                        Text("Pencadangan Otomatis", style = MaterialTheme.typography.titleSmall)
                    },
                    supportingContent = {
                        Text(
                            text = "$backupSubtitle • Ketuk untuk kelola",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Filled.Backup,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = preferences.dailyBackupEnabled,
                            onCheckedChange = onDailyBackupToggle,
                            modifier = Modifier.testTag("daily_backup_switch")
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .clickable { activeSheet = ActiveSettingsSheet.BACKUP }
                        .testTag("settings_backup_row")
                )
            }
        }

        // Seksi 2: Pencatatan & Otomatisasi
        item {
            SettingsGroupSection(title = "Pencatatan & Otomatisasi") {
                SettingsActionRow(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Mode Kategori Default",
                    subtitle = preferences.defaultCategorizationMode.labelId,
                    onClick = { activeSheet = ActiveSettingsSheet.CATEGORIZATION_MODE },
                    testTag = "settings_mode_row"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                SettingsActionRow(
                    icon = Icons.AutoMirrored.Filled.Rule,
                    title = "Aturan Kata Kunci Kustom",
                    subtitle = if (rules.isEmpty()) {
                        "Kamus bawaan aktif • Belum ada aturan kustom"
                    } else {
                        "${rules.size} aturan kustom aktif"
                    },
                    onClick = { activeSheet = ActiveSettingsSheet.CATEGORY_RULES },
                    testTag = "settings_rules_row"
                )
            }
        }

        // Seksi 3: Tampilan & Keamanan
        item {
            SettingsGroupSection(title = "Tampilan & Keamanan") {
                SettingsActionRow(
                    icon = Icons.Filled.DarkMode,
                    title = "Tema Tampilan",
                    subtitle = preferences.themeMode.labelId,
                    onClick = { activeSheet = ActiveSettingsSheet.THEME },
                    testTag = "settings_theme_row"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                ListItem(
                    headlineContent = {
                        Text("Kunci Biometrik", style = MaterialTheme.typography.titleSmall)
                    },
                    supportingContent = {
                        Text(
                            text = "Minta sidik jari, wajah, atau PIN saat membuka aplikasi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = preferences.biometricEnabled,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable && !BiometricHelper.canAuthenticate(context)) {
                                    onNotifyMessage("Perangkat belum mengaktifkan sidik jari/PIN layar kunci.")
                                } else {
                                    onBiometricToggle(wantEnable)
                                }
                            },
                            modifier = Modifier.testTag("biometric_switch")
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.testTag("settings_biometric_row")
                )
            }
        }

        // Seksi 4: Akun
        item {
            SettingsGroupSection(title = "Akun Tersinkron") {
                ListItem(
                    headlineContent = {
                        Text(
                            text = userEmail.ifBlank { "Akun Google" },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    supportingContent = {
                        Text(
                            text = "Cloud Firestore aktif • ${allTransactions.size} transaksi tersimpan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingContent = {
                        TextButton(
                            onClick = onSignOutClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Keluar", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }
    }

    // Bottom Sheets sesuai baris yang dipilih
    when (activeSheet) {
        ActiveSettingsSheet.COUPLE -> {
            CoupleSettingsBottomSheet(
                partnerState = partnerState,
                isBusy = isCoupleBusy,
                latestGeneratedCode = latestGeneratedCode,
                onGenerateCode = onGenerateInviteCode,
                onSendEmailInvite = onSendEmailInvite,
                onJoinWithCode = onJoinWithCode,
                onAcceptIncomingInvite = onAcceptIncomingInvite,
                onCancelOrDeclineInvite = onCancelOrDeclineInvite,
                onUpdateMyPrivacy = onUpdateMyPrivacy,
                onUnlinkPartner = onUnlinkPartner,
                onNotifyMessage = onNotifyMessage,
                onDismiss = { activeSheet = null }
            )
        }

        ActiveSettingsSheet.EXPORT -> {
            ExportDataBottomSheet(
                allTransactions = allTransactions,
                monthlyReport = monthlyReport,
                isBusy = isBusy,
                hasMasterSheet = hasLinkedMasterSheet,
                masterSheetUpdatedAtMillis = preferences.masterSheetUpdatedAtMillis,
                onOpenMasterSheet = if (hasLinkedMasterSheet && preferences.masterSheetUrl.isNotBlank()) {
                    {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, preferences.masterSheetUrl.toUri()))
                        } catch (_: Exception) {
                            onNotifyMessage("Tidak ada aplikasi untuk membuka tautan Google Sheets.")
                        }
                    }
                } else null,
                onExportPdf = onExportPdf,
                onExportXlsx = onExportXlsx,
                onExportCsv = onExportCsv,
                onExportGoogleSheets = { data, mode -> startGoogleSheetsExport(data, mode) },
                onDismiss = { activeSheet = null }
            )
        }

        ActiveSettingsSheet.BACKUP -> {
            ModalBottomSheet(onDismissRequest = { activeSheet = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Cadangan Data (JSON)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Status terakhir: ${preferences.lastBackupStatus}" +
                            if (preferences.lastBackupAtMillis > 0L) {
                                " (${formatDateTime(preferences.lastBackupAtMillis)})"
                            } else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onRunBackupNow()
                                activeSheet = null
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("backup_now_button")
                        ) {
                            Text("Cadangkan Sekarang")
                        }
                        OutlinedButton(
                            onClick = {
                                onShareLatestBackup()
                                activeSheet = null
                            },
                            enabled = !isBusy && preferences.lastBackupPath.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Bagikan JSON")
                        }
                    }
                }
            }
        }

        ActiveSettingsSheet.CATEGORIZATION_MODE -> {
            ModalBottomSheet(onDismissRequest = { activeSheet = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Mode Kategori Default",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Anda tetap bisa berpindah mode Manual atau Otomatis langsung di formulir transaksi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CategorizationMode.entries.forEach { mode ->
                        val selected = preferences.defaultCategorizationMode == mode
                        ListItem(
                            headlineContent = { Text(mode.labelId) },
                            supportingContent = {
                                Text(
                                    if (mode == CategorizationMode.MANUAL) {
                                        "Pilih sendiri kategori setiap kali mencatat transaksi"
                                    } else {
                                        "Deteksi kategori otomatis dari catatan & aturan kata kunci"
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            trailingContent = {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Aktif",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDefaultModeChange(mode)
                                    activeSheet = null
                                }
                        )
                    }
                }
            }
        }

        ActiveSettingsSheet.CATEGORY_RULES -> {
            ModalBottomSheet(onDismissRequest = { activeSheet = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Aturan Kata Kunci Kustom",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = { showAddRuleDialog = true }) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tambah")
                        }
                    }
                    if (rules.isEmpty()) {
                        Text(
                            text = "Belum ada aturan kustom. Kamus kata kunci bawaan Indonesia tetap aktif saat mode Otomatis dipilih.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        rules.forEach { rule ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "\"${rule.keyword}\" → ${rule.category} (${rule.parsedType.labelId})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onDeleteCategoryRule(rule.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Hapus aturan",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        ActiveSettingsSheet.THEME -> {
            ModalBottomSheet(onDismissRequest = { activeSheet = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Tema Tampilan",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    ThemeMode.entries.forEach { mode ->
                        val selected = preferences.themeMode == mode
                        ListItem(
                            headlineContent = { Text(mode.labelId) },
                            trailingContent = {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Aktif",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onThemeModeChange(mode)
                                    activeSheet = null
                                }
                                .testTag("theme_${mode.name.lowercase()}")
                        )
                    }
                }
            }
        }

        null -> Unit
    }

    if (showAddRuleDialog) {
        AddCategoryRuleDialog(
            onSave = { kw, type, cat ->
                onSaveCategoryRule(kw, type, cat)
                showAddRuleDialog = false
            },
            onDismiss = { showAddRuleDialog = false }
        )
    }
}

@Composable
private fun SettingsGroupSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    ListItem(
        headlineContent = {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
        },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(testTag)
    )
}

@Composable
private fun AddCategoryRuleDialog(
    onSave: (String, TransactionType, String) -> Unit,
    onDismiss: () -> Unit
) {
    var keyword by remember { mutableStateOf("") }
    var txType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var category by remember { mutableStateOf(FinanceCategories.expenseCategories.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
        title = { Text("Tambah Aturan Otomatisasi") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it.take(60) },
                    label = { Text("Kata Kunci Catatan") },
                    placeholder = { Text("Contoh: kopi, gojek, listrik") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    TransactionType.entries.forEachIndexed { idx, t ->
                        SegmentedButton(
                            selected = txType == t,
                            onClick = {
                                txType = t
                                category = if (t == TransactionType.INCOME) {
                                    FinanceCategories.incomeCategories.first()
                                } else {
                                    FinanceCategories.expenseCategories.first()
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, TransactionType.entries.size)
                        ) {
                            Text(t.labelId)
                        }
                    }
                }
                val cats = if (txType == TransactionType.INCOME) {
                    FinanceCategories.incomeCategories
                } else {
                    FinanceCategories.expenseCategories
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    cats.forEach { c ->
                        FilterChip(
                            selected = category == c,
                            onClick = { category = c },
                            label = { Text(c, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (keyword.isNotBlank()) onSave(keyword, txType, category)
                }
            ) {
                Text("Simpan Aturan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
