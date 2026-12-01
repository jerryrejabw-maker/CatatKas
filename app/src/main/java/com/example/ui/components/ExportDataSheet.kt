package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ExportFormat
import com.example.data.model.ExportReportData
import com.example.data.model.ExportScope
import com.example.data.model.GoogleSheetsExportMode
import com.example.data.model.MonthlyReport
import com.example.data.model.TransactionRecord
import com.example.domain.FinanceAnalyticsEngine
import com.example.domain.formatDateShort
import com.example.domain.formatDateTime
import com.example.domain.formatRupiah
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportDataBottomSheet(
    allTransactions: List<TransactionRecord>,
    monthlyReport: MonthlyReport,
    isBusy: Boolean,
    hasMasterSheet: Boolean = false,
    masterSheetUpdatedAtMillis: Long = 0L,
    onOpenMasterSheet: (() -> Unit)? = null,
    onExportPdf: (ExportReportData, Boolean) -> Unit,
    onExportXlsx: (ExportReportData, Boolean) -> Unit,
    onExportCsv: (ExportReportData, Boolean) -> Unit,
    onExportGoogleSheets: (ExportReportData, GoogleSheetsExportMode) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedScope by remember { mutableStateOf(ExportScope.SELECTED_MONTH) }
    var selectedFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var selectedSheetsMode by remember { mutableStateOf(GoogleSheetsExportMode.UPDATE_MASTER) }

    val nowMillis = remember { System.currentTimeMillis() }
    val defaultStartMillis = remember {
        Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_MONTH, -30)
        }.timeInMillis
    }
    var customStartMillis by remember { mutableLongStateOf(defaultStartMillis) }
    var customEndMillis by remember { mutableLongStateOf(nowMillis) }

    val exportData = remember(
        allTransactions,
        monthlyReport,
        selectedScope,
        customStartMillis,
        customEndMillis
    ) {
        FinanceAnalyticsEngine.buildExportReport(
            allTransactions = allTransactions,
            monthlyReport = monthlyReport,
            scope = selectedScope,
            customStartMillis = customStartMillis,
            customEndMillis = customEndMillis
        )
    }

    fun pickDate(initialMillis: Long, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = initialMillis }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                cal.set(year, month, day, 12, 0, 0)
                onPicked(cal.timeInMillis)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ekspor Data",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pilih cakupan data dan format yang diinginkan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                }
            }

            // 1. Cakupan Data
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cakupan Data",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ExportScope.entries.forEachIndexed { idx, scope ->
                        SegmentedButton(
                            selected = selectedScope == scope,
                            onClick = { selectedScope = scope },
                            shape = SegmentedButtonDefaults.itemShape(idx, ExportScope.entries.size),
                            modifier = Modifier.testTag("export_scope_${scope.name.lowercase()}")
                        ) {
                            Text(
                                text = scope.labelId,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (selectedScope == ExportScope.CUSTOM_RANGE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                pickDate(customStartMillis) { picked ->
                                    customStartMillis = picked
                                    if (picked > customEndMillis) customEndMillis = picked
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("export_range_start_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = formatDateShort(customStartMillis),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                pickDate(customEndMillis) { picked ->
                                    customEndMillis = picked
                                    if (picked < customStartMillis) customStartMillis = picked
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("export_range_end_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = formatDateShort(customEndMillis),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Pratinjau Ringkas Data yang Akan Diekspor
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = exportData.periodLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${exportData.transactions.size} transaksi",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (exportData.transactions.isEmpty()) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                        if (exportData.transactions.isEmpty()) {
                            Text(
                                text = "Belum ada transaksi pada cakupan ini. Pilih cakupan lain untuk mengekspor.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Masuk ${formatRupiah(exportData.totalIncome)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Keluar ${formatRupiah(exportData.totalExpense)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // 2. Format Ekspor (Grid 2x2 Ringkas)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pilih Format",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FormatOptionTile(
                        format = ExportFormat.PDF,
                        icon = Icons.Filled.PictureAsPdf,
                        selected = selectedFormat == ExportFormat.PDF,
                        onClick = { selectedFormat = ExportFormat.PDF },
                        modifier = Modifier.weight(1f)
                    )
                    FormatOptionTile(
                        format = ExportFormat.XLSX,
                        icon = Icons.Filled.TableChart,
                        selected = selectedFormat == ExportFormat.XLSX,
                        onClick = { selectedFormat = ExportFormat.XLSX },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FormatOptionTile(
                        format = ExportFormat.CSV,
                        icon = Icons.Filled.Description,
                        selected = selectedFormat == ExportFormat.CSV,
                        onClick = { selectedFormat = ExportFormat.CSV },
                        modifier = Modifier.weight(1f)
                    )
                    FormatOptionTile(
                        format = ExportFormat.GOOGLE_SHEETS,
                        icon = Icons.Filled.CloudUpload,
                        selected = selectedFormat == ExportFormat.GOOGLE_SHEETS,
                        onClick = { selectedFormat = ExportFormat.GOOGLE_SHEETS },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2b. Opsi Target Google Sheets (muncul khusus saat format Google Sheets aktif)
            if (selectedFormat == ExportFormat.GOOGLE_SHEETS) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Target Spreadsheet",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        GoogleSheetsExportMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = selectedSheetsMode == mode,
                                onClick = { selectedSheetsMode = mode },
                                shape = SegmentedButtonDefaults.itemShape(
                                    idx,
                                    GoogleSheetsExportMode.entries.size
                                ),
                                modifier = Modifier.testTag("export_sheets_mode_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = mode.labelId,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val hintText = when {
                                selectedSheetsMode == GoogleSheetsExportMode.CREATE_NEW ->
                                    "Membuat file Google Sheets baru terpisah untuk periode ini."
                                hasMasterSheet && masterSheetUpdatedAtMillis > 0L ->
                                    "Memperbarui 1 file utama CatatKas (terakhir ${formatDateTime(masterSheetUpdatedAtMillis)})."
                                hasMasterSheet ->
                                    "Memperbarui 1 file utama CatatKas yang sudah tertaut."
                                else ->
                                    "Belum ada file utama. Ekspor ini akan membuat 1 file utama yang bisa diperbarui berulang kali."
                            }
                            Text(
                                text = hintText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (selectedSheetsMode == GoogleSheetsExportMode.UPDATE_MASTER &&
                                hasMasterSheet &&
                                onOpenMasterSheet != null
                            ) {
                                TextButton(
                                    onClick = onOpenMasterSheet,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("open_master_sheet_button")
                                ) {
                                    Text("Buka", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Tombol Aksi
            val canExport = !isBusy && exportData.transactions.isNotEmpty()
            if (selectedFormat == ExportFormat.GOOGLE_SHEETS) {
                val sheetsButtonLabel = when {
                    selectedSheetsMode == GoogleSheetsExportMode.CREATE_NEW -> "Buat Spreadsheet Baru"
                    hasMasterSheet -> "Perbarui File Utama"
                    else -> "Buat & Tautkan File Utama"
                }
                Button(
                    onClick = {
                        onExportGoogleSheets(exportData, selectedSheetsMode)
                        onDismiss()
                    },
                    enabled = canExport,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("export_google_sheets_button")
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(sheetsButtonLabel)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            when (selectedFormat) {
                                ExportFormat.PDF -> onExportPdf(exportData, true)
                                ExportFormat.XLSX -> onExportXlsx(exportData, true)
                                ExportFormat.CSV -> onExportCsv(exportData, true)
                                ExportFormat.GOOGLE_SHEETS -> Unit
                            }
                            onDismiss()
                        },
                        enabled = canExport,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("export_save_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan File")
                    }
                    OutlinedButton(
                        onClick = {
                            when (selectedFormat) {
                                ExportFormat.PDF -> onExportPdf(exportData, false)
                                ExportFormat.XLSX -> onExportXlsx(exportData, false)
                                ExportFormat.CSV -> onExportCsv(exportData, false)
                                ExportFormat.GOOGLE_SHEETS -> Unit
                            }
                            onDismiss()
                        },
                        enabled = canExport,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("export_share_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan")
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatOptionTile(
    format: ExportFormat,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("export_format_${format.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Terpilih",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = format.labelId,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = format.subtitleId,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
