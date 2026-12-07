package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ContractCategory
import com.example.domain.ComplianceDeadline
import com.example.domain.ComplianceDeadlineEngine
import com.example.domain.ContractAlertOverview
import com.example.domain.ContractAlertSeverity
import com.example.domain.ContractExpiryAlert
import com.example.domain.DebtAlertOverview
import com.example.domain.DebtAlertSeverity
import com.example.domain.DebtDirection
import com.example.domain.DebtOverdueAlert
import com.example.domain.DebtOverdueEngine
import com.example.domain.ReminderSettings
import com.example.notifications.ComplianceNotificationHelper
import com.example.ui.components.Formatters
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeadlineRemindersSheet(
    settings: ReminderSettings,
    deadlines: List<ComplianceDeadline>,
    debtAlerts: DebtAlertOverview = DebtAlertOverview.EMPTY,
    contractAlerts: ContractAlertOverview = ContractAlertOverview.EMPTY,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onUpdateSettings: ((ReminderSettings) -> ReminderSettings) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onOpenPartnerDebtOverdue: () -> Unit = {},
    onSendDebtAlertPush: (DebtOverdueAlert) -> Unit = {},
    onOpenContractsExpiring: () -> Unit = {},
    onSendContractAlertPush: (ContractExpiryAlert) -> Unit = {},
    onSendTestPush: () -> Unit,
    onRunImmediateCheck: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val finColors = LocalFinancialColors.current

    var hasPermission by remember {
        mutableStateOf(ComplianceNotificationHelper.hasNotificationPermission(context))
    }
    var pendingActionAfterGrant by remember { mutableStateOf<(() -> Unit)?>(null) }
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var selectedFilter by remember { mutableIntStateOf(0) } // 0=Tất cả, 1=BHXH, 2=Thuế, 3=Lao động, 4=Đã nộp
    var debtDirectionFilter by remember { mutableIntStateOf(0) } // 0=Tất cả, 1=Phải thu 131, 2=Phải trả 331
    var contractCategoryFilter by remember { mutableIntStateOf(0) } // 0=Tất cả, 1=HĐ Mua bán, 2=HĐ Lao động

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted || ComplianceNotificationHelper.hasNotificationPermission(context)
        if (hasPermission) {
            pendingActionAfterGrant?.invoke()
        }
        pendingActionAfterGrant = null
    }

    fun requestPermissionOrRun(action: () -> Unit) {
        if (ComplianceNotificationHelper.hasNotificationPermission(context)) {
            hasPermission = true
            action()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingActionAfterGrant = action
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasPermission = true
            action()
        }
    }

    val filteredDeadlines = remember(deadlines, selectedFilter) {
        when (selectedFilter) {
            1 -> deadlines.filter { it.category.isSocialInsurance && !it.isCompleted }
            2 -> deadlines.filter { !it.category.isSocialInsurance && !it.category.isLaborReport && !it.isCompleted }
            3 -> deadlines.filter { it.category.isLaborReport && !it.isCompleted }
            4 -> deadlines.filter { it.isCompleted }
            else -> deadlines.filter { !it.isCompleted }
        }
    }

    val filteredDebtAlerts = remember(debtAlerts, debtDirectionFilter) {
        when (debtDirectionFilter) {
            1 -> debtAlerts.alerts.filter { it.direction == DebtDirection.RECEIVABLE_131 }
            2 -> debtAlerts.alerts.filter { it.direction == DebtDirection.PAYABLE_331 }
            else -> debtAlerts.alerts
        }
    }

    val filteredContractAlerts = remember(contractAlerts, contractCategoryFilter) {
        when (contractCategoryFilter) {
            1 -> contractAlerts.alerts.filter { it.category == ContractCategory.SALES_PURCHASE }
            2 -> contractAlerts.alerts.filter { it.category == ContractCategory.LABOR }
            else -> contractAlerts.alerts
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lịch nhắc Hợp đồng, Công nợ & Kỳ hạn",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Nhắc hết hạn HĐ mua bán & HĐLĐ, công nợ 131/331, Thuế, BHXH & Báo cáo lao động",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Đóng")
                }
            }

            // Permission & Push Dispatch Status Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (hasPermission) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    finColors.goldSurface
                },
                border = BorderStroke(
                    1.dp,
                    if (hasPermission) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    else finColors.goldAccent.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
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
                            imageVector = if (hasPermission && settings.notificationsEnabled) {
                                Icons.Filled.NotificationsActive
                            } else {
                                Icons.Filled.NotificationsOff
                            },
                            contentDescription = "Trạng thái thông báo đẩy",
                            tint = if (hasPermission) MaterialTheme.colorScheme.primary else finColors.warning
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    !hasPermission -> "Chưa cấp quyền thông báo đẩy trên thiết bị"
                                    settings.notificationsEnabled -> "Đang bật nhắc tự động trước ${settings.leadDaysBefore} ngày (${"%02d".format(settings.reminderHour)}:00)"
                                    else -> "Thông báo đẩy đang tạm tắt"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (hasPermission) {
                                    "Hệ thống tự kiểm tra nền định kỳ ngay cả khi đóng ứng dụng."
                                } else {
                                    "Cấp quyền để nhận thông báo đẩy lên thanh trạng thái Android."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!hasPermission) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { requestPermissionOrRun(onRunImmediateCheck) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("grant_notification_permission_btn")
                            ) {
                                Text("Cho phép thông báo")
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent().apply {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        } else {
                                            action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                                            data = Uri.fromParts("package", context.packageName, null)
                                        }
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Mở cài đặt thông báo",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cài đặt")
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { requestPermissionOrRun(onSendTestPush) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("send_test_push_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Send,
                                    contentDescription = "Gửi thử thông báo đẩy",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gửi thử thông báo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = { requestPermissionOrRun(onRunImmediateCheck) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("check_deadlines_now_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Kiểm tra kỳ hạn ngay",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Kiểm tra ngay", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Segmented Tabs (4 tabs: Công nợ, Hợp đồng, Kỳ hạn, Cài đặt)
            val tabs = listOf(
                "Nợ (${debtAlerts.totalAlertCount})",
                "HĐ (${contractAlerts.totalAlertCount})",
                "Kỳ hạn (${deadlines.count { !it.isCompleted }})",
                "Cài đặt"
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                        modifier = Modifier.testTag("reminders_tab_$idx")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (activeTab == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val debtFilters = listOf("Tất cả (${debtAlerts.totalAlertCount})", "Phải thu 131", "Phải trả 331")
                    debtFilters.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = debtDirectionFilter == idx,
                            onClick = { debtDirectionFilter = idx },
                            label = { Text(label) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    if (filteredDebtAlerts.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Không có công nợ quá hạn hoặc sắp đến hạn trong ${settings.debtLeadDaysBefore} ngày tới.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Hệ thống tự động theo dõi hạn thanh toán của từng chứng từ TK 131 / TK 331 và hạn mức công nợ của từng khách hàng, nhà cung cấp.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(filteredDebtAlerts, key = { it.id }) { alert ->
                            DebtAlertItemCard(
                                alert = alert,
                                onSendPush = { requestPermissionOrRun { onSendDebtAlertPush(alert) } },
                                onOpenPartnerDebt = {
                                    onDismiss()
                                    onOpenPartnerDebtOverdue()
                                }
                            )
                        }
                    }
                }
            } else if (activeTab == 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val contractFilters = listOf(
                        "Tất cả (${contractAlerts.totalAlertCount})",
                        "HĐ Mua bán (${contractAlerts.expiringSalesPurchaseCount})",
                        "HĐ Lao động (${contractAlerts.expiringLaborCount})"
                    )
                    contractFilters.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = contractCategoryFilter == idx,
                            onClick = { contractCategoryFilter = idx },
                            label = { Text(label) },
                            modifier = Modifier.testTag("contract_alert_filter_$idx")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    if (filteredContractAlerts.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Không có hợp đồng mua bán hoặc HĐLĐ có thời hạn nào sắp hết hạn trong ${settings.contractLeadDaysBefore} ngày tới.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Các hợp đồng lao động vô thời hạn được theo dõi riêng trong danh mục Hợp đồng và không tạo cảnh báo hết hạn.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenContractsExpiring()
                                    }
                                ) {
                                    Text("Mở danh mục Hợp đồng")
                                }
                            }
                        }
                    } else {
                        items(filteredContractAlerts, key = { it.notificationKey }) { alert ->
                            ContractAlertItemCard(
                                alert = alert,
                                onSendPush = { requestPermissionOrRun { onSendContractAlertPush(alert) } },
                                onOpenContracts = {
                                    onDismiss()
                                    onOpenContractsExpiring()
                                }
                            )
                        }
                    }
                }
            } else if (activeTab == 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf("Sắp đến hạn", "BHXH", "Thuế", "Lao động", "Đã nộp")
                    filters.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = selectedFilter == idx,
                            onClick = { selectedFilter = idx },
                            label = { Text(label) },
                            modifier = Modifier.testTag("deadline_filter_$idx")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    if (filteredDeadlines.isEmpty()) {
                        item {
                            Text(
                                text = if (selectedFilter == 4) {
                                    "Chưa có kỳ hạn nào được đánh dấu đã nộp."
                                } else {
                                    "Không có kỳ hạn nào đang bật trong nhóm lọc này."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 20.dp)
                            )
                        }
                    } else {
                        items(filteredDeadlines, key = { it.id }) { deadline ->
                            DeadlineItemCard(
                                deadline = deadline,
                                leadDaysBefore = settings.leadDaysBefore,
                                onToggleCompleted = { onToggleCompleted(deadline.id) }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    item {
                        ReminderToggleRow(
                            title = "Bật thông báo đẩy tự động",
                            subtitle = "Nhắc tự động qua dịch vụ nền Android WorkManager",
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    requestPermissionOrRun {
                                        onUpdateSettings { it.copy(notificationsEnabled = true) }
                                    }
                                } else {
                                    onUpdateSettings { it.copy(notificationsEnabled = false) }
                                }
                            },
                            testTag = "toggle_push_master"
                        )
                    }
                    item { HorizontalDivider() }
                    item {
                        Text(
                            text = "Cảnh báo công nợ quá hạn (TK 131 & TK 331)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    item {
                        ReminderToggleRow(
                            title = "Nhắc công nợ phải thu khách hàng (TK 131)",
                            subtitle = "Cảnh báo khi hóa đơn bán chịu hoặc dư nợ khách hàng quá hạn / sắp đến hạn",
                            checked = settings.remindOverdueReceivable,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(remindOverdueReceivable = v) } },
                            testTag = "toggle_remind_ar_overdue"
                        )
                    }
                    item {
                        ReminderToggleRow(
                            title = "Nhắc công nợ phải trả nhà cung cấp (TK 331)",
                            subtitle = "Cảnh báo khi công nợ mua hàng từ nhà cung cấp quá hạn hoặc sắp đến hạn thanh toán",
                            checked = settings.remindOverduePayable,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(remindOverduePayable = v) } },
                            testTag = "toggle_remind_ap_overdue"
                        )
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Nhắc trước hạn công nợ bao nhiêu ngày?",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1, 3, 5, 7).forEach { days ->
                                    FilterChip(
                                        selected = settings.debtLeadDaysBefore == days,
                                        onClick = { onUpdateSettings { it.copy(debtLeadDaysBefore = days) } },
                                        label = { Text("$days ngày") },
                                        modifier = Modifier.testTag("debt_lead_days_$days")
                                    )
                                }
                            }
                        }
                    }
                    item { HorizontalDivider() }
                    item {
                        Text(
                            text = "Nhắc hạn Hợp đồng mua bán & Hợp đồng lao động",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    item {
                        ReminderToggleRow(
                            title = "Nhắc hợp đồng có thời hạn sắp hết hạn",
                            subtitle = "Tự động báo trước cho HĐ mua bán & HĐLĐ có thời hạn (tự bỏ qua HĐ vô thời hạn)",
                            checked = settings.remindContractExpiry,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(remindContractExpiry = v) } },
                            testTag = "toggle_remind_contract_expiry"
                        )
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Nhắc trước hạn hợp đồng mặc định bao nhiêu ngày?",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(7, 15, 30, 60).forEach { days ->
                                    FilterChip(
                                        selected = settings.contractLeadDaysBefore == days,
                                        onClick = { onUpdateSettings { it.copy(contractLeadDaysBefore = days) } },
                                        label = { Text(if (days == 15) "15 ngày (BLLĐ)" else "$days ngày") },
                                        modifier = Modifier.testTag("contract_lead_days_$days")
                                    )
                                }
                            }
                        }
                    }
                    item { HorizontalDivider() }
                    item {
                        Text(
                            text = "Kỳ hạn Thuế, BHXH & Báo cáo lao động",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    item {
                        ReminderToggleRow(
                            title = "Báo cáo tình hình sử dụng lao động",
                            subtitle = "Định kỳ ngày 05/06 (6 tháng đầu năm) & 05/12 (cả năm) hàng năm — Mẫu 01/PLI (NĐ 145/2020)",
                            checked = settings.remindLaborReport,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(remindLaborReport = v) } },
                            testTag = "toggle_remind_labor_report"
                        )
                    }
                    item {
                        ReminderToggleRow(
                            title = "Đóng BHXH, BHYT, BHTN & KPCĐ",
                            subtitle = "Hàng tháng — Hạn chót ngày cuối cùng của tháng (QĐ 595/QĐ-BHXH)",
                            checked = settings.remindSocialInsurance,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(remindSocialInsurance = v) } },
                            testTag = "toggle_remind_bhxh"
                        )
                    }
                    item {
                        ReminderToggleRow(
                            title = "Kê khai thuế GTGT, TNCN & tạm nộp TNDN (Quý)",
                            subtitle = "Hạn chót 30/04, 31/07, 31/10 và 31/01 năm sau (Luật QLT 38/2019)",
                            checked = settings.remindTaxQuarterly,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(remindTaxQuarterly = v) } },
                            testTag = "toggle_remind_tax_quarterly"
                        )
                    }
                    item {
                        ReminderToggleRow(
                            title = "Kê khai thuế GTGT, TNCN (Tháng)",
                            subtitle = "Hạn chót ngày 20 tháng tiếp theo (dành cho DN kê khai theo tháng)",
                            checked = settings.remindTaxMonthly,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(remindTaxMonthly = v) } },
                            testTag = "toggle_remind_tax_monthly"
                        )
                    }
                    item {
                        ReminderToggleRow(
                            title = "Lệ phí môn bài & Quyết toán thuế, BCTC năm",
                            subtitle = "Hạn 30/01 (Lệ phí môn bài) & 31/03 (BCTC Thông tư 99, QT TNDN/TNCN)",
                            checked = settings.remindTaxAnnual,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(remindTaxAnnual = v) } },
                            testTag = "toggle_remind_tax_annual"
                        )
                    }
                    item { HorizontalDivider() }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Nhắc trước hạn Thuế & BHXH bao nhiêu ngày?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1, 3, 5, 7).forEach { days ->
                                    FilterChip(
                                        selected = settings.leadDaysBefore == days,
                                        onClick = { onUpdateSettings { it.copy(leadDaysBefore = days) } },
                                        label = { Text("$days ngày") }
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Khung giờ gửi thông báo đẩy",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(8 to "08:00 sáng", 9 to "09:00 sáng", 14 to "14:00 chiều").forEach { (hour, label) ->
                                    FilterChip(
                                        selected = settings.reminderHour == hour,
                                        onClick = { onUpdateSettings { it.copy(reminderHour = hour) } },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtAlertItemCard(
    alert: DebtOverdueAlert,
    onSendPush: () -> Unit,
    onOpenPartnerDebt: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val isCritical = alert.severity == DebtAlertSeverity.OVERDUE ||
        alert.severity == DebtAlertSeverity.DUE_TODAY
    val isAr = alert.direction == DebtDirection.RECEIVABLE_131

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isCritical) 1.5.dp else 1.dp,
            color = if (isCritical) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            } else {
                finColors.goldAccent.copy(alpha = 0.65f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("debt_alert_card_${alert.partnerCode}_${alert.direction.accountCode}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isCritical) MaterialTheme.colorScheme.errorContainer else finColors.goldSurface
                    ) {
                        Text(
                            text = DebtOverdueEngine.formatSeverityCountdown(alert),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isCritical) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isAr) finColors.debit.copy(alpha = 0.12f) else finColors.credit.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "${alert.direction.shortLabelVi} (${alert.direction.accountCode})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isAr) finColors.debit else finColors.credit,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Hạn: ${alert.earliestDueDate.toDisplayVi()}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isCritical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = "${alert.partnerCode} — ${alert.partnerName}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isCritical) "Số tiền quá hạn / đến hạn" else "Số tiền sắp đến hạn",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatAccountingVnd(alert.urgentAmount, showCurrency = true),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = LedgerNumberStyle.fontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (isCritical) MaterialTheme.colorScheme.error else finColors.warning
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Tổng dư nợ mở (${alert.openItems.size} khoản)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatAccountingVnd(alert.totalOpenBalance, showCurrency = true),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = LedgerNumberStyle.fontFamily,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            if (alert.partnerPhone.isNotBlank()) {
                Text(
                    text = "Điện thoại liên hệ: ${alert.partnerPhone}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSendPush,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Đẩy nhắc", style = MaterialTheme.typography.labelSmall)
                }
                FilledTonalButton(
                    onClick = onOpenPartnerDebt,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Xem & ${alert.direction.actionLabelVi}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun ContractAlertItemCard(
    alert: ContractExpiryAlert,
    onSendPush: () -> Unit,
    onOpenContracts: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val isCritical = alert.severity == ContractAlertSeverity.EXPIRED ||
        alert.severity == ContractAlertSeverity.EXPIRING_TODAY

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isCritical) 1.5.dp else 1.dp,
            color = if (isCritical) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            } else {
                finColors.goldAccent.copy(alpha = 0.65f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contract_alert_card_${alert.contractNo}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isCritical) MaterialTheme.colorScheme.errorContainer else finColors.goldSurface
                    ) {
                        Text(
                            text = alert.urgencyLabelVi(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isCritical) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = alert.categoryBadgeVi,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Hết hạn: ${alert.endDate.toDisplayVi()}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isCritical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = "${alert.contractNo} • ${alert.title}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = buildString {
                    append(alert.partyName)
                    if (alert.partyPhone.isNotBlank()) append(" • ĐT: ${alert.partyPhone}")
                    if (alert.contractValue > 0L) {
                        append(" • ")
                        append(Formatters.formatAccountingVnd(alert.contractValue, showCurrency = true))
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSendPush,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Đẩy nhắc", style = MaterialTheme.typography.labelSmall)
                }
                FilledTonalButton(
                    onClick = onOpenContracts,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Mở Hợp đồng", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun DeadlineItemCard(
    deadline: ComplianceDeadline,
    leadDaysBefore: Int,
    onToggleCompleted: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val badgeBg = when {
        deadline.isCompleted -> MaterialTheme.colorScheme.primaryContainer
        deadline.isOverdue || deadline.isDueToday -> MaterialTheme.colorScheme.errorContainer
        deadline.isUrgent(leadDaysBefore) -> finColors.goldSurface
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeText = when {
        deadline.isCompleted -> MaterialTheme.colorScheme.onPrimaryContainer
        deadline.isOverdue || deadline.isDueToday -> MaterialTheme.colorScheme.onErrorContainer
        deadline.isUrgent(leadDaysBefore) -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, finColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = ComplianceDeadlineEngine.formatCountdownLabel(deadline),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = deadline.category.shortLabelVi,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Hạn: ${deadline.dueDate.toDisplayVi()}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = deadline.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = deadline.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (deadline.dueDate.isWeekend()) {
                Text(
                    text = "Lưu ý: Hạn rơi vào cuối tuần, được chuyển sang ngày làm việc tiếp theo theo quy định.",
                    style = MaterialTheme.typography.labelSmall,
                    color = finColors.info
                )
            }

            Text(
                text = "${deadline.legalBasis} • ${deadline.suggestedAccounts}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (deadline.isCompleted) {
                    TextButton(onClick = onToggleCompleted) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Đã nộp",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Đã nộp (Bấm để hoàn tác)")
                    }
                } else {
                    FilledTonalButton(
                        onClick = onToggleCompleted,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Đánh dấu đã nộp",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Đánh dấu đã nộp")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
