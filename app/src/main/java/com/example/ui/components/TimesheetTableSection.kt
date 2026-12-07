package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AttendanceRecord
import com.example.data.model.DailyAttendanceCode
import com.example.data.model.EmployeeRecord
import com.example.domain.PayrollEngine
import com.example.ui.theme.LocalFinancialColors
import java.util.Calendar
import java.util.Locale

private val HEADER_HEIGHT = 48.dp
private val ROW_HEIGHT = 54.dp
private val FOOTER_HEIGHT = 38.dp
private val STICKY_NAME_WIDTH = 136.dp
private val DAY_CELL_WIDTH = 44.dp
private val SUMMARY_CELL_WIDTH = 48.dp

private data class CellEditTarget(
    val employee: EmployeeRecord,
    val record: AttendanceRecord,
    val day: Int
)

/**
 * Interactive Vietnamese Monthly Employee Timesheet Matrix (Bảng chấm công Mẫu 01a-LĐTL)
 * with sticky employee column, scrollable day columns (1..31), quick-paint symbol brush,
 * daily overtime entry, bulk day check-in, and direct sync to Payroll calculation.
 */
@Composable
fun MonthlyTimesheetMatrixCard(
    year: Long,
    month: Int,
    employees: List<EmployeeRecord>,
    attendanceByEmp: Map<String, AttendanceRecord>,
    canEdit: Boolean,
    canExport: Boolean,
    onSaveAttendance: (AttendanceRecord) -> Unit,
    onMarkFullMonth: () -> Unit,
    onMarkDayForAll: (Int, DailyAttendanceCode) -> Unit,
    onOpenEmployeeDetail: (EmployeeRecord, AttendanceRecord) -> Unit,
    onExportTimesheet: () -> Unit
) {
    val financialColors = LocalFinancialColors.current
    val daysCount = remember(year, month) { PayrollEngine.daysInMonth(year, month) }
    val todayCal = remember { Calendar.getInstance() }
    val isCurrentMonth = todayCal.get(Calendar.YEAR).toLong() == year &&
        (todayCal.get(Calendar.MONTH) + 1) == month
    val todayDay = if (isCurrentMonth) todayCal.get(Calendar.DAY_OF_MONTH) else 1

    // null = tap opens DailyCellEditorDialog (symbol + OT hours); non-null = 1-tap quick paint brush
    var activeBrush by remember { mutableStateOf<DailyAttendanceCode?>(null) }
    var editingCell by remember { mutableStateOf<CellEditTarget?>(null) }
    var bulkDayTarget by remember { mutableStateOf<Int?>(null) }

    val horizontalScroll = rememberScrollState()

    val recordsByEmp = remember(employees, attendanceByEmp, year, month) {
        employees.associate { emp ->
            emp.id to (attendanceByEmp[emp.id] ?: PayrollEngine.defaultAttendance(emp.id, year, month))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Header & Quick Action Bar
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, financialColors.subtleBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = "Bảng chấm công tháng",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Bảng chấm công T$month/$year",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Mẫu 01a-LĐTL • $daysCount ngày • Chạm ô ngày để chấm công & giờ OT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (canExport) {
                        OutlinedButton(
                            onClick = onExportTimesheet,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("export_timesheet_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Xuất bảng chấm công",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Xuất file", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (canEdit) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { bulkDayTarget = todayDay },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("timesheet_mark_today_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Today,
                                contentDescription = "Chấm công hôm nay",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isCurrentMonth) "Chấm hôm nay ($todayDay/$month)" else "Chấm theo ngày",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        FilledTonalButton(
                            onClick = onMarkFullMonth,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("timesheet_mark_full_month_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Chấm đủ công cả tháng",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Chấm đủ công T$month", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    // Quick-Paint Symbol Brush Strip
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TouchApp,
                                contentDescription = "Chế độ chấm nhanh",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (activeBrush == null) {
                                    "Chế độ: Chạm ô để chọn ký hiệu & nhập giờ OT"
                                } else {
                                    "Chấm nhanh: Đang chọn \"${activeBrush!!.shortSymbol}\" — chạm ô ngày để đánh dấu ngay"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = activeBrush == null,
                                onClick = { activeBrush = null },
                                label = { Text("Chi tiết + OT", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("brush_mode_detail")
                            )
                            DailyAttendanceCode.entries.forEach { code ->
                                val style = codeChipColors(code)
                                val selected = activeBrush == code
                                FilterChip(
                                    selected = selected,
                                    onClick = { activeBrush = if (selected) null else code },
                                    label = {
                                        Text(
                                            text = "${code.shortSymbol} ${shortLabelVi(code)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = style.bg,
                                        selectedLabelColor = style.fg
                                    ),
                                    modifier = Modifier.testTag("brush_mode_${code.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Scrollable Monthly Matrix Table (Sticky Name Column + Horizontally Scrollable Days 1..31 + Totals)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, financialColors.subtleBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("timesheet_matrix_card")
        ) {
            val borderCol = financialColors.subtleBorder
            val headerBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            val footerBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            val sundayHeaderBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
            val sundayCellBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.14f)

            Row(modifier = Modifier.fillMaxWidth()) {
                // LEFT STICKY COLUMN: Employee Name + Total Days
                Column(
                    modifier = Modifier
                        .width(STICKY_NAME_WIDTH)
                        .border(0.5.dp, borderCol)
                ) {
                    // Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HEADER_HEIGHT)
                            .background(headerBg)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Column {
                            Text(
                                text = "Nhân viên",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${employees.size} nhân sự",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                            )
                        }
                    }

                    // Employee Rows
                    employees.forEach { emp ->
                        val rec = recordsByEmp[emp.id]!!
                        HorizontalDivider(thickness = 0.5.dp, color = borderCol)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(ROW_HEIGHT)
                                .clickable(enabled = canEdit) { onOpenEmployeeDetail(emp, rec) }
                                .padding(start = 8.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = emp.fullName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${emp.employeeCode} • ${formatCompactDays(rec.workedDays)}c",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (canEdit) {
                                IconButton(
                                    onClick = { onOpenEmployeeDetail(emp, rec) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Chi tiết công & phụ cấp ${emp.fullName}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Footer
                    HorizontalDivider(thickness = 0.5.dp, color = borderCol)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(FOOTER_HEIGHT)
                            .background(footerBg)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "Tổng đi làm",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // RIGHT HORIZONTALLY SCROLLABLE GRID: Days 1..daysCount + Summary Columns
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScroll)
                ) {
                    // Header Row (Days 1..daysCount + 4 Summary Columns)
                    Row(modifier = Modifier.height(HEADER_HEIGHT)) {
                        for (day in 1..daysCount) {
                            val isSun = PayrollEngine.isSunday(year, month, day)
                            val isToday = isCurrentMonth && day == todayDay
                            val weekday = PayrollEngine.dayOfWeekShortVi(year, month, day)
                            val bg = when {
                                isToday -> MaterialTheme.colorScheme.primary
                                isSun -> sundayHeaderBg
                                else -> headerBg
                            }
                            val txtColor = when {
                                isToday -> MaterialTheme.colorScheme.onPrimary
                                isSun -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            }
                            Box(
                                modifier = Modifier
                                    .width(DAY_CELL_WIDTH)
                                    .height(HEADER_HEIGHT)
                                    .background(bg)
                                    .border(0.5.dp, borderCol)
                                    .clickable(enabled = canEdit) { bulkDayTarget = day }
                                    .testTag("timesheet_day_header_$day"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "%02d".format(day),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = txtColor
                                    )
                                    Text(
                                        text = weekday,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = txtColor.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                        SummaryHeaderCell("Công", headerBg, borderCol)
                        SummaryHeaderCell("Phép", headerBg, borderCol)
                        SummaryHeaderCell("KL", headerBg, borderCol)
                        SummaryHeaderCell("OT(h)", headerBg, borderCol)
                    }

                    // Employee Data Rows
                    employees.forEach { emp ->
                        val rec = recordsByEmp[emp.id]!!
                        HorizontalDivider(thickness = 0.5.dp, color = borderCol)
                        Row(modifier = Modifier.height(ROW_HEIGHT)) {
                            for (day in 1..daysCount) {
                                val isSun = PayrollEngine.isSunday(year, month, day)
                                val mark = rec.markForDay(day)
                                val otHours = rec.overtimeForDay(day)
                                val cellBg = if (isSun) sundayCellBg else Color.Transparent

                                Box(
                                    modifier = Modifier
                                        .width(DAY_CELL_WIDTH)
                                        .height(ROW_HEIGHT)
                                        .background(cellBg)
                                        .border(0.5.dp, borderCol)
                                        .clickable(enabled = canEdit) {
                                            val brush = activeBrush
                                            if (brush != null) {
                                                val updated = PayrollEngine.applyDailyCellChange(
                                                    record = rec,
                                                    day = day,
                                                    code = brush
                                                )
                                                onSaveAttendance(updated)
                                            } else {
                                                editingCell = CellEditTarget(emp, rec, day)
                                            }
                                        }
                                        .testTag("ts_cell_${emp.employeeCode}_$day"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        if (mark != null) {
                                            val style = codeChipColors(mark)
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(style.bg)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = mark.shortSymbol,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = style.fg
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = "·",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            )
                                        }

                                        if (otHours > 0.0) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "+${formatCompactDays(otHours)}h",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = financialColors.warning,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            // Summary Totals for Employee
                            SummaryValueCell(
                                value = formatCompactDays(rec.workedDays),
                                color = MaterialTheme.colorScheme.primary,
                                bold = true,
                                borderCol = borderCol
                            )
                            SummaryValueCell(
                                value = formatCompactDays(rec.paidLeaveDays),
                                color = financialColors.info,
                                bold = rec.paidLeaveDays > 0.0,
                                borderCol = borderCol
                            )
                            SummaryValueCell(
                                value = formatCompactDays(rec.unpaidLeaveDays),
                                color = if (rec.unpaidLeaveDays > 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                bold = rec.unpaidLeaveDays > 0.0,
                                borderCol = borderCol
                            )
                            SummaryValueCell(
                                value = formatCompactDays(rec.totalOvertimeHours),
                                color = if (rec.totalOvertimeHours > 0.0) financialColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                bold = rec.totalOvertimeHours > 0.0,
                                borderCol = borderCol
                            )
                        }
                    }

                    // Footer Row: Daily Present Headcount + Monthly Grand Totals
                    HorizontalDivider(thickness = 0.5.dp, color = borderCol)
                    Row(
                        modifier = Modifier
                            .height(FOOTER_HEIGHT)
                            .background(footerBg)
                    ) {
                        for (day in 1..daysCount) {
                            val dayPresent = employees.sumOf { emp ->
                                val mark = recordsByEmp[emp.id]?.markForDay(day)
                                mark?.workDayWeight ?: 0.0
                            }
                            Box(
                                modifier = Modifier
                                    .width(DAY_CELL_WIDTH)
                                    .height(FOOTER_HEIGHT)
                                    .border(0.5.dp, borderCol),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (dayPresent > 0.0) formatCompactDays(dayPresent) else "-",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (dayPresent > 0.0) FontWeight.Bold else FontWeight.Normal,
                                    color = if (dayPresent > 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        val sumWorked = employees.sumOf { recordsByEmp[it.id]?.workedDays ?: 0.0 }
                        val sumPaidLeave = employees.sumOf { recordsByEmp[it.id]?.paidLeaveDays ?: 0.0 }
                        val sumUnpaidLeave = employees.sumOf { recordsByEmp[it.id]?.unpaidLeaveDays ?: 0.0 }
                        val sumOt = employees.sumOf { recordsByEmp[it.id]?.totalOvertimeHours ?: 0.0 }

                        FooterSummaryCell(formatCompactDays(sumWorked), MaterialTheme.colorScheme.primary, borderCol)
                        FooterSummaryCell(formatCompactDays(sumPaidLeave), financialColors.info, borderCol)
                        FooterSummaryCell(formatCompactDays(sumUnpaidLeave), MaterialTheme.colorScheme.error, borderCol)
                        FooterSummaryCell(formatCompactDays(sumOt), financialColors.warning, borderCol)
                    }
                }
            }
        }

        // 3. Compact Legend Footer
        Text(
            text = "Ký hiệu: X = Đủ công (1,0) • ½ = Nửa công (0,5) • P = Phép năm • L = Nghỉ lễ • CT = Công tác • KL = Không lương • — = Nghỉ tuần. Chạm tiêu đề ngày để chấm hàng loạt.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    // Dialog 1: Edit single day cell (Symbol + Daily OT hours)
    editingCell?.let { target ->
        DailyCellEditorDialog(
            employee = target.employee,
            record = target.record,
            day = target.day,
            onDismiss = { editingCell = null },
            onSave = { code, otHours ->
                val updated = PayrollEngine.applyDailyCellChange(
                    record = target.record,
                    day = target.day,
                    code = code,
                    overtimeHours = otHours
                )
                onSaveAttendance(updated)
                editingCell = null
            }
        )
    }

    // Dialog 2: Bulk mark all active employees for a specific day
    bulkDayTarget?.let { targetDay ->
        BulkDayAttendanceDialog(
            year = year,
            month = month,
            day = targetDay,
            employeeCount = employees.size,
            onDismiss = { bulkDayTarget = null },
            onApply = { selectedCode ->
                onMarkDayForAll(targetDay, selectedCode)
                bulkDayTarget = null
            }
        )
    }
}

@Composable
private fun SummaryHeaderCell(label: String, bg: Color, borderCol: Color) {
    Box(
        modifier = Modifier
            .width(SUMMARY_CELL_WIDTH)
            .height(HEADER_HEIGHT)
            .background(bg)
            .border(0.5.dp, borderCol),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SummaryValueCell(value: String, color: Color, bold: Boolean, borderCol: Color) {
    Box(
        modifier = Modifier
            .width(SUMMARY_CELL_WIDTH)
            .height(ROW_HEIGHT)
            .border(0.5.dp, borderCol),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = color,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun FooterSummaryCell(value: String, color: Color, borderCol: Color) {
    Box(
        modifier = Modifier
            .width(SUMMARY_CELL_WIDTH)
            .height(FOOTER_HEIGHT)
            .border(0.5.dp, borderCol),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun DailyCellEditorDialog(
    employee: EmployeeRecord,
    record: AttendanceRecord,
    day: Int,
    onDismiss: () -> Unit,
    onSave: (DailyAttendanceCode?, Double) -> Unit
) {
    val monthInt = record.month.toInt()
    val weekdayFull = remember(record.year, monthInt, day) {
        PayrollEngine.dayOfWeekFullVi(record.year, monthInt, day)
    }
    val isSun = remember(record.year, monthInt, day) {
        PayrollEngine.isSunday(record.year, monthInt, day)
    }

    var selectedCode by remember(record, day) {
        mutableStateOf(
            record.markForDay(day) ?: if (isSun) DailyAttendanceCode.OFF else DailyAttendanceCode.X
        )
    }
    var otInput by remember(record, day) {
        val existingOt = record.overtimeForDay(day)
        mutableStateOf(if (existingOt > 0.0) formatCompactDays(existingOt) else "0")
    }

    val effectiveAgreedRate = record.agreedOvertimeHourlyRate.takeIf { it > 0L } ?: employee.overtimeHourlyRate
    val otRateNote = when {
        effectiveAgreedRate > 0L -> "Đơn giá tăng ca thỏa thuận: ${Formatters.formatAccountingVnd(effectiveAgreedRate)} đ/giờ"
        selectedCode == DailyAttendanceCode.L -> "Tăng ca ngày lễ: tính hệ số 300% lương giờ"
        isSun -> "Tăng ca Chủ Nhật: tính hệ số 200% lương giờ"
        else -> "Tăng ca ngày thường: tính hệ số 150% lương giờ"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Chấm công ngày %02d/%02d/%d".format(day, monthInt, record.year),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "$weekdayFull • ${employee.employeeCode} — ${employee.fullName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Chọn ký hiệu chấm công",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                val codes = DailyAttendanceCode.entries
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    codes.chunked(2).forEach { rowCodes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowCodes.forEach { code ->
                                val isSel = selectedCode == code
                                val style = codeChipColors(code)
                                Surface(
                                    onClick = { selectedCode = code },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) style.bg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    border = BorderStroke(
                                        width = if (isSel) 1.5.dp else 1.dp,
                                        color = if (isSel) style.fg else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("day_code_option_${code.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(style.bg)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = code.shortSymbol,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = style.fg
                                            )
                                        }
                                        Text(
                                            text = shortLabelVi(code),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (rowCodes.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = otInput,
                    onValueChange = { raw ->
                        val cleaned = raw.replace(',', '.').filter { it.isDigit() || it == '.' }.take(5)
                        otInput = cleaned
                    },
                    label = { Text("Giờ tăng ca ngày này (giờ)") },
                    supportingText = { Text(otRateNote) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_ot_hours_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.0, 1.0, 2.0, 3.0, 4.0).forEach { hrs ->
                        val currentVal = otInput.toDoubleOrNull() ?: 0.0
                        FilterChip(
                            selected = currentVal == hrs,
                            onClick = { otInput = formatCompactDays(hrs) },
                            label = { Text("${formatCompactDays(hrs)}h") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedOt = (otInput.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceIn(0.0, 16.0)
                    onSave(selectedCode, parsedOt)
                },
                modifier = Modifier.testTag("save_daily_cell_button")
            ) {
                Text("Lưu ngày $day")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onSave(null, 0.0) }) {
                    Text("Xóa ô")
                }
                TextButton(onClick = onDismiss) {
                    Text("Hủy")
                }
            }
        }
    )
}

@Composable
private fun BulkDayAttendanceDialog(
    year: Long,
    month: Int,
    day: Int,
    employeeCount: Int,
    onDismiss: () -> Unit,
    onApply: (DailyAttendanceCode) -> Unit
) {
    val weekdayFull = PayrollEngine.dayOfWeekFullVi(year, month, day)
    val isSun = PayrollEngine.isSunday(year, month, day)
    var selected by remember(day) {
        mutableStateOf(if (isSun) DailyAttendanceCode.OFF else DailyAttendanceCode.X)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Chấm công hàng loạt ngày %02d/%02d/%d".format(day, month, year),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "$weekdayFull • Áp dụng cho toàn bộ $employeeCount nhân viên đang làm việc",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    DailyAttendanceCode.X,
                    DailyAttendanceCode.HALF,
                    DailyAttendanceCode.L,
                    DailyAttendanceCode.CT,
                    DailyAttendanceCode.OFF
                ).forEach { code ->
                    val isSel = selected == code
                    val style = codeChipColors(code)
                    Surface(
                        onClick = { selected = code },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) style.bg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            width = if (isSel) 1.5.dp else 1.dp,
                            color = if (isSel) style.fg else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bulk_day_option_${code.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(style.bg)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = code.shortSymbol,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = style.fg
                                )
                            }
                            Text(
                                text = code.labelVi,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(selected) },
                modifier = Modifier.testTag("confirm_bulk_day_button")
            ) {
                Text("Áp dụng ngày $day")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

private data class CodeVisualStyle(val bg: Color, val fg: Color)

private fun codeChipColors(code: DailyAttendanceCode): CodeVisualStyle = when (code) {
    DailyAttendanceCode.X -> CodeVisualStyle(Color(0xFFD8F3DC), Color(0xFF1B5E20))
    DailyAttendanceCode.HALF -> CodeVisualStyle(Color(0xFFFFF3CD), Color(0xFF9A5B00))
    DailyAttendanceCode.P -> CodeVisualStyle(Color(0xFFDCEEFF), Color(0xFF0D47A1))
    DailyAttendanceCode.L -> CodeVisualStyle(Color(0xFFEDE7F6), Color(0xFF4A148C))
    DailyAttendanceCode.CT -> CodeVisualStyle(Color(0xFFE0F7FA), Color(0xFF006064))
    DailyAttendanceCode.KL -> CodeVisualStyle(Color(0xFFFFEBEE), Color(0xFFB71C1C))
    DailyAttendanceCode.OFF -> CodeVisualStyle(Color(0xFFECEFF1), Color(0xFF546E7A))
}

private fun shortLabelVi(code: DailyAttendanceCode): String = when (code) {
    DailyAttendanceCode.X -> "Đủ công"
    DailyAttendanceCode.HALF -> "Nửa công"
    DailyAttendanceCode.P -> "Phép năm"
    DailyAttendanceCode.L -> "Nghỉ lễ"
    DailyAttendanceCode.CT -> "Công tác"
    DailyAttendanceCode.KL -> "Không lương"
    DailyAttendanceCode.OFF -> "Nghỉ tuần"
}

private fun formatCompactDays(value: Double): String =
    if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", value).replace('.', ',')
    }
