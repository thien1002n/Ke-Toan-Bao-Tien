package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class EmployeeDepartment(
    val labelVi: String,
    val expenseAccount: String
) {
    PRODUCTION("Sản xuất / Xưởng cơ khí", "622"),
    FACTORY_OVERHEAD("Quản lý phân xưởng", "627"),
    SALES("Kinh doanh / Bán hàng", "641"),
    ADMIN("Văn phòng / Quản lý DN", "642")
}

enum class InsuranceContributionMode(
    val labelVi: String,
    val shortLabelVi: String,
    val descriptionVi: String
) {
    STATUTORY(
        labelVi = "Theo quy định hiện hành nhà nước",
        shortLabelVi = "Quy định NN",
        descriptionVi = "NLĐ đóng 10,5% (trừ vào lương) • DN đóng 21,5%"
    ),
    EMPLOYER_FULL(
        labelVi = "Doanh nghiệp đóng 100%",
        shortLabelVi = "DN đóng 100%",
        descriptionVi = "NLĐ đóng 0% (không trừ lương) • DN chịu toàn bộ 32%"
    )
}

@Keep
@IgnoreExtraProperties
data class EmployeeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeCode: String = "",
    val fullName: String = "",
    val position: String = "",
    val department: String = EmployeeDepartment.PRODUCTION.name,
    val expenseAccount: String = "622",
    val socialInsuranceNo: String = "",
    val taxCode: String = "",
    val dependentsCount: Long = 0L,
    val baseSalary: Long = 0L,
    val insuranceSalary: Long = 0L,
    val allowance: Long = 0L,
    val overtimeHourlyRate: Long = 0L,
    val participatesInsurance: Boolean = true,
    val participatesUnionFee: Boolean = true,
    val insuranceContributionMode: String = InsuranceContributionMode.STATUTORY.name,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedDepartment(): EmployeeDepartment =
        EmployeeDepartment.entries.firstOrNull { it.name == department } ?: EmployeeDepartment.PRODUCTION

    fun resolvedExpenseAccount(): String =
        expenseAccount.takeIf { it in setOf("622", "627", "641", "642") }
            ?: resolvedDepartment().expenseAccount

    fun resolvedInsuranceMode(): InsuranceContributionMode =
        InsuranceContributionMode.entries.firstOrNull { it.name == insuranceContributionMode }
            ?: InsuranceContributionMode.STATUTORY
}

enum class DailyAttendanceCode(
    val shortSymbol: String,
    val labelVi: String,
    val workDayWeight: Double,
    val paidLeaveWeight: Double,
    val unpaidLeaveWeight: Double
) {
    X(
        shortSymbol = "X",
        labelVi = "Đủ công (1,0)",
        workDayWeight = 1.0,
        paidLeaveWeight = 0.0,
        unpaidLeaveWeight = 0.0
    ),
    HALF(
        shortSymbol = "½",
        labelVi = "Nửa công (0,5)",
        workDayWeight = 0.5,
        paidLeaveWeight = 0.0,
        unpaidLeaveWeight = 0.0
    ),
    P(
        shortSymbol = "P",
        labelVi = "Phép năm (hưởng lương)",
        workDayWeight = 0.0,
        paidLeaveWeight = 1.0,
        unpaidLeaveWeight = 0.0
    ),
    L(
        shortSymbol = "L",
        labelVi = "Nghỉ lễ / Tết (hưởng lương)",
        workDayWeight = 0.0,
        paidLeaveWeight = 1.0,
        unpaidLeaveWeight = 0.0
    ),
    CT(
        shortSymbol = "CT",
        labelVi = "Đi công tác (1,0)",
        workDayWeight = 1.0,
        paidLeaveWeight = 0.0,
        unpaidLeaveWeight = 0.0
    ),
    KL(
        shortSymbol = "KL",
        labelVi = "Nghỉ không lương",
        workDayWeight = 0.0,
        paidLeaveWeight = 0.0,
        unpaidLeaveWeight = 1.0
    ),
    OFF(
        shortSymbol = "—",
        labelVi = "Nghỉ tuần / Chủ nhật",
        workDayWeight = 0.0,
        paidLeaveWeight = 0.0,
        unpaidLeaveWeight = 0.0
    );

    companion object {
        fun fromCode(raw: String?): DailyAttendanceCode? =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val year: Long = 2026L,
    val month: Long = 1L,
    val standardWorkDays: Double = 26.0,
    val workedDays: Double = 26.0,
    val paidLeaveDays: Double = 0.0,
    val unpaidLeaveDays: Double = 0.0,
    val overtimeHoursWeekday: Double = 0.0,
    val overtimeHoursWeekend: Double = 0.0,
    val overtimeHoursHoliday: Double = 0.0,
    val agreedOvertimeHourlyRate: Long = 0L,
    val bonus: Long = 0L,
    val advanceOrDeduction: Long = 0L,
    val note: String = "",
    val dailyMarks: Map<String, String> = emptyMap(),
    val dailyOvertimeHours: Map<String, Double> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val totalPaidDays: Double get() = workedDays + paidLeaveDays
    val totalOvertimeHours: Double get() = overtimeHoursWeekday + overtimeHoursWeekend + overtimeHoursHoliday

    fun markForDay(day: Int): DailyAttendanceCode? =
        DailyAttendanceCode.fromCode(dailyMarks[day.toString()])

    fun overtimeForDay(day: Int): Double =
        (dailyOvertimeHours[day.toString()] ?: 0.0).coerceAtLeast(0.0)
}

data class EmployeePayrollLine(
    val employee: EmployeeRecord,
    val attendance: AttendanceRecord,
    val proratedBaseSalary: Long,
    val overtimePay: Long,
    val overtimeTaxExempt: Long,
    val appliedOvertimeHourlyRate: Long = 0L,
    val allowance: Long,
    val bonus: Long,
    val grossSalary: Long,
    // Employee insurance deductions (10.5% -> TK 334 / 3383, 3384, 3386)
    val employeeBhxh: Long,
    val employeeBhyt: Long,
    val employeeBhtn: Long,
    val employeeTotalInsurance: Long,
    // Employer insurance contributions (21.5% + 2% KPCĐ -> TK 622/627/641/642 / 3383, 3384, 3386, 3382)
    val employerBhxh: Long,
    val employerBhyt: Long,
    val employerBhtn: Long,
    val employerUnionFee: Long,
    val employerTotalInsurance: Long,
    // Personal Income Tax (Luật Thuế TNCN sửa đổi 2026 - Biểu lũy tiến 5 bậc -> TK 3335)
    val taxableIncome: Long,
    val personalIncomeTax: Long,
    val advanceOrDeduction: Long,
    val netSalary: Long
)

data class MonthlyPayrollSummary(
    val year: Long,
    val month: Int,
    val lines: List<EmployeePayrollLine>,
    val totalGrossSalary: Long,
    val totalEmployeeBhxh: Long,
    val totalEmployeeBhyt: Long,
    val totalEmployeeBhtn: Long,
    val totalEmployeeInsurance: Long,
    val totalEmployerBhxh: Long,
    val totalEmployerBhyt: Long,
    val totalEmployerBhtn: Long,
    val totalEmployerUnionFee: Long,
    val totalEmployerInsurance: Long,
    val totalPersonalIncomeTax: Long,
    val totalAdvanceOrDeduction: Long,
    val totalNetSalary: Long
) {
    val totalBhxhPayable: Long get() = totalEmployeeBhxh + totalEmployerBhxh
    val totalBhytPayable: Long get() = totalEmployeeBhyt + totalEmployerBhyt
    val totalBhtnPayable: Long get() = totalEmployeeBhtn + totalEmployerBhtn
    val totalAllInsurancePayable: Long get() = totalEmployeeInsurance + totalEmployerInsurance
    val totalCompanyCost: Long get() = totalGrossSalary + totalEmployerInsurance
}
