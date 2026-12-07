package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BusinessPartner
import com.example.data.model.CompanyProfile
import com.example.data.model.PartnerType
import com.example.data.model.ProductItem
import com.example.data.model.WarehouseIssueLine
import com.example.data.model.WarehouseIssueSlip
import com.example.data.model.WarehouseOrder
import com.example.data.model.WarehouseOrderLine
import com.example.data.model.WarehouseOrderStatus
import com.example.domain.WarehouseEngine
import com.example.ui.theme.LedgerCodeStyle
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors
import java.util.UUID
import kotlin.math.roundToLong

private data class EditableOrderLine(
    val lineId: String,
    val productId: String,
    val productCode: String,
    val productName: String,
    val unitLabel: String,
    val orderedQtyText: String,
    val unitPriceText: String,
    val lineNote: String
)

@Composable
fun WarehouseOrderEditorDialog(
    initialOrder: WarehouseOrder?,
    suggestedOrderNo: String,
    partners: List<BusinessPartner>,
    products: List<ProductItem>,
    onDismiss: () -> Unit,
    onSave: (WarehouseOrder) -> Unit
) {
    val customers = remember(partners) {
        partners.filter {
            val type = it.resolvedType()
            type == PartnerType.CUSTOMER || type == PartnerType.BOTH
        }.ifEmpty { partners }
    }

    var orderNo by remember(initialOrder) {
        mutableStateOf(initialOrder?.orderNo?.ifBlank { suggestedOrderNo } ?: suggestedOrderNo)
    }
    var customerId by remember(initialOrder) { mutableStateOf(initialOrder?.customerId.orEmpty()) }
    var customerName by remember(initialOrder) { mutableStateOf(initialOrder?.customerName.orEmpty()) }
    var customerAddress by remember(initialOrder) { mutableStateOf(initialOrder?.customerAddress.orEmpty()) }
    var customerTaxCode by remember(initialOrder) { mutableStateOf(initialOrder?.customerTaxCode.orEmpty()) }
    var orderDate by remember(initialOrder) {
        mutableStateOf(initialOrder?.orderDate?.ifBlank { WarehouseEngine.todayIso() } ?: WarehouseEngine.todayIso())
    }
    var expectedDeliveryDate by remember(initialOrder) {
        mutableStateOf(initialOrder?.expectedDeliveryDate.orEmpty())
    }
    var status by remember(initialOrder) {
        mutableStateOf(initialOrder?.resolvedStatus() ?: WarehouseOrderStatus.OPEN)
    }
    var notes by remember(initialOrder) { mutableStateOf(initialOrder?.notes.orEmpty()) }
    var customerQuery by remember { mutableStateOf("") }
    var productPickerLineIndex by remember { mutableStateOf<Int?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val lines = remember(initialOrder) {
        mutableStateListOf<EditableOrderLine>().apply {
            val existing = initialOrder?.lines.orEmpty()
            if (existing.isEmpty()) {
                add(
                    EditableOrderLine(
                        lineId = "ln_${UUID.randomUUID().toString().take(8)}",
                        productId = "",
                        productCode = "",
                        productName = "",
                        unitLabel = "Cái",
                        orderedQtyText = "1",
                        unitPriceText = "0",
                        lineNote = ""
                    )
                )
            } else {
                existing.forEach { l ->
                    add(
                        EditableOrderLine(
                            lineId = l.lineId.ifBlank { "ln_${UUID.randomUUID().toString().take(8)}" },
                            productId = l.productId,
                            productCode = l.productCode,
                            productName = l.productName,
                            unitLabel = l.unitLabel.ifBlank { "Cái" },
                            orderedQtyText = formatPlainDecimal(l.orderedQty),
                            unitPriceText = l.unitPrice.toString(),
                            lineNote = l.lineNote
                        )
                    )
                }
            }
        }
    }

    val filteredCustomers = remember(customers, customerQuery) {
        val q = customerQuery.trim().lowercase()
        if (q.isBlank()) customers.take(8)
        else customers.filter {
            it.name.lowercase().contains(q) ||
                it.partnerCode.lowercase().contains(q) ||
                it.taxCode.lowercase().contains(q)
        }.take(8)
    }

    val totalValue = lines.sumOf { row ->
        val q = parseFlexibleDouble(row.orderedQtyText)
        val p = row.unitPriceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
        (q * p.toDouble()).roundToLong().coerceAtLeast(0L)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (initialOrder == null) "Tạo đơn hàng theo khách hàng" else "Sửa đơn hàng ${initialOrder.orderNo}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Quản lý đặt hàng riêng từng khách để xuất kho & đối chiếu số lượng còn lại",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Đóng")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Order No & Order Date
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = orderNo,
                            onValueChange = { orderNo = it },
                            label = { Text("Số đơn hàng *") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("warehouse_order_no_input")
                        )
                        OutlinedTextField(
                            value = orderDate,
                            onValueChange = { orderDate = it },
                            label = { Text("Ngày lập (YYYY-MM-DD) *") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("warehouse_order_date_input")
                        )
                    }

                    // Customer Selection Section (Separate per customer)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Khách hàng (tách riêng theo từng khách)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (customers.isNotEmpty()) {
                                OutlinedTextField(
                                    value = customerQuery,
                                    onValueChange = { customerQuery = it },
                                    label = { Text("Tìm nhanh khách hàng trong danh mục...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    filteredCustomers.forEach { partner ->
                                        FilterChip(
                                            selected = customerId.isNotBlank() && customerId == partner.id,
                                            onClick = {
                                                customerId = partner.id
                                                customerName = partner.name
                                                customerAddress = partner.address
                                                customerTaxCode = partner.taxCode
                                            },
                                            label = {
                                                Text(
                                                    text = partner.name,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = customerName,
                                onValueChange = {
                                    customerName = it
                                    if (customerId.isNotBlank()) customerId = ""
                                },
                                label = { Text("Tên khách hàng *") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("warehouse_order_customer_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = customerTaxCode,
                                    onValueChange = { customerTaxCode = it },
                                    label = { Text("Mã số thuế") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.9f)
                                )
                                OutlinedTextField(
                                    value = expectedDeliveryDate,
                                    onValueChange = { expectedDeliveryDate = it },
                                    label = { Text("Hẹn giao (YYYY-MM-DD)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.1f)
                                )
                            }
                            OutlinedTextField(
                                value = customerAddress,
                                onValueChange = { customerAddress = it },
                                label = { Text("Địa chỉ giao hàng") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (initialOrder != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WarehouseOrderStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = status == st,
                                    onClick = { status = st },
                                    label = { Text(st.labelVi) }
                                )
                            }
                        }
                    }

                    // Order Line Items
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Danh sách hàng hóa đặt (${lines.size} dòng)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                lines.add(
                                    EditableOrderLine(
                                        lineId = "ln_${UUID.randomUUID().toString().take(8)}",
                                        productId = "",
                                        productCode = "",
                                        productName = "",
                                        unitLabel = "Cái",
                                        orderedQtyText = "1",
                                        unitPriceText = "0",
                                        lineNote = ""
                                    )
                                )
                            },
                            modifier = Modifier.testTag("warehouse_order_add_line_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thêm mặt hàng")
                        }
                    }

                    lines.forEachIndexed { idx, row ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Mặt hàng #${idx + 1}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (products.isNotEmpty()) {
                                            TextButton(
                                                onClick = { productPickerLineIndex = idx }
                                            ) {
                                                Text("Chọn từ DM Sản phẩm", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        if (lines.size > 1) {
                                            IconButton(onClick = { lines.removeAt(idx) }) {
                                                Icon(
                                                    Icons.Filled.DeleteOutline,
                                                    contentDescription = "Xóa dòng",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = row.productCode,
                                        onValueChange = { lines[idx] = row.copy(productCode = it) },
                                        label = { Text("Mã hàng") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.75f)
                                    )
                                    OutlinedTextField(
                                        value = row.unitLabel,
                                        onValueChange = { lines[idx] = row.copy(unitLabel = it) },
                                        label = { Text("ĐVT") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.65f)
                                    )
                                }
                                OutlinedTextField(
                                    value = row.productName,
                                    onValueChange = { lines[idx] = row.copy(productName = it) },
                                    label = { Text("Tên hàng hóa / Quy cách *") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("warehouse_order_line_name_$idx")
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = row.orderedQtyText,
                                        onValueChange = { lines[idx] = row.copy(orderedQtyText = it) },
                                        label = { Text("SL đặt *") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .testTag("warehouse_order_line_qty_$idx")
                                    )
                                    OutlinedTextField(
                                        value = row.unitPriceText,
                                        onValueChange = { lines[idx] = row.copy(unitPriceText = it.filter(Char::isDigit)) },
                                        label = { Text("Đơn giá (VNĐ)") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1.15f)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Ghi chú đơn hàng (tiến độ giao, quy cách...)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (validationError != null) {
                        Text(
                            text = validationError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Tổng giá trị đơn hàng",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = Formatters.formatAccountingVnd(totalValue, showCurrency = true),
                            style = LedgerNumberStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onDismiss) { Text("Hủy") }
                        Button(
                            onClick = {
                                val cleanNo = orderNo.trim().uppercase()
                                val cleanCust = customerName.trim()
                                val cleanDate = orderDate.trim()
                                val mappedLines = lines.map { row ->
                                    WarehouseOrderLine(
                                        lineId = row.lineId,
                                        productId = row.productId,
                                        productCode = row.productCode.trim().uppercase().ifBlank { "HH" },
                                        productName = row.productName.trim(),
                                        unitLabel = row.unitLabel.trim().ifBlank { "Cái" },
                                        orderedQty = parseFlexibleDouble(row.orderedQtyText),
                                        unitPrice = row.unitPriceText.filter(Char::isDigit).toLongOrNull() ?: 0L,
                                        lineNote = row.lineNote.trim()
                                    )
                                }.filter { it.productName.isNotBlank() && it.orderedQty > 0.0 }

                                when {
                                    cleanNo.isBlank() -> validationError = "Vui lòng nhập số đơn hàng."
                                    cleanCust.isBlank() -> validationError = "Vui lòng chọn hoặc nhập tên khách hàng."
                                    !cleanDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")) ->
                                        validationError = "Ngày lập đơn hàng phải theo định dạng YYYY-MM-DD."
                                    expectedDeliveryDate.isNotBlank() &&
                                        !expectedDeliveryDate.trim().matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")) ->
                                        validationError = "Ngày hẹn giao phải theo định dạng YYYY-MM-DD hoặc để trống."
                                    mappedLines.isEmpty() ->
                                        validationError = "Cần ít nhất 1 mặt hàng có tên và số lượng đặt > 0."
                                    else -> {
                                        validationError = null
                                        onSave(
                                            WarehouseOrder(
                                                id = initialOrder?.id.orEmpty(),
                                                userId = initialOrder?.userId.orEmpty(),
                                                orderNo = cleanNo,
                                                customerId = customerId,
                                                customerName = cleanCust,
                                                customerAddress = customerAddress.trim(),
                                                customerTaxCode = customerTaxCode.trim(),
                                                orderDate = cleanDate,
                                                expectedDeliveryDate = expectedDeliveryDate.trim(),
                                                status = status.name,
                                                notes = notes.trim(),
                                                lines = mappedLines
                                            )
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.testTag("warehouse_order_save_btn")
                        ) {
                            Text("Lưu đơn hàng")
                        }
                    }
                }
            }
        }
    }

    // Catalog Product Picker Dialog (prioritizes products linked to selected customer)
    val pickerIdx = productPickerLineIndex
    if (pickerIdx != null && pickerIdx in lines.indices) {
        val sortedProducts = remember(products, customerId, customerName) {
            products.sortedByDescending { p ->
                (customerId.isNotBlank() && p.customerId == customerId) ||
                    (customerName.isNotBlank() && p.customerName.equals(customerName, ignoreCase = true))
            }
        }
        var searchProd by remember { mutableStateOf("") }
        val visibleProducts = remember(sortedProducts, searchProd) {
            val q = searchProd.trim().lowercase()
            if (q.isBlank()) sortedProducts
            else sortedProducts.filter {
                it.name.lowercase().contains(q) ||
                    it.productCode.lowercase().contains(q) ||
                    it.customerName.lowercase().contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { productPickerLineIndex = null },
            title = { Text("Chọn sản phẩm từ danh mục") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchProd,
                        onValueChange = { searchProd = it },
                        label = { Text("Tìm mã hoặc tên sản phẩm...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        visibleProducts.forEach { prod ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val cur = lines[pickerIdx]
                                        lines[pickerIdx] = cur.copy(
                                            productId = prod.id,
                                            productCode = prod.productCode,
                                            productName = prod.name,
                                            unitLabel = prod.unitLabel.ifBlank { "Cái" },
                                            unitPriceText = prod.unitPrice.toString()
                                        )
                                        productPickerLineIndex = null
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "${prod.productCode} • ${prod.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "ĐVT: ${prod.unitLabel.ifBlank { "Cái" }} • Giá: ${Formatters.formatAccountingVnd(prod.unitPrice, showCurrency = true)}" +
                                            if (prod.customerName.isNotBlank()) " • KH: ${prod.customerName}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { productPickerLineIndex = null }) { Text("Đóng") }
            }
        )
    }
}

private data class EditableIssueLine(
    val orderLineId: String,
    val productCode: String,
    val productName: String,
    val unitLabel: String,
    val orderedQty: Double,
    val remainingAvailableQty: Double,
    val requestedQtyText: String,
    val actualQtyText: String,
    val unitPriceText: String
)

@Composable
fun WarehouseIssueEditorDialog(
    initialSlip: WarehouseIssueSlip?,
    preselectedOrder: WarehouseOrder?,
    allOrders: List<WarehouseOrder>,
    allIssues: List<WarehouseIssueSlip>,
    companyProfile: CompanyProfile,
    suggestedSlipNo: String,
    onDismiss: () -> Unit,
    onSave: (WarehouseIssueSlip, printAfterSave: Boolean) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val eligibleOrders = remember(allOrders, initialSlip) {
        allOrders.filter {
            it.resolvedStatus() != WarehouseOrderStatus.CANCELLED || it.id == initialSlip?.orderId
        }
    }

    var selectedOrderId by remember(initialSlip, preselectedOrder) {
        mutableStateOf(
            initialSlip?.orderId?.ifBlank { preselectedOrder?.id.orEmpty() }
                ?: preselectedOrder?.id
                ?: eligibleOrders.firstOrNull()?.id.orEmpty()
        )
    }
    val selectedOrder = remember(selectedOrderId, eligibleOrders) {
        eligibleOrders.firstOrNull { it.id == selectedOrderId }
    }

    var slipNo by remember(initialSlip) {
        mutableStateOf(initialSlip?.slipNo?.ifBlank { suggestedSlipNo } ?: suggestedSlipNo)
    }
    var issueDate by remember(initialSlip) {
        mutableStateOf(initialSlip?.issueDate?.ifBlank { WarehouseEngine.todayIso() } ?: WarehouseEngine.todayIso())
    }
    var receiverName by remember(initialSlip, selectedOrder) {
        mutableStateOf(initialSlip?.receiverName?.ifBlank { selectedOrder?.customerName.orEmpty() } ?: selectedOrder?.customerName.orEmpty())
    }
    var reason by remember(initialSlip, selectedOrder) {
        mutableStateOf(
            initialSlip?.reason?.ifBlank {
                "Xuất kho giao hàng theo đơn hàng ${selectedOrder?.orderNo.orEmpty()}"
            } ?: "Xuất kho giao hàng theo đơn hàng ${selectedOrder?.orderNo.orEmpty()}"
        )
    }
    var warehouseName by remember(initialSlip) {
        mutableStateOf(initialSlip?.warehouseName?.ifBlank { "Kho thành phẩm" } ?: "Kho thành phẩm")
    }
    var warehouseAddress by remember(initialSlip, companyProfile) {
        mutableStateOf(initialSlip?.warehouseAddress?.ifBlank { companyProfile.address } ?: companyProfile.address)
    }
    var debitAccount by remember(initialSlip) {
        mutableStateOf(initialSlip?.debitAccount?.ifBlank { "632" } ?: "632")
    }
    var creditAccount by remember(initialSlip) {
        mutableStateOf(initialSlip?.creditAccount?.ifBlank { "155" } ?: "155")
    }
    var attachedDocs by remember(initialSlip, selectedOrder) {
        mutableStateOf(
            initialSlip?.attachedDocs?.ifBlank {
                if (selectedOrder != null) "01 Đơn đặt hàng số ${selectedOrder.orderNo}" else ""
            } ?: if (selectedOrder != null) "01 Đơn đặt hàng số ${selectedOrder.orderNo}" else ""
        )
    }
    var notes by remember(initialSlip) { mutableStateOf(initialSlip?.notes.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    fun buildEditableLinesForOrder(order: WarehouseOrder?, existingSlip: WarehouseIssueSlip?): List<EditableIssueLine> {
        if (order == null) return emptyList()
        val remainingMap = WarehouseEngine.computeRemainingQtyByLineForOrder(
            order = order,
            allIssues = allIssues,
            excludeIssueId = existingSlip?.id.orEmpty()
        )
        val existingByLineId = existingSlip?.lines?.associateBy { it.orderLineId }.orEmpty()
        return order.lines.map { oLine ->
            val avail = remainingMap[oLine.lineId] ?: 0.0
            val existing = existingByLineId[oLine.lineId]
            val defaultReq = existing?.requestedQty ?: avail
            val defaultAct = existing?.actualQty ?: avail
            EditableIssueLine(
                orderLineId = oLine.lineId,
                productCode = oLine.productCode,
                productName = oLine.productName,
                unitLabel = oLine.unitLabel.ifBlank { "Cái" },
                orderedQty = oLine.orderedQty,
                remainingAvailableQty = avail,
                requestedQtyText = formatPlainDecimal(defaultReq),
                actualQtyText = formatPlainDecimal(defaultAct),
                unitPriceText = (existing?.unitPrice ?: oLine.unitPrice).toString()
            )
        }
    }

    val issueLines = remember(selectedOrderId, initialSlip) {
        mutableStateListOf<EditableIssueLine>().apply {
            addAll(buildEditableLinesForOrder(selectedOrder, initialSlip))
        }
    }

    val totalAmount = issueLines.sumOf { row ->
        val qty = parseFlexibleDouble(row.actualQtyText)
        val price = row.unitPriceText.filter(Char::isDigit).toLongOrNull() ?: 0L
        (qty * price.toDouble()).roundToLong().coerceAtLeast(0L)
    }
    val hasOverRemainingWarning = issueLines.any { row ->
        parseFlexibleDouble(row.actualQtyText) > row.remainingAvailableQty + 0.0001
    }

    fun submit(printAfterSave: Boolean) {
        val order = selectedOrder
        val cleanNo = slipNo.trim().uppercase()
        val cleanDate = issueDate.trim()
        val cleanLines = issueLines.mapNotNull { row ->
            val act = parseFlexibleDouble(row.actualQtyText)
            if (act <= 0.0) return@mapNotNull null
            val req = parseFlexibleDouble(row.requestedQtyText).takeIf { it > 0.0 } ?: act
            val price = row.unitPriceText.filter(Char::isDigit).toLongOrNull() ?: 0L
            val amt = (act * price.toDouble()).roundToLong().coerceAtLeast(0L)
            WarehouseIssueLine(
                orderLineId = row.orderLineId,
                productCode = row.productCode,
                productName = row.productName,
                unitLabel = row.unitLabel,
                requestedQty = req,
                actualQty = act,
                unitPrice = price,
                amount = amt
            )
        }
        when {
            order == null -> validationError = "Vui lòng chọn một đơn hàng khách hàng trước khi lập phiếu xuất kho."
            cleanNo.isBlank() -> validationError = "Vui lòng nhập số phiếu xuất kho."
            !cleanDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")) ->
                validationError = "Ngày xuất kho phải theo định dạng YYYY-MM-DD."
            cleanLines.isEmpty() ->
                validationError = "Nhập số lượng thực xuất > 0 cho ít nhất 1 mặt hàng trong đơn."
            else -> {
                validationError = null
                onSave(
                    WarehouseIssueSlip(
                        id = initialSlip?.id.orEmpty(),
                        userId = initialSlip?.userId.orEmpty(),
                        slipNo = cleanNo,
                        issueDate = cleanDate,
                        orderId = order.id,
                        orderNo = order.orderNo,
                        customerId = order.customerId,
                        customerName = order.customerName,
                        customerAddress = order.customerAddress,
                        receiverName = receiverName.trim().ifBlank { order.customerName },
                        reason = reason.trim().ifBlank { "Xuất kho theo đơn hàng ${order.orderNo}" },
                        warehouseName = warehouseName.trim().ifBlank { "Kho thành phẩm" },
                        warehouseAddress = warehouseAddress.trim(),
                        debitAccount = debitAccount.trim().ifBlank { "632" },
                        creditAccount = creditAccount.trim().ifBlank { "155" },
                        attachedDocs = attachedDocs.trim(),
                        totalAmount = cleanLines.sumOf { it.amount },
                        lines = cleanLines,
                        notes = notes.trim()
                    ),
                    printAfterSave
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 780.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (initialSlip == null) "Lập Phiếu Xuất Kho (TT99)" else "Sửa Phiếu ${initialSlip.slipNo}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Mẫu số 02-VT • Thông tư 99/2025/TT-BTC (Chỉ lập phiếu xuất theo đơn hàng)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Đóng")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Select Customer Order
                    Text(
                        text = "Chọn đơn hàng khách hàng cần xuất *",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (eligibleOrders.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "Chưa có đơn hàng khách hàng nào. Hãy tạo đơn hàng ở tab \"Đơn hàng KH\" trước khi lập phiếu xuất kho.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            eligibleOrders.forEach { ord ->
                                val remMap = WarehouseEngine.computeRemainingQtyByLineForOrder(
                                    order = ord,
                                    allIssues = allIssues,
                                    excludeIssueId = initialSlip?.id.orEmpty()
                                )
                                val remSum = remMap.values.sum()
                                FilterChip(
                                    selected = selectedOrderId == ord.id,
                                    enabled = initialSlip == null,
                                    onClick = {
                                        selectedOrderId = ord.id
                                        receiverName = ord.customerName
                                        reason = "Xuất kho giao hàng theo đơn hàng ${ord.orderNo}"
                                        attachedDocs = "01 Đơn đặt hàng số ${ord.orderNo}"
                                    },
                                    label = {
                                        Text("${ord.orderNo} • ${ord.customerName.take(18)} (Còn ${WarehouseEngine.formatQty(remSum)})")
                                    }
                                )
                            }
                        }
                    }

                    // Slip Header Fields (Circular 99 Form 02-VT)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = slipNo,
                            onValueChange = { slipNo = it },
                            label = { Text("Số phiếu xuất *") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("warehouse_issue_no_input")
                        )
                        OutlinedTextField(
                            value = issueDate,
                            onValueChange = { issueDate = it },
                            label = { Text("Ngày xuất (YYYY-MM-DD) *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = debitAccount,
                            onValueChange = { debitAccount = it },
                            label = { Text("TK Nợ (TT99)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = creditAccount,
                            onValueChange = { creditAccount = it },
                            label = { Text("TK Có (TT99)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = receiverName,
                        onValueChange = { receiverName = it },
                        label = { Text("Họ và tên người nhận hàng *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("warehouse_issue_receiver_input")
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Lý do xuất kho *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = warehouseName,
                            onValueChange = { warehouseName = it },
                            label = { Text("Xuất tại kho *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = attachedDocs,
                            onValueChange = { attachedDocs = it },
                            label = { Text("Chứng từ gốc kèm theo") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = warehouseAddress,
                        onValueChange = { warehouseAddress = it },
                        label = { Text("Địa điểm kho xuất") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Lines from Selected Order showing Ordered vs Remaining Available
                    if (issueLines.isNotEmpty()) {
                        Text(
                            text = "Chi tiết số lượng xuất đợt này (để 0 nếu chưa xuất dòng đó)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (hasOverRemainingWarning) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = finColors.warning.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = finColors.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Lưu ý: Có mặt hàng có số lượng thực xuất lớn hơn số lượng còn lại trên đơn hàng.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = finColors.warning
                                )
                            }
                        }
                    }

                    issueLines.forEachIndexed { idx, row ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                                        text = "${row.productCode} • ${row.productName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "Còn xuất: ${WarehouseEngine.formatQty(row.remainingAvailableQty)} ${row.unitLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (row.remainingAvailableQty > 0.0) finColors.warning else finColors.debit
                                    )
                                }
                                Text(
                                    text = "Đơn đặt: ${WarehouseEngine.formatQty(row.orderedQty)} ${row.unitLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = row.requestedQtyText,
                                        onValueChange = { issueLines[idx] = row.copy(requestedQtyText = it) },
                                        label = { Text("SL yêu cầu") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    OutlinedTextField(
                                        value = row.actualQtyText,
                                        onValueChange = { issueLines[idx] = row.copy(actualQtyText = it) },
                                        label = { Text("SL thực xuất *") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .testTag("warehouse_issue_line_actual_$idx")
                                    )
                                    OutlinedTextField(
                                        value = row.unitPriceText,
                                        onValueChange = { issueLines[idx] = row.copy(unitPriceText = it.filter(Char::isDigit)) },
                                        label = { Text("Đơn giá") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1.1f)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Ghi chú phiếu xuất kho") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Live Amount in Words preview for TT99 Form
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Tổng cộng thành tiền: ${Formatters.formatAccountingVnd(totalAmount, showCurrency = true)}",
                                style = LedgerNumberStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Bằng chữ: ${WarehouseEngine.readVietnameseAmountInWords(totalAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (validationError != null) {
                        Text(
                            text = validationError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { submit(printAfterSave = false) },
                        enabled = eligibleOrders.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("warehouse_issue_save_btn")
                    ) {
                        Text("Lưu phiếu")
                    }
                    Button(
                        onClick = { submit(printAfterSave = true) },
                        enabled = eligibleOrders.isNotEmpty(),
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("warehouse_issue_save_and_print_btn")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lưu & In TT99")
                    }
                }
            }
        }
    }
}

/**
 * Interactive on-screen preview of official Circular 99/2025/TT-BTC Form 02-VT Goods Issue Slip
 * with 1-tap Print (Android PrintManager) and Share PDF actions.
 */
@Composable
fun WarehouseIssuePreviewDialog(
    profile: CompanyProfile,
    slip: WarehouseIssueSlip,
    onDismiss: () -> Unit,
    onPrint: (WarehouseIssueSlip) -> Unit,
    onSharePdf: (WarehouseIssueSlip) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Xem trước Phiếu xuất kho (Mẫu 02-VT)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Ban hành kèm theo Thông tư 99/2025/TT-BTC ngày 27/10/2025",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Đóng")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.companyName.ifBlank { "Đơn vị" },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (profile.taxCode.isNotBlank()) {
                                        Text(
                                            text = "MST: ${profile.taxCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Mẫu số 02 - VT",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "TT 99/2025/TT-BTC",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontStyle = FontStyle.Italic
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "PHIẾU XUẤT KHO",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Số: ${slip.slipNo} • Ngày ${slip.issueDate} • Nợ ${slip.debitAccount} / Có ${slip.creditAccount}",
                                style = LedgerCodeStyle,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth()
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            Text("• Người nhận hàng: ${slip.receiverName}", style = MaterialTheme.typography.bodySmall)
                            Text("• Khách hàng: ${slip.customerName}", style = MaterialTheme.typography.bodySmall)
                            if (slip.customerAddress.isNotBlank()) {
                                Text("• Địa chỉ: ${slip.customerAddress}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text("• Lý do xuất: ${slip.reason}", style = MaterialTheme.typography.bodySmall)
                            Text("• Đơn hàng gốc: ${slip.orderNo}", style = MaterialTheme.typography.bodySmall)
                            Text("• Kho xuất: ${slip.warehouseName}", style = MaterialTheme.typography.bodySmall)

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            // Compact Item Table Preview
                            slip.lines.forEachIndexed { idx, l ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (idx % 2 == 0) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                            else MaterialTheme.colorScheme.surface,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${idx + 1}. ${l.productName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${l.productCode} • YC: ${WarehouseEngine.formatQty(l.requestedQty)} • Thực xuất: ${WarehouseEngine.formatQty(l.actualQty)} ${l.unitLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatAccountingVnd(l.computedAmount(), showCurrency = true),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Tổng thực xuất: ${WarehouseEngine.formatQty(slip.totalActualQty())}", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = Formatters.formatAccountingVnd(slip.computedTotalAmount(), showCurrency = true),
                                    style = LedgerNumberStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Bằng chữ: ${WarehouseEngine.readVietnameseAmountInWords(slip.computedTotalAmount())}",
                                style = MaterialTheme.typography.labelSmall,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (slip.attachedDocs.isNotBlank()) {
                                Text(
                                    text = "Chứng từ gốc kèm theo: ${slip.attachedDocs}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSharePdf(slip) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("warehouse_preview_share_pdf_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chia sẻ PDF")
                    }
                    Button(
                        onClick = { onPrint(slip) },
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("warehouse_preview_print_tt99_btn")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("In phiếu TT99")
                    }
                }
            }
        }
    }
}

private fun parseFlexibleDouble(raw: String): Double =
    raw.trim().replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

private fun formatPlainDecimal(value: Double): String {
    if (value == value.roundToLong().toDouble()) return value.roundToLong().toString()
    return value.toString()
}
