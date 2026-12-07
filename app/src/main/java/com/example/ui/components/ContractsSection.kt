package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessPartner
import com.example.data.model.ContractCategory
import com.example.data.model.ContractRecord
import com.example.data.model.ContractStatus
import com.example.data.model.ContractTermType
import com.example.data.model.EmployeeRecord
import com.example.data.model.PartnerType
import com.example.data.model.SalesContractDirection
import com.example.domain.CalendarDate
import com.example.domain.ContractAlertOverview
import com.example.domain.ContractAlertSeverity
import com.example.domain.ContractExpiryAlert
import com.example.domain.ContractExpiryEngine
import com.example.ui.theme.LedgerCodeStyle
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors

@Composable
fun ContractsCatalogTab(
    contracts: List<ContractRecord>,
    partners: List<BusinessPartner>,
    employees: List<EmployeeRecord>,
    contractAlerts: ContractAlertOverview,
    defaultLeadDaysBefore: Int = ContractExpiryEngine.DEFAULT_CONTRACT_LEAD_DAYS,
    initialExpiringOnly: Boolean = false,
    expiringFilterSignal: Int = 0,
    canWriteContracts: Boolean,
    canDeleteContracts: Boolean,
    onSaveContract: (ContractRecord) -> Unit,
    onDeleteContract: (ContractRecord) -> Unit,
    onSendContractReminder: (ContractExpiryAlert) -> Unit = {},
    onSendAllExpiringContractReminders: () -> Unit = {},
    onOpenReminderSettings: () -> Unit = {}
) {
    val finColors = LocalFinancialColors.current
    var searchQuery by remember { mutableStateOf("") }
    // 0 = Tất cả, 1 = HĐ Mua bán, 2 = HĐLĐ Có thời hạn, 3 = HĐLĐ Vô thời hạn, 4 = Sắp hết hạn
    var filterMode by remember { mutableIntStateOf(if (initialExpiringOnly) 4 else 0) }
    var showFormDialog by remember { mutableStateOf(false) }
    var editingContract by remember { mutableStateOf<ContractRecord?>(null) }
    var deletingContract by remember { mutableStateOf<ContractRecord?>(null) }

    LaunchedEffect(expiringFilterSignal, initialExpiringOnly) {
        if (expiringFilterSignal > 0) {
            filterMode = if (initialExpiringOnly) 4 else 0
        }
    }

    val alertByContractId = remember(contractAlerts) {
        contractAlerts.alerts.associateBy { it.contractId }
    }

    val salesCount = remember(contracts) {
        contracts.count { it.resolvedCategory() == ContractCategory.SALES_PURCHASE }
    }
    val laborFixedCount = remember(contracts) {
        contracts.count {
            it.resolvedCategory() == ContractCategory.LABOR &&
                it.resolvedTermType() == ContractTermType.FIXED_TERM
        }
    }
    val laborIndefiniteCount = remember(contracts) {
        contracts.count {
            it.resolvedCategory() == ContractCategory.LABOR &&
                it.resolvedTermType() == ContractTermType.INDEFINITE
        }
    }

    val filteredContracts = remember(contracts, searchQuery, filterMode, alertByContractId) {
        val q = searchQuery.trim().lowercase()
        contracts.filter { item ->
            val matchFilter = when (filterMode) {
                1 -> item.resolvedCategory() == ContractCategory.SALES_PURCHASE
                2 -> item.resolvedCategory() == ContractCategory.LABOR &&
                    item.resolvedTermType() == ContractTermType.FIXED_TERM
                3 -> item.resolvedCategory() == ContractCategory.LABOR &&
                    item.resolvedTermType() == ContractTermType.INDEFINITE
                4 -> alertByContractId.containsKey(item.id.ifBlank { item.contractNo })
                else -> true
            }
            val matchSearch = q.isEmpty() ||
                item.contractNo.lowercase().contains(q) ||
                item.title.lowercase().contains(q) ||
                item.partyName.lowercase().contains(q) ||
                item.partyPhone.lowercase().contains(q) ||
                item.notes.lowercase().contains(q)
            matchFilter && matchSearch
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Executive KPI Summary Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                            Text(
                                text = "Quản lý Hợp đồng & Nhắc hạn",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "HĐ mua bán, HĐLĐ có thời hạn & vô thời hạn • Nhắc mặc định trước $defaultLeadDaysBefore ngày",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onOpenReminderSettings,
                            modifier = Modifier.testTag("contracts_reminder_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Cài đặt nhắc hạn hợp đồng",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ContractKpiChip(
                            label = "HĐ Mua bán",
                            value = "$salesCount",
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        ContractKpiChip(
                            label = "HĐLĐ Có hạn",
                            value = "$laborFixedCount",
                            containerColor = finColors.goldSurface,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        ContractKpiChip(
                            label = "HĐLĐ Vô hạn",
                            value = "$laborIndefiniteCount",
                            containerColor = finColors.debit.copy(alpha = 0.12f),
                            contentColor = finColors.debit,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (canWriteContracts) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    editingContract = null
                                    showFormDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_contract_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Thêm hợp đồng mới",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Thêm hợp đồng")
                            }
                            if (contractAlerts.hasAnyAlert) {
                                FilledTonalButton(
                                    onClick = onSendAllExpiringContractReminders,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("push_all_contract_alerts_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsActive,
                                        contentDescription = "Đẩy thông báo nhắc hạn hợp đồng",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Đẩy nhắc")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Urgent Contract Expiry Alert Banner
        if (contractAlerts.hasAnyAlert) {
            item {
                val isCritical = contractAlerts.hasAnyExpired
                Surface(
                    onClick = { filterMode = if (filterMode == 4) 0 else 4 },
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
                        .testTag("contracts_expiry_alert_banner")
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
                                contentDescription = "Cảnh báo hợp đồng sắp hết hạn",
                                tint = if (isCritical) MaterialTheme.colorScheme.error else finColors.warning,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isCritical) {
                                        "${contractAlerts.expiredCount + contractAlerts.expiringTodayCount} hợp đồng hết hạn / ${contractAlerts.totalAlertCount} cần xử lý"
                                    } else {
                                        "${contractAlerts.totalAlertCount} hợp đồng sắp hết hạn cần gia hạn"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCritical) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                                val detail = buildString {
                                    if (contractAlerts.expiringSalesPurchaseCount > 0) {
                                        append("HĐ Mua bán: ${contractAlerts.expiringSalesPurchaseCount}")
                                    }
                                    if (contractAlerts.expiringLaborCount > 0) {
                                        if (isNotEmpty()) append(" • ")
                                        append("HĐLĐ có thời hạn: ${contractAlerts.expiringLaborCount}")
                                    }
                                }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isCritical) {
                                        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (filterMode == 4) "Hiện tất cả" else "Lọc xem →",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isCritical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Search & Category / Term Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm số HĐ, đối tác, nhân viên, nội dung...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contracts_search_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filterLabels = listOf(
                        "Tất cả (${contracts.size})",
                        "HĐ Mua bán ($salesCount)",
                        "HĐLĐ Có thời hạn ($laborFixedCount)",
                        "HĐLĐ Vô thời hạn ($laborIndefiniteCount)",
                        "Sắp hết hạn (${contractAlerts.totalAlertCount})"
                    )
                    filterLabels.forEachIndexed { index, label ->
                        FilterChip(
                            selected = filterMode == index,
                            onClick = { filterMode = index },
                            label = { Text(label) },
                            modifier = Modifier.testTag("contracts_filter_$index")
                        )
                    }
                }
            }
        }

        if (filteredContracts.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (contracts.isEmpty()) {
                                "Chưa có hợp đồng mua bán hay hợp đồng lao động nào"
                            } else {
                                "Không có hợp đồng nào khớp bộ lọc hiện tại"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Lưu hợp đồng mua bán, HĐLĐ có thời hạn (tự động nhắc hẹn trước khi hết hạn) và HĐLĐ vô thời hạn tập trung trên cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (canWriteContracts && contracts.isEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    editingContract = null
                                    showFormDialog = true
                                }
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tạo hợp đồng đầu tiên")
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredContracts, key = { it.id.ifBlank { it.contractNo } }) { contract ->
                val alert = alertByContractId[contract.id.ifBlank { contract.contractNo }]
                ContractItemCard(
                    contract = contract,
                    alert = alert,
                    defaultLeadDaysBefore = defaultLeadDaysBefore,
                    canWrite = canWriteContracts,
                    canDelete = canDeleteContracts,
                    onEdit = {
                        editingContract = contract
                        showFormDialog = true
                    },
                    onDelete = { deletingContract = contract },
                    onSendReminder = {
                        if (alert != null) onSendContractReminder(alert)
                    }
                )
            }
        }
    }

    if (showFormDialog) {
        ContractEditorDialog(
            existing = editingContract,
            partners = partners,
            employees = employees,
            nextSequence = contracts.size + 1,
            defaultLeadDaysBefore = defaultLeadDaysBefore,
            onDismiss = {
                showFormDialog = false
                editingContract = null
            },
            onSave = { updated ->
                onSaveContract(updated)
                showFormDialog = false
                editingContract = null
            }
        )
    }

    if (deletingContract != null) {
        val target = deletingContract!!
        AlertDialog(
            onDismissRequest = { deletingContract = null },
            title = { Text("Xóa hợp đồng ${target.contractNo}?") },
            text = {
                Text("Hợp đồng \"${target.title}\" (${target.partyName}) sẽ bị xóa vĩnh viễn khỏi sổ dữ liệu cloud.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteContract(target)
                        deletingContract = null
                    },
                    modifier = Modifier.testTag("confirm_delete_contract_btn")
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingContract = null }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun ContractKpiChip(
    label: String,
    value: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = LedgerNumberStyle.fontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = contentColor
            )
        }
    }
}

@Composable
private fun ContractItemCard(
    contract: ContractRecord,
    alert: ContractExpiryAlert?,
    defaultLeadDaysBefore: Int,
    canWrite: Boolean,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSendReminder: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val category = contract.resolvedCategory()
    val direction = contract.resolvedSalesDirection()
    val status = contract.resolvedStatus()
    val isIndefinite = contract.isIndefiniteTerm()
    val isCritical = alert?.severity == ContractAlertSeverity.EXPIRED ||
        alert?.severity == ContractAlertSeverity.EXPIRING_TODAY

    val borderColor = when {
        isCritical -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        alert != null -> finColors.goldAccent.copy(alpha = 0.7f)
        else -> finColors.subtleBorder
    }

    val startDisplay = CalendarDate.parseIso(contract.startDate)?.toDisplayVi() ?: contract.startDate
    val endDisplay = if (isIndefinite) {
        "Không xác định thời hạn"
    } else {
        CalendarDate.parseIso(contract.endDate)?.toDisplayVi() ?: contract.endDate
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (alert != null) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contract_card_${contract.contractNo}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top badges row: Contract No + Category + Term
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = contract.contractNo,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = LedgerCodeStyle.fontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (category == ContractCategory.LABOR) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ) {
                        Text(
                            text = if (category == ContractCategory.LABOR) {
                                "HĐ Lao động"
                            } else {
                                if (direction == SalesContractDirection.PURCHASE) "HĐ Mua vào" else "HĐ Bán ra"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (category == ContractCategory.LABOR) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                // Expiry or Term badge
                val badgeBg = when {
                    status != ContractStatus.ACTIVE -> MaterialTheme.colorScheme.surfaceVariant
                    isIndefinite -> finColors.debit.copy(alpha = 0.14f)
                    isCritical -> MaterialTheme.colorScheme.errorContainer
                    alert != null -> finColors.goldSurface
                    else -> MaterialTheme.colorScheme.secondaryContainer
                }
                val badgeFg = when {
                    status != ContractStatus.ACTIVE -> MaterialTheme.colorScheme.onSurfaceVariant
                    isIndefinite -> finColors.debit
                    isCritical -> MaterialTheme.colorScheme.onErrorContainer
                    alert != null -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                }
                val badgeText = when {
                    status != ContractStatus.ACTIVE -> status.labelVi
                    isIndefinite -> "Vô thời hạn"
                    alert != null -> alert.urgencyLabelVi()
                    else -> "Có thời hạn"
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isIndefinite && status == ContractStatus.ACTIVE) {
                            Icon(
                                imageVector = Icons.Filled.AllInclusive,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg
                        )
                    }
                }
            }

            // Title
            Text(
                text = contract.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Counterparty / Employee & Value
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
                    Icon(
                        imageVector = if (category == ContractCategory.LABOR) {
                            Icons.Filled.Badge
                        } else {
                            Icons.Filled.Description
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = buildString {
                            append(contract.partyName)
                            if (contract.partyPhone.isNotBlank()) append(" • ${contract.partyPhone}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (contract.contractValue > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (category == ContractCategory.LABOR) {
                            "${Formatters.formatAccountingVnd(contract.contractValue, showCurrency = true)}/tháng"
                        } else {
                            Formatters.formatAccountingVnd(contract.contractValue, showCurrency = true)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = LedgerNumberStyle.fontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Effective date & reminder window
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.EventAvailable,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "$startDisplay → $endDisplay",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isIndefinite && status == ContractStatus.ACTIVE) {
                    val effectiveLead = contract.reminderDaysBefore.toInt().takeIf { it > 0 } ?: defaultLeadDaysBefore
                    Text(
                        text = "Nhắc trước ${effectiveLead}N",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (contract.notes.isNotBlank()) {
                Text(
                    text = contract.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (alert != null || canWrite || canDelete) {
                HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.65f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (alert != null) {
                        OutlinedButton(
                            onClick = onSendReminder,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("push_contract_alert_${contract.contractNo}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Đẩy nhắc", style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    if (canWrite) {
                        TextButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("edit_contract_${contract.contractNo}")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sửa")
                        }
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_contract_${contract.contractNo}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Xóa hợp đồng",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContractEditorDialog(
    existing: ContractRecord?,
    partners: List<BusinessPartner>,
    employees: List<EmployeeRecord>,
    nextSequence: Int,
    defaultLeadDaysBefore: Int,
    onDismiss: () -> Unit,
    onSave: (ContractRecord) -> Unit
) {
    val today = remember { CalendarDate.today() }
    val todayIso = remember(today) { today.toIsoString() }
    val defaultEndIso = remember(todayIso) {
        ContractExpiryEngine.addMonthsIso(todayIso, 12) ?: todayIso
    }

    var category by remember(existing) {
        mutableStateOf(existing?.resolvedCategory() ?: ContractCategory.SALES_PURCHASE)
    }
    var salesDirection by remember(existing) {
        mutableStateOf(
            existing?.resolvedSalesDirection()?.takeIf { it != SalesContractDirection.NONE }
                ?: SalesContractDirection.SALES
        )
    }
    var termType by remember(existing) {
        mutableStateOf(existing?.resolvedTermType() ?: ContractTermType.FIXED_TERM)
    }
    var contractNo by remember(existing) {
        mutableStateOf(
            existing?.contractNo ?: "HDMB-${today.year}-%03d".format(nextSequence)
        )
    }
    var userEditedNo by remember(existing) { mutableStateOf(existing != null) }
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var partyId by remember(existing) { mutableStateOf(existing?.partyId ?: "") }
    var partyName by remember(existing) { mutableStateOf(existing?.partyName ?: "") }
    var partyPhone by remember(existing) { mutableStateOf(existing?.partyPhone ?: "") }
    var startDate by remember(existing) { mutableStateOf(existing?.startDate?.ifBlank { todayIso } ?: todayIso) }
    var endDate by remember(existing) {
        mutableStateOf(
            existing?.endDate?.ifBlank { defaultEndIso } ?: defaultEndIso
        )
    }
    var contractValueText by remember(existing) {
        mutableStateOf(
            existing?.contractValue?.takeIf { it > 0L }?.toString() ?: ""
        )
    }
    var reminderDays by remember(existing) {
        mutableIntStateOf(existing?.reminderDaysBefore?.toInt() ?: defaultLeadDaysBefore)
    }
    var status by remember(existing) {
        mutableStateOf(existing?.resolvedStatus() ?: ContractStatus.ACTIVE)
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val matchingPartners = remember(partners, salesDirection) {
        partners.filter { partner ->
            val pType = partner.resolvedType()
            when (salesDirection) {
                SalesContractDirection.SALES -> pType == PartnerType.CUSTOMER || pType == PartnerType.BOTH
                SalesContractDirection.PURCHASE -> pType == PartnerType.SUPPLIER || pType == PartnerType.BOTH
                SalesContractDirection.NONE -> true
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "Thêm hợp đồng mới" else "Cập nhật hợp đồng",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Category selector: Sales/Purchase vs Labor
                Text(
                    text = "Loại hợp đồng",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContractCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                category = cat
                                if (!userEditedNo) {
                                    val prefix = if (cat == ContractCategory.LABOR) "HDLD" else "HDMB"
                                    contractNo = "$prefix-${today.year}-%03d".format(nextSequence)
                                }
                            },
                            label = { Text(cat.shortLabelVi) },
                            modifier = Modifier.testTag("contract_cat_${cat.name}")
                        )
                    }
                }

                // 2. Sales Direction (only for SALES_PURCHASE)
                if (category == ContractCategory.SALES_PURCHASE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(SalesContractDirection.SALES, SalesContractDirection.PURCHASE).forEach { dir ->
                            FilterChip(
                                selected = salesDirection == dir,
                                onClick = { salesDirection = dir },
                                label = { Text(dir.labelVi) },
                                modifier = Modifier.testTag("contract_dir_${dir.name}")
                            )
                        }
                    }
                }

                // 3. Term Type: Fixed-Term vs Indefinite-Term
                Text(
                    text = "Thời hạn hợp đồng",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContractTermType.entries.forEach { term ->
                        FilterChip(
                            selected = termType == term,
                            onClick = { termType = term },
                            label = { Text(term.shortLabelVi) },
                            modifier = Modifier.testTag("contract_term_${term.name}")
                        )
                    }
                }

                OutlinedTextField(
                    value = contractNo,
                    onValueChange = {
                        contractNo = it
                        userEditedNo = true
                    },
                    label = { Text("Số hợp đồng *") },
                    placeholder = {
                        Text(if (category == ContractCategory.LABOR) "VD: HDLD-2026-001" else "VD: HDMB-2026/001")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_no_input")
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tên / Nội dung hợp đồng *") },
                    placeholder = {
                        Text(
                            if (category == ContractCategory.LABOR) {
                                "VD: HĐLĐ xác định thời hạn 12 tháng - Kỹ sư cơ khí"
                            } else {
                                "VD: Hợp đồng cung cấp kết cấu thép đợt 1"
                            }
                        )
                    },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_title_input")
                )

                // Quick picker for Employee or Partner
                if (category == ContractCategory.LABOR && employees.isNotEmpty()) {
                    Text(
                        text = "Chọn nhanh từ danh sách nhân viên:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        employees.take(15).forEach { emp ->
                            FilterChip(
                                selected = partyId == emp.id && partyId.isNotBlank(),
                                onClick = {
                                    partyId = emp.id
                                    partyName = emp.fullName
                                    if (contractValueText.isBlank() && emp.baseSalary > 0L) {
                                        contractValueText = emp.baseSalary.toString()
                                    }
                                    if (title.isBlank()) {
                                        val termLabel = if (termType == ContractTermType.INDEFINITE) {
                                            "không xác định thời hạn"
                                        } else {
                                            "xác định thời hạn"
                                        }
                                        title = "HĐLĐ $termLabel - ${emp.position.ifBlank { emp.fullName }}"
                                    }
                                },
                                label = { Text("${emp.employeeCode} • ${emp.fullName}") }
                            )
                        }
                    }
                } else if (category == ContractCategory.SALES_PURCHASE && matchingPartners.isNotEmpty()) {
                    Text(
                        text = "Chọn nhanh từ danh mục đối tác:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        matchingPartners.take(15).forEach { partner ->
                            FilterChip(
                                selected = partyId == partner.id && partyId.isNotBlank(),
                                onClick = {
                                    partyId = partner.id
                                    partyName = partner.name
                                    partyPhone = partner.phone
                                },
                                label = { Text("${partner.partnerCode} • ${partner.name}") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = partyName,
                    onValueChange = { partyName = it },
                    label = {
                        Text(
                            if (category == ContractCategory.LABOR) "Họ tên người lao động *"
                            else "Tên khách hàng / nhà cung cấp *"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_party_name_input")
                )

                OutlinedTextField(
                    value = partyPhone,
                    onValueChange = { partyPhone = it },
                    label = { Text("Điện thoại liên hệ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = startDate,
                    onValueChange = { startDate = it },
                    label = { Text("Ngày bắt đầu hiệu lực (YYYY-MM-DD) *") },
                    placeholder = { Text("2026-01-15") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contract_start_date_input")
                )

                if (termType == ContractTermType.FIXED_TERM) {
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text("Ngày hết hạn hợp đồng (YYYY-MM-DD) *") },
                        placeholder = { Text("2027-01-15") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contract_end_date_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(6 to "+6 tháng", 12 to "+12 tháng", 24 to "+24 tháng", 36 to "+36 tháng").forEach { (months, label) ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    ContractExpiryEngine.addMonthsIso(startDate, months)?.let { computed ->
                                        endDate = computed
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text(
                        text = "Nhắc hẹn trước ngày hết hạn",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val leadOptions = listOf(
                            0 to "Mặc định (${defaultLeadDaysBefore}N)",
                            7 to "7 ngày",
                            15 to "15 ngày (BLLĐ)",
                            30 to "30 ngày",
                            60 to "60 ngày"
                        )
                        leadOptions.forEach { (days, label) ->
                            FilterChip(
                                selected = reminderDays == days,
                                onClick = { reminderDays = days },
                                label = { Text(label) }
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Hợp đồng vô thời hạn không có ngày hết hạn và sẽ không phát sinh cảnh báo sắp hết hạn.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = contractValueText,
                    onValueChange = { input -> contractValueText = input.filter { it.isDigit() } },
                    label = {
                        Text(
                            if (category == ContractCategory.LABOR) "Mức lương hợp đồng / tháng (VND)"
                            else "Tổng giá trị hợp đồng (VND)"
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Trạng thái hợp đồng",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ContractStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.labelVi) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Điều khoản / Ghi chú nhắc việc") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanNo = contractNo.trim().uppercase()
                    val cleanTitle = title.trim()
                    val cleanParty = partyName.trim()
                    val cleanStart = startDate.trim()
                    val cleanEnd = if (termType == ContractTermType.INDEFINITE) "" else endDate.trim()

                    when {
                        !cleanNo.matches(Regex("^[a-zA-Z0-9_\\-\\./]{1,40}$")) -> {
                            errorText = "Số hợp đồng chỉ gồm chữ, số, dấu '-', '_', '.', '/' (VD: HDMB-2026/001)."
                        }
                        cleanTitle.isEmpty() -> {
                            errorText = "Vui lòng nhập tên / nội dung hợp đồng."
                        }
                        cleanParty.isEmpty() -> {
                            errorText = "Vui lòng nhập tên đối tác hoặc người lao động."
                        }
                        CalendarDate.parseIso(cleanStart) == null -> {
                            errorText = "Ngày bắt đầu không hợp lệ. Vui lòng nhập theo dạng YYYY-MM-DD."
                        }
                        termType == ContractTermType.FIXED_TERM && CalendarDate.parseIso(cleanEnd) == null -> {
                            errorText = "Hợp đồng có thời hạn cần ngày hết hạn hợp lệ (YYYY-MM-DD)."
                        }
                        termType == ContractTermType.FIXED_TERM && cleanEnd < cleanStart -> {
                            errorText = "Ngày hết hạn không được trước ngày bắt đầu hiệu lực."
                        }
                        else -> {
                            errorText = null
                            val resolvedDir = if (category == ContractCategory.LABOR) {
                                SalesContractDirection.NONE
                            } else {
                                salesDirection
                            }
                            onSave(
                                ContractRecord(
                                    id = existing?.id ?: "",
                                    userId = existing?.userId ?: "",
                                    contractNo = cleanNo,
                                    title = cleanTitle.take(180),
                                    contractCategory = category.name,
                                    salesDirection = resolvedDir.name,
                                    termType = termType.name,
                                    partyId = partyId.trim().take(128),
                                    partyName = cleanParty.take(140),
                                    partyPhone = partyPhone.trim().take(30),
                                    startDate = cleanStart,
                                    endDate = cleanEnd,
                                    contractValue = contractValueText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                                    reminderDaysBefore = if (termType == ContractTermType.INDEFINITE) {
                                        0L
                                    } else {
                                        reminderDays.toLong().coerceIn(0L, 365L)
                                    },
                                    status = status.name,
                                    notes = notes.trim().take(500)
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("save_contract_btn")
            ) {
                Text(if (existing == null) "Lưu hợp đồng" else "Cập nhật")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}
