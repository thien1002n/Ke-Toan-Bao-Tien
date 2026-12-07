package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountingVoucher
import com.example.data.model.VoucherStatus
import com.example.data.model.VoucherType
import com.example.ui.components.Formatters
import com.example.ui.theme.LedgerCodeStyle
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel

@Composable
fun VouchersScreen(
    data: AccountingDashboardModel,
    onCreateVoucher: () -> Unit,
    onEditVoucher: (AccountingVoucher) -> Unit,
    onDeleteVoucher: (AccountingVoucher) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val role = data.currentRole
    val perms = data.currentPermissions
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<VoucherType?>(null) }
    var voucherToDelete by remember { mutableStateOf<AccountingVoucher?>(null) }

    val filtered = remember(data.vouchers, searchQuery, selectedType) {
        data.vouchers.filter { v ->
            val matchType = selectedType == null || v.resolvedType() == selectedType
            val q = searchQuery.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                v.voucherNo.lowercase().contains(q) ||
                v.description.lowercase().contains(q) ||
                v.partnerName.lowercase().contains(q) ||
                v.lines.any { it.debitAccount.contains(q) || it.creditAccount.contains(q) }
            matchType && matchQuery
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nhật ký Chứng từ",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "${filtered.size} chứng từ • Tổng PS: ${Formatters.formatCompactVnd(filtered.sumOf { it.totalAmount })}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!perms.canWriteVouchers) {
                        Surface(
                            color = finColors.goldSurface,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Chỉ xem",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm số chứng từ, diễn giải, đối tượng, TK...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voucher_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedType == null,
                        onClick = { selectedType = null },
                        label = { Text("Tất cả") }
                    )
                    VoucherType.entries.forEach { vt ->
                        FilterChip(
                            selected = selectedType == vt,
                            onClick = { selectedType = if (selectedType == vt) null else vt },
                            label = { Text("${vt.code} • ${vt.shortLabel}") }
                        )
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
                    Icon(
                        imageVector = Icons.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Chưa có chứng từ phù hợp",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (perms.canWriteVouchers) {
                            "Nhấn nút '+' để tạo chứng từ định khoản tự động (Mua hàng, Bán hàng, Thu chi) hoặc nhập bút toán thủ công."
                        } else {
                            "Tài khoản đang ở phân quyền ${role.labelVi}. Chưa có chứng từ phù hợp với bộ lọc."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id.ifBlank { it.voucherNo } }) { voucher ->
                        DetailedVoucherCard(
                            voucher = voucher,
                            canDelete = perms.canDeleteVouchers,
                            onClick = { onEditVoucher(voucher) },
                            onDeleteClick = { voucherToDelete = voucher }
                        )
                    }
                }
            }
        }

        if (perms.canWriteVouchers) {
            FloatingActionButton(
                onClick = onCreateVoucher,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("add_voucher_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Ghi chứng từ mới")
            }
        }
    }

    if (voucherToDelete != null) {
        val target = voucherToDelete!!
        AlertDialog(
            onDismissRequest = { voucherToDelete = null },
            title = { Text("Xóa chứng từ ${target.voucherNo}?") },
            text = {
                Text("Thao tác này sẽ xóa chứng từ khỏi sổ kế toán và tự động tính lại B01-DN, B02-DN, B03-DN.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteVoucher(target)
                        voucherToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { voucherToDelete = null }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun DetailedVoucherCard(
    voucher: AccountingVoucher,
    canDelete: Boolean,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val vType = voucher.resolvedType()
    val isDraft = voucher.resolvedStatus() == VoucherStatus.DRAFT

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, finColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = vType.code,
                            style = LedgerCodeStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = voucher.voucherNo,
                            style = LedgerCodeStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = Formatters.formatDisplayDate(voucher.voucherDate),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isDraft) {
                        Surface(
                            color = finColors.goldSurface,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Nháp",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = Formatters.formatAccountingVnd(voucher.totalAmount, showCurrency = true),
                        style = LedgerNumberStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (canDelete) {
                        IconButton(onClick = onDeleteClick, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Xóa chứng từ",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = voucher.description,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )

            if (voucher.partnerName.isNotBlank() || voucher.referenceNo.isNotBlank()) {
                Text(
                    text = listOfNotNull(
                        voucher.partnerName.takeIf { it.isNotBlank() }?.let { "Đối tượng: $it" },
                        voucher.referenceNo.takeIf { it.isNotBlank() }?.let { "CT gốc: $it" }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.7f))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                voucher.lines.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Nợ ${line.debitAccount}",
                                style = LedgerCodeStyle,
                                color = finColors.debit
                            )
                            Text(
                                text = " / ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Có ${line.creditAccount}",
                                style = LedgerCodeStyle,
                                color = finColors.credit
                            )
                            if (line.lineNote.isNotBlank()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = line.lineNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        Text(
                            text = Formatters.formatAccountingVnd(line.amount),
                            style = LedgerNumberStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VoucherReadOnlyDialog(
    voucher: AccountingVoucher,
    roleLabel: String,
    onDismiss: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val vType = voucher.resolvedType()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("${voucher.voucherNo} (${vType.shortLabel})")
                Text(
                    text = "Chế độ chỉ xem • Quyền: $roleLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Ngày chứng từ: ${Formatters.formatDisplayDate(voucher.voucherDate)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = voucher.description,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (voucher.partnerName.isNotBlank()) {
                    Text(
                        text = "Đối tượng: ${voucher.partnerName}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (voucher.referenceNo.isNotBlank()) {
                    Text(
                        text = "Chứng từ gốc: ${voucher.referenceNo}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                HorizontalDivider()
                voucher.lines.forEach { line ->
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
                            if (line.lineNote.isNotBlank()) {
                                Text(
                                    text = line.lineNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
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
                    Text("Tổng cộng phát sinh", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = Formatters.formatAccountingVnd(voucher.totalAmount, showCurrency = true),
                        style = LedgerNumberStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}
