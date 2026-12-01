package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CategorizationMode
import com.example.data.model.ExportReportData
import com.example.data.model.GoogleSheetsExportMode
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.example.data.repository.FinanceRepository
import com.example.data.repository.UserPreferencesRepository
import com.example.service.ReportExportManager
import com.example.service.WorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface ExportEvent {
    data class ShareFile(val uri: Uri, val mimeType: String, val title: String) : ExportEvent
    data class PromptSaveDocument(val fileName: String, val mimeType: String, val bytes: ByteArray) : ExportEvent
    data class GoogleSheetsCreated(val url: String, val wasUpdatedExisting: Boolean = false) : ExportEvent
    data class Message(val text: String) : ExportEvent
}

class SettingsExportViewModel(
    private val prefsRepository: UserPreferencesRepository,
    private val financeRepository: FinanceRepository,
    private val currentUserId: String
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserPreferences()
        )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<ExportEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ExportEvent> = _events.asSharedFlow()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setBiometricEnabled(enabled)
            _events.tryEmit(
                ExportEvent.Message(
                    if (enabled) "Kunci biometrik diaktifkan untuk pembukaan aplikasi berikutnya."
                    else "Kunci biometrik dinonaktifkan."
                )
            )
        }
    }

    fun setDefaultCategorizationMode(mode: CategorizationMode) {
        viewModelScope.launch {
            prefsRepository.setDefaultCategorizationMode(mode)
            _events.tryEmit(ExportEvent.Message("Mode pencatatan default diubah ke ${mode.labelId}."))
        }
    }

    fun setDailyBackupEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setDailyBackupEnabled(enabled)
            withContext(Dispatchers.IO) {
                WorkScheduler.syncDailyBackupSchedule(context, enabled)
            }
            _events.tryEmit(
                ExportEvent.Message(
                    if (enabled) "Pencadangan otomatis harian (24 jam) diaktifkan."
                    else "Pencadangan otomatis harian dimatikan."
                )
            )
        }
    }

    fun runBackupNow(context: Context) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val bundle = financeRepository.fetchBackupBundle(currentUserId).getOrThrow()
                val json = ReportExportManager.serializeBackupJson(bundle)
                val path = withContext(Dispatchers.IO) {
                    val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    File(backupDir, "catatkas_backup_$stamp.json").writeText(json)
                    val latest = File(backupDir, "catatkas_backup_latest.json")
                    latest.writeText(json)
                    latest.absolutePath
                }
                val total = bundle.transactions.size + bundle.bills.size
                prefsRepository.recordBackupResult(
                    timestampMillis = System.currentTimeMillis(),
                    path = path,
                    status = "Berhasil ($total item dicadangkan)"
                )
                _events.tryEmit(ExportEvent.Message("Cadangan manual selesai ($total item)."))
            } catch (e: Exception) {
                prefsRepository.recordBackupResult(
                    timestampMillis = System.currentTimeMillis(),
                    path = "",
                    status = "Gagal: ${e.localizedMessage ?: "Kesalahan"}"
                )
                _events.tryEmit(ExportEvent.Message(e.localizedMessage ?: "Gagal membuat cadangan."))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun shareLatestBackup(context: Context) {
        viewModelScope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    val file = File(context.filesDir, "backups/catatkas_backup_latest.json")
                    if (!file.exists()) null
                    else FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
                if (uri == null) {
                    _events.tryEmit(ExportEvent.Message("Belum ada file cadangan. Tekan Cadangkan Sekarang dulu."))
                    return@launch
                }
                _events.tryEmit(ExportEvent.ShareFile(uri, "application/json", "Bagikan Cadangan CatatKas"))
            } catch (e: Exception) {
                _events.tryEmit(ExportEvent.Message("Gagal membagikan cadangan: ${e.localizedMessage ?: "Kesalahan file"}"))
            }
        }
    }

    fun exportPdf(context: Context, report: ExportReportData, saveToDevice: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val bytes = ReportExportManager.generatePdfBytes(report)
                val fileName = "CatatKas_${report.fileSlug}.pdf"
                if (saveToDevice) {
                    _events.tryEmit(ExportEvent.PromptSaveDocument(fileName, "application/pdf", bytes))
                } else {
                    val uri = ReportExportManager.saveToCacheAndGetUri(context, fileName, bytes)
                    _events.tryEmit(ExportEvent.ShareFile(uri, "application/pdf", "Bagikan Laporan PDF"))
                }
            } catch (e: Exception) {
                _events.tryEmit(ExportEvent.Message("Gagal membuat PDF: ${e.localizedMessage}"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun exportXlsx(context: Context, report: ExportReportData, saveToDevice: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val bytes = ReportExportManager.generateXlsxBytes(report)
                val fileName = "CatatKas_${report.fileSlug}.xlsx"
                val mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                if (saveToDevice) {
                    _events.tryEmit(ExportEvent.PromptSaveDocument(fileName, mime, bytes))
                } else {
                    val uri = ReportExportManager.saveToCacheAndGetUri(context, fileName, bytes)
                    _events.tryEmit(ExportEvent.ShareFile(uri, mime, "Bagikan Excel (.xlsx)"))
                }
            } catch (e: Exception) {
                _events.tryEmit(ExportEvent.Message("Gagal membuat Excel: ${e.localizedMessage}"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun exportCsv(context: Context, report: ExportReportData, saveToDevice: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val bytes = ReportExportManager.generateCsvBytes(report)
                val fileName = "CatatKas_${report.fileSlug}.csv"
                val mime = "text/csv"
                if (saveToDevice) {
                    _events.tryEmit(ExportEvent.PromptSaveDocument(fileName, mime, bytes))
                } else {
                    val uri = ReportExportManager.saveToCacheAndGetUri(context, fileName, bytes)
                    _events.tryEmit(ExportEvent.ShareFile(uri, mime, "Bagikan CSV Spreadsheet"))
                }
            } catch (e: Exception) {
                _events.tryEmit(ExportEvent.Message("Gagal membuat CSV: ${e.localizedMessage}"))
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun exportToGoogleSheets(
        accessToken: String,
        report: ExportReportData,
        mode: GoogleSheetsExportMode = GoogleSheetsExportMode.UPDATE_MASTER
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val prefs = prefsRepository.preferencesFlow.first()
                val existingId = if (
                    mode == GoogleSheetsExportMode.UPDATE_MASTER &&
                    prefs.masterSheetOwnerUid == currentUserId &&
                    prefs.masterSheetId.isNotBlank()
                ) {
                    prefs.masterSheetId
                } else {
                    null
                }
                val res = ReportExportManager.exportToGoogleSheets(
                    accessToken = accessToken,
                    report = report,
                    mode = mode,
                    existingSpreadsheetId = existingId
                )
                res.onSuccess { result ->
                    if (mode == GoogleSheetsExportMode.UPDATE_MASTER) {
                        prefsRepository.saveMasterSpreadsheet(
                            ownerUid = currentUserId,
                            spreadsheetId = result.spreadsheetId,
                            spreadsheetUrl = result.spreadsheetUrl
                        )
                    }
                    _events.tryEmit(
                        ExportEvent.GoogleSheetsCreated(
                            url = result.spreadsheetUrl,
                            wasUpdatedExisting = result.wasUpdatedExisting
                        )
                    )
                }.onFailure { err ->
                    _events.tryEmit(
                        ExportEvent.Message(err.localizedMessage ?: "Gagal mengekspor ke Google Sheets.")
                    )
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun emitMessage(text: String) {
        _events.tryEmit(ExportEvent.Message(text))
    }
}
