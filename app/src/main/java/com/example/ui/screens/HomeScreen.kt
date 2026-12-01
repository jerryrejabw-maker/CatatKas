package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillReminder
import com.example.data.model.CategorizationMode
import com.example.data.model.CategoryBreakdown
import com.example.data.model.CoupleInvite
import com.example.data.model.DashboardPerspective
import com.example.data.model.MonthlyReport
import com.example.data.model.PartnerDashboardState
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.domain.YearMonthKey
import com.example.domain.dayKey
import com.example.domain.daysUntil
import com.example.domain.formatCompactRupiah
import com.example.domain.formatDateGroupLabel
import com.example.domain.formatMonthYear
import com.example.domain.formatRupiah
import com.example.ui.components.IncomingCoupleInviteBanner
import com.example.ui.components.PerspectiveSwitchBar
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PartnerHeroAccent
import com.example.ui.theme.PartnerHeroDeep
import com.example.ui.theme.PartnerHeroMid
import com.example.ui.theme.PartnerTintLight
import com.example.ui.theme.TealSecondary
import kotlin.math.roundToInt

private data class DailyTransactionGroup(
    val dateKey: String,
    val label: String,
    val dailyNet: Long,
    val items: List<TransactionRecord>
)

@Composable
fun HomeScreen(
    userDisplayName: String,
    selectedMonth: YearMonthKey,
    report: MonthlyReport,
    transactionsUiState: UiState<List<TransactionRecord>>,
    filteredTransactions: List<TransactionRecord>,
    billsUiState: UiState<List<BillReminder>>,
    searchQuery: String,
    filterType: TransactionType?,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterTypeChange: (TransactionType?) -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onOpenBillsTab: () -> Unit,
    onOpenSavingsTab: () -> Unit,
    modifier: Modifier = Modifier,
    perspective: DashboardPerspective = DashboardPerspective.SELF,
    partnerState: PartnerDashboardState = PartnerDashboardState(),
    onPerspectiveChange: (DashboardPerspective) -> Unit = {},
    onOpenCoupleSettings: () -> Unit = {},
    onAcceptIncomingInvite: (CoupleInvite) -> Unit = {}
) {
    val isPartnerMode = perspective == DashboardPerspective.PARTNER && partnerState.isConnected
    val partnerShortName = remember(partnerState.partnerName) {
        partnerState.partnerName.trim().substringBefore(" ").ifBlank { "Pasangan" }
    }
    val showIncomeInfo = !isPartnerMode || partnerState.partnerSharesIncome
    val showTransactionDetails = !isPartnerMode || partnerState.partnerSharesDetails

    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    val showSearchBar = showTransactionDetails &&
        (searchExpanded || searchQuery.isNotEmpty() || filterType != null)

    val upcomingBills = remember(billsUiState, isPartnerMode) {
        if (isPartnerMode) {
            emptyList()
        } else {
            (billsUiState as? UiState.Success)?.data
                .orEmpty()
                .filter { !it.paid && daysUntil(it.nextDueMillis) <= 5 }
        }
    }

    val groupedTransactions = remember(filteredTransactions) {
        filteredTransactions
            .groupBy { dayKey(it.occurredAtMillis) }
            .entries
            .map { (key, list) ->
                val net = list.sumOf {
                    if (it.parsedType == TransactionType.INCOME) it.amount else -it.amount
                }
                DailyTransactionGroup(
                    dateKey = key,
                    label = formatDateGroupLabel(list.first().occurredAtMillis),
                    dailyNet = net,
                    items = list
                )
            }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Ringkas
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Halo, ${userDisplayName.substringBefore(" ").ifBlank { "Sahabat" }}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = "Sinkronisasi cloud aktif",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (showTransactionDetails) {
                    IconButton(
                        onClick = {
                            if (showSearchBar) {
                                searchExpanded = false
                                if (searchQuery.isNotEmpty()) onSearchChange("")
                                if (filterType != null) onFilterTypeChange(null)
                            } else {
                                searchExpanded = true
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_search_button")
                    ) {
                        Icon(
                            imageVector = if (showSearchBar) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = if (showSearchBar) "Tutup pencarian" else "Cari & filter transaksi",
                            tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Banner Undangan Pasangan Masuk (saat belum terhubung)
        if (!partnerState.isConnected && partnerState.incomingInvites.isNotEmpty()) {
            val firstInvite = partnerState.incomingInvites.first()
            item {
                IncomingCoupleInviteBanner(
                    invite = firstInvite,
                    onAccept = { onAcceptIncomingInvite(firstInvite) },
                    onOpenSettings = onOpenCoupleSettings
                )
            }
        }

        // Tombol Switch Saya | Pasangan (muncul otomatis setelah terhubung)
        if (partnerState.isConnected) {
            item {
                PerspectiveSwitchBar(
                    partnerName = partnerState.partnerName,
                    selectedPerspective = perspective,
                    onSelectPerspective = onPerspectiveChange
                )
            }
        }

        // Kartu Ringkasan Utama (Zamrud untuk Saya, Cyan/Teal Tenang untuk Pasangan)
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = if (isPartnerMode) {
                                    listOf(PartnerHeroDeep, PartnerHeroMid, PartnerHeroAccent)
                                } else {
                                    listOf(EmeraldDeep, EmeraldPrimary, TealSecondary)
                                }
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (isPartnerMode) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .testTag("home_partner_readonly_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Visibility,
                                        contentDescription = null,
                                        tint = PartnerTintLight,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Hanya Baca • Data $partnerShortName",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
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
                                    .testTag("home_prev_month_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Bulan sebelumnya",
                                    tint = Color.White
                                )
                            }
                            Text(
                                text = formatMonthYear(selectedMonth.year, selectedMonth.month),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = onNextMonth,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_next_month_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Bulan berikutnya",
                                    tint = Color.White
                                )
                            }
                        }

                        if (showIncomeInfo) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isPartnerMode) "Arus Kas $partnerShortName" else "Arus Kas Bersih",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPartnerMode) PartnerTintLight else Color(0xFFD1FAE5)
                                )
                                Text(
                                    text = formatRupiah(report.netCashflow, showPlusSign = true),
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CompactFlowPill(
                                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                                    iconTint = Color(0xFFA7F3D0),
                                    label = "Masuk",
                                    amountText = formatRupiah(report.totalIncome),
                                    modifier = Modifier.weight(1f)
                                )
                                CompactFlowPill(
                                    icon = Icons.AutoMirrored.Filled.TrendingDown,
                                    iconTint = Color(0xFFFECDD3),
                                    label = "Keluar",
                                    amountText = formatRupiah(report.totalExpense),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            // Mode Pasangan Khusus Pengeluaran (Pemasukan disembunyikan)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp)
                            ) {
                                Text(
                                    text = "Total Pengeluaran $partnerShortName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PartnerTintLight
                                )
                                Text(
                                    text = formatRupiah(report.totalExpense),
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = PartnerTintLight,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "Pemasukan bersifat pribadi",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PartnerTintLight
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Strip Kontekstual Ringkas (Hemat & Tagihan)
        val hasPrev = report.prevMonthExpense > 0L
        if (hasPrev || upcomingBills.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasPrev) {
                        val saved = report.totalSavedVsPrevMonth
                        val isSaving = saved >= 0L
                        Surface(
                            color = if (isSaving) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenSavingsTab)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Savings,
                                    contentDescription = null,
                                    tint = if (isSaving) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (isSaving) "Hemat vs Lalu" else "Naik vs Lalu",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = formatCompactRupiah(kotlin.math.abs(saved)),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (upcomingBills.isNotEmpty()) {
                        val firstBill = upcomingBills.first()
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenBillsTab)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "${upcomingBills.size} Tagihan Dekat",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = firstBill.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bilah Pencarian & Filter (Muncul On-Demand jika rincian transaksi tersedia)
        if (showTransactionDetails) {
            item {
                AnimatedVisibility(
                    visible = showSearchBar,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            placeholder = { Text("Cari catatan, kategori, atau metode...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_transactions_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = filterType == null,
                                onClick = { onFilterTypeChange(null) },
                                label = { Text("Semua (${report.monthTransactions.size})") }
                            )
                            FilterChip(
                                selected = filterType == TransactionType.EXPENSE,
                                onClick = { onFilterTypeChange(TransactionType.EXPENSE) },
                                label = { Text("Pengeluaran") }
                            )
                            if (showIncomeInfo) {
                                FilterChip(
                                    selected = filterType == TransactionType.INCOME,
                                    onClick = { onFilterTypeChange(TransactionType.INCOME) },
                                    label = { Text("Pemasukan") }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Konten Utama: Ringkasan Kategori Saja (jika pasangan memilih SUMMARY_ONLY) atau Daftar Transaksi
        if (isPartnerMode && !showTransactionDetails) {
            item {
                PartnerSummaryOnlyCard(
                    partnerName = partnerShortName,
                    breakdowns = report.categoryBreakdowns
                )
            }
        } else {
            when (transactionsUiState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = transactionsUiState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (groupedTransactions.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(38.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = if (isPartnerMode) {
                                            "Belum ada transaksi $partnerShortName pada periode ini"
                                        } else {
                                            "Belum ada transaksi pada periode ini"
                                        },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (isPartnerMode) {
                                            "Catatan yang dibagikan $partnerShortName akan tampil otomatis di sini secara hanya baca."
                                        } else {
                                            "Ketuk tombol + di kanan bawah untuk mencatat pemasukan atau pengeluaran."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        groupedTransactions.forEach { group ->
                            item(key = "hdr_${group.dateKey}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = group.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatRupiah(group.dailyNet, showPlusSign = true),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = if (group.dailyNet >= 0L) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            items(group.items, key = { it.id }) { tx ->
                                TransactionRowCard(
                                    transaction = tx,
                                    readOnly = isPartnerMode,
                                    onClick = { if (!isPartnerMode) onEditTransaction(tx) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartnerSummaryOnlyCard(
    partnerName: String,
    breakdowns: List<CategoryBreakdown>
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("partner_summary_only_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ringkasan Kategori $partnerName",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Mode Ringkasan Saja",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }

            if (breakdowns.isEmpty()) {
                Text(
                    text = "Belum ada pengeluaran $partnerName yang tercatat pada bulan ini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                breakdowns.forEach { item ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.category,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${formatRupiah(item.amount)} (${item.percentage.roundToInt()}%)",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (item.percentage / 100f).coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "$partnerName mengaktifkan mode Ringkasan Saja. Daftar catatan transaksi individu bersifat pribadi.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactFlowPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    amountText: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFD1FAE5)
                )
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TransactionRowCard(
    transaction: TransactionRecord,
    readOnly: Boolean = false,
    onClick: () -> Unit
) {
    val isIncome = transaction.parsedType == TransactionType.INCOME
    val amountColor = if (isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val badgeBg = if (isIncome) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer

    val baseModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
    val cardModifier = if (readOnly) {
        baseModifier.testTag("partner_transaction_item_card")
    } else {
        baseModifier
            .clickable(onClick = onClick)
            .testTag("transaction_item_card")
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = cardModifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isIncome) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                    contentDescription = transaction.parsedType.labelId,
                    tint = amountColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = transaction.category,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!readOnly && transaction.parsedMode == CategorizationMode.AUTO) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Kategori otomatis",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                val subtitle = buildString {
                    if (transaction.note.isNotBlank()) {
                        append(transaction.note)
                        append(" • ")
                    }
                    append(transaction.paymentMethod)
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = if (isIncome) formatRupiah(transaction.amount, showPlusSign = true)
                else "-${formatRupiah(transaction.amount)}",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                fontWeight = FontWeight.Bold,
                color = amountColor
            )
        }
    }
}
