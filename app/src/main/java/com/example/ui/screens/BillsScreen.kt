package com.example.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BillRecurrence
import com.example.data.model.BillReminder
import com.example.data.model.FinanceCategories
import com.example.data.model.UiState
import com.example.domain.daysUntil
import com.example.domain.formatDateShort
import com.example.domain.formatRupiah
import com.example.service.WorkScheduler
import com.example.service.hasNotificationPermission
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun BillsScreen(
    billsUiState: UiState<List<BillReminder>>,
    onSaveBill: (
        existingId: String?,
        title: String,
        amount: Long,
        category: String,
        nextDueMillis: Long,
        recurrence: BillRecurrence
    ) -> Unit,
    onMarkBillPaid: (BillReminder, Boolean) -> Unit,
    onDeleteBill: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasNotifPerm by remember { mutableStateOf(hasNotificationPermission(context)) }
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
        if (granted) {
            scope.launch(Dispatchers.IO) {
                WorkScheduler.ensureBillReminderSchedule(context)
            }
        }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingBill by remember { mutableStateOf<BillReminder?>(null) }
    var billToConfirmPay by remember { mutableStateOf<BillReminder?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pengingat Tagihan",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Pantau jatuh tempo & catat lunas otomatis",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = {
                        editingBill = null
                        showAddDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_bill_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tambah")
                }
            }
        }

        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsNone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Aktifkan Notifikasi Pengingat",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Agar CatatKas dapat mengingatkan tagihan 3 hari sebelum jatuh tempo.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        ) {
                            Text("Izinkan")
                        }
                    }
                }
            }
        }

        when (billsUiState) {
            is UiState.Loading -> {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = billsUiState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                val bills = billsUiState.data
                if (bills.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(38.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Belum ada pengingat tagihan",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tambahkan tagihan rutin seperti listrik, internet, kos, atau cicilan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(bills, key = { it.id }) { bill ->
                        BillCard(
                            bill = bill,
                            onPayClick = { billToConfirmPay = bill },
                            onEditClick = {
                                editingBill = bill
                                showAddDialog = true
                            },
                            onDeleteClick = { onDeleteBill(bill.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        BillFormDialog(
            editing = editingBill,
            onSave = { title, amount, category, dueMillis, recurrence ->
                onSaveBill(editingBill?.id, title, amount, category, dueMillis, recurrence)
                showAddDialog = false
                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onDismiss = { showAddDialog = false }
        )
    }

    billToConfirmPay?.let { target ->
        var alsoRecordExpense by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { billToConfirmPay = null },
            title = { Text("Tandai Tagihan Lunas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${target.title} sebesar ${formatRupiah(target.amount)} akan ditandai lunas" +
                            if (target.parsedRecurrence != BillRecurrence.ONCE) {
                                " dan jadwal berikutnya otomatis digeser (${target.parsedRecurrence.labelId})."
                            } else "."
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = alsoRecordExpense,
                            onCheckedChange = { alsoRecordExpense = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Catat otomatis sebagai transaksi pengeluaran",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMarkBillPaid(target, alsoRecordExpense)
                        billToConfirmPay = null
                    },
                    modifier = Modifier.testTag("confirm_pay_bill_button")
                ) {
                    Text("Konfirmasi Lunas")
                }
            },
            dismissButton = {
                TextButton(onClick = { billToConfirmPay = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun BillCard(
    bill: BillReminder,
    onPayClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val days = daysUntil(bill.nextDueMillis)
    val statusText = when {
        bill.paid -> "Sudah Lunas"
        days < 0 -> "Terlambat ${-days} hari"
        days == 0 -> "Jatuh tempo hari ini!"
        days <= 3 -> "$days hari lagi"
        else -> "Jatuh tempo ${formatDateShort(bill.nextDueMillis)}"
    }
    val statusColor = when {
        bill.paid -> MaterialTheme.colorScheme.primary
        days <= 0 -> MaterialTheme.colorScheme.error
        days <= 3 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        onClick = onEditClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = bill.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${bill.category} • ${bill.parsedRecurrence.labelId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatRupiah(bill.amount),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus tagihan",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (!bill.paid) {
                        OutlinedButton(
                            onClick = onPayClick,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Lunas")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BillFormDialog(
    editing: BillReminder?,
    onSave: (String, Long, String, Long, BillRecurrence) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(editing?.title.orEmpty()) }
    var amountText by remember { mutableStateOf(editing?.amount?.takeIf { it > 0 }?.toString().orEmpty()) }
    var category by remember { mutableStateOf(editing?.category ?: "Tagihan & Utilitas") }
    var recurrence by remember { mutableStateOf(editing?.parsedRecurrence ?: BillRecurrence.MONTHLY) }
    var dueMillis by remember {
        mutableLongStateOf(editing?.nextDueMillis ?: (System.currentTimeMillis() + 3L * 24L * 60L * 60L * 1000L))
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
        title = { Text(if (editing == null) "Tambah Pengingat Tagihan" else "Ubah Tagihan") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80); errorMsg = null },
                    label = { Text("Nama Tagihan") },
                    placeholder = { Text("Contoh: Internet WiFi / Listrik PLN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("bill_title_input")
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() }.take(12); errorMsg = null },
                    label = { Text("Nominal (Rp)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("bill_amount_input")
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    BillRecurrence.entries.forEachIndexed { idx, rec ->
                        SegmentedButton(
                            selected = recurrence == rec,
                            onClick = { recurrence = rec },
                            shape = SegmentedButtonDefaults.itemShape(idx, BillRecurrence.entries.size)
                        ) {
                            Text(rec.labelId, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = dueMillis }
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                cal.set(y, m, d, 9, 0, 0)
                                dueMillis = cal.timeInMillis
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Jatuh Tempo: ${formatDateShort(dueMillis)}")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Tagihan & Utilitas", "Keluarga & Rumah", "Pendidikan", "Kesehatan", "Lainnya").forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toLongOrNull() ?: 0L
                    if (title.isBlank() || amt <= 0L) {
                        errorMsg = "Isi nama tagihan dan nominal lebih dari 0."
                        return@Button
                    }
                    onSave(title, amt, category, dueMillis, recurrence)
                },
                modifier = Modifier.testTag("save_bill_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
