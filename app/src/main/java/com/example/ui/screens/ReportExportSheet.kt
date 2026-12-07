package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ReportExportEngine
import com.example.domain.ReportExportFormat
import com.example.domain.ReportExportScope
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportExportSheet(
    data: AccountingDashboardModel,
    initialScope: ReportExportScope = ReportExportScope.FULL_PACKAGE,
    initialFormat: ReportExportFormat = ReportExportFormat.EXCEL,
    onDismiss: () -> Unit,
    onSaveToDevice: (ReportExportFormat, ReportExportScope) -> Unit,
    onShareFile: (ReportExportFormat, ReportExportScope) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val finColors = LocalFinancialColors.current

    var selectedFormat by remember(initialFormat) { mutableStateOf(initialFormat) }
    var selectedScope by remember(initialScope) { mutableStateOf(initialScope) }
    val previewFileName = remember(
        data.selectedPeriod,
        data.selectedPayrollMonth,
        data.profile.fiscalYear,
        data.profile.taxCode,
        selectedFormat,
        selectedScope
    ) {
        ReportExportEngine.suggestedFileName(data, selectedFormat, selectedScope)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedScope == ReportExportScope.FULL_BACKUP) {
                            "Sao lưu Dữ liệu Kế toán Thủ công"
                        } else {
                            "Xuất Báo cáo & Sao lưu Dữ liệu"
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${data.profile.companyName} • ${data.selectedPeriod.displayLabel(data.profile.fiscalYear)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_export_sheet")) {
                    Icon(Icons.Filled.Close, contentDescription = "Đóng")
                }
            }

            Text(
                text = "1. Chọn phạm vi dữ liệu kết xuất / sao lưu",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportExportScope.entries.forEach { scope ->
                    FilterChip(
                        selected = selectedScope == scope,
                        onClick = {
                            selectedScope = scope
                            if (scope == ReportExportScope.FULL_BACKUP && selectedFormat == ReportExportFormat.PDF) {
                                selectedFormat = ReportExportFormat.JSON
                            }
                        },
                        label = {
                            Text(
                                text = scope.labelVi,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("export_scope_${scope.name.lowercase()}")
                    )
                }
            }

            if (selectedScope == ReportExportScope.FULL_BACKUP) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_summary_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Backup,
                            contentDescription = "Thông tin gói sao lưu",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Gói sao lưu toàn bộ dữ liệu doanh nghiệp",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${data.accounts.size} tài khoản • ${data.vouchers.size} chứng từ • ${data.partners.size} đối tác • ${data.products.size} sản phẩm • ${data.employees.size} nhân viên • ${data.attendanceRecords.size} bảng công",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Bao gồm đầy đủ B01-DN, B02-DN, B03-DN, CĐPS, công nợ 131/331, dự báo dòng tiền 6 tháng và liên kết ảnh Google Drive. Khuyên dùng JSON hoặc CSV để lưu trữ an toàn.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text(
                text = "2. Chọn định dạng tệp (JSON, CSV, Excel, PDF, XML)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )

            ReportExportFormat.entries.forEach { format ->
                val isSelected = selectedFormat == format
                val (icon, accentColor) = formatVisualStyle(format)
                Surface(
                    onClick = { selectedFormat = format },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else finColors.subtleBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_format_${format.extension}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = accentColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = format.titleVi,
                                tint = accentColor,
                                modifier = Modifier.padding(9.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = format.titleVi,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = format.subtitleVi,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(
                            selected = isSelected,
                            onClick = { selectedFormat = format }
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Tên tệp dự kiến:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = previewFileName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onSaveToDevice(selectedFormat, selectedScope) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_save_to_device_btn")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Lưu về máy")
                }
                Button(
                    onClick = { onShareFile(selectedFormat, selectedScope) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_share_file_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chia sẻ tệp")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private fun formatVisualStyle(format: ReportExportFormat): Pair<ImageVector, Color> = when (format) {
    ReportExportFormat.JSON -> Icons.Filled.DataObject to Color(0xFF5E35B1)
    ReportExportFormat.CSV -> Icons.Filled.GridOn to Color(0xFF00796B)
    ReportExportFormat.EXCEL -> Icons.Filled.TableView to Color(0xFF1B7F4C)
    ReportExportFormat.PDF -> Icons.Filled.PictureAsPdf to Color(0xFFC62828)
    ReportExportFormat.XML -> Icons.Filled.Code to Color(0xFF1565C0)
}
