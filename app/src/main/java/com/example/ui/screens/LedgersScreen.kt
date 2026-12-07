package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountNature
import com.example.data.model.BusinessPartner
import com.example.data.model.ContractRecord
import com.example.data.model.GeneralLedgerReport
import com.example.data.model.LedgerAccount
import com.example.data.model.PartnerType
import com.example.data.model.ProductItem
import com.example.data.model.WarehouseIssueSlip
import com.example.data.model.WarehouseOrder
import com.example.data.network.TaxBusinessInfo
import com.example.data.network.VietnamTaxCodeLookupService
import com.example.domain.ContractAlertOverview
import com.example.domain.ContractExpiryAlert
import com.example.domain.ContractExpiryEngine
import com.example.domain.DebtAlertOverview
import com.example.domain.DebtOverdueAlert
import com.example.domain.PartnerDebtFilter
import com.example.domain.PartnerDirectoryFilter
import com.example.domain.PartnerSortOption
import com.example.domain.WarehouseBacklogReport
import com.example.ui.components.ContractsCatalogTab
import com.example.ui.components.Formatters
import com.example.ui.components.PartnerDebtTab
import com.example.ui.components.ProductsCatalogTab
import com.example.ui.components.WarehouseCatalogTab
import com.example.ui.theme.LedgerCodeStyle
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LedgersScreen(
    data: AccountingDashboardModel,
    initialTab: Int = 0,
    debtAlerts: DebtAlertOverview = data.debtAlerts,
    contractAlerts: ContractAlertOverview = data.contractAlerts,
    contractLeadDaysBefore: Int = ContractExpiryEngine.DEFAULT_CONTRACT_LEAD_DAYS,
    initialDebtOverdueOnly: Boolean = false,
    debtOverdueFilterSignal: Int = 0,
    initialContractsExpiringOnly: Boolean = false,
    contractsFilterSignal: Int = 0,
    warehouseTabSignal: Int = 0,
    computeGeneralLedger: (String) -> GeneralLedgerReport,
    onUpdateOpeningBalance: (String, Long, Long) -> Unit,
    onAddCustomAccount: (String, String, String, AccountNature, Long, Long) -> Unit,
    onSavePartner: (BusinessPartner) -> Unit,
    onDeletePartner: (BusinessPartner) -> Unit,
    onRecordDebtSettlement: (
        partnerName: String,
        isReceivable131: Boolean,
        amount: Long,
        payByBank: Boolean,
        voucherDate: String,
        note: String,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onSendDebtReminder: (DebtOverdueAlert) -> Unit = {},
    onSendAllOverdueDebtReminders: () -> Unit = {},
    onOpenDebtReminderSettings: () -> Unit = {},
    onExportPartnerDebt: () -> Unit = {},
    onSaveProduct: (ProductItem) -> Unit = {},
    onDeleteProduct: (ProductItem) -> Unit = {},
    onExportProducts: () -> Unit = {},
    onSaveContract: (ContractRecord) -> Unit = {},
    onDeleteContract: (ContractRecord) -> Unit = {},
    onSendContractReminder: (ContractExpiryAlert) -> Unit = {},
    onSendAllExpiringContractReminders: () -> Unit = {},
    onSaveWarehouseOrder: (WarehouseOrder) -> Unit = {},
    onDeleteWarehouseOrder: (WarehouseOrder) -> Unit = {},
    onSaveWarehouseIssue: (WarehouseIssueSlip, Boolean) -> Unit = { _, _ -> },
    onDeleteWarehouseIssue: (WarehouseIssueSlip) -> Unit = {},
    onPrintWarehouseIssue: (WarehouseIssueSlip) -> Unit = {},
    onShareWarehouseIssuePdf: (WarehouseIssueSlip) -> Unit = {},
    onPrintWarehouseBacklogReport: (WarehouseBacklogReport, String) -> Unit = { _, _ -> },
    onShareWarehouseBacklogReportPdf: (WarehouseBacklogReport, String) -> Unit = { _, _ -> }
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 7)) }
    LaunchedEffect(initialTab, debtOverdueFilterSignal, contractsFilterSignal, warehouseTabSignal) {
        selectedTab = initialTab.coerceIn(0, 7)
    }
    val tabs = listOf(
        "Công nợ 131/331",
        "Sản phẩm",
        if (contractAlerts.hasAnyAlert) "Hợp đồng (${contractAlerts.totalAlertCount})" else "Hợp đồng",
        if (data.warehouseReport.openOrderCount > 0) "Kho hàng (${data.warehouseReport.openOrderCount})" else "Kho hàng",
        "Đối tượng KH/NCC",
        "Hệ thống TK TT99",
        "Bảng CĐPS",
        "Sổ Cái"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)) {
            Text(
                text = "Công nợ, Kho hàng & Sổ TT99",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Kỳ: ${data.selectedPeriod.displayLabel(data.profile.fiscalYear)} • ${data.warehouseOrders.size} đơn kho • ${data.contracts.size} hợp đồng • ${data.products.size} SP",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("ledger_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> PartnerDebtTab(
                data = data,
                debtAlerts = debtAlerts,
                initialOverdueOnly = initialDebtOverdueOnly,
                overdueFilterSignal = debtOverdueFilterSignal,
                canWriteVouchers = data.currentPermissions.canWriteVouchers,
                canExportReports = data.currentPermissions.canExportReports,
                onRecordSettlement = onRecordDebtSettlement,
                onSendDebtReminder = onSendDebtReminder,
                onSendAllOverdueReminders = onSendAllOverdueDebtReminders,
                onOpenReminderSettings = onOpenDebtReminderSettings,
                onExportPartnerDebt = onExportPartnerDebt
            )
            1 -> ProductsCatalogTab(
                products = data.products,
                partners = data.partners,
                canWriteProducts = data.currentPermissions.canWritePartners,
                canDeleteProducts = data.currentPermissions.canDeletePartners,
                canExportReports = data.currentPermissions.canExportReports,
                onSaveProduct = onSaveProduct,
                onDeleteProduct = onDeleteProduct,
                onExportProducts = onExportProducts
            )
            2 -> ContractsCatalogTab(
                contracts = data.contracts,
                partners = data.partners,
                employees = data.employees,
                contractAlerts = contractAlerts,
                defaultLeadDaysBefore = contractLeadDaysBefore,
                initialExpiringOnly = initialContractsExpiringOnly,
                expiringFilterSignal = contractsFilterSignal,
                canWriteContracts = data.currentPermissions.canWritePartners,
                canDeleteContracts = data.currentPermissions.canDeletePartners,
                onSaveContract = onSaveContract,
                onDeleteContract = onDeleteContract,
                onSendContractReminder = onSendContractReminder,
                onSendAllExpiringContractReminders = onSendAllExpiringContractReminders,
                onOpenReminderSettings = onOpenDebtReminderSettings
            )
            3 -> WarehouseCatalogTab(
                profile = data.profile,
                partners = data.partners,
                products = data.products,
                orders = data.warehouseOrders,
                issues = data.warehouseIssues,
                report = data.warehouseReport,
                canWriteWarehouse = data.currentPermissions.canWriteVouchers,
                canDeleteWarehouse = data.currentPermissions.canDeleteVouchers,
                onSaveOrder = onSaveWarehouseOrder,
                onDeleteOrder = onDeleteWarehouseOrder,
                onSaveIssue = onSaveWarehouseIssue,
                onDeleteIssue = onDeleteWarehouseIssue,
                onPrintIssueSlip = onPrintWarehouseIssue,
                onShareIssueSlipPdf = onShareWarehouseIssuePdf,
                onPrintBacklogReport = onPrintWarehouseBacklogReport,
                onShareBacklogReportPdf = onShareWarehouseBacklogReportPdf
            )
            4 -> PartnersDirectoryTab(
                data = data,
                onSavePartner = onSavePartner,
                onDeletePartner = onDeletePartner
            )
            5 -> ChartOfAccountsTab(
                accounts = data.accounts,
                canManageAccounts = data.currentPermissions.canManageAccounts,
                onUpdateOpeningBalance = onUpdateOpeningBalance,
                onAddCustomAccount = onAddCustomAccount
            )
            6 -> TrialBalanceTab(data = data)
            else -> GeneralLedgerTab(
                accounts = data.accounts,
                computeGeneralLedger = computeGeneralLedger
            )
        }
    }
}

@Composable
private fun ChartOfAccountsTab(
    accounts: List<LedgerAccount>,
    canManageAccounts: Boolean,
    onUpdateOpeningBalance: (String, Long, Long) -> Unit,
    onAddCustomAccount: (String, String, String, AccountNature, Long, Long) -> Unit
) {
    val finColors = LocalFinancialColors.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf<Int?>(null) }
    var editingAccount by remember { mutableStateOf<LedgerAccount?>(null) }
    var showAddAccountDialog by remember { mutableStateOf(false) }

    val filtered = remember(accounts, searchQuery, selectedClass) {
        val q = searchQuery.trim().lowercase()
        accounts.filter { acc ->
            val matchCls = selectedClass == null || acc.accountClass.toInt() == selectedClass
            val matchQ = q.isEmpty() || acc.code.lowercase().contains(q) ||
                acc.name.lowercase().contains(q) || acc.tt99Note.lowercase().contains(q)
            matchCls && matchQ
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm mã TK (112, 215, 82112)...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                if (canManageAccounts) {
                    Button(
                        onClick = { showAddAccountDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier.testTag("add_custom_account_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Mở tiểu khoản TT99", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Mở TK")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedClass == null,
                    onClick = { selectedClass = null },
                    label = { Text("Tất cả") }
                )
                (1..9).forEach { cls ->
                    FilterChip(
                        selected = selectedClass == cls,
                        onClick = { selectedClass = if (selectedClass == cls) null else cls },
                        label = { Text("Loại $cls") }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.code }) { acc ->
                val isChild = acc.parentCode.isNotBlank()
                Surface(
                    onClick = { if (canManageAccounts) editingAccount = acc },
                    enabled = canManageAccounts,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, finColors.subtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (isChild) 24.dp else 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = acc.code,
                                    style = LedgerCodeStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = acc.resolvedNature().labelVi,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (acc.tt99Note.isNotBlank()) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = finColors.goldSurface,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (acc.customAccount) "Tự mở TT99" else "Cập nhật TT99",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = acc.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isChild) FontWeight.Normal else FontWeight.SemiBold
                            )
                            if (acc.tt99Note.isNotBlank()) {
                                Text(
                                    text = acc.tt99Note,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finColors.goldAccent
                                )
                            }
                        }
                        if (acc.openingDebit > 0L || acc.openingCredit > 0L) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (acc.openingDebit > 0L) "ĐK Nợ" else "ĐK Có",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = Formatters.formatCompactVnd(
                                        if (acc.openingDebit > 0L) acc.openingDebit else acc.openingCredit
                                    ),
                                    style = LedgerNumberStyle,
                                    color = if (acc.openingDebit > 0L) finColors.debit else finColors.credit
                                )
                            }
                        } else if (canManageAccounts) {
                            Text(
                                text = "Nhập SDĐK",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (editingAccount != null) {
        val acc = editingAccount!!
        var debitText by remember(acc.code) { mutableStateOf(if (acc.openingDebit > 0L) acc.openingDebit.toString() else "") }
        var creditText by remember(acc.code) { mutableStateOf(if (acc.openingCredit > 0L) acc.openingCredit.toString() else "") }
        AlertDialog(
            onDismissRequest = { editingAccount = null },
            title = { Text("Số dư đầu kỳ TK ${acc.code}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(acc.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = debitText,
                        onValueChange = { debitText = it.filter(Char::isDigit) },
                        label = { Text("Dư Nợ đầu kỳ (VNĐ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = creditText,
                        onValueChange = { creditText = it.filter(Char::isDigit) },
                        label = { Text("Dư Có đầu kỳ (VNĐ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateOpeningBalance(
                            acc.code,
                            Formatters.parseVndInput(debitText),
                            Formatters.parseVndInput(creditText)
                        )
                        editingAccount = null
                    }
                ) { Text("Lưu số dư") }
            },
            dismissButton = { TextButton(onClick = { editingAccount = null }) { Text("Hủy") } }
        )
    }

    if (showAddAccountDialog) {
        var code by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var parentCode by remember { mutableStateOf("") }
        var nature by remember { mutableStateOf(AccountNature.DEBIT) }
        var openDebit by remember { mutableStateOf("") }
        var openCredit by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddAccountDialog = false },
            title = { Text("Mở thêm tài khoản (Quyền tự chủ TT99)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it.filter(Char::isLetterOrDigit).take(12) },
                            label = { Text("Mã TK * (VD 11211)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = parentCode,
                            onValueChange = { parentCode = it.filter(Char::isLetterOrDigit).take(12) },
                            label = { Text("TK cha (VD 1121)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Tên tài khoản *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccountNature.entries.forEach { n ->
                            FilterChip(
                                selected = nature == n,
                                onClick = { nature = n },
                                label = { Text(n.labelVi, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = openDebit,
                            onValueChange = { openDebit = it.filter(Char::isDigit) },
                            label = { Text("ĐK Nợ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = openCredit,
                            onValueChange = { openCredit = it.filter(Char::isDigit) },
                            label = { Text("ĐK Có") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (code.length >= 3 && name.isNotBlank()) {
                            onAddCustomAccount(
                                code,
                                name,
                                parentCode,
                                nature,
                                Formatters.parseVndInput(openDebit),
                                Formatters.parseVndInput(openCredit)
                            )
                            showAddAccountDialog = false
                        }
                    }
                ) { Text("Thêm TK") }
            },
            dismissButton = { TextButton(onClick = { showAddAccountDialog = false }) { Text("Hủy") } }
        )
    }
}

@Composable
private fun PartnersDirectoryTab(
    data: AccountingDashboardModel,
    onSavePartner: (BusinessPartner) -> Unit,
    onDeletePartner: (BusinessPartner) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val perms = data.currentPermissions
    var searchQuery by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf<PartnerType?>(null) }
    var debtFilter by remember { mutableStateOf(PartnerDebtFilter.ALL) }
    var onlyWithTaxCode by remember { mutableStateOf(false) }
    var sortOption by remember { mutableStateOf(PartnerSortOption.NAME_ASC) }
    var editingPartner by remember { mutableStateOf<BusinessPartner?>(null) }
    var showPartnerForm by remember { mutableStateOf(false) }

    val typeCounts = remember(data.partnerDebts) {
        data.partnerDebts.groupingBy { it.partner.resolvedType() }.eachCount()
    }

    val filtered = remember(
        data.partnerDebts,
        searchQuery,
        filterType,
        debtFilter,
        onlyWithTaxCode,
        sortOption
    ) {
        PartnerDirectoryFilter.filterAndSort(
            items = data.partnerDebts,
            query = searchQuery,
            partnerType = filterType,
            debtFilter = debtFilter,
            onlyWithTaxCode = onlyWithTaxCode,
            sortOption = sortOption
        )
    }

    val hasActiveFilters = searchQuery.isNotBlank() ||
        filterType != null ||
        debtFilter != PartnerDebtFilter.ALL ||
        onlyWithTaxCode

    val filteredReceivableTotal = remember(filtered) {
        filtered.sumOf { it.receivableBalance131.coerceAtLeast(0L) }
    }
    val filteredPayableTotal = remember(filtered) {
        filtered.sumOf { it.payableBalance331.coerceAtLeast(0L) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Search bar + Add button
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Tìm tên, mã, MST, SĐT, địa chỉ...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Tìm kiếm đối tượng KH/NCC"
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("partner_search_clear_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Xóa từ khóa tìm kiếm",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("partner_search_input")
                )
                if (perms.canWritePartners) {
                    Button(
                        onClick = {
                            editingPartner = null
                            showPartnerForm = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier.testTag("add_partner_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Thêm KH/NCC", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Thêm")
                    }
                }
            }

            // Partner type filter chips with live counts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = filterType == null,
                    onClick = { filterType = null },
                    label = { Text("Tất cả (${data.partnerDebts.size})") },
                    modifier = Modifier.testTag("partner_type_chip_all")
                )
                PartnerType.entries.forEach { pt ->
                    val count = typeCounts[pt] ?: 0
                    FilterChip(
                        selected = filterType == pt,
                        onClick = { filterType = if (filterType == pt) null else pt },
                        label = { Text("${pt.labelVi} ($count)") },
                        modifier = Modifier.testTag("partner_type_chip_${pt.name.lowercase()}")
                    )
                }
            }

            // Debt status, MST presence & sorting chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = debtFilter == PartnerDebtFilter.HAS_DEBT,
                    onClick = {
                        debtFilter = if (debtFilter == PartnerDebtFilter.HAS_DEBT) {
                            PartnerDebtFilter.ALL
                        } else {
                            PartnerDebtFilter.HAS_DEBT
                        }
                    },
                    label = { Text(PartnerDebtFilter.HAS_DEBT.labelVi, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("partner_debt_chip_has_debt")
                )
                FilterChip(
                    selected = debtFilter == PartnerDebtFilter.RECEIVABLE_131,
                    onClick = {
                        debtFilter = if (debtFilter == PartnerDebtFilter.RECEIVABLE_131) {
                            PartnerDebtFilter.ALL
                        } else {
                            PartnerDebtFilter.RECEIVABLE_131
                        }
                    },
                    label = { Text(PartnerDebtFilter.RECEIVABLE_131.labelVi, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("partner_debt_chip_receivable")
                )
                FilterChip(
                    selected = debtFilter == PartnerDebtFilter.PAYABLE_331,
                    onClick = {
                        debtFilter = if (debtFilter == PartnerDebtFilter.PAYABLE_331) {
                            PartnerDebtFilter.ALL
                        } else {
                            PartnerDebtFilter.PAYABLE_331
                        }
                    },
                    label = { Text(PartnerDebtFilter.PAYABLE_331.labelVi, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("partner_debt_chip_payable")
                )
                FilterChip(
                    selected = onlyWithTaxCode,
                    onClick = { onlyWithTaxCode = !onlyWithTaxCode },
                    label = { Text("Có MST", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("partner_filter_has_mst")
                )
                FilterChip(
                    selected = sortOption != PartnerSortOption.NAME_ASC,
                    onClick = {
                        val entries = PartnerSortOption.entries
                        sortOption = entries[(entries.indexOf(sortOption) + 1) % entries.size]
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.SwapVert,
                            contentDescription = "Đổi thứ tự sắp xếp",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(sortOption.labelVi, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("partner_sort_chip")
                )
            }

            // Live results counter + filtered summary + quick clear
            if (data.partnerDebts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasActiveFilters) {
                                "Tìm thấy ${filtered.size} / ${data.partnerDebts.size} đối tượng"
                            } else {
                                "Tổng ${data.partnerDebts.size} đối tượng • Sắp xếp: ${sortOption.labelVi}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("partner_results_count")
                        )
                        if (hasActiveFilters && filtered.isNotEmpty()) {
                            Text(
                                text = "131: ${Formatters.formatCompactVnd(filteredReceivableTotal)} • 331: ${Formatters.formatCompactVnd(filteredPayableTotal)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (hasActiveFilters) {
                        TextButton(
                            onClick = {
                                searchQuery = ""
                                filterType = null
                                debtFilter = PartnerDebtFilter.ALL
                                onlyWithTaxCode = false
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("partner_clear_filters_btn")
                        ) {
                            Text("Xóa bộ lọc", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (data.partnerDebts.isEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Chưa có Khách hàng / Nhà cung cấp", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Thêm danh mục Khách hàng (TK 131) và Nhà cung cấp (TK 331) để chọn nhanh khi định khoản tự động & theo dõi công nợ chi tiết.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.SearchOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        modifier = Modifier.size(52.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Không tìm thấy đối tượng phù hợp", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Thử đổi từ khóa (tên, mã, MST, SĐT, địa chỉ) hoặc bỏ bớt bộ lọc đang chọn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (hasActiveFilters) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                searchQuery = ""
                                filterType = null
                                debtFilter = PartnerDebtFilter.ALL
                                onlyWithTaxCode = false
                            },
                            modifier = Modifier.testTag("partner_empty_reset_filters_btn")
                        ) {
                            Text("Xóa bộ lọc tìm kiếm")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.partner.id.ifBlank { it.partner.partnerCode } }) { item ->
                    val p = item.partner
                    Surface(
                        onClick = {
                            if (perms.canWritePartners) {
                                editingPartner = p
                                showPartnerForm = true
                            }
                        },
                        enabled = perms.canWritePartners,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, finColors.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.partnerCode, style = LedgerCodeStyle, color = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${p.resolvedType().labelVi} • TK ${p.defaultAccount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (perms.canDeletePartners) {
                                    IconButton(onClick = { onDeletePartner(p) }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Xóa đối tượng",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Text(p.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = listOfNotNull(
                                    p.taxCode.takeIf { it.isNotBlank() }?.let { "MST: $it" },
                                    p.phone.takeIf { it.isNotBlank() }?.let { "ĐT: $it" },
                                    if (p.resolvedType() != PartnerType.EMPLOYEE) "Hạn TT: ${p.paymentTermDays} ngày" else null
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (p.address.isNotBlank()) {
                                Text(
                                    text = "Đ/c: ${p.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.6f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Phải thu 131: ${Formatters.formatCompactVnd(item.receivableBalance131)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finColors.debit
                                )
                                Text(
                                    text = "Phải trả 331: ${Formatters.formatCompactVnd(item.payableBalance331)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finColors.credit
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPartnerForm) {
        PartnerFormDialog(
            existing = editingPartner,
            nextSeq = data.partners.size + 1,
            onDismiss = { showPartnerForm = false },
            onSave = { partner ->
                onSavePartner(partner)
                showPartnerForm = false
            }
        )
    }
}

@Composable
private fun PartnerFormDialog(
    existing: BusinessPartner?,
    nextSeq: Int,
    onDismiss: () -> Unit,
    onSave: (BusinessPartner) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var partnerType by remember { mutableStateOf(existing?.resolvedType() ?: PartnerType.CUSTOMER) }
    var code by remember {
        mutableStateOf(
            existing?.partnerCode ?: "${if (partnerType == PartnerType.SUPPLIER) "NCC" else "KH"}%03d".format(nextSeq)
        )
    }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var taxCode by remember { mutableStateOf(existing?.taxCode ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }

    fun openGdtPortalWithCopiedMst() {
        val normalized = VietnamTaxCodeLookupService.normalizeTaxCode(taxCode) ?: taxCode.trim()
        if (normalized.isNotBlank()) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("MST", normalized))
            Toast.makeText(
                context,
                "Đã sao chép MST $normalized — dán vào cổng Tổng cục Thuế để đối chiếu.",
                Toast.LENGTH_SHORT
            ).show()
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(VietnamTaxCodeLookupService.GDT_PORTAL_URL))
            context.startActivity(intent)
        }
    }
    var openingReceivableText by remember {
        mutableStateOf(
            if (existing != null && existing.openingReceivable > 0L) existing.openingReceivable.toString() else ""
        )
    }
    var openingPayableText by remember {
        mutableStateOf(
            if (existing != null && existing.openingPayable > 0L) existing.openingPayable.toString() else ""
        )
    }
    var paymentTermDaysText by remember {
        mutableStateOf((existing?.paymentTermDays ?: 30L).toString())
    }

    var isLookingUpMst by remember { mutableStateOf(false) }
    var lookedUpInfo by remember { mutableStateOf<TaxBusinessInfo?>(null) }
    var lookupError by remember { mutableStateOf<String?>(null) }
    var lastAutoLookedUpMst by remember {
        mutableStateOf(existing?.taxCode?.let { VietnamTaxCodeLookupService.normalizeTaxCode(it) })
    }

    suspend fun performTaxLookup(rawMst: String) {
        val normalized = VietnamTaxCodeLookupService.normalizeTaxCode(rawMst)
        if (normalized == null) {
            lookupError = "Mã số thuế cần đúng 10 số (hoặc 13 số dạng XXXXXXXXXX-XXX)."
            lookedUpInfo = null
            return
        }
        isLookingUpMst = true
        lookupError = null
        val result = VietnamTaxCodeLookupService.lookupByTaxCode(normalized)
        isLookingUpMst = false
        result.onSuccess { info ->
            lastAutoLookedUpMst = normalized
            taxCode = info.taxCode
            if (info.name.isNotBlank()) {
                name = info.name
            }
            if (info.address.isNotBlank()) {
                address = info.address
            }
            lookedUpInfo = info
            lookupError = null
        }.onFailure { err ->
            lastAutoLookedUpMst = normalized
            lookedUpInfo = null
            lookupError = err.localizedMessage ?: "Không tra cứu được thông tin từ mã số thuế này."
        }
    }

    // Automatically look up enterprise name & address when a valid 10/13-digit MST is entered
    LaunchedEffect(taxCode, partnerType) {
        if (partnerType == PartnerType.EMPLOYEE) return@LaunchedEffect
        val normalized = VietnamTaxCodeLookupService.normalizeTaxCode(taxCode)
        if (normalized != null && normalized != lastAutoLookedUpMst) {
            delay(650L)
            if (VietnamTaxCodeLookupService.normalizeTaxCode(taxCode) == normalized &&
                normalized != lastAutoLookedUpMst
            ) {
                performTaxLookup(normalized)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Thêm Khách hàng / Nhà cung cấp" else "Sửa Đối tượng ${existing.partnerCode}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PartnerType.entries.forEach { pt ->
                        FilterChip(
                            selected = partnerType == pt,
                            onClick = {
                                partnerType = pt
                                if (existing == null) {
                                    val prefix = when (pt) {
                                        PartnerType.CUSTOMER -> "KH"
                                        PartnerType.SUPPLIER -> "NCC"
                                        PartnerType.BOTH -> "DT"
                                        PartnerType.EMPLOYEE -> "NV"
                                    }
                                    code = "$prefix%03d".format(nextSeq)
                                }
                            },
                            label = { Text(pt.labelVi, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { c -> c.isLetterOrDigit() || c == '-' || c == '_' }.uppercase() },
                    label = { Text("Mã đối tượng * (VD: KH001, NCC001)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = taxCode,
                        onValueChange = { input ->
                            taxCode = input.filter { ch -> ch.isDigit() || ch == '-' }.take(14)
                            lookupError = null
                        },
                        label = { Text("Mã số thuế (tự tra cứu)") },
                        placeholder = { Text("VD: 0316956049") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("partner_tax_code_input")
                    )
                    if (partnerType != PartnerType.EMPLOYEE) {
                        FilledTonalButton(
                            onClick = {
                                if (!isLookingUpMst) {
                                    scope.launch { performTaxLookup(taxCode) }
                                }
                            },
                            enabled = !isLookingUpMst && taxCode.isNotBlank(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("partner_tax_lookup_btn")
                        ) {
                            if (isLookingUpMst) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Tra cứu tên và địa chỉ từ MST",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tra cứu", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Tax Code Lookup Feedback Banner (Prioritizing Tổng cục Thuế)
                if (isLookingUpMst) {
                    Text(
                        text = "Đang tự động tra cứu Tổng cục Thuế & dữ liệu doanh nghiệp công khai...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (lookedUpInfo != null) {
                    val info = lookedUpInfo!!
                    val isInactive = info.isInactiveStatus
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isInactive) finColors.goldSurface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("partner_tax_lookup_success")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isInactive) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isInactive) finColors.warning else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Đã điền tên & địa chỉ từ MST ${info.taxCode} • Nguồn: ${info.sourceLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isInactive) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    }
                                )
                            }
                            val extra = listOfNotNull(
                                info.status.takeIf { it.isNotBlank() }?.let { "Trạng thái: $it" },
                                info.taxAuthority.takeIf { it.isNotBlank() }?.let { "CQT: $it" },
                                info.representative.takeIf { it.isNotBlank() }?.let { "Đại diện: $it" }
                            ).joinToString(" • ")
                            if (extra.isNotBlank()) {
                                Text(
                                    text = extra,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!info.isOfficialGdt) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { openGdtPortalWithCopiedMst() },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("partner_open_gdt_portal_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = "Mở cổng Tổng cục Thuế",
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Đối chiếu Tổng cục Thuế",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (lookupError != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = lookupError!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("partner_tax_lookup_error")
                        )
                        if (partnerType != PartnerType.EMPLOYEE && VietnamTaxCodeLookupService.normalizeTaxCode(taxCode) != null) {
                            TextButton(
                                onClick = { openGdtPortalWithCopiedMst() },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("partner_open_gdt_portal_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Mở cổng Tổng cục Thuế",
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Tra cứu trực tiếp trên tracuunnt.gdt.gov.vn",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên đơn vị / Cá nhân *") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("partner_name_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Địa chỉ") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("partner_address_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Số điện thoại") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (partnerType != PartnerType.EMPLOYEE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = openingReceivableText,
                            onValueChange = { openingReceivableText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Phải thu ĐK (131)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("partner_opening_ar_input")
                        )
                        OutlinedTextField(
                            value = openingPayableText,
                            onValueChange = { openingPayableText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Phải trả ĐK (331)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("partner_opening_ap_input")
                        )
                    }
                    OutlinedTextField(
                        value = paymentTermDaysText,
                        onValueChange = { paymentTermDaysText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Hạn thanh toán công nợ mặc định (ngày)") },
                        supportingText = { Text("Dùng để tự động tính ngày quá hạn cảnh báo (0–365 ngày)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("partner_payment_term_input")
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(7, 15, 30, 45, 60).forEach { days ->
                            FilterChip(
                                selected = paymentTermDaysText.toIntOrNull() == days,
                                onClick = { paymentTermDaysText = days.toString() },
                                label = { Text("$days ngày", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (code.isNotBlank() && name.isNotBlank()) {
                        onSave(
                            BusinessPartner(
                                id = existing?.id ?: "",
                                partnerCode = code.trim(),
                                name = name.trim(),
                                partnerType = partnerType.name,
                                taxCode = taxCode.trim(),
                                phone = phone.trim(),
                                address = address.trim(),
                                defaultAccount = partnerType.defaultAccount,
                                openingReceivable = openingReceivableText.toLongOrNull() ?: 0L,
                                openingPayable = openingPayableText.toLongOrNull() ?: 0L,
                                paymentTermDays = (paymentTermDaysText.toLongOrNull() ?: 30L).coerceIn(0L, 365L)
                            )
                        )
                    }
                }
            ) { Text("Lưu đối tượng") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
private fun TrialBalanceTab(data: AccountingDashboardModel) {
    val finColors = LocalFinancialColors.current
    val tb = data.reports.trialBalance
    var onlyActive by remember { mutableStateOf(true) }
    val displayRows = remember(tb.rows, onlyActive) {
        if (onlyActive) tb.rows.filter { it.hasActivityOrBalance } else tb.rows
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (tb.isClosingBalanced) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (tb.isClosingBalanced) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (tb.isClosingBalanced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (tb.isClosingBalanced) "Bảng CĐPS cân đối: Tổng Nợ = Tổng Có" else "Số dư đầu kỳ đang bị lệch Nợ / Có",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Phát sinh Nợ = Có: ${Formatters.formatAccountingVnd(tb.totalPeriodDebit, true)} • Cuối kỳ Nợ: ${Formatters.formatCompactVnd(tb.totalClosingDebit)} | Có: ${Formatters.formatCompactVnd(tb.totalClosingCredit)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = onlyActive, onCheckedChange = { onlyActive = it })
                Text("Chỉ hiển thị tài khoản có số dư hoặc phát sinh (${displayRows.size})", style = MaterialTheme.typography.bodySmall)
            }
        }

        items(displayRows, key = { it.accountCode }) { row ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, finColors.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.accountCode, style = LedgerCodeStyle, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = row.accountName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        BalanceCol("Đầu kỳ Nợ/Có", row.openingDebit, row.openingCredit, Modifier.weight(1f))
                        BalanceCol("Phát sinh Nợ/Có", row.periodDebit, row.periodCredit, Modifier.weight(1f))
                        BalanceCol("Cuối kỳ Nợ/Có", row.closingDebit, row.closingCredit, Modifier.weight(1f))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun BalanceCol(title: String, debit: Long, credit: Long, modifier: Modifier = Modifier) {
    val finColors = LocalFinancialColors.current
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("N: ${Formatters.formatCompactVnd(debit)}", style = LedgerNumberStyle, color = finColors.debit)
        Text("C: ${Formatters.formatCompactVnd(credit)}", style = LedgerNumberStyle, color = finColors.credit)
    }
}

@Composable
private fun GeneralLedgerTab(
    accounts: List<LedgerAccount>,
    computeGeneralLedger: (String) -> GeneralLedgerReport
) {
    val finColors = LocalFinancialColors.current
    var selectedAccountCode by remember { mutableStateOf("112") }
    var showAccountPicker by remember { mutableStateOf(false) }

    val ledger = remember(selectedAccountCode, accounts, computeGeneralLedger) {
        computeGeneralLedger(selectedAccountCode)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedButton(
                onClick = { showAccountPicker = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sổ Cái TK ${ledger.accountCode} — ${ledger.accountName}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, finColors.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BalanceCol("Dư đầu kỳ", ledger.openingDebit, ledger.openingCredit, Modifier.weight(1f))
                    BalanceCol("Cộng phát sinh", ledger.totalPeriodDebit, ledger.totalPeriodCredit, Modifier.weight(1f))
                    BalanceCol("Dư cuối kỳ", ledger.closingDebit, ledger.closingCredit, Modifier.weight(1f))
                }
            }
        }

        if (ledger.entries.isEmpty()) {
            item {
                Text(
                    text = "Chưa có phát sinh trên Sổ Cái TK ${ledger.accountCode} trong kỳ kế toán này.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            items(ledger.entries) { entry ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, finColors.subtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${entry.voucherNo} • ${Formatters.formatDisplayDate(entry.voucherDate)}",
                                style = LedgerCodeStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "TK đối ứng: ${entry.correspondentAccount}",
                                style = LedgerCodeStyle,
                                color = finColors.goldAccent
                            )
                        }
                        Text(entry.description, style = MaterialTheme.typography.bodySmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (entry.debitAmount > 0) "Nợ: ${Formatters.formatAccountingVnd(entry.debitAmount)}" else "Có: ${Formatters.formatAccountingVnd(entry.creditAmount)}",
                                style = LedgerNumberStyle,
                                color = if (entry.debitAmount > 0) finColors.debit else finColors.credit
                            )
                            Text(
                                text = "Lũy kế: ${Formatters.formatAccountingVnd(entry.runningNetBalance)}",
                                style = LedgerNumberStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }

    if (showAccountPicker) {
        AccountPickerDialog(
            title = "Chọn Tài khoản xem Sổ Cái",
            accounts = accounts,
            onDismiss = { showAccountPicker = false },
            onSelect = { acc ->
                selectedAccountCode = acc.code
                showAccountPicker = false
            }
        )
    }
}
