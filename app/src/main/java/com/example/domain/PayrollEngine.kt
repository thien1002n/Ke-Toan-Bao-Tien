package com.example.domain

import com.example.data.model.AccountingVoucher
import com.example.data.model.AttendanceRecord
import com.example.data.model.DailyAttendanceCode
import com.example.data.model.EmployeeDepartment
import com.example.data.model.EmployeePayrollLine
import com.example.data.model.EmployeeRecord
import com.example.data.model.InsuranceContributionMode
import com.example.data.model.JournalLine
import com.example.data.model.MonthlyPayrollSummary
import com.example.data.model.VoucherStatus
import com.example.data.model.VoucherType
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Vietnamese Payroll, Timekeeping & Social Insurance Calculation Engine
 * conforming to Vietnam Labor Code, Social Insurance Law, PIT Law (7 brackets),
 * and Circular 99/2025/TT-BTC double-entry accounting rules.
 */
object PayrollEngine {

    // Statutory Vietnam Social Insurance Rates (NLĐ 10.5% | DN 21.5% + 2% KPCĐ)
    const val RATE_EMP_BHXH = 0.080    // 8.0% - TK 3383
    const val RATE_EMP_BHYT = 0.015    // 1.5% - TK 3384
    const val RATE_EMP_BHTN = 0.010    // 1.0% - TK 3386

    const val RATE_CORP_BHXH = 0.175   // 17.5% (Hưu trí tử tuất 14%, Ốm đau thai sản 3%, TNLĐ-BNN 0.5%) - TK 3383
    const val RATE_CORP_BHYT = 0.030   // 3.0% - TK 3384
    const val RATE_CORP_BHTN = 0.010   // 1.0% - TK 3386
    const val RATE_CORP_UNION = 0.020  // 2.0% Kinh phí công đoàn - TK 3382

    // Vietnam PIT Personal & Dependent Deductions (Áp dụng kỳ tính thuế 2026 - VND/month)
    // Bản thân: 15,5 triệu/tháng (186 triệu/năm) | Người phụ thuộc: 6,2 triệu/tháng
    const val PERSONAL_DEDUCTION = 15_500_000L
    const val DEPENDENT_DEDUCTION = 6_200_000L

    fun attendanceDocId(employeeId: String, year: Long, month: Int): String {
        val safeEmp = employeeId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64)
        return "att_${year}_%02d_$safeEmp".format(month)
    }

    fun defaultAttendance(employeeId: String, year: Long, month: Int): AttendanceRecord =
        AttendanceRecord(
            id = attendanceDocId(employeeId, year, month),
            employeeId = employeeId,
            year = year,
            month = month.toLong(),
            standardWorkDays = 26.0,
            workedDays = 26.0,
            paidLeaveDays = 0.0,
            unpaidLeaveDays = 0.0
        )

    fun daysInMonth(year: Long, month: Int): Int {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year.toInt().coerceIn(2020, 2100))
        cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun dayOfWeekCalendar(year: Long, month: Int, day: Int): Int {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year.toInt().coerceIn(2020, 2100))
        cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        cal.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, daysInMonth(year, month)))
        return cal.get(Calendar.DAY_OF_WEEK)
    }

    fun isSunday(year: Long, month: Int, day: Int): Boolean =
        dayOfWeekCalendar(year, month, day) == Calendar.SUNDAY

    fun dayOfWeekShortVi(year: Long, month: Int, day: Int): String = when (dayOfWeekCalendar(year, month, day)) {
        Calendar.MONDAY -> "T2"
        Calendar.TUESDAY -> "T3"
        Calendar.WEDNESDAY -> "T4"
        Calendar.THURSDAY -> "T5"
        Calendar.FRIDAY -> "T6"
        Calendar.SATURDAY -> "T7"
        else -> "CN"
    }

    fun dayOfWeekFullVi(year: Long, month: Int, day: Int): String = when (dayOfWeekCalendar(year, month, day)) {
        Calendar.MONDAY -> "Thứ Hai"
        Calendar.TUESDAY -> "Thứ Ba"
        Calendar.WEDNESDAY -> "Thứ Tư"
        Calendar.THURSDAY -> "Thứ Năm"
        Calendar.FRIDAY -> "Thứ Sáu"
        Calendar.SATURDAY -> "Thứ Bảy"
        else -> "Chủ Nhật"
    }

    /**
     * Builds a standard Vietnamese monthly timesheet (Mon–Sat = X, Sun = OFF).
     */
    fun buildDefaultDailyMarks(year: Long, month: Int): Map<String, String> {
        val totalDays = daysInMonth(year, month)
        return buildMap(totalDays) {
            for (d in 1..totalDays) {
                put(d.toString(), if (isSunday(year, month, d)) DailyAttendanceCode.OFF.name else DailyAttendanceCode.X.name)
            }
        }
    }

    /**
     * Recalculates monthly workedDays, paidLeaveDays, unpaidLeaveDays, and OT buckets
     * directly from dailyMarks & dailyOvertimeHours so payroll stays 100% synced with the timesheet.
     */
    fun recomputeTotalsFromDailyMarks(record: AttendanceRecord): AttendanceRecord {
        if (record.dailyMarks.isEmpty() && record.dailyOvertimeHours.isEmpty()) return record
        val maxDay = daysInMonth(record.year, record.month.toInt())
        var worked = 0.0
        var paidLeave = 0.0
        var unpaidLeave = 0.0

        val cleanMarks = buildMap<String, String> {
            record.dailyMarks.forEach { (k, v) ->
                val day = k.toIntOrNull() ?: return@forEach
                if (day in 1..maxDay) {
                    val code = DailyAttendanceCode.fromCode(v) ?: return@forEach
                    put(day.toString(), code.name)
                    worked += code.workDayWeight
                    paidLeave += code.paidLeaveWeight
                    unpaidLeave += code.unpaidLeaveWeight
                }
            }
        }

        val cleanOt = buildMap<String, Double> {
            record.dailyOvertimeHours.forEach { (k, hours) ->
                val day = k.toIntOrNull() ?: return@forEach
                val safeHours = hours.coerceIn(0.0, 16.0)
                if (day in 1..maxDay && safeHours > 0.0) {
                    put(day.toString(), safeHours)
                }
            }
        }

        var otWeekday = record.overtimeHoursWeekday
        var otWeekend = record.overtimeHoursWeekend
        var otHoliday = record.overtimeHoursHoliday
        if (cleanOt.isNotEmpty() || record.dailyMarks.isNotEmpty()) {
            // If daily OT entries exist, derive OT buckets cleanly from them;
            // if no daily OT entries exist, preserve manual monthly OT totals unless explicitly cleared
            if (cleanOt.isNotEmpty()) {
                otWeekday = 0.0
                otWeekend = 0.0
                otHoliday = 0.0
                cleanOt.forEach { (dayStr, hours) ->
                    val day = dayStr.toInt()
                    val mark = DailyAttendanceCode.fromCode(cleanMarks[dayStr])
                    when {
                        mark == DailyAttendanceCode.L -> otHoliday += hours
                        isSunday(record.year, record.month.toInt(), day) -> otWeekend += hours
                        else -> otWeekday += hours
                    }
                }
            }
        }

        return record.copy(
            workedDays = worked.coerceIn(0.0, 31.0),
            paidLeaveDays = paidLeave.coerceIn(0.0, 31.0),
            unpaidLeaveDays = unpaidLeave.coerceIn(0.0, 31.0),
            overtimeHoursWeekday = otWeekday.coerceIn(0.0, 300.0),
            overtimeHoursWeekend = otWeekend.coerceIn(0.0, 300.0),
            overtimeHoursHoliday = otHoliday.coerceIn(0.0, 300.0),
            dailyMarks = cleanMarks,
            dailyOvertimeHours = cleanOt
        )
    }

    /**
     * Updates a single day cell (attendance symbol and optional daily overtime hours)
     * and synchronizes the monthly summary fields automatically.
     */
    fun applyDailyCellChange(
        record: AttendanceRecord,
        day: Int,
        code: DailyAttendanceCode?,
        overtimeHours: Double? = null
    ): AttendanceRecord {
        val maxDay = daysInMonth(record.year, record.month.toInt())
        if (day !in 1..maxDay) return record
        val key = day.toString()
        val updatedMarks = record.dailyMarks.toMutableMap()
        if (code == null) {
            updatedMarks.remove(key)
        } else {
            updatedMarks[key] = code.name
        }

        val updatedOt = record.dailyOvertimeHours.toMutableMap()
        var otClearedToZero = false
        if (overtimeHours != null) {
            val safe = overtimeHours.coerceIn(0.0, 16.0)
            if (safe > 0.0) {
                updatedOt[key] = safe
            } else {
                if (updatedOt.remove(key) != null && updatedOt.isEmpty()) {
                    otClearedToZero = true
                }
            }
        }

        val base = record.copy(
            dailyMarks = updatedMarks,
            dailyOvertimeHours = updatedOt,
            overtimeHoursWeekday = if (otClearedToZero) 0.0 else record.overtimeHoursWeekday,
            overtimeHoursWeekend = if (otClearedToZero) 0.0 else record.overtimeHoursWeekend,
            overtimeHoursHoliday = if (otClearedToZero) 0.0 else record.overtimeHoursHoliday
        )
        return recomputeTotalsFromDailyMarks(base)
    }

    fun calculateEmployeePayroll(
        employee: EmployeeRecord,
        attendance: AttendanceRecord
    ): EmployeePayrollLine {
        val stdDays = attendance.standardWorkDays.coerceAtLeast(1.0)
        val paidDays = (attendance.workedDays + attendance.paidLeaveDays).coerceAtLeast(0.0)

        // 1. Prorated base salary & Overtime (agreed hourly rate OR statutory 150% / 200% / 300%)
        val proratedBase = (employee.baseSalary.toDouble() * (paidDays / stdDays)).roundToLong()
        val hourlyRate = employee.baseSalary.toDouble() / (stdDays * 8.0)

        val otWeekday = attendance.overtimeHoursWeekday.coerceAtLeast(0.0)
        val otWeekend = attendance.overtimeHoursWeekend.coerceAtLeast(0.0)
        val otHoliday = attendance.overtimeHoursHoliday.coerceAtLeast(0.0)
        val totalOtHours = otWeekday + otWeekend + otHoliday

        val effectiveAgreedRate = attendance.agreedOvertimeHourlyRate.takeIf { it > 0L }
            ?: employee.overtimeHourlyRate.coerceAtLeast(0L)

        val overtimePay: Long
        val overtimeTaxExempt: Long
        if (effectiveAgreedRate > 0L) {
            overtimePay = (effectiveAgreedRate.toDouble() * totalOtHours).roundToLong()
            // Per PIT law, the portion paid above normal hourly wage is PIT-exempt
            overtimeTaxExempt = max(0L, ((effectiveAgreedRate.toDouble() - hourlyRate) * totalOtHours).roundToLong())
        } else {
            overtimePay = (hourlyRate * (otWeekday * 1.5 + otWeekend * 2.0 + otHoliday * 3.0)).roundToLong()
            // Per PIT law, only the overtime premium above normal 100% rate is PIT-exempt
            overtimeTaxExempt = (hourlyRate * (otWeekday * 0.5 + otWeekend * 1.0 + otHoliday * 2.0)).roundToLong()
        }

        val allowance = employee.allowance.coerceAtLeast(0L)
        val bonus = attendance.bonus.coerceAtLeast(0L)
        val gross = proratedBase + overtimePay + allowance + bonus

        // 2. Social Insurance (BHXH / BHYT / BHTN / KPCĐ)
        // Supports both STATUTORY (NLĐ 10.5% / DN 21.5%) and EMPLOYER_FULL (NLĐ 0% / DN 32.0%)
        val insBase = if (employee.participatesInsurance) employee.insuranceSalary.coerceAtLeast(0L) else 0L
        val statutoryEmpBhxh = (insBase * RATE_EMP_BHXH).roundToLong()
        val statutoryEmpBhyt = (insBase * RATE_EMP_BHYT).roundToLong()
        val statutoryEmpBhtn = (insBase * RATE_EMP_BHTN).roundToLong()

        val statutoryCorpBhxh = (insBase * RATE_CORP_BHXH).roundToLong()
        val statutoryCorpBhyt = (insBase * RATE_CORP_BHYT).roundToLong()
        val statutoryCorpBhtn = (insBase * RATE_CORP_BHTN).roundToLong()

        val employerCoversAll = employee.resolvedInsuranceMode() == InsuranceContributionMode.EMPLOYER_FULL

        val empBhxh = if (employerCoversAll) 0L else statutoryEmpBhxh
        val empBhyt = if (employerCoversAll) 0L else statutoryEmpBhyt
        val empBhtn = if (employerCoversAll) 0L else statutoryEmpBhtn
        val empTotalIns = empBhxh + empBhyt + empBhtn

        val corpBhxh = if (employerCoversAll) statutoryCorpBhxh + statutoryEmpBhxh else statutoryCorpBhxh
        val corpBhyt = if (employerCoversAll) statutoryCorpBhyt + statutoryEmpBhyt else statutoryCorpBhyt
        val corpBhtn = if (employerCoversAll) statutoryCorpBhtn + statutoryEmpBhtn else statutoryCorpBhtn
        val corpUnion = if (employee.participatesUnionFee && insBase > 0L) {
            (insBase * RATE_CORP_UNION).roundToLong()
        } else {
            0L
        }
        val corpTotalIns = corpBhxh + corpBhyt + corpBhtn + corpUnion

        // 3. Personal Income Tax (7-bracket progressive table)
        val totalDeductions = empTotalIns +
            PERSONAL_DEDUCTION +
            (employee.dependentsCount.coerceAtLeast(0L) * DEPENDENT_DEDUCTION)
        val taxableIncome = max(0L, gross - overtimeTaxExempt - totalDeductions)
        val pit = calculateProgressivePit(taxableIncome)

        // 4. Net Take-Home Pay
        val advance = attendance.advanceOrDeduction.coerceAtLeast(0L)
        val netSalary = max(0L, gross - empTotalIns - pit - advance)

        return EmployeePayrollLine(
            employee = employee,
            attendance = attendance,
            proratedBaseSalary = proratedBase,
            overtimePay = overtimePay,
            overtimeTaxExempt = overtimeTaxExempt,
            appliedOvertimeHourlyRate = effectiveAgreedRate,
            allowance = allowance,
            bonus = bonus,
            grossSalary = gross,
            employeeBhxh = empBhxh,
            employeeBhyt = empBhyt,
            employeeBhtn = empBhtn,
            employeeTotalInsurance = empTotalIns,
            employerBhxh = corpBhxh,
            employerBhyt = corpBhyt,
            employerBhtn = corpBhtn,
            employerUnionFee = corpUnion,
            employerTotalInsurance = corpTotalIns,
            taxableIncome = taxableIncome,
            personalIncomeTax = pit,
            advanceOrDeduction = advance,
            netSalary = netSalary
        )
    }

    /**
     * Vietnam 5-bracket progressive Personal Income Tax (Luật Thuế TNCN sửa đổi, áp dụng từ kỳ tính thuế 2026):
     * - Bậc 1: Đến 10 triệu/tháng -> 5%
     * - Bậc 2: Trên 10 - 30 triệu/tháng -> 10% (trừ 500.000)
     * - Bậc 3: Trên 30 - 60 triệu/tháng -> 20% (trừ 3.500.000)
     * - Bậc 4: Trên 60 - 100 triệu/tháng -> 30% (trừ 9.500.000)
     * - Bậc 5: Trên 100 triệu/tháng -> 35% (trừ 14.500.000)
     */
    fun calculateProgressivePit(taxableIncome: Long): Long {
        if (taxableIncome <= 0L) return 0L
        val t = taxableIncome.toDouble()
        val tax = when {
            t <= 10_000_000.0 -> t * 0.05
            t <= 30_000_000.0 -> t * 0.10 - 500_000.0
            t <= 60_000_000.0 -> t * 0.20 - 3_500_000.0
            t <= 100_000_000.0 -> t * 0.30 - 9_500_000.0
            else -> t * 0.35 - 14_500_000.0
        }
        return max(0L, tax.roundToLong())
    }

    fun computeMonthlyPayroll(
        employees: List<EmployeeRecord>,
        attendanceList: List<AttendanceRecord>,
        year: Long,
        month: Int
    ): MonthlyPayrollSummary {
        val activeEmployees = employees.filter { it.active }
        val attendanceByEmp = attendanceList
            .filter { it.year == year && it.month == month.toLong() }
            .associateBy { it.employeeId }

        val lines = activeEmployees.map { emp ->
            val att = attendanceByEmp[emp.id] ?: defaultAttendance(emp.id, year, month)
            calculateEmployeePayroll(emp, att)
        }

        return MonthlyPayrollSummary(
            year = year,
            month = month,
            lines = lines,
            totalGrossSalary = lines.sumOf { it.grossSalary },
            totalEmployeeBhxh = lines.sumOf { it.employeeBhxh },
            totalEmployeeBhyt = lines.sumOf { it.employeeBhyt },
            totalEmployeeBhtn = lines.sumOf { it.employeeBhtn },
            totalEmployeeInsurance = lines.sumOf { it.employeeTotalInsurance },
            totalEmployerBhxh = lines.sumOf { it.employerBhxh },
            totalEmployerBhyt = lines.sumOf { it.employerBhyt },
            totalEmployerBhtn = lines.sumOf { it.employerBhtn },
            totalEmployerUnionFee = lines.sumOf { it.employerUnionFee },
            totalEmployerInsurance = lines.sumOf { it.employerTotalInsurance },
            totalPersonalIncomeTax = lines.sumOf { it.personalIncomeTax },
            totalAdvanceOrDeduction = lines.sumOf { it.advanceOrDeduction },
            totalNetSalary = lines.sumOf { it.netSalary }
        )
    }

    /**
     * Generates a Circular 99/2025/TT-BTC double-entry Payroll & Social Insurance Accrual Voucher
     * (Hạch toán chi phí lương, trích BHXH/BHYT/BHTN/KPCĐ & khấu trừ thuế TNCN).
     */
    fun buildPayrollAccrualVoucher(summary: MonthlyPayrollSummary): AccountingVoucher? {
        if (summary.lines.isEmpty() || summary.totalGrossSalary <= 0L) return null
        val mm = "%02d".format(summary.month)
        val voucherDate = "${summary.year}-$mm-28"
        val journalLines = mutableListOf<JournalLine>()

        // Group gross salary & employer insurance contributions by cost account (622, 627, 641, 642)
        val byExpenseAccount = summary.lines.groupBy { it.employee.resolvedExpenseAccount() }
        byExpenseAccount.toSortedMap().forEach { (expAcc, deptLines) ->
            val grossSum = deptLines.sumOf { it.grossSalary }
            if (grossSum > 0L) {
                journalLines += JournalLine(
                    debitAccount = expAcc,
                    creditAccount = "334",
                    amount = grossSum,
                    lineNote = "Chi phí lương & phụ cấp TK $expAcc tháng $mm/${summary.year}"
                )
            }
            val allEmployerFull = deptLines.all {
                it.employee.resolvedInsuranceMode() == InsuranceContributionMode.EMPLOYER_FULL
            }
            val allStatutory = deptLines.all {
                it.employee.resolvedInsuranceMode() == InsuranceContributionMode.STATUTORY
            }
            val bhxhRateNote = when {
                allEmployerFull -> "25,5% — DN đóng 100%"
                allStatutory -> "17,5%"
                else -> "theo chế độ NV"
            }
            val bhytRateNote = when {
                allEmployerFull -> "4,5% — DN đóng 100%"
                allStatutory -> "3,0%"
                else -> "theo chế độ NV"
            }
            val bhtnRateNote = when {
                allEmployerFull -> "2,0% — DN đóng 100%"
                allStatutory -> "1,0%"
                else -> "theo chế độ NV"
            }
            val corpBhxh = deptLines.sumOf { it.employerBhxh }
            if (corpBhxh > 0L) {
                journalLines += JournalLine(expAcc, "3383", corpBhxh, "BHXH DN đóng $bhxhRateNote (TK $expAcc)")
            }
            val corpBhyt = deptLines.sumOf { it.employerBhyt }
            if (corpBhyt > 0L) {
                journalLines += JournalLine(expAcc, "3384", corpBhyt, "BHYT DN đóng $bhytRateNote (TK $expAcc)")
            }
            val corpBhtn = deptLines.sumOf { it.employerBhtn }
            if (corpBhtn > 0L) {
                journalLines += JournalLine(expAcc, "3386", corpBhtn, "BHTN DN đóng $bhtnRateNote (TK $expAcc)")
            }
            val corpUnion = deptLines.sumOf { it.employerUnionFee }
            if (corpUnion > 0L) {
                journalLines += JournalLine(expAcc, "3382", corpUnion, "Kinh phí công đoàn DN 2,0% (TK $expAcc)")
            }
        }

        // Employee deductions from TK 334
        if (summary.totalEmployeeBhxh > 0L) {
            journalLines += JournalLine("334", "3383", summary.totalEmployeeBhxh, "Khấu trừ BHXH NLĐ 8,0% vào lương")
        }
        if (summary.totalEmployeeBhyt > 0L) {
            journalLines += JournalLine("334", "3384", summary.totalEmployeeBhyt, "Khấu trừ BHYT NLĐ 1,5% vào lương")
        }
        if (summary.totalEmployeeBhtn > 0L) {
            journalLines += JournalLine("334", "3386", summary.totalEmployeeBhtn, "Khấu trừ BHTN NLĐ 1,0% vào lương")
        }
        if (summary.totalPersonalIncomeTax > 0L) {
            journalLines += JournalLine("334", "3335", summary.totalPersonalIncomeTax, "Khấu trừ Thuế TNCN phải nộp tháng $mm")
        }

        if (journalLines.isEmpty()) return null

        return AccountingVoucher(
            voucherNo = "PKT-BL-${summary.year}-$mm",
            voucherType = VoucherType.PKT.name,
            voucherDate = voucherDate,
            description = "Hạch toán Bảng lương, trích BHXH/BHYT/BHTN/KPCĐ & thuế TNCN tháng $mm/${summary.year}",
            partnerName = "Cán bộ công nhân viên (${summary.lines.size} người)",
            referenceNo = "BL-$mm-${summary.year}",
            cashFlowCode = "",
            status = VoucherStatus.POSTED.name,
            totalAmount = journalLines.sumOf { it.amount },
            lines = journalLines.take(30)
        )
    }

    /**
     * Generates a Circular 99 Bank/Cash Salary Payment Voucher (Chi trả lương thực lĩnh).
     */
    fun buildSalaryPaymentVoucher(
        summary: MonthlyPayrollSummary,
        payByBank: Boolean = true
    ): AccountingVoucher? {
        if (summary.totalNetSalary <= 0L) return null
        val mm = "%02d".format(summary.month)
        val cashAccount = if (payByBank) "1121" else "1111"
        val vType = if (payByBank) VoucherType.BN else VoucherType.PC
        val prefix = if (payByBank) "BN" else "PC"

        return AccountingVoucher(
            voucherNo = "$prefix-LG-${summary.year}-$mm",
            voucherType = vType.name,
            voucherDate = "${summary.year}-$mm-28",
            description = "Chi trả lương thực lĩnh tháng $mm/${summary.year} (${summary.lines.size} nhân viên)",
            partnerName = "Cán bộ công nhân viên",
            referenceNo = "UNC-LG-$mm-${summary.year}",
            cashFlowCode = "03", // B03-DN Mã 03: Tiền chi trả cho người lao động
            status = VoucherStatus.POSTED.name,
            totalAmount = summary.totalNetSalary,
            lines = listOf(
                JournalLine(
                    debitAccount = "334",
                    creditAccount = cashAccount,
                    amount = summary.totalNetSalary,
                    lineNote = "Thanh toán lương thực lĩnh tháng $mm/${summary.year}"
                )
            )
        )
    }

    /**
     * Generates a Circular 99 Social Insurance Remittance Voucher (Nộp BHXH/BHYT/BHTN/KPCĐ).
     */
    fun buildInsuranceRemittanceVoucher(
        summary: MonthlyPayrollSummary,
        payByBank: Boolean = true
    ): AccountingVoucher? {
        if (summary.totalAllInsurancePayable <= 0L) return null
        val mm = "%02d".format(summary.month)
        val cashAccount = if (payByBank) "1121" else "1111"
        val vType = if (payByBank) VoucherType.BN else VoucherType.PC
        val prefix = if (payByBank) "BN" else "PC"

        val lines = buildList {
            if (summary.totalBhxhPayable > 0L) {
                add(JournalLine("3383", cashAccount, summary.totalBhxhPayable, "Nộp BHXH tháng $mm/${summary.year} (25,5%)"))
            }
            if (summary.totalBhytPayable > 0L) {
                add(JournalLine("3384", cashAccount, summary.totalBhytPayable, "Nộp BHYT tháng $mm/${summary.year} (4,5%)"))
            }
            if (summary.totalBhtnPayable > 0L) {
                add(JournalLine("3386", cashAccount, summary.totalBhtnPayable, "Nộp BHTN tháng $mm/${summary.year} (2,0%)"))
            }
            if (summary.totalEmployerUnionFee > 0L) {
                add(JournalLine("3382", cashAccount, summary.totalEmployerUnionFee, "Nộp Kinh phí công đoàn tháng $mm/${summary.year} (2,0%)"))
            }
        }
        if (lines.isEmpty()) return null

        return AccountingVoucher(
            voucherNo = "$prefix-BH-${summary.year}-$mm",
            voucherType = vType.name,
            voucherDate = "${summary.year}-$mm-28",
            description = "Nộp tiền BHXH, BHYT, BHTN, KPCĐ tháng $mm/${summary.year} cho cơ quan BHXH",
            partnerName = "Cơ quan Bảo hiểm Xã hội",
            referenceNo = "UNC-BH-$mm-${summary.year}",
            cashFlowCode = "03", // B03-DN Mã 03: Tiền chi trả cho người lao động & BHXH
            status = VoucherStatus.POSTED.name,
            totalAmount = lines.sumOf { it.amount },
            lines = lines
        )
    }

    val sampleEmployees: List<EmployeeRecord> = listOf(
        EmployeeRecord(
            employeeCode = "NV001",
            fullName = "Nguyễn Minh Quân",
            position = "Kỹ sư cơ khí chế tạo",
            department = EmployeeDepartment.PRODUCTION.name,
            expenseAccount = "622",
            socialInsuranceNo = "7921048821",
            taxCode = "8419283746",
            dependentsCount = 1L,
            baseSalary = 16_000_000L,
            insuranceSalary = 10_000_000L,
            allowance = 1_500_000L,
            participatesInsurance = true,
            participatesUnionFee = true,
            active = true
        ),
        EmployeeRecord(
            employeeCode = "NV002",
            fullName = "Trần Văn Hùng",
            position = "Thợ vận hành CNC",
            department = EmployeeDepartment.PRODUCTION.name,
            expenseAccount = "622",
            socialInsuranceNo = "7922194402",
            taxCode = "8520193847",
            dependentsCount = 0L,
            baseSalary = 12_500_000L,
            insuranceSalary = 8_000_000L,
            allowance = 1_000_000L,
            participatesInsurance = true,
            participatesUnionFee = true,
            active = true
        ),
        EmployeeRecord(
            employeeCode = "NV003",
            fullName = "Lê Thị Thu Hà",
            position = "Kế toán tổng hợp",
            department = EmployeeDepartment.ADMIN.name,
            expenseAccount = "642",
            socialInsuranceNo = "7918403319",
            taxCode = "8310482715",
            dependentsCount = 1L,
            baseSalary = 15_000_000L,
            insuranceSalary = 9_000_000L,
            allowance = 1_200_000L,
            participatesInsurance = true,
            participatesUnionFee = true,
            active = true
        ),
        EmployeeRecord(
            employeeCode = "NV004",
            fullName = "Phạm Đức Anh",
            position = "Chuyên viên kinh doanh cơ khí",
            department = EmployeeDepartment.SALES.name,
            expenseAccount = "641",
            socialInsuranceNo = "7924558120",
            taxCode = "8612938471",
            dependentsCount = 0L,
            baseSalary = 13_000_000L,
            insuranceSalary = 7_500_000L,
            allowance = 1_500_000L,
            participatesInsurance = true,
            participatesUnionFee = true,
            active = true
        )
    )
}
