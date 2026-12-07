package com.example.domain

import com.example.data.model.AccountingVoucher
import com.example.data.model.AttendanceRecord
import com.example.data.model.BusinessPartner
import com.example.data.model.EmployeeRecord
import com.example.data.model.LedgerAccount
import com.example.data.model.PartnerDebtSummary
import com.example.data.model.ProductItem
import com.example.data.model.StatementLineItem
import com.example.data.model.TrialBalanceRow
import com.example.ui.viewmodel.AccountingDashboardModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure-Kotlin serializer for manual accounting data backups in JSON (.json, RFC 8259)
 * and CSV (.csv, RFC 4180 with UTF-8 BOM for Vietnamese Excel / Google Sheets compatibility).
 *
 * Intentionally avoids Android-only org.json classes so the serializer runs identically on
 * Android devices and pure JVM unit tests.
 */
object AccountingBackupExportEngine {

    const val BACKUP_SCHEMA_VERSION = "1.0"
    const val UTF8_BOM = "\uFEFF"

    // =========================================================================
    // 1. JSON (.json) BACKUP GENERATOR (RFC 8259)
    // =========================================================================

    fun generateJson(
        data: AccountingDashboardModel,
        scope: ReportExportScope,
        exportedAtIso: String = currentIsoTimestamp()
    ): String {
        val sb = StringBuilder(16_384)
        val w = PrettyJsonWriter(sb)
        val year = data.profile.fiscalYear
        val periodLabel = data.selectedPeriod.displayLabel(year)

        w.obj {
            w.fieldObj("metadata") {
                w.field("schemaVersion", BACKUP_SCHEMA_VERSION)
                w.field("standard", "TT99/2025/TT-BTC")
                w.field("backupScope", scope.name)
                w.field("scopeLabel", scope.labelVi)
                w.field("exportedAtIso", exportedAtIso)
                w.field("fiscalYear", year)
                w.field("selectedPeriod", data.selectedPeriod.name)
                w.field("selectedPeriodLabel", periodLabel)
                w.field("selectedPayrollMonth", data.selectedPayrollMonth)
                w.field("workspaceRole", data.currentRole.name)
                w.field("exportedByEmail", data.currentUserEmail)
                w.fieldObj("recordCounts") {
                    w.field("accounts", data.accounts.size)
                    w.field("vouchers", data.vouchers.size)
                    w.field("postedVouchers", data.reports.postedVoucherCount)
                    w.field("draftVouchers", data.reports.draftVoucherCount)
                    w.field("partners", data.partners.size)
                    w.field("partnerDebts", data.partnerDebts.size)
                    w.field("products", data.products.size)
                    w.field("employees", data.employees.size)
                    w.field("attendanceRecords", data.attendanceRecords.size)
                }
            }

            w.fieldObj("companyProfile") {
                w.field("companyName", data.profile.companyName)
                w.field("taxCode", data.profile.taxCode)
                w.field("address", data.profile.address)
                w.field("fiscalYear", data.profile.fiscalYear)
                w.field("accountingCurrency", data.profile.accountingCurrency)
                w.field("corporateTaxRate", data.profile.corporateTaxRate)
            }

            if (scope == ReportExportScope.FULL_BACKUP) {
                w.fieldArray("accounts") {
                    data.accounts.forEach { acc -> writeAccountJson(w, acc) }
                }
                w.fieldArray("vouchers") {
                    data.vouchers.forEach { v -> writeVoucherJson(w, v) }
                }
                w.fieldArray("partners") {
                    data.partners.forEach { p -> writePartnerJson(w, p) }
                }
            }

            if (scope.includesPartnerDebt) {
                w.fieldArray("partnerDebts") {
                    data.partnerDebts.forEach { d -> writePartnerDebtJson(w, d) }
                }
            }

            if (scope.includesProducts) {
                w.fieldArray("products") {
                    data.products.forEach { prod -> writeProductJson(w, prod) }
                }
            }

            if (scope == ReportExportScope.FULL_BACKUP || scope.includesTimesheet) {
                w.fieldArray("employees") {
                    data.employees.forEach { emp -> writeEmployeeJson(w, emp) }
                }
                val attendanceList = if (scope == ReportExportScope.FULL_BACKUP) {
                    data.attendanceRecords
                } else {
                    data.attendanceRecords.filter {
                        it.year == year && it.month == data.selectedPayrollMonth.toLong()
                    }
                }
                w.fieldArray("attendanceRecords") {
                    attendanceList.forEach { rec -> writeAttendanceJson(w, rec) }
                }
            }

            if (scope.includesB01 || scope.includesB02 || scope.includesB03 || scope.includesTrialBalance) {
                w.fieldObj("financialReports") {
                    if (scope.includesB01) {
                        val bs = data.reports.balanceSheet
                        w.fieldObj("balanceSheetB01") {
                            w.field("isBalanced", bs.isBalanced)
                            w.field("totalAssets", bs.totalAssets)
                            w.field("totalAssetsOpening", bs.totalAssetsOpening)
                            w.field("totalLiabilities", bs.totalLiabilities)
                            w.field("totalEquity", bs.totalEquity)
                            w.field("totalResources", bs.totalResources)
                            w.field("cashAndEquivalentsClosing", bs.cashAndEquivalentsClosing)
                            w.field("cashAndEquivalentsOpening", bs.cashAndEquivalentsOpening)
                            w.fieldArray("lines") {
                                bs.lines.forEach { writeStatementLineJson(w, it, includeOpening = true) }
                            }
                        }
                    }
                    if (scope.includesB02) {
                        val pl = data.reports.incomeStatement
                        w.fieldObj("incomeStatementB02") {
                            w.field("grossRevenue", pl.grossRevenue)
                            w.field("netRevenue", pl.netRevenue)
                            w.field("costOfGoodsSold", pl.costOfGoodsSold)
                            w.field("grossProfit", pl.grossProfit)
                            w.field("operatingExpenses", pl.operatingExpenses)
                            w.field("profitBeforeTax", pl.profitBeforeTax)
                            w.field("corporateIncomeTax", pl.corporateIncomeTax)
                            w.field("netProfitAfterTax", pl.netProfitAfterTax)
                            w.fieldArray("lines") {
                                pl.lines.forEach { writeStatementLineJson(w, it, includeOpening = false) }
                            }
                        }
                    }
                    if (scope.includesB03) {
                        val cf = data.reports.cashFlowStatement
                        w.fieldObj("cashFlowStatementB03") {
                            w.field("operatingCashFlow", cf.operatingCashFlow)
                            w.field("investingCashFlow", cf.investingCashFlow)
                            w.field("financingCashFlow", cf.financingCashFlow)
                            w.field("netCashChange", cf.netCashChange)
                            w.field("openingCash", cf.openingCash)
                            w.field("closingCash", cf.closingCash)
                            w.field("matchesBalanceSheetCash", cf.matchesBalanceSheetCash)
                            w.fieldArray("lines") {
                                cf.lines.forEach { writeStatementLineJson(w, it, includeOpening = false) }
                            }
                        }
                    }
                    if (scope.includesTrialBalance) {
                        val tb = data.reports.trialBalance
                        w.fieldObj("trialBalance") {
                            w.field("isOpeningBalanced", tb.isOpeningBalanced)
                            w.field("isPeriodBalanced", tb.isPeriodBalanced)
                            w.field("isClosingBalanced", tb.isClosingBalanced)
                            w.field("totalOpeningDebit", tb.totalOpeningDebit)
                            w.field("totalOpeningCredit", tb.totalOpeningCredit)
                            w.field("totalPeriodDebit", tb.totalPeriodDebit)
                            w.field("totalPeriodCredit", tb.totalPeriodCredit)
                            w.field("totalClosingDebit", tb.totalClosingDebit)
                            w.field("totalClosingCredit", tb.totalClosingCredit)
                            w.fieldArray("rows") {
                                tb.rows.filter { it.hasActivityOrBalance }.forEach { writeTrialBalanceRowJson(w, it) }
                            }
                        }
                    }
                }
            }

            if (scope == ReportExportScope.FULL_BACKUP) {
                val fc = data.cashFlowForecast
                w.fieldObj("cashFlowForecast6Months") {
                    w.field("baseDate", fc.baseDate.toIsoString())
                    w.field("scenario", fc.scenario.name)
                    w.field("openingCashBalance", fc.openingCashBalance)
                    w.field("total6MonthInflow", fc.total6MonthInflow)
                    w.field("total6MonthOutflow", fc.total6MonthOutflow)
                    w.field("net6MonthCashFlow", fc.net6MonthCashFlow)
                    w.field("projectedClosingCash", fc.projectedClosingCash)
                    w.field("lowestCashBalance", fc.lowestCashBalance)
                    w.field("lowestCashMonthLabel", fc.lowestCashMonthLabel)
                    w.field("deficitMonthsCount", fc.deficitMonthsCount)
                    w.field("totalOpenReceivable", fc.totalOpenReceivable)
                    w.field("totalOpenPayable", fc.totalOpenPayable)
                    w.field("beyondHorizonReceivable", fc.beyondHorizonReceivable)
                    w.field("beyondHorizonPayable", fc.beyondHorizonPayable)
                    w.fieldArray("months") {
                        fc.months.forEach { m ->
                            w.elemObj {
                                w.field("year", m.year)
                                w.field("month", m.month)
                                w.field("label", m.fullLabel)
                                w.field("openingCashBalance", m.openingCashBalance)
                                w.field("totalInflow", m.totalInflow)
                                w.field("totalOutflow", m.totalOutflow)
                                w.field("netCashFlow", m.netCashFlow)
                                w.field("closingCashBalance", m.closingCashBalance)
                                w.field("scheduledReceivableInflow", m.scheduledReceivableInflow)
                                w.field("overdueReceivableRecovery", m.overdueReceivableRecovery)
                                w.field("scheduledPayableOutflow", m.scheduledPayableOutflow)
                                w.field("overduePayableSettlement", m.overduePayableSettlement)
                                w.field("estimatedPayrollOutflow", m.estimatedPayrollOutflow)
                                w.field("isDeficit", m.isDeficit)
                            }
                        }
                    }
                }
            }
        }
        sb.append('\n')
        return sb.toString()
    }

    private fun writeAccountJson(w: PrettyJsonWriter, acc: LedgerAccount) {
        w.elemObj {
            w.field("code", acc.code)
            w.field("name", acc.name)
            w.field("parentCode", acc.parentCode)
            w.field("accountClass", acc.accountClass)
            w.field("nature", acc.nature)
            w.field("openingDebit", acc.openingDebit)
            w.field("openingCredit", acc.openingCredit)
            w.field("customAccount", acc.customAccount)
            w.field("tt99Note", acc.tt99Note)
        }
    }

    private fun writeVoucherJson(w: PrettyJsonWriter, v: AccountingVoucher) {
        w.elemObj {
            w.field("id", v.id)
            w.field("voucherNo", v.voucherNo)
            w.field("voucherType", v.voucherType)
            w.field("voucherDate", v.voucherDate)
            w.field("dueDate", v.dueDate)
            w.field("description", v.description)
            w.field("partnerName", v.partnerName)
            w.field("referenceNo", v.referenceNo)
            w.field("cashFlowCode", v.cashFlowCode)
            w.field("status", v.status)
            w.field("totalAmount", v.totalAmount)
            w.fieldArray("lines") {
                v.lines.forEach { line ->
                    w.elemObj {
                        w.field("debitAccount", line.debitAccount)
                        w.field("creditAccount", line.creditAccount)
                        w.field("amount", line.amount)
                        w.field("lineNote", line.lineNote)
                    }
                }
            }
        }
    }

    private fun writePartnerJson(w: PrettyJsonWriter, p: BusinessPartner) {
        w.elemObj {
            w.field("id", p.id)
            w.field("partnerCode", p.partnerCode)
            w.field("name", p.name)
            w.field("partnerType", p.partnerType)
            w.field("taxCode", p.taxCode)
            w.field("phone", p.phone)
            w.field("address", p.address)
            w.field("defaultAccount", p.defaultAccount)
            w.field("openingReceivable", p.openingReceivable)
            w.field("openingPayable", p.openingPayable)
            w.field("paymentTermDays", p.paymentTermDays)
        }
    }

    private fun writePartnerDebtJson(w: PrettyJsonWriter, d: PartnerDebtSummary) {
        w.elemObj {
            w.field("partnerCode", d.partner.partnerCode)
            w.field("partnerName", d.partner.name)
            w.field("partnerType", d.partner.partnerType)
            w.field("paymentTermDays", d.partner.paymentTermDays)
            w.field("openingReceivable131", d.openingReceivable131)
            w.field("periodReceivableIncrease131", d.periodReceivableIncrease131)
            w.field("periodReceivableDecrease131", d.periodReceivableDecrease131)
            w.field("receivableBalance131", d.receivableBalance131)
            w.field("openingPayable331", d.openingPayable331)
            w.field("periodPayableIncrease331", d.periodPayableIncrease331)
            w.field("periodPayableDecrease331", d.periodPayableDecrease331)
            w.field("payableBalance331", d.payableBalance331)
            w.field("voucherCount", d.voucherCount)
            w.field("lastVoucherDate", d.lastVoucherDate)
        }
    }

    private fun writeProductJson(w: PrettyJsonWriter, prod: ProductItem) {
        w.elemObj {
            w.field("id", prod.id)
            w.field("productCode", prod.productCode)
            w.field("name", prod.name)
            w.field("weightValue", prod.weightValue)
            w.field("weightUnit", prod.weightUnit)
            w.field("weightKg", prod.weightInKg())
            w.field("customerId", prod.customerId)
            w.field("customerName", prod.customerName)
            w.field("unitLabel", prod.unitLabel)
            w.field("unitPrice", prod.unitPrice)
            w.field("imageDriveUrl", prod.imageDriveUrl)
            w.field("imageDriveFileId", prod.imageDriveFileId)
            w.field("hasEmbeddedImage", prod.imageBase64.isNotBlank())
            w.field("notes", prod.notes)
        }
    }

    private fun writeEmployeeJson(w: PrettyJsonWriter, emp: EmployeeRecord) {
        w.elemObj {
            w.field("id", emp.id)
            w.field("employeeCode", emp.employeeCode)
            w.field("fullName", emp.fullName)
            w.field("position", emp.position)
            w.field("department", emp.department)
            w.field("expenseAccount", emp.resolvedExpenseAccount())
            w.field("socialInsuranceNo", emp.socialInsuranceNo)
            w.field("taxCode", emp.taxCode)
            w.field("dependentsCount", emp.dependentsCount)
            w.field("baseSalary", emp.baseSalary)
            w.field("insuranceSalary", emp.insuranceSalary)
            w.field("allowance", emp.allowance)
            w.field("overtimeHourlyRate", emp.overtimeHourlyRate)
            w.field("participatesInsurance", emp.participatesInsurance)
            w.field("participatesUnionFee", emp.participatesUnionFee)
            w.field("insuranceContributionMode", emp.insuranceContributionMode)
            w.field("active", emp.active)
        }
    }

    private fun writeAttendanceJson(w: PrettyJsonWriter, rec: AttendanceRecord) {
        w.elemObj {
            w.field("id", rec.id)
            w.field("employeeId", rec.employeeId)
            w.field("year", rec.year)
            w.field("month", rec.month)
            w.field("standardWorkDays", rec.standardWorkDays)
            w.field("workedDays", rec.workedDays)
            w.field("paidLeaveDays", rec.paidLeaveDays)
            w.field("unpaidLeaveDays", rec.unpaidLeaveDays)
            w.field("overtimeHoursWeekday", rec.overtimeHoursWeekday)
            w.field("overtimeHoursWeekend", rec.overtimeHoursWeekend)
            w.field("overtimeHoursHoliday", rec.overtimeHoursHoliday)
            w.field("agreedOvertimeHourlyRate", rec.agreedOvertimeHourlyRate)
            w.field("bonus", rec.bonus)
            w.field("advanceOrDeduction", rec.advanceOrDeduction)
            w.field("note", rec.note)
            w.fieldObj("dailyMarks") {
                rec.dailyMarks.entries
                    .sortedBy { it.key.toIntOrNull() ?: Int.MAX_VALUE }
                    .forEach { (day, code) -> w.field(day, code) }
            }
            w.fieldObj("dailyOvertimeHours") {
                rec.dailyOvertimeHours.entries
                    .sortedBy { it.key.toIntOrNull() ?: Int.MAX_VALUE }
                    .forEach { (day, hrs) -> w.field(day, hrs) }
            }
        }
    }

    private fun writeStatementLineJson(
        w: PrettyJsonWriter,
        item: StatementLineItem,
        includeOpening: Boolean
    ) {
        w.elemObj {
            w.field("code", item.code)
            w.field("name", item.name)
            w.field("currentAmount", item.currentAmount)
            if (includeOpening) {
                w.field("openingAmount", item.openingAmount)
            }
            w.field("formula", item.formula)
            w.field("isSectionHeader", item.isSectionHeader)
            w.field("isMajorTotal", item.isMajorTotal)
        }
    }

    private fun writeTrialBalanceRowJson(w: PrettyJsonWriter, row: TrialBalanceRow) {
        w.elemObj {
            w.field("accountCode", row.accountCode)
            w.field("accountName", row.accountName)
            w.field("openingDebit", row.openingDebit)
            w.field("openingCredit", row.openingCredit)
            w.field("periodDebit", row.periodDebit)
            w.field("periodCredit", row.periodCredit)
            w.field("closingDebit", row.closingDebit)
            w.field("closingCredit", row.closingCredit)
        }
    }

    // =========================================================================
    // 2. CSV (.csv) BACKUP GENERATOR (UTF-8 WITH BOM FOR VIETNAMESE EXCEL)
    // =========================================================================

    fun generateCsv(
        data: AccountingDashboardModel,
        scope: ReportExportScope,
        exportedAtIso: String = currentIsoTimestamp()
    ): String {
        val sb = StringBuilder(12_288)
        sb.append(UTF8_BOM)

        when (scope) {
            ReportExportScope.B01_ONLY -> {
                appendStatementCsv(sb, data.reports.balanceSheet.lines, includeOpening = true)
            }
            ReportExportScope.B02_ONLY -> {
                appendStatementCsv(sb, data.reports.incomeStatement.lines, includeOpening = false)
            }
            ReportExportScope.B03_ONLY -> {
                appendStatementCsv(sb, data.reports.cashFlowStatement.lines, includeOpening = false)
            }
            ReportExportScope.TRIAL_BALANCE_ONLY -> {
                appendTrialBalanceCsv(sb, data)
            }
            ReportExportScope.PARTNER_DEBT_ONLY -> {
                appendPartnerDebtCsv(sb, data)
            }
            ReportExportScope.PRODUCTS_ONLY -> {
                appendProductsCsv(sb, data)
            }
            ReportExportScope.TIMESHEET_ONLY -> {
                appendTimesheetCsv(sb, data, allRecords = false)
            }
            ReportExportScope.FULL_PACKAGE -> {
                appendCompanyHeaderSection(sb, data, scope, exportedAtIso)
                appendSectionTitle(sb, "[B01_DN_TINH_HINH_TAI_CHINH]")
                appendStatementCsv(sb, data.reports.balanceSheet.lines, includeOpening = true)
                appendSectionTitle(sb, "[B02_DN_KET_QUA_KINH_DOANH]")
                appendStatementCsv(sb, data.reports.incomeStatement.lines, includeOpening = false)
                appendSectionTitle(sb, "[B03_DN_LUU_CHUYEN_TIEN_TE]")
                appendStatementCsv(sb, data.reports.cashFlowStatement.lines, includeOpening = false)
                appendSectionTitle(sb, "[BANG_CAN_DOI_PHAT_SINH]")
                appendTrialBalanceCsv(sb, data)
            }
            ReportExportScope.FULL_BACKUP -> {
                appendCompanyHeaderSection(sb, data, scope, exportedAtIso)

                appendSectionTitle(sb, "[HE_THONG_TAI_KHOAN]")
                appendCsvRow(
                    sb,
                    "MaTK", "TenTaiKhoan", "TKCepTren", "LoaiTK", "TinhChat",
                    "DuNoDauKy", "DuCoDauKy", "TaiKhoanTuyChinh", "GhiChuTT99"
                )
                data.accounts.forEach { acc ->
                    appendCsvRow(
                        sb,
                        acc.code, acc.name, acc.parentCode, acc.accountClass, acc.nature,
                        acc.openingDebit, acc.openingCredit, acc.customAccount, acc.tt99Note
                    )
                }

                appendSectionTitle(sb, "[CHUNG_TU_KE_TOAN]")
                appendCsvRow(
                    sb,
                    "MaCT", "SoChungTu", "LoaiCT", "NgayCT", "HanThanhToan", "TrangThai",
                    "DoiTuong", "SoThamChieu", "MaLCTT", "DienGiai", "TongTienCT",
                    "DongSo", "TKNo", "TKCo", "SoTienDong", "GhiChuDong"
                )
                data.vouchers.forEach { v ->
                    if (v.lines.isEmpty()) {
                        appendCsvRow(
                            sb,
                            v.id, v.voucherNo, v.voucherType, v.voucherDate, v.dueDate, v.status,
                            v.partnerName, v.referenceNo, v.cashFlowCode, v.description, v.totalAmount,
                            0, "", "", 0L, ""
                        )
                    } else {
                        v.lines.forEachIndexed { idx, line ->
                            appendCsvRow(
                                sb,
                                v.id, v.voucherNo, v.voucherType, v.voucherDate, v.dueDate, v.status,
                                v.partnerName, v.referenceNo, v.cashFlowCode, v.description, v.totalAmount,
                                idx + 1, line.debitAccount, line.creditAccount, line.amount, line.lineNote
                            )
                        }
                    }
                }

                appendSectionTitle(sb, "[DOI_TUONG_KH_NCC]")
                appendCsvRow(
                    sb,
                    "MaDoiTuong", "TenDoiTuong", "PhanLoai", "MaSoThue", "DienThoai",
                    "DiaChi", "TKMacDinh", "PhaiThuDauKy131", "PhaiTraDauKy331", "HanThanhToanNgay"
                )
                data.partners.forEach { p ->
                    appendCsvRow(
                        sb,
                        p.partnerCode, p.name, p.partnerType, p.taxCode, p.phone,
                        p.address, p.defaultAccount, p.openingReceivable, p.openingPayable, p.paymentTermDays
                    )
                }

                appendSectionTitle(sb, "[TONG_HOP_CONG_NO_131_331]")
                appendPartnerDebtCsv(sb, data)

                appendSectionTitle(sb, "[DANH_MUC_SAN_PHAM]")
                appendProductsCsv(sb, data)

                appendSectionTitle(sb, "[NHAN_VIEN_LUONG_BHXH]")
                appendCsvRow(
                    sb,
                    "MaNV", "HoTen", "ChucVu", "BoPhan", "TKChiPhi", "SoBHXH", "MST",
                    "NguoiPhuThuoc", "LuongCoBan", "LuongDongBHXH", "PhuCap", "DonGiaTangCa",
                    "ThamGiaBH", "ThamGiaCongDoan", "CheDoDongBHXH", "DangLamViec"
                )
                data.employees.forEach { e ->
                    appendCsvRow(
                        sb,
                        e.employeeCode, e.fullName, e.position, e.department, e.resolvedExpenseAccount(),
                        e.socialInsuranceNo, e.taxCode, e.dependentsCount, e.baseSalary, e.insuranceSalary,
                        e.allowance, e.overtimeHourlyRate, e.participatesInsurance, e.participatesUnionFee,
                        e.insuranceContributionMode, e.active
                    )
                }

                appendSectionTitle(sb, "[BANG_CHAM_CONG]")
                appendTimesheetCsv(sb, data, allRecords = true)

                appendSectionTitle(sb, "[B01_DN_TINH_HINH_TAI_CHINH]")
                appendStatementCsv(sb, data.reports.balanceSheet.lines, includeOpening = true)

                appendSectionTitle(sb, "[B02_DN_KET_QUA_KINH_DOANH]")
                appendStatementCsv(sb, data.reports.incomeStatement.lines, includeOpening = false)

                appendSectionTitle(sb, "[B03_DN_LUU_CHUYEN_TIEN_TE]")
                appendStatementCsv(sb, data.reports.cashFlowStatement.lines, includeOpening = false)

                appendSectionTitle(sb, "[BANG_CAN_DOI_PHAT_SINH]")
                appendTrialBalanceCsv(sb, data)

                appendSectionTitle(sb, "[DU_BAO_DONG_TIEN_6T]")
                appendCsvRow(
                    sb,
                    "Thang", "TonDauThang", "ThuNo131DenHan", "ThuHoiQuaHan131",
                    "TongDongTienVao", "TraNo331DenHan", "TraNoQuaHan331", "DuChiLuongBHXH",
                    "TongDongTienRa", "DongTienRong", "TonCuoiThang", "CanhBaoThieuHut"
                )
                data.cashFlowForecast.months.forEach { m ->
                    appendCsvRow(
                        sb,
                        m.fullLabel, m.openingCashBalance, m.scheduledReceivableInflow,
                        m.overdueReceivableRecovery, m.totalInflow, m.scheduledPayableOutflow,
                        m.overduePayableSettlement, m.estimatedPayrollOutflow, m.totalOutflow,
                        m.netCashFlow, m.closingCashBalance, m.isDeficit
                    )
                }
            }
        }

        return sb.toString()
    }

    private fun appendCompanyHeaderSection(
        sb: StringBuilder,
        data: AccountingDashboardModel,
        scope: ReportExportScope,
        exportedAtIso: String
    ) {
        appendCsvRow(sb, "[THONG_TIN_SAO_LUU_DOANH_NGHIEP]")
        appendCsvRow(sb, "TruongThongTin", "GiaTri")
        appendCsvRow(sb, "PhienBanSaoLuu", BACKUP_SCHEMA_VERSION)
        appendCsvRow(sb, "ChuanKeToan", "Thông tư 99/2025/TT-BTC")
        appendCsvRow(sb, "PhamViXuat", scope.labelVi)
        appendCsvRow(sb, "ThoiDiemXuat", exportedAtIso)
        appendCsvRow(sb, "TenDoanhNghiep", data.profile.companyName)
        appendCsvRow(sb, "MaSoThue", data.profile.taxCode)
        appendCsvRow(sb, "DiaChi", data.profile.address)
        appendCsvRow(sb, "NamTaiChinh", data.profile.fiscalYear)
        appendCsvRow(sb, "KyBaoCao", data.selectedPeriod.displayLabel(data.profile.fiscalYear))
        appendCsvRow(sb, "DonViTienTe", data.profile.accountingCurrency)
        appendCsvRow(sb, "ThueSuatTNDN", data.profile.corporateTaxRate)
    }

    private fun appendSectionTitle(sb: StringBuilder, title: String) {
        sb.append("\r\n")
        appendCsvRow(sb, title)
    }

    private fun appendStatementCsv(
        sb: StringBuilder,
        lines: List<StatementLineItem>,
        includeOpening: Boolean
    ) {
        if (includeOpening) {
            appendCsvRow(sb, "MaSo", "ChiTieu", "SoCuoiKy", "SoDauNam", "CongThuc")
            lines.forEach { item ->
                appendCsvRow(sb, item.code, item.name, item.currentAmount, item.openingAmount, item.formula)
            }
        } else {
            appendCsvRow(sb, "MaSo", "ChiTieu", "SoKyNay", "CongThuc")
            lines.forEach { item ->
                appendCsvRow(sb, item.code, item.name, item.currentAmount, item.formula)
            }
        }
    }

    private fun appendTrialBalanceCsv(sb: StringBuilder, data: AccountingDashboardModel) {
        val tb = data.reports.trialBalance
        appendCsvRow(
            sb,
            "MaTK", "TenTaiKhoan", "DauKyNo", "DauKyCo",
            "PhatSinhNo", "PhatSinhCo", "CuoiKyNo", "CuoiKyCo"
        )
        tb.rows.filter { it.hasActivityOrBalance }.forEach { r ->
            appendCsvRow(
                sb,
                r.accountCode, r.accountName, r.openingDebit, r.openingCredit,
                r.periodDebit, r.periodCredit, r.closingDebit, r.closingCredit
            )
        }
        appendCsvRow(
            sb,
            "TONG", "Tổng cộng", tb.totalOpeningDebit, tb.totalOpeningCredit,
            tb.totalPeriodDebit, tb.totalPeriodCredit, tb.totalClosingDebit, tb.totalClosingCredit
        )
    }

    private fun appendPartnerDebtCsv(sb: StringBuilder, data: AccountingDashboardModel) {
        appendCsvRow(
            sb,
            "MaDoiTuong", "TenDoiTuong", "PhanLoai", "HanThanhToanNgay",
            "PhaiThuDauKy131", "PhaiThuTang131", "PhaiThuGiam131", "PhaiThuCuoiKy131",
            "PhaiTraDauKy331", "PhaiTraTang331", "PhaiTraGiam331", "PhaiTraCuoiKy331",
            "SoChungTu", "NgayChungTuCuoi"
        )
        data.partnerDebts.forEach { d ->
            appendCsvRow(
                sb,
                d.partner.partnerCode, d.partner.name, d.partner.resolvedType().labelVi,
                d.partner.paymentTermDays,
                d.openingReceivable131, d.periodReceivableIncrease131, d.periodReceivableDecrease131,
                d.receivableBalance131,
                d.openingPayable331, d.periodPayableIncrease331, d.periodPayableDecrease331,
                d.payableBalance331, d.voucherCount, d.lastVoucherDate
            )
        }
    }

    private fun appendProductsCsv(sb: StringBuilder, data: AccountingDashboardModel) {
        appendCsvRow(
            sb,
            "MaSP", "TenSanPham", "TrongLuong", "DonViTrongLuong", "QuyDoiKg",
            "KhachHang", "DonViTinh", "DonGia", "LienKetAnhGoogleDrive", "GhiChu"
        )
        data.products.forEach { prod ->
            appendCsvRow(
                sb,
                prod.productCode, prod.name, prod.weightValue, prod.resolvedWeightUnit().labelVi,
                prod.weightInKg(), prod.customerName, prod.unitLabel, prod.unitPrice,
                prod.imageDriveUrl, prod.notes
            )
        }
    }

    private fun appendTimesheetCsv(
        sb: StringBuilder,
        data: AccountingDashboardModel,
        allRecords: Boolean
    ) {
        val empById = data.employees.associateBy { it.id }
        appendCsvRow(
            sb,
            "Nam", "Thang", "MaNV", "HoTen", "BoPhan", "CongChuan", "CongDiLam",
            "PhepHuongLuong", "NghiKhongLuong", "GioOTThuong", "GioOTCuoiTuan", "GioOTLeTet",
            "DonGiaOTThoaThuan", "Thuong", "TamUngKhauTru", "ChiTietNgayCong", "GhiChu"
        )
        val records = if (allRecords) {
            data.attendanceRecords.sortedWith(compareBy({ it.year }, { it.month }, { empById[it.employeeId]?.employeeCode.orEmpty() }))
        } else {
            val year = data.profile.fiscalYear
            val month = data.selectedPayrollMonth
            val byEmp = data.attendanceRecords
                .filter { it.year == year && it.month == month.toLong() }
                .associateBy { it.employeeId }
            data.employees.filter { it.active }.map { emp ->
                byEmp[emp.id] ?: PayrollEngine.defaultAttendance(emp.id, year, month)
            }
        }
        records.forEach { rec ->
            val emp = empById[rec.employeeId]
            val dailyCompact = rec.dailyMarks.entries
                .sortedBy { it.key.toIntOrNull() ?: Int.MAX_VALUE }
                .joinToString(";") { (d, c) -> "$d:$c" }
            val agreedRate = rec.agreedOvertimeHourlyRate.takeIf { it > 0L } ?: (emp?.overtimeHourlyRate ?: 0L)
            appendCsvRow(
                sb,
                rec.year, rec.month, emp?.employeeCode ?: rec.employeeId, emp?.fullName.orEmpty(),
                emp?.resolvedDepartment()?.labelVi.orEmpty(),
                rec.standardWorkDays, rec.workedDays, rec.paidLeaveDays, rec.unpaidLeaveDays,
                rec.overtimeHoursWeekday, rec.overtimeHoursWeekend, rec.overtimeHoursHoliday,
                agreedRate, rec.bonus, rec.advanceOrDeduction, dailyCompact, rec.note
            )
        }
    }

    private fun appendCsvRow(sb: StringBuilder, vararg cells: Any?) {
        cells.forEachIndexed { index, value ->
            if (index > 0) sb.append(',')
            sb.append(csvEscape(value?.toString().orEmpty()))
        }
        sb.append("\r\n")
    }

    internal fun csvEscape(raw: String): String {
        val needsQuoting = raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (!needsQuoting) {
            raw
        } else {
            buildString(raw.length + 4) {
                append('"')
                raw.forEach { ch ->
                    if (ch == '"') append("\"\"") else append(ch)
                }
                append('"')
            }
        }
    }

    private fun currentIsoTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date())

    // =========================================================================
    // 3. PURE-KOTLIN PRETTY JSON WRITER (RFC 8259)
    // =========================================================================

    private class PrettyJsonWriter(private val sb: StringBuilder) {
        private var indent = 0
        private val hasEntryStack = ArrayDeque<Boolean>()

        fun obj(block: () -> Unit) {
            sb.append("{\n")
            indent += 2
            hasEntryStack.addLast(false)
            block()
            val hadEntries = hasEntryStack.removeLast()
            indent -= 2
            if (hadEntries) sb.append('\n')
            appendIndent()
            sb.append('}')
        }

        fun elemObj(block: () -> Unit) {
            beforeArrayElement()
            obj(block)
        }

        fun fieldObj(name: String, block: () -> Unit) {
            beforeField(name)
            obj(block)
        }

        fun fieldArray(name: String, block: () -> Unit) {
            beforeField(name)
            sb.append("[\n")
            indent += 2
            hasEntryStack.addLast(false)
            block()
            val hadEntries = hasEntryStack.removeLast()
            indent -= 2
            if (hadEntries) sb.append('\n')
            appendIndent()
            sb.append(']')
        }

        fun field(name: String, value: String) {
            beforeField(name)
            appendJsonString(value)
        }

        fun field(name: String, value: Long) {
            beforeField(name)
            sb.append(value)
        }

        fun field(name: String, value: Int) {
            beforeField(name)
            sb.append(value)
        }

        fun field(name: String, value: Double) {
            beforeField(name)
            if (value.isNaN() || value.isInfinite()) {
                sb.append("0")
            } else {
                sb.append(value)
            }
        }

        fun field(name: String, value: Boolean) {
            beforeField(name)
            sb.append(if (value) "true" else "false")
        }

        private fun beforeField(name: String) {
            if (hasEntryStack.last()) {
                sb.append(",\n")
            } else {
                hasEntryStack[hasEntryStack.lastIndex] = true
            }
            appendIndent()
            appendJsonString(name)
            sb.append(": ")
        }

        private fun beforeArrayElement() {
            if (hasEntryStack.last()) {
                sb.append(",\n")
            } else {
                hasEntryStack[hasEntryStack.lastIndex] = true
            }
            appendIndent()
        }

        private fun appendIndent() {
            repeat(indent) { sb.append(' ') }
        }

        private fun appendJsonString(raw: String) {
            sb.append('"')
            for (ch in raw) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> {
                        if (ch.code < 0x20) {
                            sb.append("\\u%04x".format(Locale.US, ch.code))
                        } else {
                            sb.append(ch)
                        }
                    }
                }
            }
            sb.append('"')
        }
    }
}
