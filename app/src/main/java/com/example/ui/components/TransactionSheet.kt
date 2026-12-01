package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AutoCategorySuggestion
import com.example.data.model.CategorizationMode
import com.example.data.model.FinanceCategories
import com.example.data.model.TransactionDraft
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionSheet(
    editingTransaction: TransactionRecord?,
    defaultMode: CategorizationMode,
    aiSuggestionState: UiState<AutoCategorySuggestion>?,
    onSuggestFromRules: (String) -> AutoCategorySuggestion?,
    onDetectWithAi: (String, Long?) -> Unit,
    onClearAiSuggestion: () -> Unit,
    onSave: (
        existingId: String?,
        type: TransactionType,
        amount: Long,
        category: String,
        note: String,
        paymentMethod: String,
        mode: CategorizationMode,
        occurredAtMillis: Long
    ) -> Unit,
    onDelete: ((String) -> Unit)?,
    onDismiss: () -> Unit,
    savedDraft: TransactionDraft? = null,
    onDraftChange: (TransactionDraft) -> Unit = {},
    onDiscardDraft: () -> Unit = {},
    onAutoDetectWithAi: ((String, Long?) -> Unit)? = null
) {
    val activeDraft = remember(editingTransaction) {
        if (editingTransaction == null && savedDraft != null && savedDraft.hasMeaningfulContent) {
            savedDraft
        } else {
            null
        }
    }

    var selectedMode by remember(editingTransaction, defaultMode) {
        mutableStateOf(
            editingTransaction?.parsedMode
                ?: activeDraft?.mode
                ?: defaultMode
        )
    }
    var txType by remember(editingTransaction) {
        mutableStateOf(
            editingTransaction?.parsedType
                ?: activeDraft?.type
                ?: TransactionType.EXPENSE
        )
    }
    var amountText by remember(editingTransaction) {
        mutableStateOf(
            editingTransaction?.amount?.takeIf { it > 0 }?.toString()
                ?: activeDraft?.amountText.orEmpty()
        )
    }
    var noteText by remember(editingTransaction) {
        mutableStateOf(
            editingTransaction?.note
                ?: activeDraft?.noteText.orEmpty()
        )
    }
    var selectedCategory by remember(editingTransaction) {
        val initialType = editingTransaction?.parsedType ?: activeDraft?.type ?: TransactionType.EXPENSE
        val validCats = if (initialType == TransactionType.INCOME) {
            FinanceCategories.incomeCategories
        } else {
            FinanceCategories.expenseCategories
        }
        val candidate = editingTransaction?.category
            ?: activeDraft?.category?.takeIf { it in validCats }
            ?: validCats.first()
        mutableStateOf(candidate)
    }
    var selectedPayment by remember(editingTransaction) {
        val candidate = editingTransaction?.paymentMethod
            ?: activeDraft?.paymentMethod?.takeIf { it in FinanceCategories.paymentMethods }
            ?: FinanceCategories.paymentMethods.first()
        mutableStateOf(candidate)
    }

    var showDraftRestoredBanner by remember(editingTransaction) {
        mutableStateOf(activeDraft != null)
    }
    var autoBadgeText by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var userPickedCategoryManually by remember(editingTransaction) {
        mutableStateOf(editingTransaction != null || activeDraft != null)
    }
    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var allowImmediateDismiss by remember { mutableStateOf(false) }

    val hasUnsavedChanges = if (editingTransaction == null) {
        amountText.isNotBlank() || noteText.isNotBlank()
    } else {
        amountText != editingTransaction.amount.takeIf { it > 0 }?.toString().orEmpty() ||
            noteText != editingTransaction.note ||
            txType != editingTransaction.parsedType ||
            selectedCategory != editingTransaction.category ||
            selectedPayment != editingTransaction.paymentMethod ||
            selectedMode != editingTransaction.parsedMode
    }

    val latestHasUnsaved by rememberUpdatedState(hasUnsavedChanges)
    val latestAllowImmediate by rememberUpdatedState(allowImmediateDismiss)

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { targetValue ->
            if (targetValue == SheetValue.Hidden && latestHasUnsaved && !latestAllowImmediate) {
                showExitConfirmDialog = true
                false
            } else {
                true
            }
        }
    )

    fun buildCurrentDraft(): TransactionDraft = TransactionDraft(
        mode = selectedMode,
        type = txType,
        amountText = amountText,
        noteText = noteText,
        category = selectedCategory,
        paymentMethod = selectedPayment
    )

    fun requestCloseSheet() {
        if (hasUnsavedChanges && !allowImmediateDismiss) {
            showExitConfirmDialog = true
        } else {
            onClearAiSuggestion()
            onDismiss()
        }
    }

    fun applyAutoSuggestion(suggestion: AutoCategorySuggestion) {
        txType = suggestion.type
        selectedCategory = suggestion.category
        if (!suggestion.paymentMethod.isNullOrBlank()) {
            selectedPayment = suggestion.paymentMethod
        }
        autoBadgeText = suggestion.sourceLabel
    }

    fun triggerAutoPipeline(rawNote: String, rawAmount: String, forceManualButton: Boolean = false) {
        if (selectedMode != CategorizationMode.AUTO) return
        val clean = rawNote.trim()
        if (clean.isEmpty()) {
            autoBadgeText = null
            onClearAiSuggestion()
            return
        }
        if (!forceManualButton && userPickedCategoryManually) return

        val localMatch = onSuggestFromRules(clean)
        if (localMatch != null && !forceManualButton) {
            onClearAiSuggestion()
            applyAutoSuggestion(localMatch)
            return
        }

        if (forceManualButton) {
            onDetectWithAi(clean, rawAmount.toLongOrNull())
        } else if (clean.length >= 3) {
            autoBadgeText = null
            onAutoDetectWithAi?.invoke(clean, rawAmount.toLongOrNull())
        } else {
            autoBadgeText = null
            onClearAiSuggestion()
        }
    }

    // Simpan draf otomatis setiap kali isi transaksi baru berubah
    LaunchedEffect(
        editingTransaction,
        selectedMode,
        txType,
        amountText,
        noteText,
        selectedCategory,
        selectedPayment
    ) {
        if (editingTransaction == null && !allowImmediateDismiss) {
            onDraftChange(buildCurrentDraft())
        }
    }

    // Terapkan hasil deteksi AI ketika sukses (tanpa menimpa pilihan manual pengguna)
    LaunchedEffect(aiSuggestionState) {
        if (aiSuggestionState is UiState.Success &&
            selectedMode == CategorizationMode.AUTO &&
            !userPickedCategoryManually
        ) {
            applyAutoSuggestion(aiSuggestionState.data)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { requestCloseSheet() },
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (editingTransaction == null) "Catat Transaksi" else "Ubah Transaksi",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (editingTransaction != null && onDelete != null) {
                    IconButton(
                        onClick = {
                            allowImmediateDismiss = true
                            onClearAiSuggestion()
                            onDelete(editingTransaction.id)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_transaction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus transaksi",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Banner Draf Dipulihkan (transaksi baru)
            if (showDraftRestoredBanner && editingTransaction == null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_restored_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Restore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Draf terakhir Anda dipulihkan otomatis",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        TextButton(
                            onClick = {
                                showDraftRestoredBanner = false
                                selectedMode = defaultMode
                                txType = TransactionType.EXPENSE
                                amountText = ""
                                noteText = ""
                                selectedCategory = FinanceCategories.expenseCategories.first()
                                selectedPayment = FinanceCategories.paymentMethods.first()
                                autoBadgeText = null
                                formError = null
                                userPickedCategoryManually = false
                                onClearAiSuggestion()
                                onDiscardDraft()
                            },
                            modifier = Modifier.testTag("clear_draft_button")
                        ) {
                            Text("Kosongkan")
                        }
                    }
                }
            }

            // Opsi Mode Kategorisasi: Manual vs Otomatis
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Mode Penentuan Kategori",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CategorizationMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = selectedMode == mode,
                            onClick = {
                                selectedMode = mode
                                if (mode == CategorizationMode.AUTO) {
                                    userPickedCategoryManually = false
                                    if (noteText.isNotBlank()) {
                                        triggerAutoPipeline(noteText, amountText)
                                    }
                                } else {
                                    autoBadgeText = null
                                    onClearAiSuggestion()
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = CategorizationMode.entries.size
                            ),
                            modifier = Modifier.testTag("mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = if (mode == CategorizationMode.MANUAL) "Manual" else "Otomatis (Aturan/AI)"
                            )
                        }
                    }
                }
            }

            // Jenis Transaksi
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                TransactionType.entries.forEachIndexed { idx, t ->
                    SegmentedButton(
                        selected = txType == t,
                        onClick = {
                            txType = t
                            userPickedCategoryManually = true
                            val list = if (t == TransactionType.INCOME) {
                                FinanceCategories.incomeCategories
                            } else {
                                FinanceCategories.expenseCategories
                            }
                            if (selectedCategory !in list) {
                                selectedCategory = list.first()
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = TransactionType.entries.size
                        ),
                        modifier = Modifier.testTag("type_${t.name.lowercase()}")
                    ) {
                        Text(t.labelId)
                    }
                }
            }

            // Nominal IDR
            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    amountText = input.filter { it.isDigit() }.take(12)
                    formError = null
                },
                label = { Text("Nominal (Rp)") },
                placeholder = { Text("Contoh: 50000") },
                prefix = { Text("Rp ") },
                textStyle = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("amount_input")
            )

            // Quick nominal chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(15_000L to "+15rb", 50_000L to "+50rb", 100_000L to "+100rb", 500_000L to "+500rb")
                    .forEach { (delta, label) ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                val current = amountText.toLongOrNull() ?: 0L
                                amountText = (current + delta).coerceAtMost(1_000_000_000_000L).toString()
                                formError = null
                            },
                            label = { Text(label) }
                        )
                    }
            }

            // Catatan / Merchant
            OutlinedTextField(
                value = noteText,
                onValueChange = { newNote ->
                    val trimmed = newNote.take(200)
                    noteText = trimmed
                    if (trimmed.isBlank()) {
                        userPickedCategoryManually = false
                    }
                    if (selectedMode == CategorizationMode.AUTO) {
                        triggerAutoPipeline(trimmed, amountText)
                    }
                },
                label = { Text("Catatan / Nama Merchant") },
                placeholder = { Text("Contoh: Kopi Kenangan, Token PLN, Gaji") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_input")
            )

            if (selectedMode == CategorizationMode.AUTO) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val statusText = when {
                        aiSuggestionState is UiState.Loading -> "Mendeteksi kategori dengan AI..."
                        autoBadgeText != null -> "Terisi otomatis: $autoBadgeText"
                        userPickedCategoryManually -> "Kategori dipilih manual"
                        else -> "Ketik catatan — deteksi berjalan otomatis"
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auto_category_status_text")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            userPickedCategoryManually = false
                            triggerAutoPipeline(noteText, amountText, forceManualButton = true)
                        },
                        enabled = noteText.isNotBlank() && aiSuggestionState !is UiState.Loading,
                        modifier = Modifier.testTag("ai_detect_category_button")
                    ) {
                        if (aiSuggestionState is UiState.Loading) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Deteksi AI")
                    }
                }
                if (aiSuggestionState is UiState.Error) {
                    Text(
                        text = aiSuggestionState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            // Pilihan Kategori
            Text(
                text = "Kategori",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val categoryOptions = if (txType == TransactionType.INCOME) {
                FinanceCategories.incomeCategories
            } else {
                FinanceCategories.expenseCategories
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categoryOptions.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = {
                            selectedCategory = cat
                            userPickedCategoryManually = true
                            autoBadgeText = null
                        },
                        leadingIcon = if (selectedCategory == cat) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(cat) }
                    )
                }
            }

            // Metode Pembayaran
            Text(
                text = "Metode Pembayaran",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FinanceCategories.paymentMethods.forEach { method ->
                    FilterChip(
                        selected = selectedPayment == method,
                        onClick = { selectedPayment = method },
                        label = { Text(method) }
                    )
                }
            }

            if (!formError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formError.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = { requestCloseSheet() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("cancel_transaction_button")
                ) {
                    Text("Batal")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val parsedAmount = amountText.toLongOrNull()
                        if (parsedAmount == null || parsedAmount <= 0L) {
                            formError = "Masukkan nominal Rupiah lebih dari 0."
                            return@Button
                        }
                        allowImmediateDismiss = true
                        onClearAiSuggestion()
                        onSave(
                            editingTransaction?.id,
                            txType,
                            parsedAmount,
                            selectedCategory,
                            noteText,
                            selectedPayment,
                            selectedMode,
                            editingTransaction?.occurredAtMillis ?: System.currentTimeMillis()
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("save_transaction_button")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Simpan Transaksi")
                }
            }
        }
    }

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            title = {
                Text(
                    text = if (editingTransaction == null) "Keluar dari Catat Transaksi?" else "Batalkan Perubahan?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (editingTransaction == null) {
                        "Isian Anda belum disimpan sebagai transaksi. Pilih Simpan Draf agar dapat dilanjutkan kapan saja tanpa mengetik ulang."
                    } else {
                        "Perubahan pada transaksi ini belum disimpan."
                    }
                )
            },
            confirmButton = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { showExitConfirmDialog = false },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_continue_editing_button")
                    ) {
                        Text("Lanjut Mengedit")
                    }
                    if (editingTransaction == null) {
                        OutlinedButton(
                            onClick = {
                                showExitConfirmDialog = false
                                onDraftChange(buildCurrentDraft())
                                allowImmediateDismiss = true
                                onClearAiSuggestion()
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_save_draft_close_button")
                        ) {
                            Text("Simpan Draf & Tutup")
                        }
                    }
                    TextButton(
                        onClick = {
                            showExitConfirmDialog = false
                            allowImmediateDismiss = true
                            if (editingTransaction == null) {
                                onDiscardDraft()
                            }
                            onClearAiSuggestion()
                            onDismiss()
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_discard_close_button")
                    ) {
                        Text(if (editingTransaction == null) "Buang Draf & Tutup" else "Buang Perubahan")
                    }
                }
            },
            modifier = Modifier.testTag("exit_transaction_confirm_dialog")
        )
    }
}
