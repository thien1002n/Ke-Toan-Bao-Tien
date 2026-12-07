package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.DailyAttendanceCode
import com.example.data.model.EmployeeDepartment
import com.example.data.model.EmployeeRecord
import com.example.data.model.InsuranceContributionMode
import com.example.domain.PayrollEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PayrollEngineTest {

    @Test
    fun calculatesVietnamSocialInsuranceAndLatest2026PitAccurately() {
        val employee = EmployeeRecord(
            id = "emp1",
            employeeCode = "NV001",
            fullName = "Nguyễn Minh Quân",
            department = EmployeeDepartment.PRODUCTION.name,
            expenseAccount = "622",
            dependentsCount = 1L,
            baseSalary = 35_000_000L,
            insuranceSalary = 10_000_000L,
            allowance = 2_000_000L,
            participatesInsurance = true,
            participatesUnionFee = true,
            active = true
        )
        val attendance = AttendanceRecord(
            id = "att_2026_03_emp1",
            employeeId = "emp1",
            year = 2026L,
            month = 3L,
            standardWorkDays = 26.0,
            workedDays = 26.0,
            paidLeaveDays = 0.0,
            unpaidLeaveDays = 0.0,
            bonus = 1_000_000L,
            advanceOrDeduction = 500_000L
        )

        val line = PayrollEngine.calculateEmployeePayroll(employee, attendance)

        // Gross = 35M + 2M + 1M = 38M
        assertEquals(38_000_000L, line.grossSalary)

        // Employee social insurance (10.5% of 10M): BHXH 800k, BHYT 150k, BHTN 100k = 1,050,000
        assertEquals(800_000L, line.employeeBhxh)
        assertEquals(150_000L, line.employeeBhyt)
        assertEquals(100_000L, line.employeeBhtn)
        assertEquals(1_050_000L, line.employeeTotalInsurance)

        // Employer social insurance (21.5% + 2% KPCĐ of 10M): 1.75M + 300k + 100k + 200k = 2,350,000
        assertEquals(1_750_000L, line.employerBhxh)
        assertEquals(300_000L, line.employerBhyt)
        assertEquals(100_000L, line.employerBhtn)
        assertEquals(200_000L, line.employerUnionFee)
        assertEquals(2_350_000L, line.employerTotalInsurance)

        // 2026 PIT Deductions: 1,050,000 (BH) + 15,500,000 (Personal) + 6,200,000 (1 Dependent) = 22,750,000
        // Taxable income = 38,000,000 - 22,750,000 = 15,250,000
        // 2026 5-Bracket PIT Bracket 2 (10M..30M @ 10%): 15,250,000 * 10% - 500,000 = 1,025,000
        assertEquals(15_250_000L, line.taxableIncome)
        assertEquals(1_025_000L, line.personalIncomeTax)

        // Net = 38,000,000 - 1,050,000 - 1,025,000 - 500,000 = 35,425,000
        assertEquals(35_425_000L, line.netSalary)
    }

    @Test
    fun verifiesAllFiveBracketsOfLatest2026ProgressivePit() {
        assertEquals(0L, PayrollEngine.calculateProgressivePit(0L))
        // Bracket 1: <= 10M @ 5%
        assertEquals(250_000L, PayrollEngine.calculateProgressivePit(5_000_000L))
        assertEquals(500_000L, PayrollEngine.calculateProgressivePit(10_000_000L))
        // Bracket 2: 10M..30M @ 10% (minus 500k)
        assertEquals(1_500_000L, PayrollEngine.calculateProgressivePit(20_000_000L))
        assertEquals(2_500_000L, PayrollEngine.calculateProgressivePit(30_000_000L))
        // Bracket 3: 30M..60M @ 20% (minus 3.5M)
        assertEquals(5_500_000L, PayrollEngine.calculateProgressivePit(45_000_000L))
        assertEquals(8_500_000L, PayrollEngine.calculateProgressivePit(60_000_000L))
        // Bracket 4: 60M..100M @ 30% (minus 9.5M)
        assertEquals(14_500_000L, PayrollEngine.calculateProgressivePit(80_000_000L))
        assertEquals(20_500_000L, PayrollEngine.calculateProgressivePit(100_000_000L))
        // Bracket 5: > 100M @ 35% (minus 14.5M)
        assertEquals(27_500_000L, PayrollEngine.calculateProgressivePit(120_000_000L))
    }

    @Test
    fun calculatesProratedSalaryAndOvertimeTaxExemption() {
        val employee = EmployeeRecord(
            id = "emp2",
            employeeCode = "NV002",
            fullName = "Trần Văn Hùng",
            baseSalary = 20_800_000L, // exact 100,000 VND / hour for 26 days * 8h
            insuranceSalary = 8_000_000L,
            allowance = 0L,
            dependentsCount = 0L,
            participatesInsurance = true,
            participatesUnionFee = true,
            active = true
        )
        val attendance = AttendanceRecord(
            id = "att_2026_03_emp2",
            employeeId = "emp2",
            year = 2026L,
            month = 3L,
            standardWorkDays = 26.0,
            workedDays = 24.0,
            paidLeaveDays = 2.0, // total 26 paid days
            overtimeHoursWeekday = 10.0, // 10 * 100k * 1.5 = 1,500,000 (exempt premium: 500,000)
            overtimeHoursWeekend = 4.0,  // 4 * 100k * 2.0 = 800,000 (exempt premium: 400,000)
            overtimeHoursHoliday = 2.0   // 2 * 100k * 3.0 = 600,000 (exempt premium: 400,000)
        )

        val line = PayrollEngine.calculateEmployeePayroll(employee, attendance)

        assertEquals(20_800_000L, line.proratedBaseSalary)
        assertEquals(2_900_000L, line.overtimePay)
        assertEquals(1_300_000L, line.overtimeTaxExempt)
        assertEquals(23_700_000L, line.grossSalary)
    }

    @Test
    fun generatesCircular99BalancedPayrollAndInsuranceVouchers() {
        val employees = PayrollEngine.sampleEmployees.mapIndexed { i, e -> e.copy(id = "e$i") }
        val summary = PayrollEngine.computeMonthlyPayroll(
            employees = employees,
            attendanceList = emptyList(),
            year = 2026L,
            month = 4
        )

        assertEquals(4, summary.lines.size)
        assertTrue(summary.totalGrossSalary > 0L)
        assertTrue(summary.totalNetSalary > 0L)

        val accrual = PayrollEngine.buildPayrollAccrualVoucher(summary)
        assertNotNull(accrual)
        assertEquals("PKT-BL-2026-04", accrual!!.voucherNo)
        val debits = accrual.lines.map { it.debitAccount }.toSet()
        val credits = accrual.lines.map { it.creditAccount }.toSet()
        assertTrue(debits.containsAll(setOf("622", "641", "642", "334")))
        assertTrue(credits.containsAll(setOf("334", "3383", "3384", "3386", "3382")))
        assertEquals(accrual.lines.sumOf { it.amount }, accrual.totalAmount)

        val payment = PayrollEngine.buildSalaryPaymentVoucher(summary, payByBank = true)
        assertNotNull(payment)
        assertEquals("BN-LG-2026-04", payment!!.voucherNo)
        assertEquals("03", payment.cashFlowCode)
        assertEquals("334", payment.lines.single().debitAccount)
        assertEquals("1121", payment.lines.single().creditAccount)
        assertEquals(summary.totalNetSalary, payment.totalAmount)

        val insurance = PayrollEngine.buildInsuranceRemittanceVoucher(summary, payByBank = true)
        assertNotNull(insurance)
        assertEquals("BN-BH-2026-04", insurance!!.voucherNo)
        assertEquals("03", insurance.cashFlowCode)
        assertEquals(summary.totalAllInsurancePayable, insurance.totalAmount)
        assertEquals(setOf("3383", "3384", "3386", "3382"), insurance.lines.map { it.debitAccount }.toSet())
    }

    @Test
    fun calculatesEmployerFullSocialInsuranceModeAccurately() {
        val employee = EmployeeRecord(
            id = "emp_full",
            employeeCode = "NV005",
            fullName = "Vũ Hoàng Nam",
            department = EmployeeDepartment.PRODUCTION.name,
            expenseAccount = "622",
            dependentsCount = 0L,
            baseSalary = 20_000_000L,
            insuranceSalary = 10_000_000L,
            allowance = 0L,
            participatesInsurance = true,
            participatesUnionFee = true,
            insuranceContributionMode = InsuranceContributionMode.EMPLOYER_FULL.name,
            active = true
        )
        val attendance = PayrollEngine.defaultAttendance("emp_full", 2026L, 5)

        val line = PayrollEngine.calculateEmployeePayroll(employee, attendance)

        // Employee pays 0% BHXH/BHYT/BHTN
        assertEquals(0L, line.employeeBhxh)
        assertEquals(0L, line.employeeBhyt)
        assertEquals(0L, line.employeeBhtn)
        assertEquals(0L, line.employeeTotalInsurance)

        // Employer covers 100% of mandatory insurance (25.5% + 4.5% + 2.0% = 32%) + 2% KPCĐ = 34%
        assertEquals(2_550_000L, line.employerBhxh)
        assertEquals(450_000L, line.employerBhyt)
        assertEquals(200_000L, line.employerBhtn)
        assertEquals(200_000L, line.employerUnionFee)
        assertEquals(3_400_000L, line.employerTotalInsurance)

        // 2026 PIT: 20,000,000 - 15,500,000 = 4,500,000 * 5% = 225,000
        assertEquals(4_500_000L, line.taxableIncome)
        assertEquals(225_000L, line.personalIncomeTax)
        // Net salary has zero BHXH deduction: 20,000,000 - 225,000 = 19,775,000
        assertEquals(19_775_000L, line.netSalary)

        // Circular 99 accrual voucher must NOT post any TK 334 -> 3383/3384/3386 deductions
        val summary = PayrollEngine.computeMonthlyPayroll(listOf(employee), listOf(attendance), 2026L, 5)
        assertEquals(3_400_000L, summary.totalAllInsurancePayable)
        val accrual = PayrollEngine.buildPayrollAccrualVoucher(summary)!!
        assertTrue(accrual.lines.none { it.debitAccount == "334" && it.creditAccount in setOf("3383", "3384", "3386") })
        assertEquals(2_550_000L, accrual.lines.first { it.debitAccount == "622" && it.creditAccount == "3383" }.amount)
    }

    @Test
    fun calculatesAgreedOvertimeHourlyRateAndAttendanceOverrideAccurately() {
        // Base salary 12,480,000 / (26 * 8 = 208h) = exact 60,000 VND/hour normal rate
        val employee = EmployeeRecord(
            id = "emp_ot",
            employeeCode = "NV006",
            fullName = "Phạm Văn Đức",
            department = EmployeeDepartment.PRODUCTION.name,
            expenseAccount = "622",
            baseSalary = 12_480_000L,
            insuranceSalary = 8_000_000L,
            allowance = 0L,
            overtimeHourlyRate = 80_000L, // agreed 80,000 VND/hour (+20,000/h above normal rate)
            participatesInsurance = true,
            participatesUnionFee = true,
            active = true
        )
        val defaultMonthAttendance = AttendanceRecord(
            id = "att_2026_05_emp_ot",
            employeeId = "emp_ot",
            year = 2026L,
            month = 5L,
            standardWorkDays = 26.0,
            workedDays = 26.0,
            overtimeHoursWeekday = 8.0,
            overtimeHoursWeekend = 4.0,
            overtimeHoursHoliday = 0.0,
            agreedOvertimeHourlyRate = 0L // uses employee default 80,000 VND/h
        )

        val defaultLine = PayrollEngine.calculateEmployeePayroll(employee, defaultMonthAttendance)
        // 12 hours * 80,000 = 960,000; exempt premium = 12 * (80,000 - 60,000) = 240,000
        assertEquals(80_000L, defaultLine.appliedOvertimeHourlyRate)
        assertEquals(960_000L, defaultLine.overtimePay)
        assertEquals(240_000L, defaultLine.overtimeTaxExempt)
        assertEquals(12_480_000L + 960_000L, defaultLine.grossSalary)

        // Monthly attendance override: 100,000 VND/hour overrides employee default 80,000
        val overrideAttendance = defaultMonthAttendance.copy(agreedOvertimeHourlyRate = 100_000L)
        val overrideLine = PayrollEngine.calculateEmployeePayroll(employee, overrideAttendance)
        // 12 hours * 100,000 = 1,200,000; exempt premium = 12 * (100,000 - 60,000) = 480,000
        assertEquals(100_000L, overrideLine.appliedOvertimeHourlyRate)
        assertEquals(1_200_000L, overrideLine.overtimePay)
        assertEquals(480_000L, overrideLine.overtimeTaxExempt)

        // Statutory fallback when both employee and attendance agreed rates are 0
        val statutoryEmp = employee.copy(overtimeHourlyRate = 0L)
        val statutoryLine = PayrollEngine.calculateEmployeePayroll(statutoryEmp, defaultMonthAttendance)
        // 8h * 60k * 1.5 (720k) + 4h * 60k * 2.0 (480k) = 1,200,000
        assertEquals(0L, statutoryLine.appliedOvertimeHourlyRate)
        assertEquals(1_200_000L, statutoryLine.overtimePay)
    }

    @Test
    fun dailyTimesheetGridRecomputesWorkedLeaveAndOvertimeAccurately() {
        // March 2026 has 31 days; March 1, 8, 15, 22, 29 are Sundays (5 Sundays -> 26 workdays Mon-Sat)
        assertEquals(31, PayrollEngine.daysInMonth(2026L, 3))
        assertTrue(PayrollEngine.isSunday(2026L, 3, 1))
        assertEquals("CN", PayrollEngine.dayOfWeekShortVi(2026L, 3, 1))
        assertEquals("T2", PayrollEngine.dayOfWeekShortVi(2026L, 3, 2))

        val defaultMarks = PayrollEngine.buildDefaultDailyMarks(2026L, 3)
        assertEquals(31, defaultMarks.size)
        assertEquals(26, defaultMarks.values.count { it == DailyAttendanceCode.X.name })
        assertEquals(5, defaultMarks.values.count { it == DailyAttendanceCode.OFF.name })

        var rec = PayrollEngine.defaultAttendance("emp_ts", 2026L, 3)
            .copy(dailyMarks = defaultMarks)
        rec = PayrollEngine.recomputeTotalsFromDailyMarks(rec)
        assertEquals(26.0, rec.workedDays, 0.001)
        assertEquals(0.0, rec.paidLeaveDays, 0.001)

        // Day 2 (Mon): X + 2h weekday OT
        rec = PayrollEngine.applyDailyCellChange(rec, day = 2, code = DailyAttendanceCode.X, overtimeHours = 2.0)
        // Day 3 (Tue): HALF (0.5 day)
        rec = PayrollEngine.applyDailyCellChange(rec, day = 3, code = DailyAttendanceCode.HALF, overtimeHours = 0.0)
        // Day 4 (Wed): P (paid leave)
        rec = PayrollEngine.applyDailyCellChange(rec, day = 4, code = DailyAttendanceCode.P, overtimeHours = 0.0)
        // Day 5 (Thu): KL (unpaid leave)
        rec = PayrollEngine.applyDailyCellChange(rec, day = 5, code = DailyAttendanceCode.KL, overtimeHours = 0.0)
        // Day 8 (Sun): OFF + 3h weekend OT
        rec = PayrollEngine.applyDailyCellChange(rec, day = 8, code = DailyAttendanceCode.OFF, overtimeHours = 3.0)
        // Day 10 (Tue): L (holiday) + 4h holiday OT
        rec = PayrollEngine.applyDailyCellChange(rec, day = 10, code = DailyAttendanceCode.L, overtimeHours = 4.0)

        // Worked: 26 - 0.5 (day3) - 1 (day4) - 1 (day5) - 1 (day10) = 22.5
        assertEquals(22.5, rec.workedDays, 0.001)
        // Paid leave: P (day4) + L (day10) = 2.0
        assertEquals(2.0, rec.paidLeaveDays, 0.001)
        // Unpaid leave: KL (day5) = 1.0
        assertEquals(1.0, rec.unpaidLeaveDays, 0.001)
        // OT buckets classified automatically by weekday / Sunday / holiday
        assertEquals(2.0, rec.overtimeHoursWeekday, 0.001)
        assertEquals(3.0, rec.overtimeHoursWeekend, 0.001)
        assertEquals(4.0, rec.overtimeHoursHoliday, 0.001)
        assertEquals(9.0, rec.totalOvertimeHours, 0.001)
    }
}
