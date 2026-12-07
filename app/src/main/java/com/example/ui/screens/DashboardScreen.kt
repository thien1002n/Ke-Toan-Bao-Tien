package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountingVoucher
import com.example.data.model.CompanyProfile
import com.example.data.model.ContractCategory
import com.example.data.model.ContractTermType
import com.example.data.model.ReportPeriod
import com.example.data.model.WeightUnit
import com.example.domain.CalendarDate
import com.example.domain.ComplianceDeadline
import com.example.domain.ComplianceDeadlineEngine
import com.example.domain.ContractAlertOverview
import com.example.domain.DebtAlertOverview
import com.example.domain.ReportExportFormat
import com.example.domain.WarehouseEngine
import com.example.ui.components.DashboardCashFlowForecastCard
import com.example.ui.components.DashboardExecutiveOverviewSection
import com.example.ui.components.Formatters
import com.example.ui.components.formatWeightDisplay
import com.example.ui.theme.LedgerCodeStyle
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel
import kotlin.math.max

@Composable
fun DashboardScreen(
    data: AccountingDashboardModel,
    onSelectPeriod: (ReportPeriod) -> Unit,
    onOpenNewVoucher: () -> Unit,
    onOpenVoucherDetail: (AccountingVoucher) -> Unit,
    onOpenReports: () -> Unit,
    onOpenIncomeStatement: () -> Unit = onOpenReports,
    onOpenCashFlowForecast: () -> Unit = onOpenReports,
    onOpenPartnerDebt: () -> Unit = {},
    onOpenOverdueDebt: () -> Unit = onOpenPartnerDebt,
    onOpenProducts: () -> Unit = {},
    onOpenContracts: () -> Unit = {},
    onOpenExpiringContracts: () -> Unit = onOpenContracts,
    onOpenWarehouse: () -> Unit = {},
    onRunClosing: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenManualBackup: (ReportExportFormat) -> Unit = { onExportCsv() },
    onLoadSampleData: () -> Unit,
    onSaveCompanyProfile: (String, String, String, Long, Double) -> Unit,
    onOpenTeamAccess: () -> Unit,
    debtAlerts: DebtAlertOverview = data.debtAlerts,
    contractAlerts: ContractAlertOverview = data.contractAlerts,
    urgentDeadlineCount: Int = 0,
    nextUrgentDeadline: ComplianceDeadline? = null,
    onOpenDeadlineReminders: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val role = data.currentRole
    val perms = data.currentPermissions
    var showProfileDialog by remember { mutableStateOf(false) }

    val currentMonthPeriod = remember {
        val m = CalendarDate.today().month.coerceIn(1, 12)
        ReportPeriod.entries.firstOrNull { it.startMonth == m && it.endMonth == m } ?: ReportPeriod.M01
    }
    val quickPeriods = remember(currentMonthPeriod) {
        listOf(
            ReportPeriod.FULL_YEAR,
            currentMonthPeriod,
            ReportPeriod.Q1,
            ReportPeriod.Q2,
            ReportPeriod.Q3,
            ReportPeriod.Q4
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Bar with Company Identity & Sign Out
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (role.canEditCompanyProfile) {
                                showProfileDialog = true
                            } else {
                                onOpenTeamAccess()
                            }
                        }
                        .padding(vertical = 4.dp)
                        .testTag("company_profile_header")
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Business,
                            contentDescription = "Thông tin doanh nghiệp",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = data.profile.companyName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("TT99 • Năm ${data.profile.fiscalYear}")
                                append(" • ${role.shortLabelVi}")
                                if (data.profile.taxCode.isNotBlank()) append(" • MST ${data.profile.taxCode}")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onOpenDeadlineReminders,
                    modifier = Modifier.testTag("open_deadline_reminders_btn")
                ) {
                    BadgedBox(
                        badge = {
                            if (urgentDeadlineCount > 0) {
                                Badge { Text(urgentDeadlineCount.toString()) }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "Thông báo kỳ hạn thuế và BHXH",
                            tint = if (urgentDeadlineCount > 0) finColors.warning else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = onOpenTeamAccess,
                    modifier = Modifier.testTag("open_team_access_btn")
                ) {
                    BadgedBox(
                        badge = {
                            if (data.pendingInviteCount > 0) {
                                Badge { Text(data.pendingInviteCount.toString()) }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ManageAccounts,
                            contentDescription = "Liên kết Gmail và phân quyền",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = "Đăng xuất tài khoản"
                    )
                }
            }
        }

        // Shared Workspace / Pending Invite Banner
        if (!data.isOwnWorkspace || data.pendingInviteCount > 0) {
            item {
                Surface(
                    onClick = onOpenTeamAccess,
                    shape = RoundedCornerShape(14.dp),
                    color = if (!data.isOwnWorkspace) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        finColors.goldSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (!data.isOwnWorkspace) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            finColors.goldAccent.copy(alpha = 0.55f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workspace_status_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (!data.isOwnWorkspace) {
                                        val defaultTag = if (data.isActiveWorkspaceDefault) " • Mặc định" else ""
                                        "Đang mở sổ liên kết$defaultTag • Quyền: ${role.labelVi}"
                                    } else {
                                        "Bạn có ${data.pendingInviteCount} lời mời liên kết Gmail mới"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (!data.isOwnWorkspace) {
                                        perms.summaryVi()
                                    } else {
                                        "Chạm để xem và xác nhận liên kết sổ kế toán"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (!data.isOwnWorkspace) "Đổi sổ" else "Xem",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Fiscal Period Filter Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPeriods.forEach { period ->
                    FilterChip(
                        selected = data.selectedPeriod == period,
                        onClick = { onSelectPeriod(period) },
                        label = {
                            Text(
                                text = period.displayLabel(data.profile.fiscalYear),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }
        }

        // Executive Financial Overview: Total Assets (270), Total Liabilities (300), Net Profit (B02-60)
        item {
            DashboardExecutiveOverviewSection(
                data = data,
                onOpenBalanceSheet = onOpenReports,
                onOpenIncomeStatement = onOpenIncomeStatement
            )
        }

        // Quick Action Row (Permission-Gated)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (perms.canWriteVouchers) {
                    QuickActionTile(
                        icon = Icons.Filled.Add,
                        label = "Ghi chứng từ",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onOpenNewVoucher,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_add_voucher_btn")
                    )
                }
                if (perms.canClosePeriod) {
                    QuickActionTile(
                        icon = Icons.Filled.AutoFixHigh,
                        label = "Kết chuyển 911",
                        containerColor = finColors.goldSurface,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = onRunClosing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_close_period_btn")
                    )
                }
                if (perms.canExportReports) {
                    QuickActionTile(
                        icon = Icons.Filled.FileDownload,
                        label = "Xuất BCTC",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = onExportCsv,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_export_btn")
                    )
                }
                if (!perms.canWriteVouchers || !perms.canClosePeriod || !perms.canExportReports) {
                    QuickActionTile(
                        icon = Icons.Filled.ManageAccounts,
                        label = "Phân quyền",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onOpenTeamAccess,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_team_access_tile")
                    )
                }
            }
        }

        // Overdue / Due-Soon AR & AP Debt Alert Banner
        if (debtAlerts.hasAnyAlert) {
            item {
                val isCritical = debtAlerts.hasAnyOverdue
                Surface(
                    onClick = onOpenOverdueDebt,
                    shape = RoundedCornerShape(14.dp),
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
                        .testTag("dashboard_overdue_debt_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "Cảnh báo công nợ quá hạn",
                                tint = if (isCritical) MaterialTheme.colorScheme.error else finColors.warning,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isCritical) {
                                        "Cảnh báo ${debtAlerts.totalOverdueCount} công nợ quá hạn thanh toán"
                                    } else {
                                        "${debtAlerts.dueSoonCount} công nợ sắp đến hạn thanh toán"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCritical) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                                val subtitle = buildString {
                                    if (debtAlerts.overdueReceivableCount > 0) {
                                        append("Phải thu KH: ${Formatters.formatCompactVnd(debtAlerts.overdueReceivableAmount)} (${debtAlerts.overdueReceivableCount})")
                                    }
                                    if (debtAlerts.overduePayableCount > 0) {
                                        if (isNotEmpty()) append(" • ")
                                        append("Phải trả NCC: ${Formatters.formatCompactVnd(debtAlerts.overduePayableAmount)} (${debtAlerts.overduePayableCount})")
                                    }
                                    if (isEmpty() && debtAlerts.dueSoonCount > 0) {
                                        append("Tổng sắp đến hạn: ${Formatters.formatCompactVnd(debtAlerts.dueSoonAmount)}")
                                    }
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isCritical) {
                                        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Xử lý →",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isCritical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // AR/AP Công nợ 131/331 & Sản phẩm Quick Summary Row
        item {
            val totalAr131 = data.partnerDebts.sumOf { it.receivableBalance131.coerceAtLeast(0L) }
            val totalAp331 = data.partnerDebts.sumOf { it.payableBalance331.coerceAtLeast(0L) }
            val totalProductWeightKg = data.products.sumOf { it.weightInKg() }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = onOpenPartnerDebt,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (debtAlerts.hasAnyOverdue) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_debt_summary_card")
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Công nợ Phải thu (131) & Phải trả (331)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (debtAlerts.hasAnyOverdue) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = "${debtAlerts.totalOverdueCount} quá hạn",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Chi tiết →",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = finColors.debit.copy(alpha = 0.08f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Phải thu KH (131)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatCompactVnd(totalAr131),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = LedgerNumberStyle.fontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = finColors.debit
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = finColors.credit.copy(alpha = 0.08f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Phải trả NCC (331)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatCompactVnd(totalAp331),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = LedgerNumberStyle.fontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = finColors.credit
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    onClick = onOpenProducts,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_products_summary_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Quản lý Sản phẩm & Gia công",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${data.products.size} sản phẩm • Tổng trọng lượng ${formatWeightDisplay(totalProductWeightKg, WeightUnit.KG)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Mở danh mục →",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Contracts (Sales/Purchase & Fixed/Indefinite Labor) Quick Summary Card
                val salesContractsCount = data.contracts.count { it.resolvedCategory() == ContractCategory.SALES_PURCHASE }
                val laborFixedCount = data.contracts.count {
                    it.resolvedCategory() == ContractCategory.LABOR && it.resolvedTermType() == ContractTermType.FIXED_TERM
                }
                val laborIndefCount = data.contracts.count {
                    it.resolvedCategory() == ContractCategory.LABOR && it.resolvedTermType() == ContractTermType.INDEFINITE
                }
                Surface(
                    onClick = if (contractAlerts.hasAnyAlert) onOpenExpiringContracts else onOpenContracts,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        when {
                            contractAlerts.hasAnyExpired -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                            contractAlerts.hasAnyAlert -> finColors.goldAccent.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_contracts_summary_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Hợp đồng Mua bán & Lao động",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (contractAlerts.hasAnyAlert) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (contractAlerts.hasAnyExpired) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            finColors.goldSurface
                                        }
                                    ) {
                                        Text(
                                            text = "${contractAlerts.totalAlertCount} sắp hết hạn",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (contractAlerts.hasAnyExpired) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            },
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "$salesContractsCount HĐ mua bán • $laborFixedCount HĐLĐ có hạn • $laborIndefCount HĐLĐ vô hạn",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (contractAlerts.hasAnyAlert) "Kiểm tra →" else "Mở danh mục →",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (contractAlerts.hasAnyExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Warehouse: Customer Orders, TT99 Issue Slips & Remaining-to-Dispatch Summary Card
                val whReport = data.warehouseReport
                Surface(
                    onClick = onOpenWarehouse,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (whReport.openOrderCount > 0) finColors.warning.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_warehouse_summary_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Kho hàng & Xuất kho TT99",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (whReport.openOrderCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = finColors.warning.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "Còn xuất ${WarehouseEngine.formatQty(whReport.totalRemainingQty)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.warning,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${data.warehouseOrders.size} đơn hàng KH • ${data.warehouseIssues.size} phiếu xuất TT99 • ${whReport.openOrderCount} đơn chưa xuất đủ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Mở kho →",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 6-Month Cash Flow Forecast Trend Preview Card
        item {
            DashboardCashFlowForecastCard(
                forecast = data.cashFlowForecast,
                onOpenForecastDetail = onOpenCashFlowForecast
            )
        }

        // Manual Accounting Data Backup Card (JSON / CSV)
        if (perms.canExportReports) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_manual_backup_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Backup,
                                    contentDescription = "Sao lưu dữ liệu kế toán thủ công",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sao lưu dữ liệu kế toán (JSON / CSV)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${data.accounts.size} tài khoản • ${data.vouchers.size} chứng từ • ${data.partners.size} đối tác • ${data.products.size} sản phẩm • ${data.employees.size} nhân viên",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onOpenManualBackup(ReportExportFormat.JSON) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_backup_json_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DataObject,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sao lưu JSON")
                            }
                            OutlinedButton(
                                onClick = { onOpenManualBackup(ReportExportFormat.CSV) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_backup_csv_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GridOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sao lưu CSV")
                            }
                        }
                    }
                }
            }
        }

        // Upcoming Tax & BHXH Push Reminder Banner
        if (nextUrgentDeadline != null) {
            item {
                val isCritical = nextUrgentDeadline.isOverdue || nextUrgentDeadline.isDueToday
                Surface(
                    onClick = onOpenDeadlineReminders,
                    shape = RoundedCornerShape(14.dp),
                    color = if (isCritical) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isCritical) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_deadline_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = "Nhắc hạn thuế và BHXH",
                                tint = if (isCritical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "${ComplianceDeadlineEngine.formatCountdownLabel(nextUrgentDeadline)} • Hạn ${nextUrgentDeadline.dueDate.toDisplayVi()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCritical) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    }
                                )
                                Text(
                                    text = nextUrgentDeadline.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isCritical) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Lịch nhắc",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isCritical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Empty-state onboarding helper (only when no vouchers yet)
        if (data.vouchers.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, finColors.goldAccent.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Dataset,
                                contentDescription = null,
                                tint = finColors.goldAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Sổ kế toán Thông tư 99 đã sẵn sàng",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = if (perms.canWriteVouchers) {
                                "Hệ thống đã khởi tạo ${data.accounts.size} tài khoản chuẩn Thông tư 99/2025/TT-BTC. Bạn có thể ghi chứng từ thực tế ngay hoặc nạp bộ dữ liệu mẫu 1 kỳ kế toán để kiểm chứng tự động B01-DN, B02-DN và B03-DN."
                            } else {
                                "Sổ kế toán này chưa có chứng từ phát sinh. Tài khoản của bạn đang ở phân quyền ${role.labelVi} (không có quyền lập chứng từ)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (perms.canWriteVouchers) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onOpenNewVoucher,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Ghi chứng từ đầu tiên")
                                }
                                if (data.isOwnWorkspace) {
                                    OutlinedButton(
                                        onClick = onLoadSampleData,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("load_sample_data_btn")
                                    ) {
                                        Text("Nạp mẫu TT99")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Unclosed P&L Reminder Banner
        if (data.reports.hasUnclosedPnL) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = finColors.goldSurface,
                    border = BorderStroke(1.dp, finColors.goldAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Còn số dư Doanh thu / Chi phí chưa kết chuyển",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (perms.canClosePeriod) {
                                    "B01-DN đang tạm tính LNST vào Mã 421b để giữ cân đối. Bấm Kết chuyển để lập bút toán TK 911 & Thuế TNDN TK 82111."
                                } else {
                                    "B01-DN đang tạm tính LNST vào Mã 421b. Bút toán kết chuyển 911 yêu cầu được cấp quyền kết chuyển cuối kỳ."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        if (perms.canClosePeriod) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onRunClosing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("Kết chuyển", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Visual P&L & Cash Flow Snapshot Card with Custom Canvas Bar Chart
        item {
            FinancialVisualChartCard(
                data = data,
                onOpenReports = onOpenReports
            )
        }

        // Recent Vouchers Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Chứng từ phát sinh gần đây (${data.vouchers.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onOpenReports) {
                    Text("Xem BCTC")
                }
            }
        }

        if (data.vouchers.isNotEmpty()) {
            items(data.vouchers.take(5), key = { it.id.ifBlank { it.voucherNo } }) { voucher ->
                CompactVoucherCard(
                    voucher = voucher,
                    onClick = { onOpenVoucherDetail(voucher) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }

    if (showProfileDialog) {
        CompanyProfileDialog(
            profile = data.profile,
            onDismiss = { showProfileDialog = false },
            onSave = { name, tax, addr, year, rate ->
                onSaveCompanyProfile(name, tax, addr, year, rate)
                showProfileDialog = false
            }
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.height(74.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FinancialVisualChartCard(
    data: AccountingDashboardModel,
    onOpenReports: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val pl = data.reports.incomeStatement
    val cf = data.reports.cashFlowStatement

    val totalExpenses = pl.costOfGoodsSold + pl.operatingExpenses + pl.corporateIncomeTax
    val maxVal = max(1L, listOf(pl.netRevenue, totalExpenses, kotlin.math.abs(pl.netProfitAfterTax), kotlin.math.abs(cf.operatingCashFlow)).max())

    val bars = listOf(
        Triple("Doanh thu", pl.netRevenue, MaterialTheme.colorScheme.primary),
        Triple("Tổng chi phí", totalExpenses, finColors.credit),
        Triple("LN sau thuế", pl.netProfitAfterTax, finColors.goldAccent),
        Triple("LC Tiền HĐKD", cf.operatingCashFlow, finColors.debit)
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, finColors.subtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenReports() }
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
                Column {
                    Text(
                        text = "Biểu đồ Kết quả KD & Dòng tiền",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Tự động tổng hợp từ B02-DN & B03-DN (${data.selectedPeriod.displayLabel(data.profile.fiscalYear)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            bars.forEach { (label, amount, barColor) ->
                val ratio = (kotlin.math.abs(amount).toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = label, style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = Formatters.formatAccountingVnd(amount, showCurrency = true),
                            style = LedgerNumberStyle,
                            color = if (amount < 0) finColors.credit else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {
                        drawRoundRect(
                            color = barColor.copy(alpha = 0.14f),
                            topLeft = Offset.Zero,
                            size = Size(size.width, size.height),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                        if (ratio > 0f) {
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset.Zero,
                                size = Size(size.width * ratio.coerceAtLeast(0.03f), size.height),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompactVoucherCard(
    voucher: AccountingVoucher,
    onClick: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val type = voucher.resolvedType()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, finColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = type.code,
                        style = LedgerCodeStyle,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = voucher.voucherNo,
                        style = LedgerCodeStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Formatters.formatDisplayDate(voucher.voucherDate),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = voucher.description,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val firstLine = voucher.lines.firstOrNull()
                if (firstLine != null) {
                    val more = if (voucher.lines.size > 1) " (+${voucher.lines.size - 1} dòng)" else ""
                    Text(
                        text = "Nợ ${firstLine.debitAccount} / Có ${firstLine.creditAccount}$more",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = Formatters.formatAccountingVnd(voucher.totalAmount),
                style = LedgerNumberStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CompanyProfileDialog(
    profile: CompanyProfile,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Long, Double) -> Unit
) {
    var name by remember { mutableStateOf(profile.companyName) }
    var taxCode by remember { mutableStateOf(profile.taxCode) }
    var address by remember { mutableStateOf(profile.address) }
    var yearText by remember { mutableStateOf(profile.fiscalYear.toString()) }
    var taxRateText by remember { mutableStateOf(profile.corporateTaxRate.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thông tin Doanh nghiệp (TT99)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên doanh nghiệp *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = taxCode,
                    onValueChange = { taxCode = it },
                    label = { Text("Mã số thuế (MST)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Địa chỉ trụ sở") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Năm tài chính") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = taxRateText,
                        onValueChange = { taxRateText = it },
                        label = { Text("Thuế suất TNDN (%)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val y = yearText.toLongOrNull()?.coerceIn(2020L, 2100L) ?: 2026L
                    val rate = taxRateText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 50.0) ?: 20.0
                    onSave(name.ifBlank { "Công Ty TNHH Dịch Vụ Phát Triển Cơ Khí Bảo Tiến" }, taxCode, address, y, rate)
                }
            ) {
                Text("Lưu thông tin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
