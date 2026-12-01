package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CoupleInvite
import com.example.data.model.CoupleInviteMode
import com.example.data.model.DashboardPerspective
import com.example.data.model.PartnerDashboardState
import com.example.data.model.PartnerDetailMode
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun PerspectiveSwitchBar(
    partnerName: String,
    selectedPerspective: DashboardPerspective,
    onSelectPerspective: (DashboardPerspective) -> Unit,
    modifier: Modifier = Modifier
) {
    val partnerShortName = remember(partnerName) {
        partnerName.trim().substringBefore(" ").ifBlank { "Pasangan" }.take(14)
    }

    SingleChoiceSegmentedButtonRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("perspective_switch_bar")
    ) {
        SegmentedButton(
            selected = selectedPerspective == DashboardPerspective.SELF,
            onClick = { onSelectPerspective(DashboardPerspective.SELF) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            icon = {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            modifier = Modifier.testTag("perspective_self")
        ) {
            Text(
                text = "Saya",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        SegmentedButton(
            selected = selectedPerspective == DashboardPerspective.PARTNER,
            onClick = { onSelectPerspective(DashboardPerspective.PARTNER) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            icon = {
                Icon(
                    imageVector = Icons.Filled.People,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            modifier = Modifier.testTag("perspective_partner")
        ) {
            Text(
                text = partnerShortName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PartnerReadOnlyBadge(
    partnerName: String,
    modifier: Modifier = Modifier
) {
    val shortName = partnerName.trim().substringBefore(" ").ifBlank { "Pasangan" }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier.testTag("partner_read_only_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Hanya Baca • Data $shortName",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun IncomingCoupleInviteBanner(
    invite: CoupleInvite,
    onAccept: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("incoming_couple_invite_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Undangan Mode Pasangan",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "${invite.inviterName.ifBlank { "Pasangan" }} mengajak berbagi pantauan kas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Detail")
            }
            Button(
                onClick = onAccept,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("banner_accept_invite_button")
            ) {
                Text("Terima")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoupleSettingsBottomSheet(
    partnerState: PartnerDashboardState,
    isBusy: Boolean,
    latestGeneratedCode: String?,
    onGenerateCode: () -> Unit,
    onSendEmailInvite: (String) -> Unit,
    onJoinWithCode: (String) -> Unit,
    onAcceptIncomingInvite: (CoupleInvite) -> Unit,
    onCancelOrDeclineInvite: (String) -> Unit,
    onUpdateMyPrivacy: (PartnerDetailMode, Boolean) -> Unit,
    onUnlinkPartner: () -> Unit,
    onNotifyMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showUnlinkConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mode Pasangan",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Lihat pengeluaran satu sama lain tanpa mencampuri atau mengubah data pribadi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
            }

            if (partnerState.isConnected) {
                ConnectedCoupleSection(
                    partnerState = partnerState,
                    isBusy = isBusy,
                    onUpdateMyPrivacy = onUpdateMyPrivacy,
                    onRequestUnlink = { showUnlinkConfirm = true }
                )
            } else {
                UnconnectedCoupleSection(
                    partnerState = partnerState,
                    isBusy = isBusy,
                    latestGeneratedCode = latestGeneratedCode,
                    onGenerateCode = onGenerateCode,
                    onSendEmailInvite = onSendEmailInvite,
                    onJoinWithCode = onJoinWithCode,
                    onAcceptIncomingInvite = onAcceptIncomingInvite,
                    onCancelOrDeclineInvite = onCancelOrDeclineInvite,
                    onCopyCode = { code ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Kode Pasangan CatatKas", code))
                        onNotifyMessage("Kode $code disalin ke papan klip.")
                    },
                    onShareCode = { code ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Yuk hubungkan Mode Pasangan di CatatKas! Masukkan kode undangan saya: $code"
                            )
                        }
                        try {
                            context.startActivity(Intent.createChooser(intent, "Bagikan Kode Pasangan"))
                        } catch (_: Exception) {
                            onNotifyMessage("Tidak ada aplikasi untuk membagikan kode.")
                        }
                    }
                )
            }
        }
    }

    if (showUnlinkConfirm) {
        AlertDialog(
            onDismissRequest = { showUnlinkConfirm = false },
            title = { Text("Putuskan Hubungan Pasangan?") },
            text = {
                Text(
                    "Anda dan ${partnerState.partnerName} tidak lagi dapat melihat pengeluaran masing-masing. " +
                        "Semua catatan keuangan pribadi Anda tetap aman dan tidak terhapus."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnlinkConfirm = false
                        onUnlinkPartner()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_unlink_couple_button")
                ) {
                    Text("Ya, Putuskan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnlinkConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun ConnectedCoupleSection(
    partnerState: PartnerDashboardState,
    isBusy: Boolean,
    onUpdateMyPrivacy: (PartnerDetailMode, Boolean) -> Unit,
    onRequestUnlink: () -> Unit
) {
    val myDetailMode = partnerState.myPrivacy?.parsedDetailMode
        ?: PartnerDetailMode.SUMMARY_AND_TRANSACTIONS
    val myShareIncome = partnerState.myPrivacy?.shareIncome ?: false
    val partnerShort = partnerState.partnerName.substringBefore(" ").ifBlank { "Pasangan" }

    // Kartu Status Terhubung
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Terhubung dengan ${partnerState.partnerName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Data terpisah & hanya baca • Gunakan tombol Saya / $partnerShort di Beranda & Laporan",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
            }
        }
    }

    // Pengaturan Privasi Data Saya
    Text(
        text = "Privasi Data Saya untuk $partnerShort",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )

    PartnerDetailMode.entries.forEach { mode ->
        val selected = myDetailMode == mode
        val tag = if (mode == PartnerDetailMode.SUMMARY_AND_TRANSACTIONS) {
            "privacy_detail_summary_and_transactions"
        } else {
            "privacy_detail_summary_only"
        }
        Surface(
            color = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = !isBusy) {
                    if (!selected) onUpdateMyPrivacy(mode, myShareIncome)
                }
                .testTag(tag)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mode.labelId,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = mode.descriptionId,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Tampilkan Pemasukan Saya",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = if (myShareIncome) {
                        "$partnerShort dapat melihat pemasukan dan pengeluaran Anda."
                    } else {
                        "Hanya pengeluaran yang ditampilkan. Pemasukan Anda tetap rahasia."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = myShareIncome,
                enabled = !isBusy,
                onCheckedChange = { checked ->
                    onUpdateMyPrivacy(myDetailMode, checked)
                },
                modifier = Modifier.testTag("privacy_share_income_switch")
            )
        }
    }

    // Status berbagi pasangan
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            val detailLabel = if (partnerState.partnerSharesDetails) "Ringkasan & Transaksi" else "Ringkasan Saja"
            val incomeLabel = if (partnerState.partnerSharesIncome) "Pengeluaran + Pemasukan" else "Khusus Pengeluaran"
            Text(
                text = "Setelan $partnerShort saat ini: $detailLabel • $incomeLabel",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

    OutlinedButton(
        onClick = onRequestUnlink,
        enabled = !isBusy,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("couple_unlink_button")
    ) {
        Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Putuskan Hubungan Pasangan")
    }
}

@Composable
private fun UnconnectedCoupleSection(
    partnerState: PartnerDashboardState,
    isBusy: Boolean,
    latestGeneratedCode: String?,
    onGenerateCode: () -> Unit,
    onSendEmailInvite: (String) -> Unit,
    onJoinWithCode: (String) -> Unit,
    onAcceptIncomingInvite: (CoupleInvite) -> Unit,
    onCancelOrDeclineInvite: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onShareCode: (String) -> Unit
) {
    var selectedMode by rememberSaveable { mutableStateOf(CoupleInviteMode.CODE) }
    var joinCodeInput by rememberSaveable { mutableStateOf("") }
    var partnerEmailInput by rememberSaveable { mutableStateOf("") }

    // Undangan Masuk via Email
    if (partnerState.incomingInvites.isNotEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Undangan Masuk (${partnerState.incomingInvites.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                partnerState.incomingInvites.forEach { invite ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = invite.inviterName.ifBlank { "Pasangan" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Mengajak terhubung di Mode Pasangan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(
                                onClick = { onCancelOrDeclineInvite(invite.id) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("decline_incoming_invite_button")
                            ) {
                                Text("Tolak")
                            }
                            Button(
                                onClick = { onAcceptIncomingInvite(invite) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("accept_incoming_invite_button")
                            ) {
                                Text("Terima")
                            }
                        }
                    }
                }
            }
        }
    }

    // Pilih Metode Hubungkan: Kode Undangan atau Email Google
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = selectedMode == CoupleInviteMode.CODE,
            onClick = { selectedMode = CoupleInviteMode.CODE },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
            icon = { Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("couple_mode_code_tab")
        ) {
            Text("Kode Undangan", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SegmentedButton(
            selected = selectedMode == CoupleInviteMode.EMAIL,
            onClick = { selectedMode = CoupleInviteMode.EMAIL },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
            icon = { Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("couple_mode_email_tab")
        ) {
            Text("Email Google", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    if (selectedMode == CoupleInviteMode.CODE) {
        val activeCodeInvite = partnerState.sentInvites.firstOrNull { it.parsedMode == CoupleInviteMode.CODE }
        val activeCode = latestGeneratedCode?.takeIf { it.isNotBlank() } ?: activeCodeInvite?.id

        // Bagian 1: Buat & Bagikan Kode Saya
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Bagikan Kode Anda",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (!activeCode.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = activeCode.toCharArray().joinToString(" "),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                letterSpacing = 2.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                                .testTag("generated_couple_code_text")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onCopyCode(activeCode) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salin")
                        }
                        Button(
                            onClick = { onShareCode(activeCode) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Bagikan")
                        }
                    }
                    if (activeCodeInvite != null) {
                        TextButton(
                            onClick = { onCancelOrDeclineInvite(activeCodeInvite.id) },
                            enabled = !isBusy,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Batalkan Kode", color = MaterialTheme.colorScheme.error)
                        }
                    }
                } else {
                    Text(
                        text = "Buat kode 6 karakter lalu kirim ke pasangan agar mereka bisa menautkan akun.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onGenerateCode,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("generate_couple_code_button")
                    ) {
                        Text("Buat Kode Undangan")
                    }
                }
            }
        }

        // Bagian 2: Masukkan Kode dari Pasangan
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Punya Kode dari Pasangan?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = joinCodeInput,
                    onValueChange = { raw ->
                        joinCodeInput = raw.uppercase().filter { it.isLetterOrDigit() }.take(8)
                    },
                    label = { Text("Masukkan 6 karakter kode") },
                    placeholder = { Text("Contoh: K7M9P2") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_couple_code_input")
                )
                Button(
                    onClick = { onJoinWithCode(joinCodeInput) },
                    enabled = !isBusy && joinCodeInput.trim().length >= 6,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("join_couple_code_button")
                ) {
                    Text("Hubungkan dengan Kode")
                }
            }
        }
    } else {
        // Tab Email Google
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Undang via Email Akun Google",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Masukkan alamat email Google yang dipakai pasangan untuk masuk ke CatatKas. Undangan akan muncul otomatis di Beranda mereka.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = partnerEmailInput,
                    onValueChange = { partnerEmailInput = it.trim().take(120) },
                    label = { Text("Email Google Pasangan") },
                    placeholder = { Text("pasangan@gmail.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invite_partner_email_input")
                )
                Button(
                    onClick = {
                        onSendEmailInvite(partnerEmailInput)
                        partnerEmailInput = ""
                    },
                    enabled = !isBusy && partnerEmailInput.contains("@") && partnerEmailInput.contains("."),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("send_email_invite_button")
                ) {
                    Text("Kirim Undangan Email")
                }
            }
        }

        val pendingEmailSent = partnerState.sentInvites.filter { it.parsedMode == CoupleInviteMode.EMAIL }
        if (pendingEmailSent.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Undangan Email Menunggu Konfirmasi",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                pendingEmailSent.forEach { inv ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = inv.targetEmailLower.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onCancelOrDeclineInvite(inv.id) },
                                enabled = !isBusy
                            ) {
                                Text("Batalkan", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(4.dp))
}
