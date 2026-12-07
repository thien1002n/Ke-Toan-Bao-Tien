package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceRecord
import com.example.data.model.EmployeeDepartment
import com.example.data.model.EmployeeRecord
import com.example.data.model.InsuranceContributionMode
import com.example.data.model.MonthlyPayrollSummary
import com.example.domain.PayrollEngine
import com.example.ui.components.Formatters
import com.example.ui.theme.LocalFinancialColors
import java.util.Locale

@Composable
fun EmployeeFormDialog(
    existing: EmployeeRecord?,
    nextSeq: Int,
    onDismiss: () -> Unit,
    onSave: (EmployeeRecord) -> Unit
) {
    var code by remember(existing) {
        mutableStateOf(existing?.employeeCode?.ifBlank { "NV%03d".format(nextSeq) } ?: "NV%03d".format(nextSeq))
    }
    var fullName by remember(existing) { mutableStateOf(existing?.fullName.orEmpty()) }
    var position by remember(existing) { mutableStateOf(existing?.position.orEmpty()) }
    var department by remember(existing) { mutableStateOf(existing?.resolvedDepartment() ?: EmployeeDepartment.PRODUCTION) }
    var socialInsuranceNo by remember(existing) { mutableStateOf(existing?.socialInsuranceNo.orEmpty()) }
    var taxCode by remember(existing) { mutableStateOf(existing?.taxCode.orEmpty()) }
    var dependentsInput by remember(existing) { mutableStateOf((existing?.dependentsCount ?: 0L).toString()) }
    var baseSalaryInput by remember(existing) { mutableStateOf((existing?.baseSalary ?: 12_000_000L).toString()) }
    var insuranceSalaryInput by remember(existing) {
        mutableStateOf((existing?.insuranceSalary ?: 8_000_000L).toString())
    }
    var allowanceInput by remember(existing) { mutableStateOf((existing?.allowance ?: 1_000_000L).toString()) }
    var overtimeHourlyRateInput by remember(existing) {
        mutableStateOf((existing?.overtimeHourlyRate ?: 0L).toString())
    }
    var participatesInsurance by remember(existing) { mutableStateOf(existing?.participatesInsurance ?: true) }
    var participatesUnionFee by remember(existing) { mutableStateOf(existing?.participatesUnionFee ?: true) }
    var insuranceMode by remember(existing) {
        mutableStateOf(existing?.resolvedInsuranceMode() ?: InsuranceContributionMode.STATUTORY)
    }
    var active by remember(existing) { mutableStateOf(existing?.active ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "Thêm nhân viên mới" else "Cập nhật hồ sơ nhân viên",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase().take(20) },
                        label = { Text("Mã NV *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.4f)
                            .testTag("employee_code_input")
                    )
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = {
                            fullName = it.take(120)
                            validationError = null
                        },
                        label = { Text("Họ và tên *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.6f)
                            .testTag("employee_name_input")
                    )
                }

                OutlinedTextField(
                    value = position,
                    onValueChange = { position = it.take(80) },
                    label = { Text("Chức vụ / Vị trí") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Bộ phận & Tài khoản chi phí (Thông tư 99)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EmployeeDepartment.entries.forEach { dept ->
                        FilterChip(
                            selected = department == dept,
                            onClick = { department = dept },
                            label = { Text("TK ${dept.expenseAccount} • ${dept.labelVi}") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = baseSalaryInput,
                        onValueChange = { baseSalaryInput = it.filter { c -> c.isDigit() }.take(12) },
                        label = { Text("Lương cơ bản (VNĐ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("employee_base_salary_input")
                    )
                    OutlinedTextField(
                        value = insuranceSalaryInput,
                        onValueChange = { insuranceSalaryInput = it.filter { c -> c.isDigit() }.take(12) },
                        label = { Text("Lương đóng BHXH") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("employee_insurance_salary_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = allowanceInput,
                        onValueChange = { allowanceInput = it.filter { c -> c.isDigit() }.take(12) },
                        label = { Text("Phụ cấp (VNĐ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dependentsInput,
                        onValueChange = { dependentsInput = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Người phụ thuộc") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                OutlinedTextField(
                    value = overtimeHourlyRateInput,
                    onValueChange = { overtimeHourlyRateInput = it.filter { c -> c.isDigit() }.take(9) },
                    label = { Text("Đơn giá tăng ca thỏa thuận (VNĐ/giờ)") },
                    supportingText = {
                        Text("Để 0 để tự tính theo hệ số 150%/200%/300% lương cơ bản")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("employee_ot_rate_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = socialInsuranceNo,
                        onValueChange = { socialInsuranceNo = it.take(24) },
                        label = { Text("Mã số BHXH") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = taxCode,
                        onValueChange = { taxCode = it.take(24) },
                        label = { Text("MST cá nhân") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()

                ToggleOptionRow(
                    title = "Tham gia BHXH / BHYT / BHTN",
                    subtitle = if (insuranceMode == InsuranceContributionMode.EMPLOYER_FULL) {
                        "Doanh nghiệp đóng 100% (32%) • Không trừ lương NLĐ"
                    } else {
                        "Theo quy định nhà nước (NLĐ 10,5% • DN 21,5%)"
                    },
                    checked = participatesInsurance,
                    onCheckedChange = { participatesInsurance = it }
                )

                if (participatesInsurance) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Tùy chọn đóng BHXH giữa NLĐ và Doanh nghiệp",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        InsuranceContributionMode.entries.forEach { mode ->
                            val selected = insuranceMode == mode
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { insuranceMode = mode }
                                    .testTag("emp_insurance_mode_${mode.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = { insuranceMode = mode }
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.labelVi,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = mode.descriptionVi,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ToggleOptionRow(
                    title = "Trích Kinh phí công đoàn (2%)",
                    subtitle = "DN chịu 2% vào chi phí — TK 3382",
                    checked = participatesUnionFee,
                    onCheckedChange = { participatesUnionFee = it }
                )
                ToggleOptionRow(
                    title = "Đang làm việc",
                    subtitle = "Đưa nhân viên vào bảng chấm công và tính lương tháng",
                    checked = active,
                    onCheckedChange = { active = it }
                )

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedCode = code.trim()
                    val trimmedName = fullName.trim()
                    if (trimmedCode.isBlank() || trimmedName.isBlank()) {
                        validationError = "Vui lòng nhập đầy đủ Mã NV và Họ và tên."
                        return@Button
                    }
                    val baseSal = Formatters.parseVndInput(baseSalaryInput)
                    val insSal = Formatters.parseVndInput(insuranceSalaryInput)
                    val allow = Formatters.parseVndInput(allowanceInput)
                    val otRate = Formatters.parseVndInput(overtimeHourlyRateInput).coerceIn(0L, 100_000_000L)
                    val deps = (dependentsInput.toLongOrNull() ?: 0L).coerceIn(0L, 20L)
                    onSave(
                        EmployeeRecord(
                            id = existing?.id.orEmpty(),
                            userId = existing?.userId.orEmpty(),
                            employeeCode = trimmedCode,
                            fullName = trimmedName,
                            position = position.trim(),
                            department = department.name,
                            expenseAccount = department.expenseAccount,
                            socialInsuranceNo = socialInsuranceNo.trim(),
                            taxCode = taxCode.trim(),
                            dependentsCount = deps,
                            baseSalary = baseSal,
                            insuranceSalary = insSal,
                            allowance = allow,
                            overtimeHourlyRate = otRate,
                            participatesInsurance = participatesInsurance,
                            participatesUnionFee = participatesUnionFee,
                            insuranceContributionMode = insuranceMode.name,
                            active = active,
                            createdAt = existing?.createdAt
                        )
                    )
                },
                modifier = Modifier.testTag("save_employee_button")
            ) {
                Text("Lưu nhân viên")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

@Composable
private fun ToggleOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AttendanceEditDialog(
    employee: EmployeeRecord,
    existing: AttendanceRecord,
    onDismiss: () -> Unit,
    onSave: (AttendanceRecord) -> Unit
) {
    var standardDaysInput by remember(existing) { mutableStateOf(formatDecimalInput(existing.standardWorkDays)) }
    var workedDaysInput by remember(existing) { mutableStateOf(formatDecimalInput(existing.workedDays)) }
    var paidLeaveInput by remember(existing) { mutableStateOf(formatDecimalInput(existing.paidLeaveDays)) }
    var unpaidLeaveInput by remember(existing) { mutableStateOf(formatDecimalInput(existing.unpaidLeaveDays)) }
    var otWeekdayInput by remember(existing) { mutableStateOf(formatDecimalInput(existing.overtimeHoursWeekday)) }
    var otWeekendInput by remember(existing) { mutableStateOf(formatDecimalInput(existing.overtimeHoursWeekend)) }
    var otHolidayInput by remember(existing) { mutableStateOf(formatDecimalInput(existing.overtimeHoursHoliday)) }
    var agreedOtRateInput by remember(existing, employee) {
        val initialRate = existing.agreedOvertimeHourlyRate.takeIf { it > 0L } ?: employee.overtimeHourlyRate
        mutableStateOf(initialRate.toString())
    }
    var bonusInput by remember(existing) { mutableStateOf(existing.bonus.toString()) }
    var advanceInput by remember(existing) { mutableStateOf(existing.advanceOrDeduction.toString()) }
    var note by remember(existing) { mutableStateOf(existing.note) }

    val draftRecord = remember(
        existing,
        standardDaysInput,
        workedDaysInput,
        paidLeaveInput,
        unpaidLeaveInput,
        otWeekdayInput,
        otWeekendInput,
        otHolidayInput,
        agreedOtRateInput,
        bonusInput,
        advanceInput,
        note
    ) {
        existing.copy(
            standardWorkDays = parseDecimal(standardDaysInput, 26.0).coerceIn(1.0, 31.0),
            workedDays = parseDecimal(workedDaysInput, 0.0).coerceIn(0.0, 31.0),
            paidLeaveDays = parseDecimal(paidLeaveInput, 0.0).coerceIn(0.0, 31.0),
            unpaidLeaveDays = parseDecimal(unpaidLeaveInput, 0.0).coerceIn(0.0, 31.0),
            overtimeHoursWeekday = parseDecimal(otWeekdayInput, 0.0).coerceIn(0.0, 200.0),
            overtimeHoursWeekend = parseDecimal(otWeekendInput, 0.0).coerceIn(0.0, 200.0),
            overtimeHoursHoliday = parseDecimal(otHolidayInput, 0.0).coerceIn(0.0, 200.0),
            agreedOvertimeHourlyRate = Formatters.parseVndInput(agreedOtRateInput).coerceIn(0L, 100_000_000L),
            bonus = Formatters.parseVndInput(bonusInput),
            advanceOrDeduction = Formatters.parseVndInput(advanceInput),
            note = note.trim().take(200)
        )
    }

    val livePreview = remember(employee, draftRecord) {
        PayrollEngine.calculateEmployeePayroll(employee, draftRecord)
    }
    val financialColors = LocalFinancialColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Chấm công tháng ${existing.month}/${existing.year}",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${employee.employeeCode} — ${employee.fullName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Tạm tính lương theo công hiện tại",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tổng Gross:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = Formatters.formatAccountingVnd(livePreview.grossSalary, true),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (livePreview.overtimePay > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (livePreview.appliedOvertimeHourlyRate > 0L) {
                                        "Tăng ca (${Formatters.formatAccountingVnd(livePreview.appliedOvertimeHourlyRate)} đ/h):"
                                    } else {
                                        "Tăng ca (150%/200%/300%):"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = Formatters.formatAccountingVnd(livePreview.overtimePay, true),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "BHXH NLĐ + Thuế TNCN:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "-${Formatters.formatAccountingVnd(livePreview.employeeTotalInsurance + livePreview.personalIncomeTax, true)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = financialColors.credit
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Thực lĩnh (Net):",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = Formatters.formatAccountingVnd(livePreview.netSalary, true),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = standardDaysInput,
                        onValueChange = { standardDaysInput = sanitizeDecimalInput(it) },
                        label = { Text("Công chuẩn") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = workedDaysInput,
                        onValueChange = { workedDaysInput = sanitizeDecimalInput(it) },
                        label = { Text("Công đi làm") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("attendance_worked_days_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = paidLeaveInput,
                        onValueChange = { paidLeaveInput = sanitizeDecimalInput(it) },
                        label = { Text("Phép hưởng lương") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unpaidLeaveInput,
                        onValueChange = { unpaidLeaveInput = sanitizeDecimalInput(it) },
                        label = { Text("Nghỉ không lương") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                val hasAgreedOtRate = livePreview.appliedOvertimeHourlyRate > 0L
                Text(
                    text = if (hasAgreedOtRate) {
                        "Giờ làm thêm (OT — theo đơn giá thỏa thuận)"
                    } else {
                        "Giờ làm thêm (OT — theo hệ số Bộ luật Lao động)"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = agreedOtRateInput,
                    onValueChange = { agreedOtRateInput = it.filter { c -> c.isDigit() }.take(9) },
                    label = { Text("Đơn giá giờ tăng ca thỏa thuận (VNĐ/giờ)") },
                    supportingText = {
                        Text(
                            if (employee.overtimeHourlyRate > 0L) {
                                "Mặc định hồ sơ NV: ${Formatters.formatAccountingVnd(employee.overtimeHourlyRate)} đ/giờ (điều chỉnh riêng tháng này nếu cần)"
                            } else {
                                "Để 0 để tự tính theo hệ số 150%/200%/300% lương cơ bản"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("attendance_ot_rate_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = otWeekdayInput,
                        onValueChange = { otWeekdayInput = sanitizeDecimalInput(it) },
                        label = { Text(if (hasAgreedOtRate) "Ngày thường" else "Thường 150%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = otWeekendInput,
                        onValueChange = { otWeekendInput = sanitizeDecimalInput(it) },
                        label = { Text(if (hasAgreedOtRate) "Cuối tuần" else "Cuối tuần 200%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = otHolidayInput,
                        onValueChange = { otHolidayInput = sanitizeDecimalInput(it) },
                        label = { Text(if (hasAgreedOtRate) "Ngày lễ" else "Lễ 300%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = bonusInput,
                        onValueChange = { bonusInput = it.filter { c -> c.isDigit() }.take(12) },
                        label = { Text("Thưởng / KPI (VNĐ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = advanceInput,
                        onValueChange = { advanceInput = it.filter { c -> c.isDigit() }.take(12) },
                        label = { Text("Tạm ứng / Trừ (VNĐ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Ghi chú chấm công") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draftRecord) },
                modifier = Modifier.testTag("save_attendance_button")
            ) {
                Text("Lưu chấm công")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialInsuranceSummaryCard(
    summary: MonthlyPayrollSummary,
    employees: List<EmployeeRecord> = emptyList(),
    canEditPolicy: Boolean = false,
    onApplyModeToAll: (InsuranceContributionMode) -> Unit = {}
) {
    val financialColors = LocalFinancialColors.current
    val insuredEmployees = employees.filter { it.active && it.participatesInsurance }
    val allEmployerFull = insuredEmployees.isNotEmpty() &&
        insuredEmployees.all { it.resolvedInsuranceMode() == InsuranceContributionMode.EMPLOYER_FULL }
    val allStatutory = insuredEmployees.isNotEmpty() &&
        insuredEmployees.all { it.resolvedInsuranceMode() == InsuranceContributionMode.STATUTORY }

    val subtitlePolicy = when {
        allEmployerFull -> "Doanh nghiệp đóng 100% (32% + 2% KPCĐ) • NLĐ không bị trừ lương"
        allStatutory -> "Theo quy định nhà nước (NLĐ 10,5% • DN 21,5% + 2% KPCĐ)"
        insuredEmployees.isNotEmpty() -> "Áp dụng hỗn hợp theo từng nhân viên (Quy định NN & DN đóng 100%)"
        else -> "Hỗ trợ chọn đóng theo quy định nhà nước hoặc DN đóng 100%"
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, financialColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.HealthAndSafety,
                    contentDescription = "Tổng hợp Bảo hiểm xã hội",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "Tỷ lệ trích BHXH, BHYT, BHTN & KPCĐ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitlePolicy,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (canEditPolicy && employees.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Áp dụng nhanh phương thức đóng BHXH cho toàn bộ nhân sự:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val modes = InsuranceContributionMode.entries
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { idx, mode ->
                            val isSelected = when (mode) {
                                InsuranceContributionMode.STATUTORY -> allStatutory
                                InsuranceContributionMode.EMPLOYER_FULL -> allEmployerFull
                            }
                            SegmentedButton(
                                selected = isSelected,
                                onClick = { onApplyModeToAll(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                                modifier = Modifier.testTag("bulk_insurance_mode_${mode.name.lowercase()}")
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
                }
            }

            HorizontalDivider()

            InsuranceAccountRow(
                accountCode = "TK 3383",
                label = if (allEmployerFull) {
                    "Bảo hiểm xã hội (NLĐ 0% • DN đóng 100%: 25,5%)"
                } else {
                    "Bảo hiểm xã hội (Tổng 25,5%: NLĐ 8% • DN 17,5%)"
                },
                employeeAmount = summary.totalEmployeeBhxh,
                employerAmount = summary.totalEmployerBhxh,
                totalAmount = summary.totalBhxhPayable
            )
            InsuranceAccountRow(
                accountCode = "TK 3384",
                label = if (allEmployerFull) {
                    "Bảo hiểm y tế (NLĐ 0% • DN đóng 100%: 4,5%)"
                } else {
                    "Bảo hiểm y tế (Tổng 4,5%: NLĐ 1,5% • DN 3,0%)"
                },
                employeeAmount = summary.totalEmployeeBhyt,
                employerAmount = summary.totalEmployerBhyt,
                totalAmount = summary.totalBhytPayable
            )
            InsuranceAccountRow(
                accountCode = "TK 3386",
                label = if (allEmployerFull) {
                    "Bảo hiểm thất nghiệp (NLĐ 0% • DN đóng 100%: 2,0%)"
                } else {
                    "Bảo hiểm thất nghiệp (Tổng 2,0%: NLĐ 1% • DN 1%)"
                },
                employeeAmount = summary.totalEmployeeBhtn,
                employerAmount = summary.totalEmployerBhtn,
                totalAmount = summary.totalBhtnPayable
            )
            InsuranceAccountRow(
                accountCode = "TK 3382",
                label = "Kinh phí công đoàn (DN chịu 2,0%)",
                employeeAmount = 0L,
                employerAmount = summary.totalEmployerUnionFee,
                totalAmount = summary.totalEmployerUnionFee
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tổng BHXH & KPCĐ phải nộp tháng ${summary.month}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = Formatters.formatAccountingVnd(summary.totalAllInsurancePayable, true),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Thuế TNCN khấu trừ (TK 3335)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.formatAccountingVnd(summary.totalPersonalIncomeTax, true),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = financialColors.warning
                )
            }
            Text(
                text = "Thuế TNCN mới nhất (2026): Giảm trừ bản thân 15,5 tr • NPT 6,2 tr • Biểu lũy tiến 5 bậc (5% – 10% – 20% – 30% – 35%)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InsuranceAccountRow(
    accountCode: String,
    label: String,
    employeeAmount: Long,
    employerAmount: Long,
    totalAmount: Long
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$accountCode • $label",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = Formatters.formatAccountingVnd(totalAmount, true),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = "NLĐ: ${Formatters.formatAccountingVnd(employeeAmount)} ₫  |  DN: ${Formatters.formatAccountingVnd(employerAmount)} ₫",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun sanitizeDecimalInput(raw: String): String {
    val normalized = raw.replace(',', '.')
    val sb = StringBuilder()
    var hasDot = false
    for (ch in normalized) {
        if (ch.isDigit()) {
            sb.append(ch)
        } else if (ch == '.' && !hasDot) {
            hasDot = true
            sb.append(ch)
        }
    }
    return sb.toString().take(6)
}

private fun parseDecimal(raw: String, fallback: Double): Double =
    raw.replace(',', '.').toDoubleOrNull() ?: fallback

private fun formatDecimalInput(value: Double): String =
    if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
