package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CategorizationMode
import com.example.data.model.ThemeMode
import com.example.data.model.TransactionDraft
import com.example.data.model.TransactionType
import com.example.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "catatkas_prefs")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val DEFAULT_CAT_MODE = stringPreferencesKey("default_categorization_mode")
        val DAILY_BACKUP_ENABLED = booleanPreferencesKey("daily_backup_enabled")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at_millis")
        val LAST_BACKUP_PATH = stringPreferencesKey("last_backup_path")
        val LAST_BACKUP_STATUS = stringPreferencesKey("last_backup_status")
        val MASTER_SHEET_ID = stringPreferencesKey("master_sheet_id")
        val MASTER_SHEET_URL = stringPreferencesKey("master_sheet_url")
        val MASTER_SHEET_UPDATED_AT = longPreferencesKey("master_sheet_updated_at_millis")
        val MASTER_SHEET_OWNER_UID = stringPreferencesKey("master_sheet_owner_uid")

        val DRAFT_OWNER_UID = stringPreferencesKey("tx_draft_owner_uid")
        val DRAFT_MODE = stringPreferencesKey("tx_draft_mode")
        val DRAFT_TYPE = stringPreferencesKey("tx_draft_type")
        val DRAFT_AMOUNT = stringPreferencesKey("tx_draft_amount")
        val DRAFT_NOTE = stringPreferencesKey("tx_draft_note")
        val DRAFT_CATEGORY = stringPreferencesKey("tx_draft_category")
        val DRAFT_PAYMENT = stringPreferencesKey("tx_draft_payment")
        val DRAFT_UPDATED_AT = longPreferencesKey("tx_draft_updated_at")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = ThemeMode.fromRaw(prefs[Keys.THEME_MODE]),
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            defaultCategorizationMode = CategorizationMode.fromRaw(prefs[Keys.DEFAULT_CAT_MODE]),
            dailyBackupEnabled = prefs[Keys.DAILY_BACKUP_ENABLED] ?: true,
            lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT] ?: 0L,
            lastBackupPath = prefs[Keys.LAST_BACKUP_PATH].orEmpty(),
            lastBackupStatus = prefs[Keys.LAST_BACKUP_STATUS] ?: "Belum pernah dicadangkan",
            masterSheetId = prefs[Keys.MASTER_SHEET_ID].orEmpty(),
            masterSheetUrl = prefs[Keys.MASTER_SHEET_URL].orEmpty(),
            masterSheetUpdatedAtMillis = prefs[Keys.MASTER_SHEET_UPDATED_AT] ?: 0L,
            masterSheetOwnerUid = prefs[Keys.MASTER_SHEET_OWNER_UID].orEmpty()
        )
    }

    val transactionDraftFlow: Flow<TransactionDraft> = context.dataStore.data.map { prefs ->
        TransactionDraft(
            ownerUid = prefs[Keys.DRAFT_OWNER_UID].orEmpty(),
            mode = CategorizationMode.fromRaw(prefs[Keys.DRAFT_MODE]),
            type = TransactionType.fromRaw(prefs[Keys.DRAFT_TYPE]),
            amountText = prefs[Keys.DRAFT_AMOUNT].orEmpty(),
            noteText = prefs[Keys.DRAFT_NOTE].orEmpty(),
            category = prefs[Keys.DRAFT_CATEGORY].orEmpty(),
            paymentMethod = prefs[Keys.DRAFT_PAYMENT].orEmpty(),
            updatedAtMillis = prefs[Keys.DRAFT_UPDATED_AT] ?: 0L
        )
    }

    suspend fun saveTransactionDraft(draft: TransactionDraft) {
        context.dataStore.edit {
            it[Keys.DRAFT_OWNER_UID] = draft.ownerUid
            it[Keys.DRAFT_MODE] = draft.mode.name
            it[Keys.DRAFT_TYPE] = draft.type.name
            it[Keys.DRAFT_AMOUNT] = draft.amountText
            it[Keys.DRAFT_NOTE] = draft.noteText
            it[Keys.DRAFT_CATEGORY] = draft.category
            it[Keys.DRAFT_PAYMENT] = draft.paymentMethod
            it[Keys.DRAFT_UPDATED_AT] = draft.updatedAtMillis
        }
    }

    suspend fun clearTransactionDraft() {
        context.dataStore.edit {
            it.remove(Keys.DRAFT_OWNER_UID)
            it.remove(Keys.DRAFT_MODE)
            it.remove(Keys.DRAFT_TYPE)
            it.remove(Keys.DRAFT_AMOUNT)
            it.remove(Keys.DRAFT_NOTE)
            it.remove(Keys.DRAFT_CATEGORY)
            it.remove(Keys.DRAFT_PAYMENT)
            it.remove(Keys.DRAFT_UPDATED_AT)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setDefaultCategorizationMode(mode: CategorizationMode) {
        context.dataStore.edit { it[Keys.DEFAULT_CAT_MODE] = mode.name }
    }

    suspend fun setDailyBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DAILY_BACKUP_ENABLED] = enabled }
    }

    suspend fun recordBackupResult(timestampMillis: Long, path: String, status: String) {
        context.dataStore.edit {
            it[Keys.LAST_BACKUP_AT] = timestampMillis
            it[Keys.LAST_BACKUP_PATH] = path
            it[Keys.LAST_BACKUP_STATUS] = status
        }
    }

    suspend fun saveMasterSpreadsheet(
        ownerUid: String,
        spreadsheetId: String,
        spreadsheetUrl: String,
        updatedAtMillis: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit {
            it[Keys.MASTER_SHEET_OWNER_UID] = ownerUid
            it[Keys.MASTER_SHEET_ID] = spreadsheetId
            it[Keys.MASTER_SHEET_URL] = spreadsheetUrl
            it[Keys.MASTER_SHEET_UPDATED_AT] = updatedAtMillis
        }
    }
}
