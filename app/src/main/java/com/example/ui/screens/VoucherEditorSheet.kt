package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountingVoucher
import com.example.data.model.BusinessPartner
import com.example.data.model.Circular99ChartOfAccounts
import com.example.data.model.JournalLine
import com.example.data.model.LedgerAccount
import com.example.data.model.VoucherStatus
import com.example.data.model.VoucherType
import com.example.domain.AutoOperationType
import com.example.domain.AutoPostingEngine
import com.example.domain.DebtOverdueEngine
import com.example.domain.PaymentChannel
import com.example.ui.components.Formatters
import com.example.ui.theme.LedgerCodeStyle
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors

private data class EditableLine(
    val debit: String,
    val credit: String,
    val amountText: String,
    val note: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherEditorSheet(
    existingVoucher: AccountingVoucher?,
    accounts: List<LedgerAccount>,
    partners: List<BusinessPartner>,
    fiscalYear: Long,
    nextSequenceNumber: Int,
    canClosePeriod: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (AccountingVoucher) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val finColors = LocalFinancialColors.current

    // Mode 0 = Định khoản tự động (Auto-Post Wizard TT99); Mode 1 = Định khoản thủ công
    var editorMode by remember { mutableIntStateOf(if (existingVoucher == null) 0 else 1) }

    // Shared header fields
    var voucherType by remember { mutableStateOf(existingVoucher?.resolvedType() ?: VoucherType.BH) }
    var voucherNo by remember {
        mutableStateOf(
            existingVoucher?.voucherNo ?: "${voucherType.code}-$fiscalYear-%03d".format(nextSequenceNumber)
        )
    }
    var voucherDate by remember { mutableStateOf(existingVoucher?.voucherDate ?: "$fiscalYear-03-28") }
    var dueDate by remember { mutableStateOf(existingVoucher?.dueDate ?: "") }
    var partnerName by remember { mutableStateOf(existingVoucher?.partnerName ?: "") }
    var referenceNo by remember { mutableStateOf(existingVoucher?.referenceNo ?: "") }
    var description by remember { mutableStateOf(existingVoucher?.description ?: "") }
    var cashFlowCode by remember { mutableStateOf(existingVoucher?.cashFlowCode ?: "") }
    var status by remember { mutableStateOf(existingVoucher?.resolvedStatus() ?: VoucherStatus.POSTED) }

    // Auto-Post Wizard State
    var selectedOperation by remember { mutableStateOf(AutoOperationType.SALE_GOODS) }
    var paymentChannel by remember { mutableStateOf(PaymentChannel.BANK_DEMAND) }
    var autoAmountText by remember { mutableStateOf("") }
    var autoVatRate by remember { mutableIntStateOf(10) }
    var autoCogsText by remember { mutableStateOf("") }

    // Manual Lines State
    val manualLines = remember {
        mutableStateListOf<EditableLine>().apply {
            if (existingVoucher != null && existingVoucher.lines.isNotEmpty()) {
                existingVoucher.lines.forEach {
                    add(EditableLine(it.debitAccount, it.creditAccount, it.amount.toString(), it.lineNote))
                }
            } else {
                add(EditableLine("1121", "5111", "", "Doanh thu bán hàng"))
            }
        }
    }

    var accountPickerTarget by remember { mutableStateOf<Pair<Int, Boolean>?>(null) } // (lineIdx, isDebit)
    var showPartnerPicker by remember { mutableStateOf(false) }
    var showCashFlowPicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val autoPreview = remember(
        selectedOperation,
        paymentChannel,
        autoAmountText,
        autoVatRate,
        autoCogsText,
        partnerName
    ) {
        AutoPostingEngine.generatePosting(
            operation = selectedOperation,
            paymentChannel = paymentChannel,
            baseAmount = Formatters.parseVndInput(autoAmountText),
            vatRatePercent = autoVatRate,
            cogsAmount = Formatters.parseVndInput(autoCogsText),
            partnerName = partnerName
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
        ) {
            // Sheet Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (existingVoucher == null) "Ghi Chứng từ Kế toán (TT99)" else "Sửa Chứng từ ${existingVoucher.voucherNo}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Tự động cập nhật B01-DN, B02-DN & B03-DN khi lưu",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Đóng")
                }
            }

            // Mode Switcher: Auto-Post vs Manual
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SegmentedButton(
                    selected = editorMode == 0,
                    onClick = {
                        editorMode = 0
                        validationError = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("mode_auto_posting")
                ) {
                    Text("Định khoản tự động")
                }
                SegmentedButton(
                    selected = editorMode == 1,
                    onClick = {
                        editorMode = 1
                        validationError = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("mode_manual_posting")
                ) {
                    Text("Định khoản chi tiết")
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (editorMode == 0) {
                    // --- AUTO POSTING WIZARD ---
                    Text(
                        text = "1. Chọn Nghiệp vụ kinh tế phát sinh",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AutoOperationType.entries.forEach { op ->
                            FilterChip(
                                selected = selectedOperation == op,
                                onClick = {
                                    selectedOperation = op
                                    voucherType = op.voucherType
                                    if (existingVoucher == null) {
                                        voucherNo = "${op.voucherType.code}-$fiscalYear-%03d".format(nextSequenceNumber)
                                    }
                                    if (description.isBlank()) {
                                        description = op.labelVi
                                    }
                                },
                                label = { Text(op.labelVi, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    // Circular 99 Posting Rule Explanation Card
                    Surface(
                        color = finColors.goldSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Quy tắc TT99: ${selectedOperation.ruleSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Text(
                        text = "2. Phương thức thanh toán / Công nợ",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PaymentChannel.entries.forEach { ch ->
                            FilterChip(
                                selected = paymentChannel == ch,
                                onClick = {
                                    paymentChannel = ch
                                    if (ch == PaymentChannel.ON_CREDIT && dueDate.isBlank()) {
                                        val matchedPartner = partners.firstOrNull {
                                            it.name.equals(partnerName.trim(), ignoreCase = true)
                                        }
                                        val term = matchedPartner?.paymentTermDays?.toInt()
                                            ?: DebtOverdueEngine.DEFAULT_PAYMENT_TERM_DAYS
                                        dueDate = DebtOverdueEngine.computeDefaultDueDateIso(voucherDate, term)
                                    }
                                },
                                label = { Text(ch.labelVi, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    // Partner & Date
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = voucherNo,
                            onValueChange = { voucherNo = it },
                            label = { Text("Số chứng từ *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = voucherDate,
                            onValueChange = { voucherDate = it },
                            label = { Text("Ngày (Năm-Tháng-Ngày)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = partnerName,
                        onValueChange = { partnerName = it },
                        label = { Text("Khách hàng / Nhà cung cấp") },
                        trailingIcon = {
                            IconButton(onClick = { showPartnerPicker = true }) {
                                Icon(Icons.Filled.PersonSearch, contentDescription = "Chọn từ danh mục KH/NCC")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (paymentChannel == PaymentChannel.ON_CREDIT) {
                        DueDateInputSection(
                            voucherDate = voucherDate,
                            dueDate = dueDate,
                            onDueDateChange = { dueDate = it }
                        )
                    }

                    OutlinedTextField(
                        value = autoAmountText,
                        onValueChange = { autoAmountText = it.filter(Char::isDigit) },
                        label = {
                            Text(
                                if (selectedOperation.supportsVat) "Số tiền chưa thuế GTGT (VNĐ) *"
                                else "Số tiền phát sinh (VNĐ) *"
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auto_amount_input")
                    )

                    if (selectedOperation.supportsVat) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Thuế GTGT:", style = MaterialTheme.typography.labelMedium)
                            listOf(0, 5, 8, 10).forEach { rate ->
                                FilterChip(
                                    selected = autoVatRate == rate,
                                    onClick = { autoVatRate = rate },
                                    label = { Text("$rate%") }
                                )
                            }
                        }
                    }

                    if (selectedOperation.supportsCogs) {
                        OutlinedTextField(
                            value = autoCogsText,
                            onValueChange = { autoCogsText = it.filter(Char::isDigit) },
                            label = { Text("Giá vốn hàng xuất kho (VNĐ — tùy chọn)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Diễn giải nghiệp vụ *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Live Auto-Generated Journal Preview
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Xem trước Bút toán Tự động (${autoPreview.voucherType.code})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (autoPreview.cashFlowCode.isNotBlank()) {
                                    Text(
                                        text = "B03 Mã ${autoPreview.cashFlowCode}",
                                        style = LedgerCodeStyle,
                                        color = finColors.goldAccent
                                    )
                                }
                            }
                            if (autoPreview.lines.isEmpty()) {
                                Text(
                                    text = "Nhập số tiền để hệ thống tự động sinh bút toán Nợ / Có cân đối.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                autoPreview.lines.forEach { line ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Nợ ${line.debitAccount} / Có ${line.creditAccount}",
                                                style = LedgerCodeStyle,
                                                color = finColors.debit
                                            )
                                            Text(
                                                text = line.lineNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = Formatters.formatAccountingVnd(line.amount, showCurrency = true),
                                            style = LedgerNumberStyle
                                        )
                                    }
                                }
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Tổng cộng phát sinh (Nợ = Có)", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        text = Formatters.formatAccountingVnd(autoPreview.grandTotal, showCurrency = true),
                                        style = LedgerNumberStyle.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // --- MANUAL DOUBLE-ENTRY MODE ---
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val allowedTypes = if (canClosePeriod) {
                            VoucherType.entries
                        } else {
                            VoucherType.entries.filter { it != VoucherType.KC }
                        }
                        allowedTypes.forEach { vt ->
                            FilterChip(
                                selected = voucherType == vt,
                                onClick = {
                                    voucherType = vt
                                    if (existingVoucher == null) {
                                        voucherNo = "${vt.code}-$fiscalYear-%03d".format(nextSequenceNumber)
                                    }
                                },
                                label = { Text("${vt.code} • ${vt.shortLabel}") }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = voucherNo,
                            onValueChange = { voucherNo = it },
                            label = { Text("Số chứng từ *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = voucherDate,
                            onValueChange = { voucherDate = it },
                            label = { Text("Ngày (Năm-Tháng-Ngày)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Diễn giải *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = partnerName,
                            onValueChange = { partnerName = it },
                            label = { Text("Đối tượng KH/NCC") },
                            trailingIcon = {
                                IconButton(onClick = { showPartnerPicker = true }) {
                                    Icon(Icons.Filled.PersonSearch, contentDescription = "Chọn đối tượng")
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = referenceNo,
                            onValueChange = { referenceNo = it },
                            label = { Text("Số HĐ gốc") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    DueDateInputSection(
                        voucherDate = voucherDate,
                        dueDate = dueDate,
                        onDueDateChange = { dueDate = it }
                    )

                    // Cash Flow Code Override selector
                    Surface(
                        onClick = { showCashFlowPicker = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, finColors.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val cfLabel = Circular99ChartOfAccounts.cashFlowOptions
                            .firstOrNull { it.code == cashFlowCode }?.label
                            ?: "Tự động phân loại theo TK đối ứng"
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Chỉ tiêu Lưu chuyển tiền tệ (B03-DN)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(text = cfLabel, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Đổi", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Chi tiết dòng định khoản (Nợ / Có)", style = MaterialTheme.typography.titleSmall)
                        TextButton(
                            onClick = { manualLines.add(EditableLine("1121", "5111", "", "")) }
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thêm dòng")
                        }
                    }

                    manualLines.forEachIndexed { idx, line ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, finColors.subtleBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { accountPickerTarget = idx to true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Nợ: ${line.debit}", style = LedgerCodeStyle, color = finColors.debit)
                                    }
                                    OutlinedButton(
                                        onClick = { accountPickerTarget = idx to false },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Có: ${line.credit}", style = LedgerCodeStyle, color = finColors.credit)
                                    }
                                    if (manualLines.size > 1) {
                                        IconButton(onClick = { manualLines.removeAt(idx) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Xóa dòng", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = line.amountText,
                                    onValueChange = { txt ->
                                        manualLines[idx] = line.copy(amountText = txt.filter(Char::isDigit))
                                    },
                                    label = { Text("Số tiền (VNĐ) *") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = line.note,
                                    onValueChange = { txt ->
                                        manualLines[idx] = line.copy(note = txt)
                                    },
                                    label = { Text("Diễn giải dòng") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // Posting status toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Trạng thái:", style = MaterialTheme.typography.labelMedium)
                    VoucherStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.labelVi) }
                        )
                    }
                }

                if (validationError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError ?: "",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Sticky Save Bar
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Hủy")
                    }
                    Button(
                        onClick = {
                            if (voucherNo.isBlank()) {
                                validationError = "Vui lòng nhập số chứng từ."
                                return@Button
                            }
                            if (!voucherDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                                validationError = "Ngày chứng từ phải đúng định dạng Năm-Tháng-Ngày (VD: 2026-03-28)."
                                return@Button
                            }
                            val cleanDue = dueDate.trim()
                            if (cleanDue.isNotEmpty() && !cleanDue.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                                validationError = "Hạn thanh toán phải để trống hoặc đúng định dạng Năm-Tháng-Ngày (VD: 2026-04-28)."
                                return@Button
                            }
                            val finalLines: List<JournalLine>
                            val finalType: VoucherType
                            val finalCf: String
                            val finalDesc: String

                            if (editorMode == 0) {
                                finalLines = autoPreview.lines
                                finalType = autoPreview.voucherType
                                finalCf = autoPreview.cashFlowCode
                                finalDesc = description.ifBlank { selectedOperation.labelVi }
                            } else {
                                finalLines = manualLines.map {
                                    JournalLine(
                                        debitAccount = it.debit.trim(),
                                        creditAccount = it.credit.trim(),
                                        amount = Formatters.parseVndInput(it.amountText),
                                        lineNote = it.note.trim()
                                    )
                                }.filter { it.debitAccount.isNotBlank() && it.creditAccount.isNotBlank() && it.amount > 0L }
                                finalType = voucherType
                                finalCf = cashFlowCode
                                finalDesc = description.trim()
                            }

                            if (finalDesc.isBlank()) {
                                validationError = "Vui lòng nhập diễn giải nghiệp vụ."
                                return@Button
                            }
                            if (finalLines.isEmpty()) {
                                validationError = "Cần ít nhất 1 dòng định khoản hợp lệ với số tiền > 0."
                                return@Button
                            }

                            onSave(
                                AccountingVoucher(
                                    id = existingVoucher?.id ?: "",
                                    voucherNo = voucherNo.trim(),
                                    voucherType = finalType.name,
                                    voucherDate = voucherDate.trim(),
                                    dueDate = cleanDue,
                                    description = finalDesc,
                                    partnerName = partnerName.trim(),
                                    referenceNo = referenceNo.trim(),
                                    cashFlowCode = finalCf,
                                    status = status.name,
                                    totalAmount = finalLines.sumOf { it.amount },
                                    lines = finalLines
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1.6f)
                            .testTag("save_voucher_button")
                    ) {
                        Text("Ghi sổ & Cập nhật BCTC")
                    }
                }
            }
        }
    }

    // Searchable Circular 99 Account Picker Dialog
    if (accountPickerTarget != null) {
        val (lineIndex, isDebit) = accountPickerTarget!!
        AccountPickerDialog(
            title = if (isDebit) "Chọn Tài khoản Nợ (TT99)" else "Chọn Tài khoản Có (TT99)",
            accounts = accounts,
            onDismiss = { accountPickerTarget = null },
            onSelect = { acc ->
                val curr = manualLines[lineIndex]
                manualLines[lineIndex] = if (isDebit) curr.copy(debit = acc.code) else curr.copy(credit = acc.code)
                accountPickerTarget = null
            }
        )
    }

    // Partner Directory Picker Dialog
    if (showPartnerPicker) {
        PartnerPickerDialog(
            partners = partners,
            onDismiss = { showPartnerPicker = false },
            onSelect = { p ->
                partnerName = p.name
                if (paymentChannel == PaymentChannel.ON_CREDIT || dueDate.isBlank()) {
                    val computed = DebtOverdueEngine.computeDefaultDueDateIso(
                        voucherDate,
                        p.paymentTermDays.toInt()
                    )
                    if (computed.isNotBlank() && paymentChannel == PaymentChannel.ON_CREDIT) {
                        dueDate = computed
                    }
                }
                showPartnerPicker = false
            }
        )
    }

    // B03-DN Cash Flow Code Picker Dialog
    if (showCashFlowPicker) {
        AlertDialog(
            onDismissRequest = { showCashFlowPicker = false },
            title = { Text("Chọn chỉ tiêu Lưu chuyển tiền (B03-DN)") },
            text = {
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    items(Circular99ChartOfAccounts.cashFlowOptions) { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    cashFlowCode = opt.code
                                    showCashFlowPicker = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(opt.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(opt.section, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCashFlowPicker = false }) { Text("Đóng") } }
        )
    }
}

@Composable
fun AccountPickerDialog(
    title: String,
    accounts: List<LedgerAccount>,
    onDismiss: () -> Unit,
    onSelect: (LedgerAccount) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(accounts, query) {
        val q = query.trim().lowercase()
        accounts.filter { q.isEmpty() || it.code.lowercase().contains(q) || it.name.lowercase().contains(q) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Tìm mã TK (112, 215, 511)...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(filtered, key = { it.code }) { acc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(acc) }
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = acc.code,
                                style = LedgerCodeStyle,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(58.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(acc.name, style = MaterialTheme.typography.bodySmall)
                                if (acc.tt99Note.isNotBlank()) {
                                    Text(
                                        text = acc.tt99Note,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocalFinancialColors.current.goldAccent
                                    )
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } }
    )
}

@Composable
private fun PartnerPickerDialog(
    partners: List<BusinessPartner>,
    onDismiss: () -> Unit,
    onSelect: (BusinessPartner) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn Khách hàng / Nhà cung cấp") },
        text = {
            if (partners.isEmpty()) {
                Text(
                    text = "Danh mục đối tượng đang trống. Bạn có thể thêm Khách hàng/NCC trong mục Sổ sách → Đối tượng KH/NCC hoặc gõ tên trực tiếp.",
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    items(partners, key = { it.id.ifBlank { it.partnerCode } }) { p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(p) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${p.partnerCode} — ${p.name}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${p.resolvedType().labelVi} • TK ${p.defaultAccount}" +
                                        if (p.taxCode.isNotBlank()) " • MST ${p.taxCode}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } }
    )
}

@Composable
private fun DueDateInputSection(
    voucherDate: String,
    dueDate: String,
    onDueDateChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = dueDate,
            onValueChange = onDueDateChange,
            label = { Text("Hạn thanh toán công nợ (YYYY-MM-DD — tùy chọn)") },
            placeholder = { Text("Để trống = tự tính theo hạn TT của KH/NCC") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voucher_due_date_input")
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(7, 15, 30, 45, 60).forEach { days ->
                val targetIso = DebtOverdueEngine.computeDefaultDueDateIso(voucherDate, days)
                FilterChip(
                    selected = targetIso.isNotBlank() && dueDate == targetIso,
                    onClick = { if (targetIso.isNotBlank()) onDueDateChange(targetIso) },
                    label = { Text("+$days ngày", style = MaterialTheme.typography.labelSmall) }
                )
            }
            if (dueDate.isNotBlank()) {
                FilterChip(
                    selected = false,
                    onClick = { onDueDateChange("") },
                    label = { Text("Xóa hạn", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
    }
}
