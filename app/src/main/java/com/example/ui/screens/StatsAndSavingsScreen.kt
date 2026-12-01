package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CategorySavingsStatus
import com.example.data.model.DashboardPerspective
import com.example.data.model.MonthlyReport
import com.example.data.model.PartnerDashboardState
import com.example.data.model.SavingsStatusLevel
import com.example.domain.YearMonthKey
import com.example.domain.formatMonthYear
import com.example.domain.formatRupiah
import com.example.ui.components.ExpenseDonutChart
import com.example.ui.components.IncomeExpenseBarChart
import com.example.ui.components.PartnerReadOnlyBadge
import com.example.ui.components.PerspectiveSwitchBar
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

@Composable
fun StatsAndSavingsScreen(
    selectedMonth: YearMonthKey,
    report: MonthlyReport,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSaveSavingsGoal: (category: String, reductionPercent: Long, customCap: Long?) -> Unit,
    modifier: Modifier = Modifier,
    perspective: DashboardPerspective = DashboardPerspective.SELF,
    partnerState: PartnerDashboardState = PartnerDashboardState(),
    onPerspectiveChange: (DashboardPerspective) -> Unit = {}
) {
    val isPartnerMode = perspective == DashboardPerspective.PARTNER && partnerState.isConnected
    val showIncomeInfo = !isPartnerMode || partnerState.partnerSharesIncome
    val partnerShortName = remember(partnerState.partnerName) {
        partnerState.partnerName.trim().substringBefore(" ").ifBlank { "Pasangan" }
    }

    var editingSavings by remember { mutableStateOf<CategorySavingsStatus?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isPartnerMode) "Laporan $partnerShortName" else "Laporan & Target Hemat",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }

                if (partnerState.isConnected) {
                    PerspectiveSwitchBar(
                        partnerName = partnerState.partnerName,
                        selectedPerspective = perspective,
                        onSelectPerspective = onPerspectiveChange
                    )
                }

                if (isPartnerMode) {
                    PartnerReadOnlyBadge(partnerName = partnerState.partnerName)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPrevMonth,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("stats_prev_month_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Bulan sebelumnya")
                    }
                    Text(
                        text = formatMonthYear(selectedMonth.year, selectedMonth.month),
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(
                        onClick = onNextMonth,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("stats_next_month_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Bulan berikutnya")
                    }
                }
            }
        }

        // Laporan Bulanan Otomatis
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isPartnerMode) {
                            "Ringkasan Bulanan $partnerShortName"
                        } else {
                            "Laporan Keuangan Bulanan Otomatis"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )

                    if (showIncomeInfo) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ReportMetricTile(
                                label = "Pemasukan",
                                value = formatRupiah(report.totalIncome),
                                isPositive = true,
                                modifier = Modifier.weight(1f)
                            )
                            ReportMetricTile(
                                label = "Pengeluaran",
                                value = formatRupiah(report.totalExpense),
                                isPositive = false,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ReportMetricTile(
                                label = "Arus Kas Bersih",
                                value = formatRupiah(report.netCashflow, showPlusSign = true),
                                isPositive = report.netCashflow >= 0L,
                                modifier = Modifier.weight(1f)
                            )
                            ReportMetricTile(
                                label = "Rasio Tabungan",
                                value = "${report.savingsRatePercent.roundToInt()}%",
                                isPositive = report.savingsRatePercent >= 10f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        // Mode Pasangan: hanya pengeluaran (pemasukan pribadi)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ReportMetricTile(
                                label = "Pengeluaran Bulan Ini",
                                value = formatRupiah(report.totalExpense),
                                isPositive = false,
                                modifier = Modifier.weight(1f)
                            )
                            ReportMetricTile(
                                label = "Pengeluaran Bulan Lalu",
                                value = if (report.prevMonthExpense > 0L) formatRupiah(report.prevMonthExpense) else "-",
                                isPositive = report.totalSavedVsPrevMonth >= 0L,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stats_partner_income_hidden_note")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "$partnerShortName hanya membagikan data pengeluaran. Pemasukan dan rasio tabungan bersifat pribadi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (report.prevMonthExpense > 0L) {
                        val delta = report.totalSavedVsPrevMonth
                        val subject = if (isPartnerMode) partnerShortName else "Anda"
                        val text = if (delta >= 0L) {
                            "$subject menghemat ${formatRupiah(delta)} dibanding bulan lalu (${formatRupiah(report.prevMonthExpense)})."
                        } else {
                            "Pengeluaran $subject naik ${formatRupiah(-delta)} dibanding bulan lalu (${formatRupiah(report.prevMonthExpense)})."
                        }
                        Surface(
                            color = if (delta >= 0L) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        // Grafik Komposisi Kategori
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isPartnerMode) {
                            "Distribusi Pengeluaran $partnerShortName"
                        } else {
                            "Distribusi Pengeluaran (Ketuk Segmen)"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    ExpenseDonutChart(
                        breakdowns = report.categoryBreakdowns,
                        totalExpense = report.totalExpense
                    )
                }
            }
        }

        // Grafik Tren Arus Kas (disembunyikan jika pasangan memilih Ringkasan Saja)
        if (!isPartnerMode || (partnerState.partnerSharesDetails && report.dailyFlows.isNotEmpty())) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = when {
                                !isPartnerMode -> "Tren Pemasukan vs Pengeluaran"
                                showIncomeInfo -> "Tren Pemasukan vs Pengeluaran $partnerShortName"
                                else -> "Tren Pengeluaran Harian $partnerShortName"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        IncomeExpenseBarChart(dailyFlows = report.dailyFlows)
                    }
                }
            }
        }

        // Target Hemat (Editable hanya untuk mode Saya; info pribadi untuk mode Pasangan)
        if (isPartnerMode) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stats_partner_savings_private_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Savings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Column {
                            Text(
                                text = "Target Hemat Tetap Pribadi",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Anda dan $partnerShortName mengelola target hemat masing-masing secara terpisah tanpa saling mengubah.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Savings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Target Hemat vs Bulan Lalu",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Batas anggaran dihitung otomatis dari realisasi bulan lalu dikurangi target hemat Anda.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (report.savingsStatuses.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Belum ada data pengeluaran untuk dibandingkan dengan bulan sebelumnya. Catat transaksi agar patokan hemat otomatis muncul di sini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(report.savingsStatuses, key = { it.category }) { st ->
                    SavingsBenchmarkCard(
                        status = st,
                        onEditClick = { editingSavings = st }
                    )
                }
            }
        }
    }

    if (!isPartnerMode) {
        editingSavings?.let { target ->
            SavingsGoalDialog(
                status = target,
                onSave = { pct, cap ->
                    onSaveSavingsGoal(target.category, pct, cap)
                    editingSavings = null
                },
                onDismiss = { editingSavings = null }
            )
        }
    }
}

@Composable
private fun ReportMetricTile(
    label: String,
    value: String,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                fontWeight = FontWeight.Bold,
                color = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun SavingsBenchmarkCard(
    status: CategorySavingsStatus,
    onEditClick: () -> Unit
) {
    val progressColor = when (status.status) {
        SavingsStatusLevel.HEMAT -> MaterialTheme.colorScheme.primary
        SavingsStatusLevel.MENDEKATI_BATAS -> MaterialTheme.colorScheme.tertiary
        SavingsStatusLevel.MELEBIHI -> MaterialTheme.colorScheme.error
        SavingsStatusLevel.TANPA_PEMBANDING -> MaterialTheme.colorScheme.secondary
    }
    val progress = if (status.recommendedLimit > 0L) {
        (status.currentMonthExpense.toFloat() / status.recommendedLimit.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = status.category,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = status.status.labelId,
                        style = MaterialTheme.typography.labelSmall,
                        color = progressColor
                    )
                }
                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("edit_savings_${status.category}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Atur target hemat ${status.category}",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (status.recommendedLimit > 0L) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = progressColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Bulan ini: ${formatRupiah(status.currentMonthExpense)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                )
                Text(
                    text = if (status.recommendedLimit > 0L) {
                        "Batas hemat: ${formatRupiah(status.recommendedLimit)}"
                    } else {
                        "Target hemat: ${status.targetReductionPercent}%"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (status.prevMonthExpense > 0L) {
                val info = if (status.savedVsPrevMonth >= 0L) {
                    "Bulan lalu: ${formatRupiah(status.prevMonthExpense)} • Hemat ${formatRupiah(status.savedVsPrevMonth)}"
                } else {
                    "Bulan lalu: ${formatRupiah(status.prevMonthExpense)} • Lebih ${formatRupiah(-status.savedVsPrevMonth)}"
                }
                Text(
                    text = info,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SavingsGoalDialog(
    status: CategorySavingsStatus,
    onSave: (reductionPercent: Long, customCap: Long?) -> Unit,
    onDismiss: () -> Unit
) {
    var percent by remember { mutableFloatStateOf(status.targetReductionPercent.toFloat()) }
    var capText by remember { mutableStateOf(status.customMonthlyCap?.toString().orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Target Hemat: ${status.category}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Pengeluaran bulan lalu: ${formatRupiah(status.prevMonthExpense)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Target kurangi pengeluaran: ${percent.roundToInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = percent,
                    onValueChange = { percent = it },
                    valueRange = 0f..50f,
                    steps = 9
                )
                if (status.prevMonthExpense > 0L && capText.isBlank()) {
                    val previewCap = ((status.prevMonthExpense * (100 - percent.roundToInt())) / 100.0).toLong()
                    Text(
                        text = "Batas otomatis bulan ini: ${formatRupiah(previewCap)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily)
                    )
                }
                OutlinedTextField(
                    value = capText,
                    onValueChange = { capText = it.filter { c -> c.isDigit() }.take(12) },
                    label = { Text("Atau batas manual Rp (opsional)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val custom = capText.toLongOrNull()?.takeIf { it > 0L }
                    onSave(percent.roundToInt().toLong(), custom)
                },
                modifier = Modifier.testTag("save_savings_goal_button")
            ) {
                Text("Simpan Target")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
