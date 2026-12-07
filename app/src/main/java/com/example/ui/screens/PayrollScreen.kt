package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceRecord
import com.example.data.model.DailyAttendanceCode
import com.example.data.model.EmployeePayrollLine
import com.example.data.model.EmployeeRecord
import com.example.data.model.InsuranceContributionMode
import com.example.data.model.MonthlyPayrollSummary
import com.example.domain.PayrollEngine
import com.example.ui.components.Formatters
import com.example.ui.components.MonthlyTimesheetMatrixCard
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel
import java.util.Locale

private enum class PaymentActionKind {
    SALARY_PAYMENT,
    INSURANCE_REMITTANCE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayrollScreen(
    data: AccountingDashboardModel,
    onSelectPayrollMonth: (Int) -> Unit,
    onSaveEmployee: (EmployeeRecord) -> Unit,
    onDeleteEmployee: (EmployeeRecord) -> Unit,
    onSaveAttendance: (AttendanceRecord) -> Unit,
    onMarkFullAttendance: () -> Unit,
    onMarkDayForAll: (Int, DailyAttendanceCode) -> Unit = { _, _ -> },
    onExportTimesheet: () -> Unit = {},
    onLoadSampleEmployees: () -> Unit,
    onApplyInsuranceModeToAll: (InsuranceContributionMode) -> Unit = {},
    onPostPayrollAccrual: () -> Unit,
    onPostSalaryPayment: (Boolean) -> Unit,
    onPostInsuranceRemittance: (Boolean) -> Unit
) {
    var activeSubTab by remember { mutableIntStateOf(0) }
    var timesheetViewMode by remember { mutableIntStateOf(0) } // 0 = Bảng chấm công ngày, 1 = Danh sách thẻ
    var showEmployeeDialog by remember { mutableStateOf(false) }
    var editingEmployee by remember { mutableStateOf<EmployeeRecord?>(null) }
    var deletingEmployee by remember { mutableStateOf<EmployeeRecord?>(null) }
    var editingAttendancePair by remember { mutableStateOf<Pair<EmployeeRecord, AttendanceRecord>?>(null) }
    var pendingPaymentAction by remember { mutableStateOf<PaymentActionKind?>(null) }

    val perms = data.currentPermissions
    val summary = data.monthlyPayroll
    val activeEmployees = remember(data.employees) { data.employees.filter { it.active } }
    val attendanceByEmp = remember(data.attendanceRecords, data.profile.fiscalYear, data.selectedPayrollMonth) {
        data.attendanceRecords
            .filter { it.year == data.profile.fiscalYear && it.month == data.selectedPayrollMonth.toLong() }
            .associateBy { it.employeeId }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Chấm công, BHXH & Tính lương",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tháng ${data.selectedPayrollMonth}/${data.profile.fiscalYear} • ${activeEmployees.size} nhân sự đang làm việc • Tổng chi phí: ${Formatters.formatCompactVnd(summary.totalCompanyCost)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..12).forEach { m ->
                        FilterChip(
                            selected = data.selectedPayrollMonth == m,
                            onClick = { onSelectPayrollMonth(m) },
                            label = { Text("T$m") },
                            modifier = Modifier.testTag("payroll_month_chip_$m")
                        )
                    }
                }
            }

            item {
                val tabs = listOf("Chấm công", "Bảng lương", "Nhân sự & BHXH")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { idx, title ->
                        SegmentedButton(
                            selected = activeSubTab == idx,
                            onClick = { activeSubTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                            modifier = Modifier.testTag("payroll_subtab_$idx")
                        ) {
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            when (activeSubTab) {
                0 -> {
                    if (activeEmployees.isEmpty()) {
                        item {
                            EmptyPayrollRosterCard(
                                canWritePartners = perms.canWritePartners,
                                onAddEmployee = {
                                    editingEmployee = null
                                    showEmployeeDialog = true
                                },
                                onLoadSampleEmployees = onLoadSampleEmployees
                            )
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = timesheetViewMode == 0,
                                    onClick = { timesheetViewMode = 0 },
                                    label = { Text("Bảng chấm công ngày") },
                                    modifier = Modifier.testTag("timesheet_view_matrix_chip")
                                )
                                FilterChip(
                                    selected = timesheetViewMode == 1,
                                    onClick = { timesheetViewMode = 1 },
                                    label = { Text("Danh sách rút gọn") },
                                    modifier = Modifier.testTag("timesheet_view_cards_chip")
                                )
                            }
                        }

                        if (timesheetViewMode == 0) {
                            item {
                                MonthlyTimesheetMatrixCard(
                                    year = data.profile.fiscalYear,
                                    month = data.selectedPayrollMonth,
                                    employees = activeEmployees,
                                    attendanceByEmp = attendanceByEmp,
                                    canEdit = perms.canWriteVouchers,
                                    canExport = perms.canExportReports,
                                    onSaveAttendance = onSaveAttendance,
                                    onMarkFullMonth = onMarkFullAttendance,
                                    onMarkDayForAll = onMarkDayForAll,
                                    onOpenEmployeeDetail = { emp, rec ->
                                        if (perms.canWriteVouchers) {
                                            editingAttendancePair = emp to rec
                                        }
                                    },
                                    onExportTimesheet = onExportTimesheet
                                )
                            }
                        } else {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Chấm công T${data.selectedPayrollMonth}/${data.profile.fiscalYear}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (perms.canWriteVouchers) {
                                        FilledTonalButton(
                                            onClick = onMarkFullAttendance,
                                            modifier = Modifier.testTag("mark_full_attendance_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "Chấm đủ công tháng",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Chấm đủ công")
                                        }
                                    }
                                }
                            }

                            items(activeEmployees, key = { "att_${it.id}" }) { emp ->
                                val record = attendanceByEmp[emp.id]
                                    ?: PayrollEngine.defaultAttendance(emp.id, data.profile.fiscalYear, data.selectedPayrollMonth)
                                val savedInDb = attendanceByEmp.containsKey(emp.id)
                                AttendanceEmployeeCard(
                                    employee = emp,
                                    record = record,
                                    isSaved = savedInDb,
                                    canEdit = perms.canWriteVouchers,
                                    onQuickAdjustDays = { delta ->
                                        val updated = record.copy(
                                            workedDays = (record.workedDays + delta).coerceIn(0.0, 31.0)
                                        )
                                        onSaveAttendance(updated)
                                    },
                                    onOpenDetail = {
                                        if (perms.canWriteVouchers) {
                                            editingAttendancePair = emp to record
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        PayrollHeroSummaryCard(summary = summary)
                    }

                    if (activeEmployees.isNotEmpty() && perms.canWritePartners) {
                        item {
                            PayrollInsuranceModeBar(
                                employees = activeEmployees,
                                onSelectMode = onApplyInsuranceModeToAll
                            )
                        }
                    }

                    if (summary.lines.isNotEmpty() && perms.canWriteVouchers) {
                        item {
                            PayrollAutoPostingCard(
                                month = data.selectedPayrollMonth,
                                year = data.profile.fiscalYear,
                                onPostAccrual = onPostPayrollAccrual,
                                onRequestSalaryPayment = { pendingPaymentAction = PaymentActionKind.SALARY_PAYMENT },
                                onRequestInsuranceRemittance = { pendingPaymentAction = PaymentActionKind.INSURANCE_REMITTANCE }
                            )
                        }
                    }

                    if (summary.lines.isEmpty()) {
                        item {
                            EmptyPayrollRosterCard(
                                canWritePartners = perms.canWritePartners,
                                onAddEmployee = {
                                    editingEmployee = null
                                    showEmployeeDialog = true
                                },
                                onLoadSampleEmployees = onLoadSampleEmployees
                            )
                        }
                    } else {
                        item {
                            Text(
                                text = "Chi tiết phiếu lương từng nhân viên (${summary.lines.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        items(summary.lines, key = { "pay_${it.employee.id}" }) { line ->
                            EmployeePayslipCard(line = line)
                        }
                    }
                }

                else -> {
                    item {
                        SocialInsuranceSummaryCard(
                            summary = summary,
                            employees = data.employees,
                            canEditPolicy = perms.canWritePartners,
                            onApplyModeToAll = onApplyInsuranceModeToAll
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Danh sách nhân sự (${data.employees.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (perms.canWritePartners) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (data.employees.isEmpty()) {
                                        OutlinedButton(
                                            onClick = onLoadSampleEmployees,
                                            modifier = Modifier.testTag("load_sample_employees_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = "Nạp 4 NV mẫu",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("4 NV mẫu")
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            editingEmployee = null
                                            showEmployeeDialog = true
                                        },
                                        modifier = Modifier.testTag("add_employee_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PersonAdd,
                                            contentDescription = "Thêm nhân viên",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Thêm NV")
                                    }
                                }
                            }
                        }
                    }

                    if (data.employees.isEmpty()) {
                        item {
                            EmptyPayrollRosterCard(
                                canWritePartners = perms.canWritePartners,
                                onAddEmployee = {
                                    editingEmployee = null
                                    showEmployeeDialog = true
                                },
                                onLoadSampleEmployees = onLoadSampleEmployees
                            )
                        }
                    } else {
                        items(data.employees, key = { "emp_${it.id}" }) { emp ->
                            EmployeeRosterCard(
                                employee = emp,
                                canEdit = perms.canWritePartners,
                                canDelete = perms.canDeletePartners,
                                onEdit = {
                                    editingEmployee = emp
                                    showEmployeeDialog = true
                                },
                                onDelete = { deletingEmployee = emp }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showEmployeeDialog) {
        EmployeeFormDialog(
            existing = editingEmployee,
            nextSeq = data.employees.size + 1,
            onDismiss = {
                showEmployeeDialog = false
                editingEmployee = null
            },
            onSave = { emp ->
                onSaveEmployee(emp)
                showEmployeeDialog = false
                editingEmployee = null
            }
        )
    }

    editingAttendancePair?.let { (emp, rec) ->
        AttendanceEditDialog(
            employee = emp,
            existing = rec,
            onDismiss = { editingAttendancePair = null },
            onSave = { updated ->
                onSaveAttendance(updated)
                editingAttendancePair = null
            }
        )
    }

    deletingEmployee?.let { emp ->
        AlertDialog(
            onDismissRequest = { deletingEmployee = null },
            title = { Text("Xóa hồ sơ nhân viên?") },
            text = {
                Text("Bạn có chắc muốn xóa nhân viên ${emp.employeeCode} — ${emp.fullName} khỏi danh sách không?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteEmployee(emp)
                        deletingEmployee = null
                    }
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingEmployee = null }) {
                    Text("Hủy")
                }
            }
        )
    }

    pendingPaymentAction?.let { actionKind ->
        val isSalary = actionKind == PaymentActionKind.SALARY_PAYMENT
        val amount = if (isSalary) summary.totalNetSalary else summary.totalAllInsurancePayable
        AlertDialog(
            onDismissRequest = { pendingPaymentAction = null },
            title = {
                Text(
                    if (isSalary) {
                        "Lập chứng từ chi trả lương T${data.selectedPayrollMonth}"
                    } else {
                        "Lập chứng từ nộp BHXH & KPCĐ T${data.selectedPayrollMonth}"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isSalary) {
                            "Số tiền chi trả (Nợ TK 334): ${Formatters.formatAccountingVnd(amount, true)}. Chọn hình thức thanh toán để tự động ghi sổ Thông tư 99 (Mã LCTT 03):"
                        } else {
                            "Số tiền nộp cơ quan BHXH (Nợ TK 3383, 3384, 3386, 3382): ${Formatters.formatAccountingVnd(amount, true)}. Chọn tài khoản thanh toán:"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSalary) onPostSalaryPayment(true) else onPostInsuranceRemittance(true)
                        pendingPaymentAction = null
                    },
                    modifier = Modifier.testTag("confirm_pay_bank_button")
                ) {
                    Text("Chuyển khoản (TK 1121)")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { pendingPaymentAction = null }) {
                        Text("Hủy")
                    }
                    FilledTonalButton(
                        onClick = {
                            if (isSalary) onPostSalaryPayment(false) else onPostInsuranceRemittance(false)
                            pendingPaymentAction = null
                        },
                        modifier = Modifier.testTag("confirm_pay_cash_button")
                    ) {
                        Text("Tiền mặt (1111)")
                    }
                }
            }
        )
    }
}

@Composable
private fun EmptyPayrollRosterCard(
    canWritePartners: Boolean,
    onAddEmployee: () -> Unit,
    onLoadSampleEmployees: () -> Unit
) {
    val financialColors = LocalFinancialColors.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, financialColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Schedule,
                contentDescription = "Chưa có dữ liệu nhân sự",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "Chưa có danh sách nhân viên",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Thêm hồ sơ nhân viên cùng mức lương cơ bản & mức đóng BHXH để chấm công, tính lương và tự động hạch toán vào sổ Thông tư 99.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (canWritePartners) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onAddEmployee,
                        modifier = Modifier.testTag("empty_add_employee_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Thêm nhân viên",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Thêm nhân viên")
                    }
                    OutlinedButton(
                        onClick = onLoadSampleEmployees,
                        modifier = Modifier.testTag("empty_load_sample_employees_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Nạp 4 nhân viên mẫu",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nạp 4 NV mẫu")
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceEmployeeCard(
    employee: EmployeeRecord,
    record: AttendanceRecord,
    isSaved: Boolean,
    canEdit: Boolean,
    onQuickAdjustDays: (Double) -> Unit,
    onOpenDetail: () -> Unit
) {
    val financialColors = LocalFinancialColors.current
    val dept = employee.resolvedDepartment()
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, financialColors.subtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canEdit, onClick = onOpenDetail)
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${employee.employeeCode} • ${employee.fullName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${employee.position.ifBlank { dept.labelVi }} • TK ${employee.resolvedExpenseAccount()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSaved) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (isSaved) "Đã lưu công" else "Mặc định",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSaved) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Công thực tế: ${formatDayCount(record.workedDays)} / ${formatDayCount(record.standardWorkDays)} ngày",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val effectiveOtRate = record.agreedOvertimeHourlyRate.takeIf { it > 0L }
                        ?: employee.overtimeHourlyRate
                    val extras = buildList {
                        if (record.paidLeaveDays > 0.0) add("Phép: ${formatDayCount(record.paidLeaveDays)}d")
                        if (record.unpaidLeaveDays > 0.0) add("Không lương: ${formatDayCount(record.unpaidLeaveDays)}d")
                        if (record.totalOvertimeHours > 0.0) {
                            val rateSuffix = if (effectiveOtRate > 0L) {
                                " (${Formatters.formatAccountingVnd(effectiveOtRate)} đ/h)"
                            } else {
                                ""
                            }
                            add("OT: ${formatDayCount(record.totalOvertimeHours)}h$rateSuffix")
                        }
                        if (record.bonus > 0L) add("Thưởng: ${Formatters.formatCompactVnd(record.bonus)}")
                    }
                    if (extras.isNotEmpty()) {
                        Text(
                            text = extras.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = financialColors.info
                        )
                    }
                }

                if (canEdit) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onQuickAdjustDays(-0.5) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("att_minus_${employee.employeeCode}")
                        ) {
                            Text("-0,5")
                        }
                        FilledTonalButton(
                            onClick = { onQuickAdjustDays(0.5) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("att_plus_${employee.employeeCode}")
                        ) {
                            Text("+0,5")
                        }
                        IconButton(
                            onClick = onOpenDetail,
                            modifier = Modifier.testTag("att_edit_${employee.employeeCode}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Chỉnh sửa chấm công chi tiết"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PayrollHeroSummaryCard(summary: MonthlyPayrollSummary) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "TỔNG LƯƠNG THỰC LĨNH THÁNG ${summary.month}/${summary.year}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
            )
            Text(
                text = Formatters.formatAccountingVnd(summary.totalNetSalary, true),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HeroMetricCell(
                    label = "Tổng Gross (TK 334)",
                    value = Formatters.formatCompactVnd(summary.totalGrossSalary),
                    modifier = Modifier.weight(1f)
                )
                HeroMetricCell(
                    label = "BH NLĐ khấu trừ",
                    value = Formatters.formatCompactVnd(summary.totalEmployeeInsurance),
                    modifier = Modifier.weight(1f)
                )
                HeroMetricCell(
                    label = "Thuế TNCN (3335)",
                    value = Formatters.formatCompactVnd(summary.totalPersonalIncomeTax),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HeroMetricCell(
                    label = "BH + KPCĐ DN đóng",
                    value = Formatters.formatCompactVnd(summary.totalEmployerInsurance),
                    modifier = Modifier.weight(1f)
                )
                HeroMetricCell(
                    label = "Tổng BH nộp (338)",
                    value = Formatters.formatCompactVnd(summary.totalAllInsurancePayable),
                    modifier = Modifier.weight(1f)
                )
                HeroMetricCell(
                    label = "Tổng chi phí DN",
                    value = Formatters.formatCompactVnd(summary.totalCompanyCost),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimary
        )
    }
}

@Composable
private fun PayrollAutoPostingCard(
    month: Int,
    year: Long,
    onPostAccrual: () -> Unit,
    onRequestSalaryPayment: () -> Unit,
    onRequestInsuranceRemittance: () -> Unit
) {
    val financialColors = LocalFinancialColors.current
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountBalance,
                    contentDescription = "Định khoản tự động Thông tư 99",
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Hạch toán tự động vào sổ Thông tư 99",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tự động tạo bút toán Nợ 622/627/641/642, Có 334/3382/3383/3384/3386/3335 cho T$month/$year",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onPostAccrual,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_payroll_accrual_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.PostAdd,
                    contentDescription = "Hạch toán bảng lương và bảo hiểm",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("1. Hạch toán Bảng lương & Trích BHXH (PKT)")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onRequestSalaryPayment,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("post_salary_payment_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Payments,
                        contentDescription = "Chi trả lương thực lĩnh",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("2. Chi lương (334)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onRequestInsuranceRemittance,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("post_insurance_remittance_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.HealthAndSafety,
                        contentDescription = "Nộp bảo hiểm xã hội",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("3. Nộp BHXH (338)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun EmployeePayslipCard(line: EmployeePayrollLine) {
    var expanded by remember { mutableStateOf(false) }
    val financialColors = LocalFinancialColors.current
    val emp = line.employee
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, financialColors.subtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${emp.employeeCode} • ${emp.fullName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Công: ${formatDayCount(line.attendance.totalPaidDays)}/${formatDayCount(line.attendance.standardWorkDays)} • TK ${emp.resolvedExpenseAccount()} • Gross: ${Formatters.formatAccountingVnd(line.grossSalary)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatAccountingVnd(line.netSalary, true),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = financialColors.debit
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Thu gọn phiếu lương" else "Xem chi tiết phiếu lương",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (expanded) {
                HorizontalDivider()
                PayslipDetailRow("Lương theo ngày công", line.proratedBaseSalary)
                if (line.overtimePay > 0L) {
                    val otLabel = if (line.appliedOvertimeHourlyRate > 0L) {
                        "Lương tăng ca (${formatDayCount(line.attendance.totalOvertimeHours)}h × ${Formatters.formatAccountingVnd(line.appliedOvertimeHourlyRate)} đ/h thỏa thuận)"
                    } else {
                        "Lương làm thêm giờ (OT 150%/200%/300%)"
                    }
                    PayslipDetailRow(otLabel, line.overtimePay)
                }
                if (line.allowance > 0L) {
                    PayslipDetailRow("Phụ cấp cố định", line.allowance)
                }
                if (line.bonus > 0L) {
                    PayslipDetailRow("Thưởng KPI / Chuyên cần", line.bonus)
                }
                PayslipDetailRow("Tổng thu nhập (Gross)", line.grossSalary, bold = true)
                HorizontalDivider()
                val empMode = emp.resolvedInsuranceMode()
                if (emp.participatesInsurance && empMode == InsuranceContributionMode.EMPLOYER_FULL) {
                    Text(
                        text = "Chế độ BHXH: Doanh nghiệp đóng 100% (NLĐ đóng 0% — không trừ lương)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    PayslipDetailRow("Khấu trừ BHXH NLĐ (8%)", -line.employeeBhxh)
                    PayslipDetailRow("Khấu trừ BHYT NLĐ (1,5%)", -line.employeeBhyt)
                    PayslipDetailRow("Khấu trừ BHTN NLĐ (1%)", -line.employeeBhtn)
                }
                PayslipDetailRow(
                    "Thuế TNCN (TN tính thuế: ${Formatters.formatCompactVnd(line.taxableIncome)})",
                    -line.personalIncomeTax
                )
                if (line.advanceOrDeduction > 0L) {
                    PayslipDetailRow("Tạm ứng / Khấu trừ khác", -line.advanceOrDeduction)
                }
                PayslipDetailRow("THỰC LĨNH (NET)", line.netSalary, bold = true)
                HorizontalDivider()
                val corpLabel = if (empMode == InsuranceContributionMode.EMPLOYER_FULL) {
                    "DN đóng 100% BH (TK ${emp.resolvedExpenseAccount()})"
                } else {
                    "Phần doanh nghiệp đóng thêm (TK ${emp.resolvedExpenseAccount()})"
                }
                Text(
                    text = "$corpLabel: BHXH ${Formatters.formatAccountingVnd(line.employerBhxh)} • BHYT ${Formatters.formatAccountingVnd(line.employerBhyt)} • BHTN ${Formatters.formatAccountingVnd(line.employerBhtn)} • KPCĐ ${Formatters.formatAccountingVnd(line.employerUnionFee)} (Tổng: ${Formatters.formatAccountingVnd(line.employerTotalInsurance, true)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PayslipDetailRow(label: String, amount: Long, bold: Boolean = false) {
    val financialColors = LocalFinancialColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (amount < 0L) {
                "-${Formatters.formatAccountingVnd(-amount, true)}"
            } else {
                Formatters.formatAccountingVnd(amount, true)
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = when {
                amount < 0L -> financialColors.credit
                bold -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

@Composable
private fun EmployeeRosterCard(
    employee: EmployeeRecord,
    canEdit: Boolean,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val financialColors = LocalFinancialColors.current
    val dept = employee.resolvedDepartment()
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, financialColors.subtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canEdit, onClick = onEdit)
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${employee.employeeCode} • ${employee.fullName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${employee.position.ifBlank { dept.labelVi }} • ${dept.labelVi} (TK ${employee.resolvedExpenseAccount()})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    if (canEdit) {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Sửa nhân viên"
                            )
                        }
                    }
                    if (canDelete) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Xóa nhân viên",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Lương CB: ${Formatters.formatAccountingVnd(employee.baseSalary, true)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Đóng BH: ${Formatters.formatAccountingVnd(employee.insuranceSalary, true)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(
                    text = if (!employee.participatesInsurance) {
                        "Không BHXH"
                    } else if (employee.resolvedInsuranceMode() == InsuranceContributionMode.EMPLOYER_FULL) {
                        "DN đóng 100% BH"
                    } else {
                        "BH theo quy định NN"
                    },
                    highlighted = employee.participatesInsurance
                )
                if (employee.overtimeHourlyRate > 0L) {
                    StatusBadge(
                        text = "OT: ${Formatters.formatAccountingVnd(employee.overtimeHourlyRate)} đ/giờ",
                        highlighted = false
                    )
                }
                if (employee.socialInsuranceNo.isNotBlank()) {
                    StatusBadge(text = "Sổ BH: ${employee.socialInsuranceNo}", highlighted = false)
                }
                if (employee.dependentsCount > 0L) {
                    StatusBadge(text = "${employee.dependentsCount} NPT", highlighted = false)
                }
                if (!employee.active) {
                    StatusBadge(text = "Đã nghỉ việc", highlighted = false)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PayrollInsuranceModeBar(
    employees: List<EmployeeRecord>,
    onSelectMode: (InsuranceContributionMode) -> Unit
) {
    val financialColors = LocalFinancialColors.current
    val insured = employees.filter { it.participatesInsurance }
    val allFull = insured.isNotEmpty() && insured.all { it.resolvedInsuranceMode() == InsuranceContributionMode.EMPLOYER_FULL }
    val allStatutory = insured.isNotEmpty() && insured.all { it.resolvedInsuranceMode() == InsuranceContributionMode.STATUTORY }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, financialColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.HealthAndSafety,
                    contentDescription = "Chế độ đóng BHXH",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Tùy chọn đóng BHXH giữa NLĐ & Doanh nghiệp",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            val modes = InsuranceContributionMode.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { idx, mode ->
                    val selected = when (mode) {
                        InsuranceContributionMode.STATUTORY -> allStatutory
                        InsuranceContributionMode.EMPLOYER_FULL -> allFull
                    }
                    SegmentedButton(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                        modifier = Modifier.testTag("payroll_tab_insurance_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = mode.shortLabelVi,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
            Text(
                text = when {
                    allFull -> "Đang áp dụng: Doanh nghiệp đóng 100% (32% BH + 2% KPCĐ) — Không khấu trừ lương NLĐ."
                    allStatutory -> "Đang áp dụng: Theo quy định nhà nước (NLĐ khấu trừ 10,5% • DN đóng 21,5% + 2% KPCĐ)."
                    else -> "Đang áp dụng riêng theo từng nhân viên (bấm nút trên để đồng bộ toàn bộ)."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatusBadge(text: String, highlighted: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private fun formatDayCount(value: Double): String =
    if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        String.format(Locale("vi", "VN"), "%.1f", value)
    }
