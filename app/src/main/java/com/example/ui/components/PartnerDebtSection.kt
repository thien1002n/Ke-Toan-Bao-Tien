package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PartnerDebtLedgerEntry
import com.example.data.model.PartnerDebtSummary
import com.example.data.model.PartnerType
import com.example.domain.DebtAlertOverview
import com.example.domain.DebtAlertSeverity
import com.example.domain.DebtOverdueAlert
import com.example.domain.DebtOverdueEngine
import com.example.domain.PartnerDebtAgingSummary
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class DebtFilterMode(val labelVi: String) {
    RECEIVABLE_131("Phải thu KH (131)"),
    PAYABLE_331("Phải trả NCC (331)"),
    ALL("Tất cả công nợ")
}

private data class SettlementTarget(
    val summary: PartnerDebtSummary,
    val isReceivable131: Boolean
)

@Composable
fun PartnerDebtTab(
    data: AccountingDashboardModel,
    debtAlerts: DebtAlertOverview = data.debtAlerts,
    initialOverdueOnly: Boolean = false,
    overdueFilterSignal: Int = 0,
    canWriteVouchers: Boolean,
    canExportReports: Boolean,
    onRecordSettlement: (
        partnerName: String,
        isReceivable131: Boolean,
        amount: Long,
        payByBank: Boolean,
        voucherDate: String,
        note: String,
        onDone: () -> Unit
    ) -> Unit,
    onSendDebtReminder: (DebtOverdueAlert) -> Unit = {},
    onSendAllOverdueReminders: () -> Unit = {},
    onOpenReminderSettings: () -> Unit = {},
    onExportPartnerDebt: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    var filterMode by remember { mutableStateOf(DebtFilterMode.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var onlyOpenDebt by remember { mutableStateOf(false) }
    var onlyOverdue by remember { mutableStateOf(initialOverdueOnly) }
    var inspectingDebt by remember { mutableStateOf<PartnerDebtSummary?>(null) }
    var settlementTarget by remember { mutableStateOf<SettlementTarget?>(null) }

    LaunchedEffect(overdueFilterSignal, initialOverdueOnly) {
        if (overdueFilterSignal > 0) {
            onlyOverdue = initialOverdueOnly
        }
    }

    val allDebts = data.partnerDebts
    val totalReceivable = allDebts.sumOf { it.receivableBalance131.coerceAtLeast(0L) }
    val totalCustomerPrepaid = allDebts.sumOf { (-it.receivableBalance131).coerceAtLeast(0L) }
    val totalPayable = allDebts.sumOf { it.payableBalance331.coerceAtLeast(0L) }
    val totalSupplierPrepaid = allDebts.sumOf { (-it.payableBalance331).coerceAtLeast(0L) }
    val netDebtPosition = totalReceivable - totalPayable
    val customersOwingCount = allDebts.count { it.receivableBalance131 > 0L }
    val suppliersOwedCount = allDebts.count { it.payableBalance331 > 0L }

    val filteredDebts = remember(allDebts, debtAlerts, filterMode, searchQuery, onlyOpenDebt, onlyOverdue) {
        val q = searchQuery.trim().lowercase()
        allDebts.filter { summary ->
            val p = summary.partner
            val type = p.resolvedType()
            val aging = debtAlerts.agingByPartnerKey[DebtOverdueEngine.normalizePartnerKey(p.name)]
            val matchesMode = when (filterMode) {
                DebtFilterMode.RECEIVABLE_131 ->
                    type == PartnerType.CUSTOMER || type == PartnerType.BOTH || summary.hasReceivableActivity
                DebtFilterMode.PAYABLE_331 ->
                    type == PartnerType.SUPPLIER || type == PartnerType.BOTH || summary.hasPayableActivity
                DebtFilterMode.ALL ->
                    type != PartnerType.EMPLOYEE || summary.hasReceivableActivity || summary.hasPayableActivity
            }
            val matchesOpen = if (!onlyOpenDebt) {
                true
            } else {
                when (filterMode) {
                    DebtFilterMode.RECEIVABLE_131 -> summary.receivableBalance131 != 0L
                    DebtFilterMode.PAYABLE_331 -> summary.payableBalance331 != 0L
                    DebtFilterMode.ALL -> summary.hasAnyOpenDebt
                }
            }
            val matchesOverdue = if (!onlyOverdue) {
                true
            } else {
                when (filterMode) {
                    DebtFilterMode.RECEIVABLE_131 -> aging?.receivableAlert?.requiresAttention == true
                    DebtFilterMode.PAYABLE_331 -> aging?.payableAlert?.requiresAttention == true
                    DebtFilterMode.ALL -> aging?.hasOverdueOrDueSoon == true
                }
            }
            val matchesSearch = q.isBlank() ||
                p.name.lowercase().contains(q) ||
                p.partnerCode.lowercase().contains(q) ||
                p.taxCode.lowercase().contains(q)
            matchesMode && matchesOpen && matchesOverdue && matchesSearch
        }.sortedWith(
            compareBy<PartnerDebtSummary> { summary ->
                val aging = debtAlerts.agingByPartnerKey[DebtOverdueEngine.normalizePartnerKey(summary.partner.name)]
                val relevantSeverity = when (filterMode) {
                    DebtFilterMode.RECEIVABLE_131 -> aging?.receivableAlert?.severity
                    DebtFilterMode.PAYABLE_331 -> aging?.payableAlert?.severity
                    DebtFilterMode.ALL -> aging?.worstSeverity
                }
                if (relevantSeverity != null && relevantSeverity != DebtAlertSeverity.ON_TRACK) {
                    relevantSeverity.priority
                } else {
                    99
                }
            }.thenByDescending { summary ->
                when (filterMode) {
                    DebtFilterMode.RECEIVABLE_131 -> abs(summary.receivableBalance131)
                    DebtFilterMode.PAYABLE_331 -> abs(summary.payableBalance331)
                    DebtFilterMode.ALL -> abs(summary.receivableBalance131) + abs(summary.payableBalance331)
                }
            }.thenBy { it.partner.partnerCode }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Dual Hero Summary Card (TK 131 vs TK 331)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("debt_summary_hero_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF0D3B2E),
                                    Color(0xFF155644),
                                    Color(0xFF0A2E24)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "TỔNG HỢP CÔNG NỢ (TK 131 & TK 331)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFC5E6D8),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Kỳ: ${data.selectedPeriod.displayLabel(data.profile.fiscalYear)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            if (canExportReports) {
                                Surface(
                                    onClick = onExportPartnerDebt,
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    modifier = Modifier.testTag("debt_export_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Download,
                                            contentDescription = "Xuất công nợ",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Xuất sổ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.10f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowDownward,
                                            contentDescription = null,
                                            tint = Color(0xFF86EFAC),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Phải thu KH (131)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFC5E6D8)
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatAccountingVnd(totalReceivable, showCurrency = true),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = LedgerNumberStyle.fontFamily,
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color(0xFF86EFAC),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$customersOwingCount KH còn nợ" +
                                            if (totalCustomerPrepaid > 0L) " • Ứng trước: ${Formatters.formatCompactVnd(totalCustomerPrepaid)}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.10f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowUpward,
                                            contentDescription = null,
                                            tint = Color(0xFFFCA5A5),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Phải trả NCC (331)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFC5E6D8)
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatAccountingVnd(totalPayable, showCurrency = true),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = LedgerNumberStyle.fontFamily,
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color(0xFFFCA5A5),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$suppliersOwedCount NCC cần trả" +
                                            if (totalSupplierPrepaid > 0L) " • Trả trước: ${Formatters.formatCompactVnd(totalSupplierPrepaid)}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Chênh lệch công nợ ròng (Phải thu − Phải trả)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE7BD67)
                            )
                            Text(
                                text = Formatters.formatAccountingVnd(netDebtPosition, showCurrency = true),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = LedgerNumberStyle.fontFamily,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (netDebtPosition >= 0L) Color(0xFFE7BD67) else Color(0xFFFCA5A5)
                            )
                        }
                    }
                }
            }
        }

        // Overdue & Due-Soon Debt Warning Banner
        if (debtAlerts.hasAnyAlert) {
            item {
                val isCritical = debtAlerts.hasAnyOverdue
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isCritical) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        finColors.goldSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isCritical) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                        } else {
                            finColors.goldAccent.copy(alpha = 0.65f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_overdue_warning_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isCritical) Icons.Filled.Warning else Icons.Filled.Schedule,
                                contentDescription = "Cảnh báo công nợ quá hạn",
                                tint = if (isCritical) MaterialTheme.colorScheme.error else finColors.warning,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isCritical) {
                                        "Cảnh báo ${debtAlerts.totalOverdueCount} khoản công nợ quá hạn / đến hạn hôm nay"
                                    } else {
                                        "${debtAlerts.dueSoonCount} khoản công nợ sắp đến hạn thanh toán"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCritical) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                                val detailText = buildString {
                                    if (debtAlerts.overdueReceivableCount > 0) {
                                        append("Phải thu KH (131): ${debtAlerts.overdueReceivableCount} ĐT (${Formatters.formatCompactVnd(debtAlerts.overdueReceivableAmount)})")
                                    }
                                    if (debtAlerts.overduePayableCount > 0) {
                                        if (isNotEmpty()) append(" • ")
                                        append("Phải trả NCC (331): ${debtAlerts.overduePayableCount} ĐT (${Formatters.formatCompactVnd(debtAlerts.overduePayableAmount)})")
                                    }
                                    if (debtAlerts.dueSoonCount > 0) {
                                        if (isNotEmpty()) append(" • ")
                                        append("Sắp đến hạn: ${debtAlerts.dueSoonCount} ĐT (${Formatters.formatCompactVnd(debtAlerts.dueSoonAmount)})")
                                    }
                                }
                                Text(
                                    text = detailText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isCritical) {
                                        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onSendAllOverdueReminders,
                                colors = if (isCritical) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                } else {
                                    ButtonDefaults.buttonColors()
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .testTag("debt_push_all_overdue_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Đẩy nhắc quá hạn",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenReminderSettings,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("debt_open_reminder_settings_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cài đặt nhắc", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Filter Chips + Search Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = onlyOverdue,
                        onClick = { onlyOverdue = !onlyOverdue },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (debtAlerts.hasAnyOverdue) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "Quá hạn / Sắp hạn (${debtAlerts.totalAlertCount})",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("debt_filter_overdue_only")
                    )
                    DebtFilterMode.entries.forEach { mode ->
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = mode },
                            label = { Text(mode.labelVi, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("debt_filter_${mode.name.lowercase()}")
                        )
                    }
                    FilterChip(
                        selected = onlyOpenDebt,
                        onClick = { onlyOpenDebt = !onlyOpenDebt },
                        label = { Text("Chỉ còn dư nợ", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("debt_filter_open_only")
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm khách hàng, nhà cung cấp, mã hoặc MST...") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = "Tìm công nợ")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_search_input")
                )
            }
        }

        if (filteredDebts.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Chưa có dữ liệu công nợ phù hợp",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Thêm khách hàng/nhà cung cấp có số dư công nợ đầu kỳ hoặc lập chứng từ hạch toán TK 131 / TK 331 để theo dõi tự động.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredDebts, key = { "${it.partner.id}_${it.partner.partnerCode}" }) { summary ->
                val aging = debtAlerts.agingByPartnerKey[DebtOverdueEngine.normalizePartnerKey(summary.partner.name)]
                PartnerDebtCard(
                    summary = summary,
                    aging = aging,
                    filterMode = filterMode,
                    canWriteVouchers = canWriteVouchers,
                    onOpenDetail = { inspectingDebt = summary },
                    onSettleReceivable = {
                        settlementTarget = SettlementTarget(summary = summary, isReceivable131 = true)
                    },
                    onSettlePayable = {
                        settlementTarget = SettlementTarget(summary = summary, isReceivable131 = false)
                    },
                    onSendDebtReminder = onSendDebtReminder
                )
            }
        }
    }

    if (inspectingDebt != null) {
        val liveSummary = data.partnerDebts.firstOrNull {
            it.partner.id == inspectingDebt!!.partner.id &&
                it.partner.name == inspectingDebt!!.partner.name
        } ?: inspectingDebt!!
        val liveAging = debtAlerts.agingByPartnerKey[DebtOverdueEngine.normalizePartnerKey(liveSummary.partner.name)]
        PartnerDebtDetailDialog(
            summary = liveSummary,
            aging = liveAging,
            periodLabel = data.selectedPeriod.displayLabel(data.profile.fiscalYear),
            canWriteVouchers = canWriteVouchers,
            onDismiss = { inspectingDebt = null },
            onSendDebtReminder = onSendDebtReminder,
            onSettle = { isAr ->
                inspectingDebt = null
                settlementTarget = SettlementTarget(summary = liveSummary, isReceivable131 = isAr)
            }
        )
    }

    if (settlementTarget != null) {
        val target = settlementTarget!!
        val suggestedAmount = if (target.isReceivable131) {
            target.summary.receivableBalance131.coerceAtLeast(0L)
        } else {
            target.summary.payableBalance331.coerceAtLeast(0L)
        }
        DebtSettlementDialog(
            partnerName = target.summary.partner.name,
            isReceivable131 = target.isReceivable131,
            suggestedAmount = suggestedAmount,
            fiscalYear = data.profile.fiscalYear,
            onDismiss = { settlementTarget = null },
            onConfirm = { amount, payByBank, date, note ->
                onRecordSettlement(
                    target.summary.partner.name,
                    target.isReceivable131,
                    amount,
                    payByBank,
                    date,
                    note
                ) {
                    settlementTarget = null
                }
            }
        )
    }
}

@Composable
private fun PartnerDebtCard(
    summary: PartnerDebtSummary,
    aging: PartnerDebtAgingSummary?,
    filterMode: DebtFilterMode,
    canWriteVouchers: Boolean,
    onOpenDetail: () -> Unit,
    onSettleReceivable: () -> Unit,
    onSettlePayable: () -> Unit,
    onSendDebtReminder: (DebtOverdueAlert) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val partner = summary.partner
    val type = partner.resolvedType()

    val showArBlock = when (filterMode) {
        DebtFilterMode.RECEIVABLE_131 -> true
        DebtFilterMode.PAYABLE_331 -> false
        DebtFilterMode.ALL -> summary.hasReceivableActivity || type == PartnerType.CUSTOMER || type == PartnerType.BOTH
    }
    val showApBlock = when (filterMode) {
        DebtFilterMode.PAYABLE_331 -> true
        DebtFilterMode.RECEIVABLE_131 -> false
        DebtFilterMode.ALL -> summary.hasPayableActivity || type == PartnerType.SUPPLIER || type == PartnerType.BOTH
    }

    val topAlert = remember(aging, filterMode) {
        when (filterMode) {
            DebtFilterMode.RECEIVABLE_131 -> aging?.receivableAlert?.takeIf { it.requiresAttention }
            DebtFilterMode.PAYABLE_331 -> aging?.payableAlert?.takeIf { it.requiresAttention }
            DebtFilterMode.ALL -> listOfNotNull(aging?.receivableAlert, aging?.payableAlert)
                .filter { it.requiresAttention }
                .minByOrNull { it.severity.priority }
        }
    }
    val cardBorderColor = when (topAlert?.severity) {
        DebtAlertSeverity.OVERDUE, DebtAlertSeverity.DUE_TODAY ->
            MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        DebtAlertSeverity.DUE_SOON ->
            finColors.goldAccent.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        onClick = onOpenDetail,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (topAlert != null) 1.5.dp else 1.dp, cardBorderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("debt_card_${partner.partnerCode}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Partner code, name, type badge, overdue badge & 1-tap reminder button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = partner.partnerCode,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (summary.isDirectoryPartner) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                finColors.goldSurface
                            }
                        ) {
                            Text(
                                text = if (summary.isDirectoryPartner) type.labelVi else "Từ chứng từ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "Hạn TT: ${partner.paymentTermDays} ngày",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (topAlert != null) {
                            val isRed = topAlert.severity == DebtAlertSeverity.OVERDUE ||
                                topAlert.severity == DebtAlertSeverity.DUE_TODAY
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isRed) MaterialTheme.colorScheme.errorContainer else finColors.goldSurface
                            ) {
                                Text(
                                    text = DebtOverdueEngine.formatSeverityCountdown(topAlert),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isRed) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = partner.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (partner.taxCode.isNotBlank() || summary.lastVoucherDate.isNotBlank()) {
                        Text(
                            text = buildString {
                                if (partner.taxCode.isNotBlank()) append("MST: ${partner.taxCode}")
                                if (partner.taxCode.isNotBlank() && summary.lastVoucherDate.isNotBlank()) append(" • ")
                                if (summary.lastVoucherDate.isNotBlank()) append("GD gần nhất: ${summary.lastVoucherDate}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (topAlert != null) {
                    IconButton(
                        onClick = { onSendDebtReminder(topAlert) },
                        modifier = Modifier.testTag("debt_card_push_${partner.partnerCode}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "Gửi thông báo nhắc hạn công nợ",
                            tint = if (topAlert.severity == DebtAlertSeverity.OVERDUE || topAlert.severity == DebtAlertSeverity.DUE_TODAY) {
                                MaterialTheme.colorScheme.error
                            } else {
                                finColors.warning
                            }
                        )
                    }
                }
            }

            if (showArBlock) {
                DebtMetricStrip(
                    title = "Phải thu khách hàng (TK 131)",
                    opening = summary.openingReceivable131,
                    increaseLabel = "Phát sinh tăng",
                    increase = summary.periodReceivableIncrease131,
                    decreaseLabel = "Đã thu",
                    decrease = summary.periodReceivableDecrease131,
                    closing = summary.receivableBalance131,
                    positiveStatusLabel = "KH còn nợ",
                    negativeStatusLabel = "KH ứng trước",
                    accentColor = finColors.debit,
                    containerColor = finColors.debit.copy(alpha = 0.08f),
                    alert = aging?.receivableAlert
                )
            }

            if (showApBlock) {
                DebtMetricStrip(
                    title = "Phải trả nhà cung cấp (TK 331)",
                    opening = summary.openingPayable331,
                    increaseLabel = "Phát sinh tăng",
                    increase = summary.periodPayableIncrease331,
                    decreaseLabel = "Đã trả",
                    decrease = summary.periodPayableDecrease331,
                    closing = summary.payableBalance331,
                    positiveStatusLabel = "Còn phải trả NCC",
                    negativeStatusLabel = "Đã trả trước NCC",
                    accentColor = finColors.credit,
                    containerColor = finColors.credit.copy(alpha = 0.07f),
                    alert = aging?.payableAlert
                )
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenDetail,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ReceiptLong,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Sổ chi tiết (${summary.voucherCount})",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (canWriteVouchers && showArBlock && summary.receivableBalance131 > 0L) {
                    FilledTonalButton(
                        onClick = onSettleReceivable,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("debt_collect_btn_${partner.partnerCode}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Payments,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Thu nợ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (canWriteVouchers && showApBlock && summary.payableBalance331 > 0L) {
                    FilledTonalButton(
                        onClick = onSettlePayable,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("debt_pay_btn_${partner.partnerCode}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalance,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Trả nợ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtMetricStrip(
    title: String,
    opening: Long,
    increaseLabel: String,
    increase: Long,
    decreaseLabel: String,
    decrease: Long,
    closing: Long,
    positiveStatusLabel: String,
    negativeStatusLabel: String,
    accentColor: Color,
    containerColor: Color,
    alert: DebtOverdueAlert? = null
) {
    val finColors = LocalFinancialColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                )
                val statusText = when {
                    closing > 0L -> positiveStatusLabel
                    closing < 0L -> negativeStatusLabel
                    else -> "Đã tất toán"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (closing == 0L) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DebtMiniColumn("Đầu kỳ", Formatters.formatCompactVnd(opening), Modifier.weight(1f))
                DebtMiniColumn(increaseLabel, Formatters.formatCompactVnd(increase), Modifier.weight(1f))
                DebtMiniColumn(decreaseLabel, Formatters.formatCompactVnd(decrease), Modifier.weight(1f))
                Column(
                    modifier = Modifier.weight(1.15f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "Còn lại",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatCompactVnd(abs(closing)),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = LedgerNumberStyle.fontFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (closing == 0L) MaterialTheme.colorScheme.onSurface else accentColor
                    )
                }
            }

            if (alert != null && closing > 0L) {
                val isCritical = alert.severity == DebtAlertSeverity.OVERDUE ||
                    alert.severity == DebtAlertSeverity.DUE_TODAY
                val lineColor = when {
                    isCritical -> MaterialTheme.colorScheme.error
                    alert.severity == DebtAlertSeverity.DUE_SOON -> finColors.warning
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = buildString {
                        append(DebtOverdueEngine.formatSeverityCountdown(alert))
                        append(" • Hạn sớm nhất: ${alert.earliestDueDate.toDisplayVi()}")
                        if (alert.requiresAttention) {
                            append(" • Cần xử lý: ${Formatters.formatCompactVnd(alert.urgentAmount)}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (alert.requiresAttention) FontWeight.SemiBold else FontWeight.Normal,
                    color = lineColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DebtMiniColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = LedgerNumberStyle.fontFamily,
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PartnerDebtDetailDialog(
    summary: PartnerDebtSummary,
    aging: PartnerDebtAgingSummary?,
    periodLabel: String,
    canWriteVouchers: Boolean,
    onDismiss: () -> Unit,
    onSendDebtReminder: (DebtOverdueAlert) -> Unit,
    onSettle: (isReceivable131: Boolean) -> Unit
) {
    val finColors = LocalFinancialColors.current
    var showReceivable by remember {
        mutableStateOf(
            summary.hasReceivableActivity || !summary.hasPayableActivity
        )
    }
    val entries: List<PartnerDebtLedgerEntry> = if (showReceivable) {
        summary.receivableEntries
    } else {
        summary.payableEntries
    }
    val currentAlert = if (showReceivable) aging?.receivableAlert else aging?.payableAlert
    val opening = if (showReceivable) summary.openingReceivable131 else summary.openingPayable331
    val closing = if (showReceivable) summary.receivableBalance131 else summary.payableBalance331

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Sổ chi tiết công nợ đối tượng",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${summary.partner.partnerCode} — ${summary.partner.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Kỳ đối chiếu: $periodLabel • Hạn TT mặc định: ${summary.partner.paymentTermDays} ngày",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = showReceivable,
                        onClick = { showReceivable = true },
                        label = { Text("Phải thu 131 (${summary.receivableEntries.size})") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !showReceivable,
                        onClick = { showReceivable = false },
                        label = { Text("Phải trả 331 (${summary.payableEntries.size})") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Số dư đầu kỳ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = Formatters.formatAccountingVnd(opening, showCurrency = true),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = LedgerNumberStyle.fontFamily),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Số dư cuối kỳ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = Formatters.formatAccountingVnd(closing, showCurrency = true),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = LedgerNumberStyle.fontFamily),
                                fontWeight = FontWeight.Bold,
                                color = if (showReceivable) finColors.debit else finColors.credit
                            )
                        }
                    }
                }

                // FIFO Open Debt Aging Breakdown
                if (currentAlert != null && currentAlert.openItems.isNotEmpty()) {
                    val isCritical = currentAlert.severity == DebtAlertSeverity.OVERDUE ||
                        currentAlert.severity == DebtAlertSeverity.DUE_TODAY
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isCritical -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            currentAlert.severity == DebtAlertSeverity.DUE_SOON -> finColors.goldSurface
                            else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isCritical -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                                currentAlert.severity == DebtAlertSeverity.DUE_SOON -> finColors.goldAccent.copy(alpha = 0.6f)
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Tuổi nợ chưa tất toán (FIFO)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = DebtOverdueEngine.formatSeverityCountdown(currentAlert),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCritical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                            }
                            currentAlert.openItems.forEach { item ->
                                val itemCritical = item.severity == DebtAlertSeverity.OVERDUE ||
                                    item.severity == DebtAlertSeverity.DUE_TODAY
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${item.voucherNo} • Hạn ${item.dueDate.toDisplayVi()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = DebtOverdueEngine.formatInvoiceCountdown(item),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                itemCritical -> MaterialTheme.colorScheme.error
                                                item.severity == DebtAlertSeverity.DUE_SOON -> finColors.warning
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatAccountingVnd(item.remainingAmount, showCurrency = true),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = LedgerNumberStyle.fontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (itemCritical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (currentAlert.requiresAttention) {
                                OutlinedButton(
                                    onClick = { onSendDebtReminder(currentAlert) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("debt_detail_push_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsActive,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Gửi thông báo nhắc hạn ngay", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                if (entries.isEmpty()) {
                    Text(
                        text = "Không phát sinh chứng từ ${if (showReceivable) "TK 131" else "TK 331"} trong kỳ đã chọn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    entries.forEach { entry ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${entry.voucherDate} • ${entry.voucherNo}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "TK ĐƯ: ${entry.correspondentAccount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (entry.dueDate.isNotBlank()) {
                                    Text(
                                        text = "Hạn thanh toán: ${entry.dueDate}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = finColors.warning,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    text = entry.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val deltaText = if (entry.debitAmount > 0L) {
                                        "Nợ: ${Formatters.formatAccountingVnd(entry.debitAmount)}"
                                    } else {
                                        "Có: ${Formatters.formatAccountingVnd(entry.creditAmount)}"
                                    }
                                    Text(
                                        text = deltaText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = LedgerNumberStyle.fontFamily),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (entry.debitAmount > 0L) finColors.debit else finColors.credit
                                    )
                                    Text(
                                        text = "Dư: ${Formatters.formatAccountingVnd(entry.runningBalance)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = LedgerNumberStyle.fontFamily),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (canWriteVouchers && closing > 0L) {
                Button(onClick = { onSettle(showReceivable) }) {
                    Text(if (showReceivable) "Thu nợ ngay" else "Trả nợ ngay")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Đóng") }
            }
        },
        dismissButton = {
            if (canWriteVouchers && closing > 0L) {
                TextButton(onClick = onDismiss) { Text("Đóng") }
            }
        }
    )
}

@Composable
private fun DebtSettlementDialog(
    partnerName: String,
    isReceivable131: Boolean,
    suggestedAmount: Long,
    fiscalYear: Long,
    onDismiss: () -> Unit,
    onConfirm: (amount: Long, payByBank: Boolean, voucherDate: String, note: String) -> Unit
) {
    val today = remember(fiscalYear) {
        val now = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (now.startsWith(fiscalYear.toString())) now else "$fiscalYear-${now.substring(5)}"
    }
    var amountText by remember { mutableStateOf(if (suggestedAmount > 0L) suggestedAmount.toString() else "") }
    var payByBank by remember { mutableStateOf(true) }
    var voucherDate by remember { mutableStateOf(today) }
    var note by remember {
        mutableStateOf(
            if (isReceivable131) "Thu tiền công nợ khách hàng — $partnerName"
            else "Thanh toán công nợ nhà cung cấp — $partnerName"
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val postingPreview = if (isReceivable131) {
        val cashAcc = if (payByBank) "1121 (TGNH)" else "1111 (Tiền mặt)"
        "Định khoản tự động: Nợ $cashAcc — Có 131 • Dòng tiền B03 Mã 01"
    } else {
        val cashAcc = if (payByBank) "1121 (TGNH)" else "1111 (Tiền mặt)"
        "Định khoản tự động: Nợ 331 — Có $cashAcc • Dòng tiền B03 Mã 02"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isReceivable131) "Thu công nợ khách hàng (TK 131)" else "Thanh toán công nợ NCC (TK 331)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = partnerName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Hình thức thanh toán",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = payByBank,
                        onClick = { payByBank = true },
                        label = { Text("Chuyển khoản (1121)") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settle_bank_chip")
                    )
                    FilterChip(
                        selected = !payByBank,
                        onClick = { payByBank = false },
                        label = { Text("Tiền mặt (1111)") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settle_cash_chip")
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { ch -> ch.isDigit() }
                        validationError = null
                    },
                    label = { Text("Số tiền thanh toán (VNĐ)") },
                    supportingText = {
                        val parsed = amountText.toLongOrNull() ?: 0L
                        Text(Formatters.formatAccountingVnd(parsed, showCurrency = true))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settle_amount_input")
                )

                OutlinedTextField(
                    value = voucherDate,
                    onValueChange = { voucherDate = it },
                    label = { Text("Ngày hạch toán (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settle_date_input")
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Diễn giải chứng từ") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settle_note_input")
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = postingPreview,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toLongOrNull() ?: 0L
                    if (amount <= 0L) {
                        validationError = "Vui lòng nhập số tiền lớn hơn 0 đ."
                    } else if (!voucherDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
                        validationError = "Ngày chứng từ phải theo định dạng YYYY-MM-DD."
                    } else {
                        onConfirm(amount, payByBank, voucherDate, note)
                    }
                },
                modifier = Modifier.testTag("settle_confirm_btn")
            ) {
                Text("Ghi sổ chứng từ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
