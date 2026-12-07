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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.model.BusinessPartner
import com.example.data.model.CompanyProfile
import com.example.data.model.ProductItem
import com.example.data.model.WarehouseIssueSlip
import com.example.data.model.WarehouseOrder
import com.example.domain.CustomerBacklogSummary
import com.example.domain.OrderFulfillmentStatus
import com.example.domain.OrderFulfillmentSummary
import com.example.domain.WarehouseBacklogReport
import com.example.domain.WarehouseEngine
import com.example.ui.theme.LedgerCodeStyle
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors

@Composable
fun WarehouseCatalogTab(
    profile: CompanyProfile,
    partners: List<BusinessPartner>,
    products: List<ProductItem>,
    orders: List<WarehouseOrder>,
    issues: List<WarehouseIssueSlip>,
    report: WarehouseBacklogReport,
    canWriteWarehouse: Boolean,
    canDeleteWarehouse: Boolean,
    onSaveOrder: (WarehouseOrder) -> Unit,
    onDeleteOrder: (WarehouseOrder) -> Unit,
    onSaveIssue: (WarehouseIssueSlip, printAfterSave: Boolean) -> Unit,
    onDeleteIssue: (WarehouseIssueSlip) -> Unit,
    onPrintIssueSlip: (WarehouseIssueSlip) -> Unit,
    onShareIssueSlipPdf: (WarehouseIssueSlip) -> Unit,
    onPrintBacklogReport: (WarehouseBacklogReport, String) -> Unit,
    onShareBacklogReportPdf: (WarehouseBacklogReport, String) -> Unit
) {
    val finColors = LocalFinancialColors.current
    var subSection by remember { mutableIntStateOf(0) } // 0 = Đơn hàng KH, 1 = Phiếu xuất kho, 2 = Báo cáo còn xuất
    var selectedCustomerKey by remember { mutableStateOf<String?>(null) }
    var reportPendingOnly by remember { mutableStateOf(true) }

    var showOrderDialog by remember { mutableStateOf(false) }
    var editingOrder by remember { mutableStateOf<WarehouseOrder?>(null) }
    var deletingOrder by remember { mutableStateOf<WarehouseOrder?>(null) }

    var showIssueDialog by remember { mutableStateOf(false) }
    var editingIssue by remember { mutableStateOf<WarehouseIssueSlip?>(null) }
    var issueForOrder by remember { mutableStateOf<WarehouseOrder?>(null) }
    var deletingIssue by remember { mutableStateOf<WarehouseIssueSlip?>(null) }
    var previewIssue by remember { mutableStateOf<WarehouseIssueSlip?>(null) }

    val filteredCustomers = remember(report.customers, selectedCustomerKey) {
        if (selectedCustomerKey == null) report.customers
        else report.customers.filter { it.customerKey == selectedCustomerKey }
    }
    val filteredIssues = remember(issues, selectedCustomerKey, report.customers) {
        if (selectedCustomerKey == null) issues
        else {
            val custName = report.customers.firstOrNull { it.customerKey == selectedCustomerKey }?.customerName
            issues.filter { slip ->
                val slipKey = slip.customerId.trim().ifBlank { slip.customerName.trim().lowercase() }
                slipKey == selectedCustomerKey || (custName != null && slip.customerName.equals(custName, ignoreCase = true))
            }
        }
    }
    val activeFilterLabel = remember(selectedCustomerKey, report.customers) {
        report.customers.firstOrNull { it.customerKey == selectedCustomerKey }?.customerName
            ?: "Tất cả khách hàng"
    }
    val filteredReportForExport = remember(selectedCustomerKey, orders, issues, report) {
        if (selectedCustomerKey == null) report
        else {
            val subOrders = orders.filter { it.customerGroupKey() == selectedCustomerKey }
            val subOrderIds = subOrders.map { it.id }.toSet()
            val subIssues = issues.filter { it.orderId in subOrderIds }
            WarehouseEngine.computeBacklogReport(subOrders, subIssues)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Warehouse Hero Summary Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.secondaryContainer
                                )
                            ),
                            shape = RoundedCornerShape(18.dp)
                        )
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Kho Hàng & Xuất Kho TT99",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Đơn hàng riêng từng khách • Chỉ lập Phiếu xuất kho (Mẫu 02-VT)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                            ) {
                                Text(
                                    text = "${report.openOrderCount} đơn chờ xuất",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (report.openOrderCount > 0) finColors.warning else finColors.debit,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WarehouseKpiPill(
                                label = "Tổng đặt hàng",
                                value = WarehouseEngine.formatQty(report.totalOrderedQty),
                                modifier = Modifier.weight(1f)
                            )
                            WarehouseKpiPill(
                                label = "Đã xuất kho",
                                value = WarehouseEngine.formatQty(report.totalIssuedQty),
                                modifier = Modifier.weight(1f)
                            )
                            WarehouseKpiPill(
                                label = "Còn phải xuất",
                                value = WarehouseEngine.formatQty(report.totalRemainingQty),
                                valueColor = if (report.totalRemainingQty > 0.0001) finColors.warning else finColors.debit,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (canWriteWarehouse) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        editingOrder = null
                                        showOrderDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("warehouse_create_order_btn")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Tạo đơn hàng KH", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        editingIssue = null
                                        issueForOrder = report.allOrderSummaries.firstOrNull { it.hasRemainingQty }?.order
                                            ?: orders.firstOrNull()
                                        showIssueDialog = true
                                    },
                                    enabled = orders.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("warehouse_create_issue_btn")
                                ) {
                                    Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Xuất kho TT99", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3 Sub-Section Navigation Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = subSection == 0,
                    onClick = { subSection = 0 },
                    leadingIcon = { Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("Đơn hàng KH (${orders.size})") },
                    modifier = Modifier.testTag("warehouse_subtab_orders")
                )
                FilterChip(
                    selected = subSection == 1,
                    onClick = { subSection = 1 },
                    leadingIcon = { Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("Phiếu xuất kho (${issues.size})") },
                    modifier = Modifier.testTag("warehouse_subtab_issues")
                )
                FilterChip(
                    selected = subSection == 2,
                    onClick = { subSection = 2 },
                    leadingIcon = { Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("Báo cáo còn xuất") },
                    modifier = Modifier.testTag("warehouse_subtab_report")
                )
            }
        }

        // Customer Filter Strip (Orders separated per customer)
        if (report.customers.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCustomerKey == null,
                        onClick = { selectedCustomerKey = null },
                        label = { Text("Tất cả KH (${report.customers.size})") },
                        modifier = Modifier.testTag("warehouse_filter_customer_all")
                    )
                    report.customers.forEach { cust ->
                        val remBadge = if (cust.totalRemainingQty > 0.0001) {
                            " • Còn ${WarehouseEngine.formatQty(cust.totalRemainingQty)}"
                        } else {
                            " • Đủ"
                        }
                        FilterChip(
                            selected = selectedCustomerKey == cust.customerKey,
                            onClick = {
                                selectedCustomerKey = if (selectedCustomerKey == cust.customerKey) null else cust.customerKey
                            },
                            label = {
                                Text(
                                    text = "${cust.customerName.take(22)}$remBadge",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }

        // Sub-Section 0: Customer Orders (Grouped by Individual Customer)
        if (subSection == 0) {
            if (filteredCustomers.isEmpty()) {
                item {
                    WarehouseEmptyStateCard(
                        title = "Chưa có đơn hàng khách hàng nào",
                        subtitle = "Nhấn \"Tạo đơn hàng KH\" để lập đơn đặt hàng riêng cho từng khách hàng, sau đó xuất kho theo từng đợt và theo dõi số lượng còn lại.",
                        actionLabel = if (canWriteWarehouse) "Tạo đơn hàng đầu tiên" else null,
                        onAction = {
                            editingOrder = null
                            showOrderDialog = true
                        }
                    )
                }
            } else {
                filteredCustomers.forEach { customerGroup ->
                    item(key = "cust_hdr_${customerGroup.customerKey}") {
                        CustomerOrderGroupHeader(customerGroup)
                    }
                    items(customerGroup.orders, key = { "ord_${it.order.id}" }) { summary ->
                        WarehouseOrderCard(
                            summary = summary,
                            canWrite = canWriteWarehouse,
                            canDelete = canDeleteWarehouse,
                            onCreateIssueForOrder = {
                                editingIssue = null
                                issueForOrder = summary.order
                                showIssueDialog = true
                            },
                            onEditOrder = {
                                editingOrder = summary.order
                                showOrderDialog = true
                            },
                            onDeleteOrder = { deletingOrder = summary.order }
                        )
                    }
                }
            }
        }

        // Sub-Section 1: Goods Issue Slips ONLY (Phiếu xuất kho Mẫu 02-VT TT99)
        if (subSection == 1) {
            if (filteredIssues.isEmpty()) {
                item {
                    WarehouseEmptyStateCard(
                        title = "Chưa có phiếu xuất kho nào",
                        subtitle = "Kho hàng chỉ quản lý Phiếu xuất kho (Mẫu 02-VT theo Thông tư 99/2025/TT-BTC) từ đơn hàng khách hàng đã tạo.",
                        actionLabel = if (canWriteWarehouse && orders.isNotEmpty()) "Lập phiếu xuất kho ngay" else null,
                        onAction = {
                            editingIssue = null
                            issueForOrder = report.allOrderSummaries.firstOrNull { it.hasRemainingQty }?.order
                                ?: orders.firstOrNull()
                            showIssueDialog = true
                        }
                    )
                }
            } else {
                items(filteredIssues, key = { "pxk_${it.id}" }) { slip ->
                    WarehouseIssueSlipCard(
                        slip = slip,
                        canWrite = canWriteWarehouse,
                        canDelete = canDeleteWarehouse,
                        onPreview = { previewIssue = slip },
                        onPrint = { onPrintIssueSlip(slip) },
                        onSharePdf = { onShareIssueSlipPdf(slip) },
                        onEdit = {
                            editingIssue = slip
                            issueForOrder = orders.firstOrNull { it.id == slip.orderId }
                            showIssueDialog = true
                        },
                        onDelete = { deletingIssue = slip }
                    )
                }
            }
        }

        // Sub-Section 2: Remaining-to-Dispatch Backlog Report (Báo cáo số lượng còn lại phải xuất)
        if (subSection == 2) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Báo cáo hàng còn lại phải xuất",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Phạm vi: $activeFilterLabel • Giá trị còn lại: ${Formatters.formatAccountingVnd(filteredReportForExport.totalRemainingValue, showCurrency = true)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = reportPendingOnly,
                                onClick = { reportPendingOnly = true },
                                label = { Text("Chỉ đơn còn xuất") }
                            )
                            FilterChip(
                                selected = !reportPendingOnly,
                                onClick = { reportPendingOnly = false },
                                label = { Text("Tất cả đơn hàng") }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onShareBacklogReportPdf(filteredReportForExport, activeFilterLabel) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("warehouse_report_share_pdf_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Xuất PDF")
                            }
                            Button(
                                onClick = { onPrintBacklogReport(filteredReportForExport, activeFilterLabel) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("warehouse_report_print_btn")
                            ) {
                                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("In báo cáo")
                            }
                        }
                    }
                }
            }

            val reportCustomers = filteredCustomers.mapNotNull { cust ->
                val filteredOrds = if (reportPendingOnly) {
                    cust.orders.filter { it.hasRemainingQty }
                } else {
                    cust.orders
                }
                if (filteredOrds.isEmpty()) null else cust.copy(orders = filteredOrds)
            }

            if (reportCustomers.isEmpty()) {
                item {
                    WarehouseEmptyStateCard(
                        title = if (reportPendingOnly) "Tất cả đơn hàng đã xuất đủ!" else "Chưa có dữ liệu báo cáo kho",
                        subtitle = if (reportPendingOnly) {
                            "Hiện không còn đơn hàng nào tồn đọng số lượng cần xuất kho."
                        } else {
                            "Tạo đơn hàng theo khách hàng để hệ thống tự động theo dõi số lượng đặt, đã xuất và còn phải xuất."
                        },
                        actionLabel = null,
                        onAction = {}
                    )
                }
            } else {
                items(reportCustomers, key = { "rep_cust_${it.customerKey}" }) { custSummary ->
                    CustomerBacklogReportCard(
                        customer = custSummary,
                        canWrite = canWriteWarehouse,
                        onDispatchRemaining = { order ->
                            editingIssue = null
                            issueForOrder = order
                            showIssueDialog = true
                        }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }

    // Dialogs
    if (showOrderDialog) {
        WarehouseOrderEditorDialog(
            initialOrder = editingOrder,
            suggestedOrderNo = WarehouseEngine.suggestNextOrderNo(orders, profile.fiscalYear),
            partners = partners,
            products = products,
            onDismiss = {
                showOrderDialog = false
                editingOrder = null
            },
            onSave = { order ->
                onSaveOrder(order)
                showOrderDialog = false
                editingOrder = null
            }
        )
    }

    if (showIssueDialog) {
        WarehouseIssueEditorDialog(
            initialSlip = editingIssue,
            preselectedOrder = issueForOrder,
            allOrders = orders,
            allIssues = issues,
            companyProfile = profile,
            suggestedSlipNo = WarehouseEngine.suggestNextIssueSlipNo(issues, profile.fiscalYear),
            onDismiss = {
                showIssueDialog = false
                editingIssue = null
                issueForOrder = null
            },
            onSave = { slip, printAfterSave ->
                onSaveIssue(slip, printAfterSave)
                showIssueDialog = false
                editingIssue = null
                issueForOrder = null
            }
        )
    }

    previewIssue?.let { slip ->
        WarehouseIssuePreviewDialog(
            profile = profile,
            slip = slip,
            onDismiss = { previewIssue = null },
            onPrint = onPrintIssueSlip,
            onSharePdf = onShareIssueSlipPdf
        )
    }

    deletingOrder?.let { ord ->
        AlertDialog(
            onDismissRequest = { deletingOrder = null },
            title = { Text("Xóa đơn hàng ${ord.orderNo}?") },
            text = {
                Text("Đơn hàng của khách ${ord.customerName} sẽ bị xóa khỏi danh sách theo dõi kho.")
            },
            confirmButton = {
                Button(onClick = {
                    onDeleteOrder(ord)
                    deletingOrder = null
                }) { Text("Xóa") }
            },
            dismissButton = {
                TextButton(onClick = { deletingOrder = null }) { Text("Hủy") }
            }
        )
    }

    deletingIssue?.let { slip ->
        AlertDialog(
            onDismissRequest = { deletingIssue = null },
            title = { Text("Xóa phiếu xuất kho ${slip.slipNo}?") },
            text = {
                Text("Số lượng đã xuất trên phiếu này sẽ được hoàn lại vào số lượng còn lại phải xuất của đơn hàng ${slip.orderNo}.")
            },
            confirmButton = {
                Button(onClick = {
                    onDeleteIssue(slip)
                    deletingIssue = null
                }) { Text("Xóa") }
            },
            dismissButton = {
                TextButton(onClick = { deletingIssue = null }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun WarehouseKpiPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = LedgerNumberStyle,
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CustomerOrderGroupHeader(customer: CustomerBacklogSummary) {
    val finColors = LocalFinancialColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = customer.customerName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${customer.totalOrderCount} đơn • Đặt ${WarehouseEngine.formatQty(customer.totalOrderedQty)} • Đã xuất ${WarehouseEngine.formatQty(customer.totalIssuedQty)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (customer.totalRemainingQty > 0.0001) finColors.warning.copy(alpha = 0.14f) else finColors.debit.copy(alpha = 0.14f)
        ) {
            Text(
                text = if (customer.totalRemainingQty > 0.0001) {
                    "Còn xuất: ${WarehouseEngine.formatQty(customer.totalRemainingQty)}"
                } else {
                    "Đã xuất đủ"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (customer.totalRemainingQty > 0.0001) finColors.warning else finColors.debit,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun WarehouseOrderCard(
    summary: OrderFulfillmentSummary,
    canWrite: Boolean,
    canDelete: Boolean,
    onCreateIssueForOrder: () -> Unit,
    onEditOrder: () -> Unit,
    onDeleteOrder: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val (statusBg, statusFg) = when (summary.computedStatus) {
        OrderFulfillmentStatus.COMPLETED -> finColors.debit.copy(alpha = 0.14f) to finColors.debit
        OrderFulfillmentStatus.PARTIAL -> finColors.warning.copy(alpha = 0.14f) to finColors.warning
        OrderFulfillmentStatus.NOT_ISSUED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        OrderFulfillmentStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = summary.order.orderNo,
                        style = LedgerCodeStyle,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                        Text(
                            text = summary.computedStatus.labelVi,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = statusFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (summary.isOverdueDelivery) {
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Text(
                                text = "Trễ hẹn giao",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    text = summary.order.orderDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Tiến độ xuất: ${WarehouseEngine.formatQty(summary.totalIssuedQty)} / ${WarehouseEngine.formatQty(summary.totalOrderedQty)} (${summary.fulfillmentPercent}%)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = "Còn lại: ${WarehouseEngine.formatQty(summary.totalRemainingQty)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (summary.hasRemainingQty) finColors.warning else finColors.debit
                    )
                }
                LinearProgressIndicator(
                    progress = { (summary.fulfillmentPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (summary.hasRemainingQty) MaterialTheme.colorScheme.primary else finColors.debit
                )
            }

            // Line breakdown
            summary.lines.forEach { lf ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${lf.line.productCode} • ${lf.line.productName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Đặt: ${WarehouseEngine.formatQty(lf.orderedQty)} • Đã xuất: ${WarehouseEngine.formatQty(lf.issuedQty)} ${lf.line.unitLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Còn ${WarehouseEngine.formatQty(lf.remainingQty)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (lf.remainingQty > 0.0001) finColors.warning else finColors.debit
                    )
                }
            }

            if (summary.order.expectedDeliveryDate.isNotBlank() || summary.issueSlips.isNotEmpty()) {
                Text(
                    text = buildString {
                        if (summary.order.expectedDeliveryDate.isNotBlank()) {
                            append("Hẹn giao: ${summary.order.expectedDeliveryDate}")
                        }
                        if (summary.issueSlips.isNotEmpty()) {
                            if (isNotEmpty()) append(" • ")
                            append("Đã lập ${summary.issueSlips.size} phiếu xuất kho")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canWrite && summary.hasRemainingQty) {
                    Button(
                        onClick = onCreateIssueForOrder,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("warehouse_order_dispatch_btn_${summary.order.orderNo}")
                    ) {
                        Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lập phiếu xuất kho")
                    }
                } else if (summary.computedStatus == OrderFulfillmentStatus.COMPLETED) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = finColors.debit,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Đã giao đủ hàng",
                            style = MaterialTheme.typography.labelMedium,
                            color = finColors.debit
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Row {
                    if (canWrite) {
                        IconButton(onClick = onEditOrder) {
                            Icon(Icons.Filled.Edit, contentDescription = "Sửa đơn hàng")
                        }
                    }
                    if (canDelete) {
                        IconButton(onClick = onDeleteOrder) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Xóa đơn hàng",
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
private fun WarehouseIssueSlipCard(
    slip: WarehouseIssueSlip,
    canWrite: Boolean,
    canDelete: Boolean,
    onPreview: () -> Unit,
    onPrint: () -> Unit,
    onSharePdf: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = slip.slipNo,
                            style = LedgerCodeStyle,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "Mẫu 02-VT • TT99",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${slip.customerName} • Đơn: ${slip.orderNo}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatAccountingVnd(slip.computedTotalAmount(), showCurrency = true),
                        style = LedgerNumberStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${slip.issueDate} • Nợ ${slip.debitAccount}/Có ${slip.creditAccount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Người nhận: ${slip.receiverName} • Kho: ${slip.warehouseName} • SL thực xuất: ${WarehouseEngine.formatQty(slip.totalActualQty())}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            slip.lines.forEach { l ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "• ${l.productName} (${l.productCode})",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${WarehouseEngine.formatQty(l.actualQty)} ${l.unitLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onPrint,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("warehouse_issue_print_btn_${slip.slipNo}")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("In TT99")
                    }
                    OutlinedButton(
                        onClick = onPreview,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Xem")
                    }
                    IconButton(onClick = onSharePdf) {
                        Icon(Icons.Filled.Share, contentDescription = "Chia sẻ PDF")
                    }
                }
                Row {
                    if (canWrite) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Filled.Edit, contentDescription = "Sửa phiếu xuất")
                        }
                    }
                    if (canDelete) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Xóa phiếu xuất",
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
private fun CustomerBacklogReportCard(
    customer: CustomerBacklogSummary,
    canWrite: Boolean,
    onDispatchRemaining: (WarehouseOrder) -> Unit
) {
    val finColors = LocalFinancialColors.current
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                        text = customer.customerName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Giá trị còn phải xuất: ${Formatters.formatAccountingVnd(customer.totalRemainingValue, showCurrency = true)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (customer.totalRemainingQty > 0.0001) finColors.warning.copy(alpha = 0.14f) else finColors.debit.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "Còn ${WarehouseEngine.formatQty(customer.totalRemainingQty)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (customer.totalRemainingQty > 0.0001) finColors.warning else finColors.debit,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            customer.orders.forEach { ordSummary ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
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
                                text = "${ordSummary.order.orderNo} (${ordSummary.order.orderDate})",
                                style = LedgerCodeStyle,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (canWrite && ordSummary.hasRemainingQty) {
                                TextButton(
                                    onClick = { onDispatchRemaining(ordSummary.order) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Xuất kho tiếp", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        // Table Header
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text("Mặt hàng", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.7f))
                            Text("Đặt", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.55f))
                            Text("Xuất", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.55f))
                            Text("Còn", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = finColors.warning, modifier = Modifier.weight(0.55f))
                        }
                        HorizontalDivider()

                        ordSummary.lines.forEach { lf ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${lf.line.productName} (${lf.line.unitLabel})",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1.7f)
                                )
                                Text(
                                    text = WarehouseEngine.formatQty(lf.orderedQty),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(0.55f)
                                )
                                Text(
                                    text = WarehouseEngine.formatQty(lf.issuedQty),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(0.55f)
                                )
                                Text(
                                    text = WarehouseEngine.formatQty(lf.remainingQty),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lf.remainingQty > 0.0001) finColors.warning else finColors.debit,
                                    modifier = Modifier.weight(0.55f)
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
private fun WarehouseEmptyStateCard(
    title: String,
    subtitle: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Filled.Inventory2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null) {
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}
