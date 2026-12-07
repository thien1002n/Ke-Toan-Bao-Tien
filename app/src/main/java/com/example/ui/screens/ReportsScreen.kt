package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ReportPeriod
import com.example.data.model.StatementLineItem
import com.example.ui.components.CashFlowForecastTab
import com.example.ui.components.Formatters
import com.example.ui.theme.LedgerCodeStyle
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel

@Composable
fun ReportsScreen(
    data: AccountingDashboardModel,
    initialTab: Int = 0,
    tabSelectionSignal: Int = 0,
    onSelectPeriod: (ReportPeriod) -> Unit,
    onRunClosing: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenPartnerDebt: () -> Unit = {}
) {
    val finColors = LocalFinancialColors.current
    var selectedReportTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 3)) } // 0 = B01-DN, 1 = B02-DN, 2 = B03-DN, 3 = Dự báo 6T
    var expandedCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tabSelectionSignal, initialTab) {
        if (tabSelectionSignal > 0) {
            selectedReportTab = initialTab.coerceIn(0, 3)
            expandedCode = null
        }
    }

    val periods = remember {
        listOf(
            ReportPeriod.FULL_YEAR,
            ReportPeriod.Q1,
            ReportPeriod.Q2,
            ReportPeriod.Q3,
            ReportPeriod.Q4
        )
    }

    val bs = data.reports.balanceSheet
    val pl = data.reports.incomeStatement
    val cf = data.reports.cashFlowStatement

    val currentLines = when (selectedReportTab) {
        0 -> bs.lines
        1 -> pl.lines
        else -> cf.lines
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header + Actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Báo cáo Tài chính Tự động",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Chuẩn Thông tư 99/2025/TT-BTC • Chạm từng dòng để xem công thức",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val perms = data.currentPermissions
            if (perms.canExportReports || perms.canClosePeriod) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (perms.canExportReports) {
                        Button(
                            onClick = onExportCsv,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_reports_csv_btn")
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Xuất Excel / PDF / XML")
                        }
                    }
                    if (perms.canClosePeriod) {
                        OutlinedButton(
                            onClick = onRunClosing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reports_run_closing_btn")
                        ) {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kết chuyển 911")
                        }
                    }
                }
            }

            if (selectedReportTab != 3) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    periods.forEach { p ->
                        FilterChip(
                            selected = data.selectedPeriod == p,
                            onClick = { onSelectPeriod(p) },
                            label = { Text(p.displayLabel(data.profile.fiscalYear), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val labels = listOf("B01-DN", "B02-DN", "B03-DN", "Dự báo 6T")
                labels.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedReportTab == idx,
                        onClick = {
                            selectedReportTab = idx
                            expandedCode = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, labels.size),
                        modifier = Modifier.testTag("report_tab_$idx")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (selectedReportTab == 3) {
            CashFlowForecastTab(
                data = data,
                onOpenPartnerDebt = onOpenPartnerDebt
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
            // Report Title & Verification Header Banner
            item {
                when (selectedReportTab) {
                    0 -> ReportVerificationBanner(
                        title = "MẪU SỐ B01-DN — BÁO CÁO TÌNH HÌNH TÀI CHÍNH",
                        subtitle = "(Thay tên gọi Bảng cân đối kế toán theo Thông tư 99/2025/TT-BTC)",
                        isVerified = bs.isBalanced,
                        verificationText = if (bs.isBalanced) {
                            "Cân đối tuyệt đối: Tổng Tài sản (270) = Tổng Nguồn vốn (440) = ${Formatters.formatAccountingVnd(bs.totalAssets, true)}"
                        } else {
                            "Đang lệch ${Formatters.formatAccountingVnd(bs.difference, true)} — Kiểm tra Số dư đầu kỳ trên Bảng CĐPS"
                        }
                    )
                    1 -> ReportVerificationBanner(
                        title = "MẪU SỐ B02-DN — KẾT QUẢ HOẠT ĐỘNG KINH DOANH",
                        subtitle = "Tự động tính từ TK Loại 5, 6, 7, 8 (tách TK 82111 & 82112 Thuế tối thiểu toàn cầu theo TT99)",
                        isVerified = true,
                        verificationText = "Doanh thu thuần: ${Formatters.formatCompactVnd(pl.netRevenue)} • LNST (Mã 60): ${Formatters.formatAccountingVnd(pl.netProfitAfterTax, true)}"
                    )
                    else -> ReportVerificationBanner(
                        title = "MẪU SỐ B03-DN — LƯU CHUYỂN TIỀN TỆ (TRỰC TIẾP)",
                        subtitle = "Phân tích tự động tài khoản đối ứng của Tiền & Tương đương tiền (111, 112, 113, 1281)",
                        isVerified = cf.matchesBalanceSheetCash,
                        verificationText = if (cf.matchesBalanceSheetCash) {
                            "Đối chiếu khớp 100%: Tiền cuối kỳ B03-DN (Mã 70) = B01-DN (Mã 110) = ${Formatters.formatAccountingVnd(cf.closingCash, true)}"
                        } else {
                            "Chênh lệch tiền cuối kỳ giữa B03-DN và B01-DN"
                        }
                    )
                }
            }

            // Column Header Strip
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mã", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
                        Text("Chỉ tiêu", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            text = if (selectedReportTab == 0) "Cuối kỳ / Đầu năm" else "Kỳ này (VNĐ)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            items(currentLines, key = { "${selectedReportTab}_${it.code}_${it.name}" }) { item ->
                val isExpanded = expandedCode == item.code
                StatementRowCard(
                    item = item,
                    showOpeningColumn = (selectedReportTab == 0),
                    isExpanded = isExpanded,
                    onToggleExpand = {
                        expandedCode = if (isExpanded) null else item.code
                    }
                )
            }
        }
        }
    }
}

@Composable
private fun ReportVerificationBanner(
    title: String,
    subtitle: String,
    isVerified: Boolean,
    verificationText: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isVerified) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (isVerified) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = (if (isVerified) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer).copy(alpha = 0.8f)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isVerified) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (isVerified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = verificationText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isVerified) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun StatementRowCard(
    item: StatementLineItem,
    showOpeningColumn: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val bgColor = when {
        item.isMajorTotal -> MaterialTheme.colorScheme.primary
        item.isSectionHeader -> MaterialTheme.colorScheme.surfaceVariant
        item.isSubTotal -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        item.isMajorTotal -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderStroke = when {
        item.isMajorTotal -> null
        item.isSubTotal -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
        else -> BorderStroke(0.75.dp, finColors.subtleBorder.copy(alpha = 0.8f))
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleExpand() }
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.code,
                    style = LedgerCodeStyle,
                    color = if (item.isMajorTotal) Color(0xFFE7BD67) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(42.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.name,
                            style = if (item.isMajorTotal || item.isSectionHeader || item.isSubTotal) {
                                MaterialTheme.typography.titleSmall
                            } else {
                                MaterialTheme.typography.bodySmall
                            },
                            fontWeight = if (item.isMajorTotal || item.isSectionHeader || item.isSubTotal) FontWeight.Bold else FontWeight.Normal,
                            color = textColor
                        )
                    }
                    if (item.tt99Highlight.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Surface(
                            color = if (item.isMajorTotal) Color.White.copy(alpha = 0.16f) else finColors.goldSurface,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = item.tt99Highlight,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.isMajorTotal) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatAccountingVnd(item.currentAmount),
                        style = LedgerNumberStyle.copy(
                            fontWeight = if (item.isMajorTotal || item.isSectionHeader || item.isSubTotal) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = when {
                            item.isMajorTotal -> Color.White
                            item.currentAmount < 0L -> finColors.credit
                            else -> textColor
                        }
                    )
                    if (showOpeningColumn) {
                        Text(
                            text = "ĐN: ${Formatters.formatAccountingVnd(item.openingAmount)}",
                            style = LedgerNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = if (item.isMajorTotal) Color(0xFFC5E6D8) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = "Xem công thức",
                    tint = if (item.isMajorTotal) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .background(
                            color = if (item.isMajorTotal) Color.Black.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Functions,
                            contentDescription = null,
                            tint = if (item.isMajorTotal) Color(0xFFE7BD67) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Công thức TT99: ${item.formula}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor
                        )
                    }

                    if (item.drilldown.isNotEmpty()) {
                        HorizontalDivider(color = textColor.copy(alpha = 0.14f))
                        item.drilldown.forEach { d ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(d.label, style = MaterialTheme.typography.labelSmall, color = textColor)
                                    Text(
                                        text = d.reference,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textColor.copy(alpha = 0.72f)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Formatters.formatAccountingVnd(d.amount),
                                    style = LedgerNumberStyle,
                                    color = textColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
