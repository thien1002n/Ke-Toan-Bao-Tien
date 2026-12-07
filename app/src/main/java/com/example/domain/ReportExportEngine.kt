package com.example.domain

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.model.StatementLineItem
import com.example.data.model.TrialBalanceRow
import com.example.ui.components.Formatters
import com.example.ui.viewmodel.AccountingDashboardModel
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ReportExportFormat(
    val extension: String,
    val mimeType: String,
    val titleVi: String,
    val subtitleVi: String
) {
    JSON(
        extension = "json",
        mimeType = "application/json",
        titleVi = "JSON (.json) — Sao lưu chuẩn",
        subtitleVi = "Sao lưu đầy đủ cấu trúc dữ liệu (tài khoản, chứng từ, công nợ, sản phẩm, nhân sự, BCTC & dự báo)"
    ),
    CSV(
        extension = "csv",
        mimeType = "text/csv",
        titleVi = "CSV (.csv) — Bảng dữ liệu",
        subtitleVi = "Tệp bảng dữ liệu UTF-8 (có BOM tiếng Việt), mở trực tiếp trên Excel, Google Sheets & lưu trữ dài hạn"
    ),
    EXCEL(
        extension = "xlsx",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        titleVi = "Excel (.xlsx)",
        subtitleVi = "Bảng tính nhiều trang tính (B01, B02, B03, CĐPS), định dạng số kế toán chuẩn Excel & Google Sheets"
    ),
    PDF(
        extension = "pdf",
        mimeType = "application/pdf",
        titleVi = "PDF (.pdf)",
        subtitleVi = "Báo cáo khổ A4 trình bày chuẩn Thông tư 99/2025/TT-BTC, sẵn sàng in ấn và ký duyệt"
    ),
    XML(
        extension = "xml",
        mimeType = "application/xml",
        titleVi = "XML (.xml)",
        subtitleVi = "Tệp dữ liệu cấu trúc chuẩn UTF-8 phục vụ lưu trữ điện tử, đối chiếu và tích hợp phần mềm"
    )
}

enum class ReportExportScope(
    val fileSlug: String,
    val labelVi: String
) {
    FULL_BACKUP("SaoLuu_DuLieu", "Sao lưu toàn bộ dữ liệu"),
    FULL_PACKAGE("TronBo_BCTC", "Trọn bộ BCTC (B01, B02, B03 & CĐPS)"),
    B01_ONLY("B01_DN", "Chỉ B01-DN (Tình hình TC)"),
    B02_ONLY("B02_DN", "Chỉ B02-DN (KQ Kinh doanh)"),
    B03_ONLY("B03_DN", "Chỉ B03-DN (Lưu chuyển TT)"),
    TRIAL_BALANCE_ONLY("Bang_CDPS", "Chỉ Bảng CĐPS"),
    TIMESHEET_ONLY("Bang_Cham_Cong", "Bảng chấm công NV"),
    PARTNER_DEBT_ONLY("CongNo_131_331", "Công nợ 131/331"),
    PRODUCTS_ONLY("DanhMuc_SanPham", "Danh mục Sản phẩm");

    val includesB01: Boolean get() = this == FULL_BACKUP || this == FULL_PACKAGE || this == B01_ONLY
    val includesB02: Boolean get() = this == FULL_BACKUP || this == FULL_PACKAGE || this == B02_ONLY
    val includesB03: Boolean get() = this == FULL_BACKUP || this == FULL_PACKAGE || this == B03_ONLY
    val includesTrialBalance: Boolean get() = this == FULL_BACKUP || this == FULL_PACKAGE || this == TRIAL_BALANCE_ONLY
    val includesTimesheet: Boolean get() = this == FULL_BACKUP || this == TIMESHEET_ONLY
    val includesPartnerDebt: Boolean get() = this == FULL_BACKUP || this == PARTNER_DEBT_ONLY
    val includesProducts: Boolean get() = this == FULL_BACKUP || this == PRODUCTS_ONLY
}

object ReportExportEngine {

    fun suggestedFileName(
        data: AccountingDashboardModel,
        format: ReportExportFormat,
        scope: ReportExportScope
    ): String {
        val year = data.profile.fiscalYear
        if (scope == ReportExportScope.FULL_BACKUP) {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val mstSlug = data.profile.taxCode.replace("[^A-Za-z0-9]".toRegex(), "").take(14)
            return if (mstSlug.isNotBlank()) {
                "SaoLuu_KeToan99_${mstSlug}_${year}_${stamp}.${format.extension}"
            } else {
                "SaoLuu_KeToan99_${year}_${stamp}.${format.extension}"
            }
        }
        if (scope == ReportExportScope.TIMESHEET_ONLY) {
            val mm = "%02d".format(data.selectedPayrollMonth)
            return "BangChamCong_T${mm}_${year}.${format.extension}"
        }
        val periodCode = data.selectedPeriod.shortCode.replace("[^A-Za-z0-9_-]".toRegex(), "")
        return "TT99_${scope.fileSlug}_${periodCode}_${year}.${format.extension}"
    }

    fun generateBytes(
        data: AccountingDashboardModel,
        format: ReportExportFormat,
        scope: ReportExportScope
    ): ByteArray = when (format) {
        ReportExportFormat.JSON -> AccountingBackupExportEngine.generateJson(data, scope).toByteArray(Charsets.UTF_8)
        ReportExportFormat.CSV -> AccountingBackupExportEngine.generateCsv(data, scope).toByteArray(Charsets.UTF_8)
        ReportExportFormat.EXCEL -> generateXlsx(data, scope)
        ReportExportFormat.PDF -> generatePdf(data, scope)
        ReportExportFormat.XML -> generateXml(data, scope).toByteArray(Charsets.UTF_8)
    }

    // =========================================================================
    // 1. GENUINE OFFICE OPEN XML (.XLSX) GENERATOR
    // =========================================================================

    private data class XlsxSheetSpec(
        val sheetName: String,
        val xmlContent: String
    )

    private fun generateXlsx(
        data: AccountingDashboardModel,
        scope: ReportExportScope
    ): ByteArray {
        val periodLabel = data.selectedPeriod.displayLabel(data.profile.fiscalYear)
        val sheets = buildList {
            if (scope.includesB01) {
                add(
                    XlsxSheetSpec(
                        sheetName = "B01-DN",
                        xmlContent = buildStatementWorksheetXml(
                            companyName = data.profile.companyName,
                            taxCode = data.profile.taxCode,
                            address = data.profile.address,
                            formCode = "Mẫu số B01-DN",
                            reportTitle = "BÁO CÁO TÌNH HÌNH TÀI CHÍNH",
                            periodLabel = periodLabel,
                            includeOpeningCol = true,
                            lines = data.reports.balanceSheet.lines
                        )
                    )
                )
            }
            if (scope.includesB02) {
                add(
                    XlsxSheetSpec(
                        sheetName = "B02-DN",
                        xmlContent = buildStatementWorksheetXml(
                            companyName = data.profile.companyName,
                            taxCode = data.profile.taxCode,
                            address = data.profile.address,
                            formCode = "Mẫu số B02-DN",
                            reportTitle = "BÁO CÁO KẾT QUẢ HOẠT ĐỘNG KINH DOANH",
                            periodLabel = periodLabel,
                            includeOpeningCol = false,
                            lines = data.reports.incomeStatement.lines
                        )
                    )
                )
            }
            if (scope.includesB03) {
                add(
                    XlsxSheetSpec(
                        sheetName = "B03-DN",
                        xmlContent = buildStatementWorksheetXml(
                            companyName = data.profile.companyName,
                            taxCode = data.profile.taxCode,
                            address = data.profile.address,
                            formCode = "Mẫu số B03-DN",
                            reportTitle = "BÁO CÁO LƯU CHUYỂN TIỀN TỆ (TRỰC TIẾP)",
                            periodLabel = periodLabel,
                            includeOpeningCol = false,
                            lines = data.reports.cashFlowStatement.lines
                        )
                    )
                )
            }
            if (scope.includesTrialBalance) {
                add(
                    XlsxSheetSpec(
                        sheetName = "Bang CDPS",
                        xmlContent = buildTrialBalanceWorksheetXml(
                            companyName = data.profile.companyName,
                            taxCode = data.profile.taxCode,
                            periodLabel = periodLabel,
                            rows = data.reports.trialBalance.rows.filter { it.hasActivityOrBalance },
                            totalOpeningDebit = data.reports.trialBalance.totalOpeningDebit,
                            totalOpeningCredit = data.reports.trialBalance.totalOpeningCredit,
                            totalPeriodDebit = data.reports.trialBalance.totalPeriodDebit,
                            totalPeriodCredit = data.reports.trialBalance.totalPeriodCredit,
                            totalClosingDebit = data.reports.trialBalance.totalClosingDebit,
                            totalClosingCredit = data.reports.trialBalance.totalClosingCredit
                        )
                    )
                )
            }
            if (scope.includesTimesheet) {
                add(
                    XlsxSheetSpec(
                        sheetName = "Cham Cong T${data.selectedPayrollMonth}",
                        xmlContent = buildTimesheetWorksheetXml(data)
                    )
                )
            }
            if (scope.includesPartnerDebt) {
                add(
                    XlsxSheetSpec(
                        sheetName = "Cong No 131-331",
                        xmlContent = buildPartnerDebtWorksheetXml(data, periodLabel)
                    )
                )
            }
            if (scope.includesProducts) {
                add(
                    XlsxSheetSpec(
                        sheetName = "Danh Muc SP",
                        xmlContent = buildProductsWorksheetXml(data)
                    )
                )
            }
        }

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", buildContentTypesXml(sheets.size))
            writeZipEntry(zos, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zos, "xl/workbook.xml", buildWorkbookXml(sheets))
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheets.size))
            writeZipEntry(zos, "xl/styles.xml", XLSX_STYLES_XML)
            sheets.forEachIndexed { idx, sheet ->
                writeZipEntry(zos, "xl/worksheets/sheet${idx + 1}.xml", sheet.xmlContent)
            }
        }
        return out.toByteArray()
    }

    private fun writeZipEntry(zos: ZipOutputStream, path: String, content: String) {
        val entry = ZipEntry(path)
        zos.putNextEntry(entry)
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun buildContentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("""</Types>""")
    }

    private fun buildWorkbookXml(sheets: List<XlsxSheetSpec>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        sheets.forEachIndexed { idx, spec ->
            append("""<sheet name="${xmlEsc(spec.sheetName)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("""</Relationships>""")
    }

    // Style indices in XLSX_STYLES_XML:
    // 0 = Normal text
    // 1 = Title bold (13pt emerald)
    // 2 = Subtitle italic / muted
    // 3 = Table Header (white bold on dark emerald #0D3B2E)
    // 4 = Bold text (section/subtotal)
    // 5 = Normal number (#,##0)
    // 6 = Bold number (#,##0)
    // 7 = Major Total text (bold on soft emerald #E6F4EE)
    // 8 = Major Total number (#,##0 bold on soft emerald #E6F4EE)
    private fun buildStatementWorksheetXml(
        companyName: String,
        taxCode: String,
        address: String,
        formCode: String,
        reportTitle: String,
        periodLabel: String,
        includeOpeningCol: Boolean,
        lines: List<StatementLineItem>
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("<cols>")
        append("""<col min="1" max="1" width="12" customWidth="1"/>""")
        append("""<col min="2" max="2" width="48" customWidth="1"/>""")
        append("""<col min="3" max="3" width="22" customWidth="1"/>""")
        if (includeOpeningCol) {
            append("""<col min="4" max="4" width="22" customWidth="1"/>""")
            append("""<col min="5" max="5" width="46" customWidth="1"/>""")
        } else {
            append("""<col min="4" max="4" width="46" customWidth="1"/>""")
        }
        append("</cols>")
        append("<sheetData>")

        var rowIdx = 1
        append(xlsxRow(rowIdx++, listOf("A" to strCell(companyName, 1))))
        val taxAndAddr = listOfNotNull(
            taxCode.takeIf { it.isNotBlank() }?.let { "MST: $it" },
            address.takeIf { it.isNotBlank() }?.let { "Địa chỉ: $it" }
        ).joinToString(" • ").ifBlank { "Ban hành theo Thông tư 99/2025/TT-BTC" }
        append(xlsxRow(rowIdx++, listOf("A" to strCell(taxAndAddr, 2))))
        append(xlsxRow(rowIdx++, listOf("A" to strCell("$formCode — $reportTitle", 1))))
        append(xlsxRow(rowIdx++, listOf("A" to strCell("Kỳ báo cáo: $periodLabel • Đơn vị tính: VNĐ", 2))))
        rowIdx++ // Blank spacer row

        if (includeOpeningCol) {
            append(
                xlsxRow(
                    rowIdx++,
                    listOf(
                        "A" to strCell("Mã số", 3),
                        "B" to strCell("Chỉ tiêu", 3),
                        "C" to strCell("Số cuối kỳ (VNĐ)", 3),
                        "D" to strCell("Số đầu năm (VNĐ)", 3),
                        "E" to strCell("Công thức Thông tư 99", 3)
                    )
                )
            )
        } else {
            append(
                xlsxRow(
                    rowIdx++,
                    listOf(
                        "A" to strCell("Mã số", 3),
                        "B" to strCell("Chỉ tiêu", 3),
                        "C" to strCell("Kỳ này (VNĐ)", 3),
                        "D" to strCell("Công thức Thông tư 99", 3)
                    )
                )
            )
        }

        lines.forEach { item ->
            val txtStyle = when {
                item.isMajorTotal -> 7
                item.isSectionHeader || item.isSubTotal -> 4
                else -> 0
            }
            val numStyle = when {
                item.isMajorTotal -> 8
                item.isSectionHeader || item.isSubTotal -> 6
                else -> 5
            }
            if (includeOpeningCol) {
                append(
                    xlsxRow(
                        rowIdx++,
                        listOf(
                            "A" to strCell(item.code, txtStyle),
                            "B" to strCell(item.name, txtStyle),
                            "C" to numCell(item.currentAmount, numStyle),
                            "D" to numCell(item.openingAmount, numStyle),
                            "E" to strCell(item.formula, txtStyle)
                        )
                    )
                )
            } else {
                append(
                    xlsxRow(
                        rowIdx++,
                        listOf(
                            "A" to strCell(item.code, txtStyle),
                            "B" to strCell(item.name, txtStyle),
                            "C" to numCell(item.currentAmount, numStyle),
                            "D" to strCell(item.formula, txtStyle)
                        )
                    )
                )
            }
        }

        append("</sheetData></worksheet>")
    }

    private fun buildTrialBalanceWorksheetXml(
        companyName: String,
        taxCode: String,
        periodLabel: String,
        rows: List<TrialBalanceRow>,
        totalOpeningDebit: Long,
        totalOpeningCredit: Long,
        totalPeriodDebit: Long,
        totalPeriodCredit: Long,
        totalClosingDebit: Long,
        totalClosingCredit: Long
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("<cols>")
        append("""<col min="1" max="1" width="12" customWidth="1"/>""")
        append("""<col min="2" max="2" width="40" customWidth="1"/>""")
        for (c in 3..8) {
            append("""<col min="$c" max="$c" width="18" customWidth="1"/>""")
        }
        append("</cols>")
        append("<sheetData>")

        var rowIdx = 1
        append(xlsxRow(rowIdx++, listOf("A" to strCell(companyName, 1))))
        append(xlsxRow(rowIdx++, listOf("A" to strCell("BẢNG CÂN ĐỐI PHÁT SINH TÀI KHOẢN (TT99) — Kỳ: $periodLabel${if (taxCode.isNotBlank()) " • MST: $taxCode" else ""}", 2))))
        rowIdx++

        append(
            xlsxRow(
                rowIdx++,
                listOf(
                    "A" to strCell("Mã TK", 3),
                    "B" to strCell("Tên tài khoản", 3),
                    "C" to strCell("Đầu kỳ Nợ", 3),
                    "D" to strCell("Đầu kỳ Có", 3),
                    "E" to strCell("Phát sinh Nợ", 3),
                    "F" to strCell("Phát sinh Có", 3),
                    "G" to strCell("Cuối kỳ Nợ", 3),
                    "H" to strCell("Cuối kỳ Có", 3)
                )
            )
        )

        rows.forEach { r ->
            append(
                xlsxRow(
                    rowIdx++,
                    listOf(
                        "A" to strCell(r.accountCode, 0),
                        "B" to strCell(r.accountName, 0),
                        "C" to numCell(r.openingDebit, 5),
                        "D" to numCell(r.openingCredit, 5),
                        "E" to numCell(r.periodDebit, 5),
                        "F" to numCell(r.periodCredit, 5),
                        "G" to numCell(r.closingDebit, 5),
                        "H" to numCell(r.closingCredit, 5)
                    )
                )
            )
        }

        append(
            xlsxRow(
                rowIdx,
                listOf(
                    "A" to strCell("TỔNG", 7),
                    "B" to strCell("TỔNG CỘNG BẢNG CÂN ĐỐI PHÁT SINH", 7),
                    "C" to numCell(totalOpeningDebit, 8),
                    "D" to numCell(totalOpeningCredit, 8),
                    "E" to numCell(totalPeriodDebit, 8),
                    "F" to numCell(totalPeriodCredit, 8),
                    "G" to numCell(totalClosingDebit, 8),
                    "H" to numCell(totalClosingCredit, 8)
                )
            )
        )

        append("</sheetData></worksheet>")
    }

    private fun buildTimesheetWorksheetXml(data: AccountingDashboardModel): String = buildString {
        val year = data.profile.fiscalYear
        val month = data.selectedPayrollMonth
        val daysCount = PayrollEngine.daysInMonth(year, month)
        val activeEmployees = data.employees.filter { it.active }
        val attendanceByEmp = data.attendanceRecords
            .filter { it.year == year && it.month == month.toLong() }
            .associateBy { it.employeeId }

        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("<cols>")
        append("""<col min="1" max="1" width="6" customWidth="1"/>""")
        append("""<col min="2" max="2" width="12" customWidth="1"/>""")
        append("""<col min="3" max="3" width="26" customWidth="1"/>""")
        append("""<col min="4" max="4" width="18" customWidth="1"/>""")
        for (c in 5..(4 + daysCount)) {
            append("""<col min="$c" max="$c" width="5" customWidth="1"/>""")
        }
        for (c in (5 + daysCount)..(8 + daysCount)) {
            append("""<col min="$c" max="$c" width="10" customWidth="1"/>""")
        }
        append("</cols>")
        append("<sheetData>")

        var rowIdx = 1
        append(xlsxRow(rowIdx++, listOf("A" to strCell(data.profile.companyName, 1))))
        append(
            xlsxRow(
                rowIdx++,
                listOf("A" to strCell("BẢNG CHẤM CÔNG NHÂN VIÊN THÁNG $month/$year (Mẫu 01a-LĐTL)${if (data.profile.taxCode.isNotBlank()) " • MST: ${data.profile.taxCode}" else ""}", 2))
            )
        )
        rowIdx++

        val headerCells = buildList {
            add(xlsxColName(1) to strCell("STT", 3))
            add(xlsxColName(2) to strCell("Mã NV", 3))
            add(xlsxColName(3) to strCell("Họ và tên", 3))
            add(xlsxColName(4) to strCell("Bộ phận", 3))
            for (d in 1..daysCount) {
                val wd = PayrollEngine.dayOfWeekShortVi(year, month, d)
                add(xlsxColName(4 + d) to strCell("%02d($wd)".format(d), 3))
            }
            add(xlsxColName(5 + daysCount) to strCell("Công đi làm", 3))
            add(xlsxColName(6 + daysCount) to strCell("Phép/Lễ", 3))
            add(xlsxColName(7 + daysCount) to strCell("Không lương", 3))
            add(xlsxColName(8 + daysCount) to strCell("Giờ OT", 3))
        }
        append(xlsxRow(rowIdx++, headerCells))

        var sumWorked = 0.0
        var sumPaidLeave = 0.0
        var sumUnpaid = 0.0
        var sumOt = 0.0

        activeEmployees.forEachIndexed { idx, emp ->
            val rec = attendanceByEmp[emp.id] ?: PayrollEngine.defaultAttendance(emp.id, year, month)
            sumWorked += rec.workedDays
            sumPaidLeave += rec.paidLeaveDays
            sumUnpaid += rec.unpaidLeaveDays
            sumOt += rec.totalOvertimeHours

            val rowCells = buildList {
                add(xlsxColName(1) to numCell((idx + 1).toLong(), 0))
                add(xlsxColName(2) to strCell(emp.employeeCode, 0))
                add(xlsxColName(3) to strCell(emp.fullName, 0))
                add(xlsxColName(4) to strCell(emp.resolvedDepartment().labelVi, 0))
                for (d in 1..daysCount) {
                    val mark = rec.markForDay(d)?.shortSymbol.orEmpty()
                    val ot = rec.overtimeForDay(d)
                    val cellText = when {
                        mark.isNotEmpty() && ot > 0.0 -> "$mark+${formatDecimalShort(ot)}h"
                        mark.isNotEmpty() -> mark
                        ot > 0.0 -> "+${formatDecimalShort(ot)}h"
                        else -> ""
                    }
                    add(xlsxColName(4 + d) to strCell(cellText, 0))
                }
                add(xlsxColName(5 + daysCount) to strCell(formatDecimalShort(rec.workedDays), 4))
                add(xlsxColName(6 + daysCount) to strCell(formatDecimalShort(rec.paidLeaveDays), 0))
                add(xlsxColName(7 + daysCount) to strCell(formatDecimalShort(rec.unpaidLeaveDays), 0))
                add(xlsxColName(8 + daysCount) to strCell(formatDecimalShort(rec.totalOvertimeHours), 0))
            }
            append(xlsxRow(rowIdx++, rowCells))
        }

        val totalCells = buildList {
            add(xlsxColName(1) to strCell("", 7))
            add(xlsxColName(2) to strCell("TỔNG", 7))
            add(xlsxColName(3) to strCell("Tổng cộng (${activeEmployees.size} nhân viên)", 7))
            add(xlsxColName(4) to strCell("", 7))
            for (d in 1..daysCount) {
                val present = activeEmployees.sumOf { emp ->
                    val rec = attendanceByEmp[emp.id] ?: PayrollEngine.defaultAttendance(emp.id, year, month)
                    rec.markForDay(d)?.workDayWeight ?: 0.0
                }
                add(xlsxColName(4 + d) to strCell(if (present > 0.0) formatDecimalShort(present) else "", 7))
            }
            add(xlsxColName(5 + daysCount) to strCell(formatDecimalShort(sumWorked), 7))
            add(xlsxColName(6 + daysCount) to strCell(formatDecimalShort(sumPaidLeave), 7))
            add(xlsxColName(7 + daysCount) to strCell(formatDecimalShort(sumUnpaid), 7))
            add(xlsxColName(8 + daysCount) to strCell(formatDecimalShort(sumOt), 7))
        }
        append(xlsxRow(rowIdx, totalCells))

        append("</sheetData></worksheet>")
    }

    private fun xlsxColName(oneBasedIndex: Int): String {
        var n = oneBasedIndex
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.insert(0, ('A' + rem))
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun formatDecimalShort(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(Locale.US, "%.1f", v)

    private fun buildPartnerDebtWorksheetXml(
        data: AccountingDashboardModel,
        periodLabel: String
    ): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        sb.append("""<col min="1" max="1" width="12" customWidth="1"/>""")
        sb.append("""<col min="2" max="2" width="32" customWidth="1"/>""")
        sb.append("""<col min="3" max="3" width="16" customWidth="1"/>""")
        sb.append("""<col min="4" max="11" width="18" customWidth="1"/>""")
        sb.append("</cols><sheetData>")

        var r = 1
        sb.append(xlsxRow(r++, listOf("A" to strCell(data.profile.companyName, 1))))
        sb.append(xlsxRow(r++, listOf("A" to strCell("MST: ${data.profile.taxCode.ifBlank { "Chưa cập nhật" }} • Kỳ: $periodLabel", 2))))
        sb.append(xlsxRow(r++, listOf("A" to strCell("BẢNG TỔNG HỢP CÔNG NỢ PHẢI THU (TK 131) & PHẢI TRẢ (TK 331)", 1))))
        r++
        sb.append(
            xlsxRow(
                r++,
                listOf(
                    "A" to strCell("Mã ĐT", 3),
                    "B" to strCell("Tên khách hàng / nhà cung cấp", 3),
                    "C" to strCell("Nhóm", 3),
                    "D" to strCell("Phải thu ĐK (131)", 3),
                    "E" to strCell("PS Tăng 131", 3),
                    "F" to strCell("Đã thu 131", 3),
                    "G" to strCell("Còn phải thu 131", 3),
                    "H" to strCell("Phải trả ĐK (331)", 3),
                    "I" to strCell("PS Tăng 331", 3),
                    "J" to strCell("Đã trả 331", 3),
                    "K" to strCell("Còn phải trả 331", 3)
                )
            )
        )

        var sumArOpen = 0L; var sumArInc = 0L; var sumArDec = 0L; var sumArEnd = 0L
        var sumApOpen = 0L; var sumApInc = 0L; var sumApDec = 0L; var sumApEnd = 0L

        data.partnerDebts.forEach { d ->
            sumArOpen += d.openingReceivable131
            sumArInc += d.periodReceivableIncrease131
            sumArDec += d.periodReceivableDecrease131
            sumArEnd += d.receivableBalance131
            sumApOpen += d.openingPayable331
            sumApInc += d.periodPayableIncrease331
            sumApDec += d.periodPayableDecrease331
            sumApEnd += d.payableBalance331
            sb.append(
                xlsxRow(
                    r++,
                    listOf(
                        "A" to strCell(d.partner.partnerCode, 0),
                        "B" to strCell(d.partner.name, 0),
                        "C" to strCell(d.partner.resolvedType().labelVi, 0),
                        "D" to numCell(d.openingReceivable131, 5),
                        "E" to numCell(d.periodReceivableIncrease131, 5),
                        "F" to numCell(d.periodReceivableDecrease131, 5),
                        "G" to numCell(d.receivableBalance131, 6),
                        "H" to numCell(d.openingPayable331, 5),
                        "I" to numCell(d.periodPayableIncrease331, 5),
                        "J" to numCell(d.periodPayableDecrease331, 5),
                        "K" to numCell(d.payableBalance331, 6)
                    )
                )
            )
        }

        sb.append(
            xlsxRow(
                r,
                listOf(
                    "A" to strCell("", 7),
                    "B" to strCell("TỔNG CỘNG CÔNG NỢ", 7),
                    "C" to strCell("", 7),
                    "D" to numCell(sumArOpen, 8),
                    "E" to numCell(sumArInc, 8),
                    "F" to numCell(sumArDec, 8),
                    "G" to numCell(sumArEnd, 8),
                    "H" to numCell(sumApOpen, 8),
                    "I" to numCell(sumApInc, 8),
                    "J" to numCell(sumApDec, 8),
                    "K" to numCell(sumApEnd, 8)
                )
            )
        )
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun buildProductsWorksheetXml(data: AccountingDashboardModel): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("<cols>")
        sb.append("""<col min="1" max="1" width="14" customWidth="1"/>""")
        sb.append("""<col min="2" max="2" width="32" customWidth="1"/>""")
        sb.append("""<col min="3" max="3" width="16" customWidth="1"/>""")
        sb.append("""<col min="4" max="4" width="28" customWidth="1"/>""")
        sb.append("""<col min="5" max="5" width="12" customWidth="1"/>""")
        sb.append("""<col min="6" max="6" width="18" customWidth="1"/>""")
        sb.append("""<col min="7" max="7" width="32" customWidth="1"/>""")
        sb.append("""<col min="8" max="8" width="44" customWidth="1"/>""")
        sb.append("</cols><sheetData>")

        var r = 1
        sb.append(xlsxRow(r++, listOf("A" to strCell(data.profile.companyName, 1))))
        sb.append(xlsxRow(r++, listOf("A" to strCell("DANH MỤC SẢN PHẨM (TÊN, TRỌNG LƯỢNG, KHÁCH HÀNG, ẢNH GOOGLE DRIVE)", 1))))
        r++
        sb.append(
            xlsxRow(
                r++,
                listOf(
                    "A" to strCell("Mã SP", 3),
                    "B" to strCell("Tên sản phẩm", 3),
                    "C" to strCell("Trọng lượng", 3),
                    "D" to strCell("Khách hàng", 3),
                    "E" to strCell("ĐVT", 3),
                    "F" to strCell("Đơn giá (VNĐ)", 3),
                    "G" to strCell("Quy cách / Ghi chú", 3),
                    "H" to strCell("Liên kết ảnh Google Drive", 3)
                )
            )
        )

        data.products.forEach { prod ->
            val wt = "${formatDecimalShort(prod.weightValue)} ${prod.resolvedWeightUnit().labelVi}"
            sb.append(
                xlsxRow(
                    r++,
                    listOf(
                        "A" to strCell(prod.productCode, 0),
                        "B" to strCell(prod.name, 0),
                        "C" to strCell(wt, 0),
                        "D" to strCell(prod.customerName, 0),
                        "E" to strCell(prod.unitLabel, 0),
                        "F" to numCell(prod.unitPrice, 5),
                        "G" to strCell(prod.notes, 0),
                        "H" to strCell(prod.imageDriveUrl, 0)
                    )
                )
            )
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private sealed class XlsxCell(val style: Int) {
        class Str(val value: String, style: Int) : XlsxCell(style)
        class Num(val value: Long, style: Int) : XlsxCell(style)
    }

    private fun strCell(value: String, style: Int): XlsxCell = XlsxCell.Str(value, style)
    private fun numCell(value: Long, style: Int): XlsxCell = XlsxCell.Num(value, style)

    private fun xlsxRow(rowNum: Int, cells: List<Pair<String, XlsxCell>>): String = buildString {
        append("""<row r="$rowNum">""")
        cells.forEach { (col, cell) ->
            when (cell) {
                is XlsxCell.Str -> {
                    append("""<c r="$col$rowNum" t="inlineStr" s="${cell.style}"><is><t>${xmlEsc(cell.value)}</t></is></c>""")
                }
                is XlsxCell.Num -> {
                    append("""<c r="$col$rowNum" s="${cell.style}"><v>${cell.value}</v></c>""")
                }
            }
        }
        append("</row>")
    }

    // =========================================================================
    // 2. NATIVE A4 MULTI-PAGE PDF GENERATOR (android.graphics.pdf.PdfDocument)
    // =========================================================================

    private fun generatePdf(
        data: AccountingDashboardModel,
        scope: ReportExportScope
    ): ByteArray {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f
        val contentWidth = pageWidth - margin * 2f
        val periodLabel = data.selectedPeriod.displayLabel(data.profile.fiscalYear)
        val todayStr = SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN")).format(Date())

        val emeraldDark = Color.rgb(13, 59, 46)
        val emeraldLightBg = Color.rgb(230, 244, 238)
        val sectionBg = Color.rgb(243, 245, 244)
        val borderGray = Color.rgb(205, 214, 210)
        val textDark = Color.rgb(22, 33, 29)
        val textMuted = Color.rgb(92, 108, 102)

        val paintCompany = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emeraldDark
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val paintMeta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 8.5f
        }
        val paintTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val paintHeaderCell = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val paintHeaderCellRight = Paint(paintHeaderCell).apply {
            textAlign = Paint.Align.RIGHT
        }
        val paintRowNormal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 8.5f
        }
        val paintRowBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val paintNumNormal = Paint(paintRowNormal).apply {
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.MONOSPACE
        }
        val paintNumBold = Paint(paintRowBold).apply {
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val paintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val paintStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderGray
            strokeWidth = 0.6f
        }

        var pageNum = 0

        fun drawStatementPdf(
            formCode: String,
            reportTitle: String,
            subtitle: String,
            includeOpening: Boolean,
            lines: List<StatementLineItem>
        ) {
            var page: PdfDocument.Page? = null
            var canvas: android.graphics.Canvas? = null
            var y = 0f

            fun finishCurrentPage(drawSignatures: Boolean = false) {
                val p = page ?: return
                val c = canvas ?: return
                if (drawSignatures && y < pageHeight - 105f) {
                    y += 16f
                    val sigCenter1 = margin + contentWidth * 0.17f
                    val sigCenter2 = margin + contentWidth * 0.50f
                    val sigCenter3 = margin + contentWidth * 0.83f
                    val pSigBold = Paint(paintRowBold).apply { textAlign = Paint.Align.CENTER }
                    val pSigSub = Paint(paintMeta).apply { textAlign = Paint.Align.CENTER }
                    c.drawText("Ngày lập: $todayStr", sigCenter3, y, pSigSub)
                    y += 14f
                    c.drawText("Người lập biểu", sigCenter1, y, pSigBold)
                    c.drawText("Kế toán trưởng", sigCenter2, y, pSigBold)
                    c.drawText("Giám đốc", sigCenter3, y, pSigBold)
                    y += 11f
                    c.drawText("(Ký, họ tên)", sigCenter1, y, pSigSub)
                    c.drawText("(Ký, họ tên)", sigCenter2, y, pSigSub)
                    c.drawText("(Ký, họ tên, đóng dấu)", sigCenter3, y, pSigSub)
                }
                val footerPaint = Paint(paintMeta).apply { textAlign = Paint.Align.RIGHT }
                c.drawText(
                    "BCTC Thông tư 99/2025/TT-BTC • Trang $pageNum",
                    pageWidth - margin,
                    pageHeight - 18f,
                    footerPaint
                )
                pdf.finishPage(p)
                page = null
                canvas = null
            }

            fun startNewPage(isFirstPageOfReport: Boolean) {
                finishCurrentPage(drawSignatures = false)
                pageNum += 1
                val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                page = pdf.startPage(info)
                canvas = page!!.canvas
                val c = canvas!!
                y = margin

                if (isFirstPageOfReport) {
                    // Company Info Header
                    c.drawText(truncateText(data.profile.companyName, paintCompany, 340f), margin, y + 10f, paintCompany)
                    val rightHeader = Paint(paintRowBold).apply { textAlign = Paint.Align.RIGHT; color = emeraldDark }
                    c.drawText(formCode, pageWidth - margin, y + 10f, rightHeader)
                    y += 14f
                    val mstLine = buildString {
                        if (data.profile.taxCode.isNotBlank()) append("MST: ${data.profile.taxCode}")
                        if (data.profile.address.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(data.profile.address)
                        }
                        if (isEmpty()) append("Chế độ Kế toán Doanh nghiệp")
                    }
                    c.drawText(truncateText(mstLine, paintMeta, 340f), margin, y + 8f, paintMeta)
                    val rightSub = Paint(paintMeta).apply { textAlign = Paint.Align.RIGHT }
                    c.drawText("Thông tư 99/2025/TT-BTC", pageWidth - margin, y + 8f, rightSub)
                    y += 18f

                    // Emerald Banner Title
                    paintFill.color = emeraldDark
                    c.drawRoundRect(margin, y, pageWidth - margin, y + 36f, 6f, 6f, paintFill)
                    c.drawText(reportTitle, pageWidth / 2f, y + 16f, paintTitle)
                    val bannerSub = Paint(paintMeta).apply {
                        color = Color.rgb(197, 230, 216)
                        textAlign = Paint.Align.CENTER
                    }
                    c.drawText("$subtitle • Kỳ: $periodLabel • ĐVT: VNĐ", pageWidth / 2f, y + 29f, bannerSub)
                    y += 44f
                } else {
                    c.drawText("$formCode — $reportTitle (tiếp theo)", margin, y + 10f, paintCompany)
                    y += 18f
                }

                // Table Column Header
                paintFill.color = emeraldDark
                c.drawRect(margin, y, pageWidth - margin, y + 20f, paintFill)
                val colCodeX = margin + 6f
                val colNameX = margin + 46f
                if (includeOpening) {
                    c.drawText("Mã", colCodeX, y + 13f, paintHeaderCell)
                    c.drawText("Chỉ tiêu", colNameX, y + 13f, paintHeaderCell)
                    c.drawText("Số cuối kỳ", pageWidth - margin - 102f, y + 13f, paintHeaderCellRight)
                    c.drawText("Số đầu năm", pageWidth - margin - 6f, y + 13f, paintHeaderCellRight)
                } else {
                    c.drawText("Mã", colCodeX, y + 13f, paintHeaderCell)
                    c.drawText("Chỉ tiêu", colNameX, y + 13f, paintHeaderCell)
                    c.drawText("Kỳ này (VNĐ)", pageWidth - margin - 6f, y + 13f, paintHeaderCellRight)
                }
                y += 20f
            }

            startNewPage(isFirstPageOfReport = true)

            lines.forEach { item ->
                val rowHeight = 17.5f
                if (y + rowHeight > pageHeight - 40f) {
                    startNewPage(isFirstPageOfReport = false)
                }
                val c = canvas!!
                when {
                    item.isMajorTotal -> {
                        paintFill.color = emeraldLightBg
                        c.drawRect(margin, y, pageWidth - margin, y + rowHeight, paintFill)
                    }
                    item.isSectionHeader -> {
                        paintFill.color = sectionBg
                        c.drawRect(margin, y, pageWidth - margin, y + rowHeight, paintFill)
                    }
                }
                c.drawRect(margin, y, pageWidth - margin, y + rowHeight, paintStroke)

                val isEmph = item.isMajorTotal || item.isSectionHeader || item.isSubTotal
                val txtPaint = if (isEmph) paintRowBold else paintRowNormal
                val numPaint = if (isEmph) paintNumBold else paintNumNormal

                val baseline = y + 12f
                c.drawText(item.code, margin + 6f, baseline, txtPaint)
                val nameMaxW = if (includeOpening) contentWidth - 245f else contentWidth - 150f
                c.drawText(truncateText(item.name, txtPaint, nameMaxW), margin + 46f, baseline, txtPaint)

                if (includeOpening) {
                    c.drawText(Formatters.formatAccountingVnd(item.currentAmount), pageWidth - margin - 102f, baseline, numPaint)
                    c.drawText(Formatters.formatAccountingVnd(item.openingAmount), pageWidth - margin - 6f, baseline, numPaint)
                } else {
                    c.drawText(Formatters.formatAccountingVnd(item.currentAmount), pageWidth - margin - 6f, baseline, numPaint)
                }
                y += rowHeight
            }

            if (y > pageHeight - 105f) {
                startNewPage(isFirstPageOfReport = false)
            }
            finishCurrentPage(drawSignatures = true)
        }

        fun drawTrialBalancePdf() {
            val activeRows = data.reports.trialBalance.rows.filter { it.hasActivityOrBalance }
            var page: PdfDocument.Page? = null
            var canvas: android.graphics.Canvas? = null
            var y = 0f

            fun finishTbPage() {
                val p = page ?: return
                val c = canvas ?: return
                val footerPaint = Paint(paintMeta).apply { textAlign = Paint.Align.RIGHT }
                c.drawText("Bảng Cân đối Phát sinh TT99 • Trang $pageNum", pageWidth - margin, pageHeight - 18f, footerPaint)
                pdf.finishPage(p)
                page = null
                canvas = null
            }

            fun startTbPage(first: Boolean) {
                finishTbPage()
                pageNum += 1
                val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                page = pdf.startPage(info)
                canvas = page!!.canvas
                val c = canvas!!
                y = margin
                if (first) {
                    c.drawText(truncateText(data.profile.companyName, paintCompany, 360f), margin, y + 10f, paintCompany)
                    y += 16f
                    paintFill.color = emeraldDark
                    c.drawRoundRect(margin, y, pageWidth - margin, y + 32f, 6f, 6f, paintFill)
                    c.drawText("BẢNG CÂN ĐỐI PHÁT SINH TÀI KHOẢN (TT99)", pageWidth / 2f, y + 15f, paintTitle)
                    val bannerSub = Paint(paintMeta).apply { color = Color.rgb(197, 230, 216); textAlign = Paint.Align.CENTER }
                    c.drawText("Kỳ: $periodLabel • Đơn vị tính: VNĐ", pageWidth / 2f, y + 26f, bannerSub)
                    y += 40f
                } else {
                    c.drawText("BẢNG CÂN ĐỐI PHÁT SINH (tiếp theo)", margin, y + 10f, paintCompany)
                    y += 18f
                }
                paintFill.color = emeraldDark
                c.drawRect(margin, y, pageWidth - margin, y + 20f, paintFill)
                val smallHdr = Paint(paintHeaderCell).apply { textSize = 7.5f }
                val smallHdrR = Paint(paintHeaderCellRight).apply { textSize = 7.5f }
                c.drawText("TK", margin + 4f, y + 13f, smallHdr)
                c.drawText("Tên tài khoản", margin + 36f, y + 13f, smallHdr)
                c.drawText("ĐK Nợ", margin + 230f, y + 13f, smallHdrR)
                c.drawText("ĐK Có", margin + 290f, y + 13f, smallHdrR)
                c.drawText("PS Nợ", margin + 350f, y + 13f, smallHdrR)
                c.drawText("PS Có", margin + 410f, y + 13f, smallHdrR)
                c.drawText("CK Nợ", margin + 470f, y + 13f, smallHdrR)
                c.drawText("CK Có", pageWidth - margin - 3f, y + 13f, smallHdrR)
                y += 20f
            }

            startTbPage(true)
            val smallTxt = Paint(paintRowNormal).apply { textSize = 7.5f }
            val smallNum = Paint(paintNumNormal).apply { textSize = 7.2f }
            val smallBold = Paint(paintRowBold).apply { textSize = 7.5f }
            val smallNumBold = Paint(paintNumBold).apply { textSize = 7.2f }

            activeRows.forEach { r ->
                val rh = 16.5f
                if (y + rh > pageHeight - 40f) startTbPage(false)
                val c = canvas!!
                c.drawRect(margin, y, pageWidth - margin, y + rh, paintStroke)
                val b = y + 11.5f
                c.drawText(r.accountCode, margin + 4f, b, smallBold)
                c.drawText(truncateText(r.accountName, smallTxt, 132f), margin + 36f, b, smallTxt)
                c.drawText(Formatters.formatAccountingVnd(r.openingDebit), margin + 230f, b, smallNum)
                c.drawText(Formatters.formatAccountingVnd(r.openingCredit), margin + 290f, b, smallNum)
                c.drawText(Formatters.formatAccountingVnd(r.periodDebit), margin + 350f, b, smallNum)
                c.drawText(Formatters.formatAccountingVnd(r.periodCredit), margin + 410f, b, smallNum)
                c.drawText(Formatters.formatAccountingVnd(r.closingDebit), margin + 470f, b, smallNum)
                c.drawText(Formatters.formatAccountingVnd(r.closingCredit), pageWidth - margin - 3f, b, smallNum)
                y += rh
            }

            val tb = data.reports.trialBalance
            val rh = 18f
            if (y + rh > pageHeight - 40f) startTbPage(false)
            val c = canvas!!
            paintFill.color = emeraldLightBg
            c.drawRect(margin, y, pageWidth - margin, y + rh, paintFill)
            c.drawRect(margin, y, pageWidth - margin, y + rh, paintStroke)
            val b = y + 12f
            c.drawText("TỔNG", margin + 4f, b, smallBold)
            c.drawText("TỔNG CỘNG PHÁT SINH", margin + 36f, b, smallBold)
            c.drawText(Formatters.formatAccountingVnd(tb.totalOpeningDebit), margin + 230f, b, smallNumBold)
            c.drawText(Formatters.formatAccountingVnd(tb.totalOpeningCredit), margin + 290f, b, smallNumBold)
            c.drawText(Formatters.formatAccountingVnd(tb.totalPeriodDebit), margin + 350f, b, smallNumBold)
            c.drawText(Formatters.formatAccountingVnd(tb.totalPeriodCredit), margin + 410f, b, smallNumBold)
            c.drawText(Formatters.formatAccountingVnd(tb.totalClosingDebit), margin + 470f, b, smallNumBold)
            c.drawText(Formatters.formatAccountingVnd(tb.totalClosingCredit), pageWidth - margin - 3f, b, smallNumBold)
            finishTbPage()
        }

        fun drawTimesheetPdf() {
            val landW = 842
            val landH = 595
            val m = 24f
            val year = data.profile.fiscalYear
            val month = data.selectedPayrollMonth
            val daysCount = PayrollEngine.daysInMonth(year, month)
            val activeEmployees = data.employees.filter { it.active }
            val attendanceByEmp = data.attendanceRecords
                .filter { it.year == year && it.month == month.toLong() }
                .associateBy { it.employeeId }

            val sttW = 22f
            val codeW = 42f
            val nameW = 104f
            val sumColW = 30f // 4 summary columns = 120f
            val daysAreaW = (landW - m * 2f) - sttW - codeW - nameW - sumColW * 4f
            val dayW = daysAreaW / daysCount.toFloat()

            var page: PdfDocument.Page? = null
            var canvas: android.graphics.Canvas? = null
            var y = 0f

            val pCell = Paint(paintRowNormal).apply { textSize = 6.8f; textAlign = Paint.Align.CENTER }
            val pCellLeft = Paint(paintRowNormal).apply { textSize = 7.2f; textAlign = Paint.Align.LEFT }
            val pCellBold = Paint(paintRowBold).apply { textSize = 7.0f; textAlign = Paint.Align.CENTER }
            val pHdr = Paint(paintHeaderCell).apply { textSize = 6.5f; textAlign = Paint.Align.CENTER }
            val pHdrLeft = Paint(paintHeaderCell).apply { textSize = 7.0f; textAlign = Paint.Align.LEFT }
            val sunBg = Color.rgb(252, 236, 236)

            fun finishTsPage(drawFooterSigs: Boolean) {
                val p = page ?: return
                val c = canvas ?: return
                if (drawFooterSigs) {
                    val legendY = (y + 14f).coerceAtMost(landH - 82f)
                    val pLeg = Paint(paintMeta).apply { textSize = 7.2f }
                    c.drawText(
                        "Ký hiệu: X = Đủ công (1,0) • ½ = Nửa công (0,5) • P = Phép năm • L = Nghỉ lễ • CT = Công tác • KL = Không lương • — = Nghỉ tuần",
                        m,
                        legendY,
                        pLeg
                    )
                    val sigY = legendY + 18f
                    val colW = (landW - m * 2f) / 3f
                    val pSigBold = Paint(paintRowBold).apply { textSize = 8.5f; textAlign = Paint.Align.CENTER }
                    val pSigSub = Paint(paintMeta).apply { textSize = 7.2f; textAlign = Paint.Align.CENTER }
                    listOf("Người chấm công", "Phụ trách bộ phận", "Giám đốc").forEachIndexed { idx, title ->
                        val cx = m + colW * idx + colW / 2f
                        c.drawText(title, cx, sigY, pSigBold)
                        c.drawText("(Ký, họ tên)", cx, sigY + 11f, pSigSub)
                    }
                }
                val footerPaint = Paint(paintMeta).apply { textAlign = Paint.Align.RIGHT }
                c.drawText("Bảng chấm công T$month/$year (Mẫu 01a-LĐTL) • Trang $pageNum", landW - m, landH - 12f, footerPaint)
                pdf.finishPage(p)
                page = null
                canvas = null
            }

            fun startTsPage(first: Boolean) {
                finishTsPage(false)
                pageNum += 1
                val info = PdfDocument.PageInfo.Builder(landW, landH, pageNum).create()
                page = pdf.startPage(info)
                canvas = page!!.canvas
                val c = canvas!!
                y = m
                if (first) {
                    c.drawText(truncateText(data.profile.companyName, paintCompany, 500f), m, y + 10f, paintCompany)
                    val metaR = Paint(paintMeta).apply { textAlign = Paint.Align.RIGHT }
                    c.drawText("Mẫu số 01a-LĐTL • Ngày in: $todayStr", landW - m, y + 10f, metaR)
                    y += 16f
                    paintFill.color = emeraldDark
                    c.drawRoundRect(m, y, landW - m, y + 30f, 6f, 6f, paintFill)
                    c.drawText("BẢNG CHẤM CÔNG NHÂN VIÊN THÁNG $month/$year", landW / 2f, y + 15f, paintTitle)
                    val sub = Paint(paintMeta).apply { color = Color.rgb(197, 230, 216); textAlign = Paint.Align.CENTER }
                    c.drawText("MST: ${data.profile.taxCode.ifBlank { "—" }} • Tổng nhân sự: ${activeEmployees.size}", landW / 2f, y + 25f, sub)
                    y += 38f
                } else {
                    c.drawText("BẢNG CHẤM CÔNG THÁNG $month/$year (tiếp theo)", m, y + 10f, paintCompany)
                    y += 16f
                }

                // Header Row
                val hdrH = 22f
                paintFill.color = emeraldDark
                c.drawRect(m, y, landW - m, y + hdrH, paintFill)
                var x = m
                c.drawText("STT", x + sttW / 2f, y + 14f, pHdr); x += sttW
                c.drawText("Mã NV", x + codeW / 2f, y + 14f, pHdr); x += codeW
                c.drawText("Họ và tên", x + 4f, y + 14f, pHdrLeft); x += nameW
                for (d in 1..daysCount) {
                    val wd = PayrollEngine.dayOfWeekShortVi(year, month, d)
                    c.drawText("%02d".format(d), x + dayW / 2f, y + 9.5f, pHdr)
                    c.drawText(wd, x + dayW / 2f, y + 18.5f, pHdr)
                    x += dayW
                }
                c.drawText("Công", x + sumColW / 2f, y + 14f, pHdr); x += sumColW
                c.drawText("Phép", x + sumColW / 2f, y + 14f, pHdr); x += sumColW
                c.drawText("KL", x + sumColW / 2f, y + 14f, pHdr); x += sumColW
                c.drawText("OT(h)", x + sumColW / 2f, y + 14f, pHdr)
                y += hdrH
            }

            startTsPage(true)

            var sumWorked = 0.0
            var sumPaidLeave = 0.0
            var sumUnpaid = 0.0
            var sumOt = 0.0

            activeEmployees.forEachIndexed { idx, emp ->
                val rh = 18f
                if (y + rh > landH - 95f) startTsPage(false)
                val c = canvas!!
                val rec = attendanceByEmp[emp.id] ?: PayrollEngine.defaultAttendance(emp.id, year, month)
                sumWorked += rec.workedDays
                sumPaidLeave += rec.paidLeaveDays
                sumUnpaid += rec.unpaidLeaveDays
                sumOt += rec.totalOvertimeHours

                var x = m
                c.drawRect(m, y, landW - m, y + rh, paintStroke)
                val baseY = y + 12f
                c.drawText("${idx + 1}", x + sttW / 2f, baseY, pCell); x += sttW
                c.drawText(emp.employeeCode, x + codeW / 2f, baseY, pCellBold); x += codeW
                c.drawText(truncateText(emp.fullName, pCellLeft, nameW - 6f), x + 3f, baseY, pCellLeft); x += nameW

                for (d in 1..daysCount) {
                    if (PayrollEngine.isSunday(year, month, d)) {
                        paintFill.color = sunBg
                        c.drawRect(x, y, x + dayW, y + rh, paintFill)
                    }
                    c.drawRect(x, y, x + dayW, y + rh, paintStroke)
                    val mark = rec.markForDay(d)?.shortSymbol.orEmpty()
                    val ot = rec.overtimeForDay(d)
                    if (mark.isNotEmpty()) {
                        c.drawText(mark, x + dayW / 2f, if (ot > 0.0) y + 9.5f else baseY, pCellBold)
                    }
                    if (ot > 0.0) {
                        val otP = Paint(pCell).apply { textSize = 5.4f; color = Color.rgb(180, 95, 0) }
                        c.drawText("+${formatDecimalShort(ot)}", x + dayW / 2f, y + 16f, otP)
                    }
                    x += dayW
                }
                c.drawRect(x, y, x + sumColW, y + rh, paintStroke)
                c.drawText(formatDecimalShort(rec.workedDays), x + sumColW / 2f, baseY, pCellBold); x += sumColW
                c.drawRect(x, y, x + sumColW, y + rh, paintStroke)
                c.drawText(formatDecimalShort(rec.paidLeaveDays), x + sumColW / 2f, baseY, pCell); x += sumColW
                c.drawRect(x, y, x + sumColW, y + rh, paintStroke)
                c.drawText(formatDecimalShort(rec.unpaidLeaveDays), x + sumColW / 2f, baseY, pCell); x += sumColW
                c.drawRect(x, y, x + sumColW, y + rh, paintStroke)
                c.drawText(formatDecimalShort(rec.totalOvertimeHours), x + sumColW / 2f, baseY, pCell)
                y += rh
            }

            // Total Row
            val trH = 19f
            if (y + trH > landH - 95f) startTsPage(false)
            val c = canvas!!
            paintFill.color = emeraldLightBg
            c.drawRect(m, y, landW - m, y + trH, paintFill)
            c.drawRect(m, y, landW - m, y + trH, paintStroke)
            val tbY = y + 12.5f
            c.drawText("TỔNG CỘNG (${activeEmployees.size} NV)", m + 6f, tbY, Paint(pCellLeft).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) })
            var tx = m + sttW + codeW + nameW
            for (d in 1..daysCount) {
                val present = activeEmployees.sumOf { emp ->
                    val rec = attendanceByEmp[emp.id] ?: PayrollEngine.defaultAttendance(emp.id, year, month)
                    rec.markForDay(d)?.workDayWeight ?: 0.0
                }
                c.drawText(if (present > 0.0) formatDecimalShort(present) else "", tx + dayW / 2f, tbY, pCellBold)
                tx += dayW
            }
            c.drawText(formatDecimalShort(sumWorked), tx + sumColW / 2f, tbY, pCellBold); tx += sumColW
            c.drawText(formatDecimalShort(sumPaidLeave), tx + sumColW / 2f, tbY, pCellBold); tx += sumColW
            c.drawText(formatDecimalShort(sumUnpaid), tx + sumColW / 2f, tbY, pCellBold); tx += sumColW
            c.drawText(formatDecimalShort(sumOt), tx + sumColW / 2f, tbY, pCellBold)
            y += trH

            finishTsPage(drawFooterSigs = true)
        }

        fun drawPartnerDebtPdf() {
            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = margin

            fun drawHeader() {
                canvas.drawText(data.profile.companyName.uppercase(Locale("vi", "VN")), margin, y + 10f, paintCompany)
                canvas.drawText("MST: ${data.profile.taxCode.ifBlank { "Chưa cập nhật" }}  •  Kỳ: $periodLabel", margin, y + 22f, paintMeta)
                y += 32f
                val bannerPaint = Paint().apply { color = emeraldDark }
                canvas.drawRect(margin, y, margin + contentWidth, y + 26f, bannerPaint)
                canvas.drawText("BẢNG TỔNG HỢP CÔNG NỢ PHẢI THU (131) & PHẢI TRẢ (331)", margin + contentWidth / 2f, y + 17f, paintTitle)
                y += 34f

                val colW = floatArrayOf(54f, 157f, 80f, 80f, 80f, 80f)
                val headers = listOf("Mã ĐT", "Đối tượng KH / NCC", "Phải thu ĐK", "Còn phải thu", "Phải trả ĐK", "Còn phải trả")
                canvas.drawRect(margin, y, margin + contentWidth, y + 20f, bannerPaint)
                var x = margin
                headers.forEachIndexed { idx, h ->
                    canvas.drawText(h, x + 4f, y + 13f, paintHeaderCell)
                    x += colW[idx]
                }
                y += 20f
            }

            drawHeader()
            val colW = floatArrayOf(54f, 157f, 80f, 80f, 80f, 80f)
            val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textDark; textSize = 8f }
            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textDark; textSize = 8f; textAlign = Paint.Align.RIGHT }
            val linePaint = Paint().apply { color = borderGray; strokeWidth = 0.6f }

            data.partnerDebts.forEach { d ->
                if (y > pageHeight - 70f) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin
                    drawHeader()
                }
                val rowH = 18f
                var x = margin
                canvas.drawText(truncateText(d.partner.partnerCode, rowPaint, colW[0] - 6f), x + 3f, y + 12f, rowPaint); x += colW[0]
                canvas.drawText(truncateText(d.partner.name, rowPaint, colW[1] - 6f), x + 3f, y + 12f, rowPaint); x += colW[1]
                canvas.drawText(Formatters.formatAccountingVnd(d.openingReceivable131), x + colW[2] - 4f, y + 12f, numPaint); x += colW[2]
                canvas.drawText(Formatters.formatAccountingVnd(d.receivableBalance131), x + colW[3] - 4f, y + 12f, numPaint); x += colW[3]
                canvas.drawText(Formatters.formatAccountingVnd(d.openingPayable331), x + colW[4] - 4f, y + 12f, numPaint); x += colW[4]
                canvas.drawText(Formatters.formatAccountingVnd(d.payableBalance331), x + colW[5] - 4f, y + 12f, numPaint)
                canvas.drawLine(margin, y + rowH, margin + contentWidth, y + rowH, linePaint)
                y += rowH
            }

            // Total row
            val totalBg = Paint().apply { color = emeraldLightBg }
            val boldNum = Paint(numPaint).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            val boldTxt = Paint(rowPaint).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            canvas.drawRect(margin, y, margin + contentWidth, y + 20f, totalBg)
            var tx = margin + colW[0]
            canvas.drawText("TỔNG CỘNG", tx + 3f, y + 13f, boldTxt); tx += colW[1]
            canvas.drawText(Formatters.formatAccountingVnd(data.partnerDebts.sumOf { it.openingReceivable131 }), tx + colW[2] - 4f, y + 13f, boldNum); tx += colW[2]
            canvas.drawText(Formatters.formatAccountingVnd(data.partnerDebts.sumOf { it.receivableBalance131 }), tx + colW[3] - 4f, y + 13f, boldNum); tx += colW[3]
            canvas.drawText(Formatters.formatAccountingVnd(data.partnerDebts.sumOf { it.openingPayable331 }), tx + colW[4] - 4f, y + 13f, boldNum); tx += colW[4]
            canvas.drawText(Formatters.formatAccountingVnd(data.partnerDebts.sumOf { it.payableBalance331 }), tx + colW[5] - 4f, y + 13f, boldNum)
            y += 28f
            canvas.drawText("Ngày kết xuất: $todayStr", margin, y, paintMeta)
            pdf.finishPage(page)
        }

        fun drawProductsPdf() {
            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = margin

            fun drawHeader() {
                canvas.drawText(data.profile.companyName.uppercase(Locale("vi", "VN")), margin, y + 10f, paintCompany)
                canvas.drawText("Ngày kết xuất: $todayStr  •  Tổng số sản phẩm: ${data.products.size}", margin, y + 22f, paintMeta)
                y += 32f
                val bannerPaint = Paint().apply { color = emeraldDark }
                canvas.drawRect(margin, y, margin + contentWidth, y + 26f, bannerPaint)
                canvas.drawText("DANH MỤC SẢN PHẨM & GIA CÔNG", margin + contentWidth / 2f, y + 17f, paintTitle)
                y += 34f

                val colW = floatArrayOf(64f, 165f, 70f, 142f, 90f)
                val headers = listOf("Mã SP", "Tên sản phẩm", "Trọng lượng", "Khách hàng", "Đơn giá (VNĐ)")
                canvas.drawRect(margin, y, margin + contentWidth, y + 20f, bannerPaint)
                var x = margin
                headers.forEachIndexed { idx, h ->
                    canvas.drawText(h, x + 4f, y + 13f, paintHeaderCell)
                    x += colW[idx]
                }
                y += 20f
            }

            drawHeader()
            val colW = floatArrayOf(64f, 165f, 70f, 142f, 90f)
            val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textDark; textSize = 8.2f }
            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textDark; textSize = 8.2f; textAlign = Paint.Align.RIGHT }
            val linePaint = Paint().apply { color = borderGray; strokeWidth = 0.6f }

            data.products.forEach { prod ->
                if (y > pageHeight - 60f) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin
                    drawHeader()
                }
                val rowH = 18f
                var x = margin
                val wt = "${formatDecimalShort(prod.weightValue)} ${prod.resolvedWeightUnit().labelVi}"
                canvas.drawText(truncateText(prod.productCode, rowPaint, colW[0] - 6f), x + 3f, y + 12f, rowPaint); x += colW[0]
                canvas.drawText(truncateText(prod.name, rowPaint, colW[1] - 6f), x + 3f, y + 12f, rowPaint); x += colW[1]
                canvas.drawText(wt, x + 3f, y + 12f, rowPaint); x += colW[2]
                canvas.drawText(truncateText(prod.customerName, rowPaint, colW[3] - 6f), x + 3f, y + 12f, rowPaint); x += colW[3]
                canvas.drawText(Formatters.formatAccountingVnd(prod.unitPrice), x + colW[4] - 4f, y + 12f, numPaint)
                canvas.drawLine(margin, y + rowH, margin + contentWidth, y + rowH, linePaint)
                y += rowH
            }
            pdf.finishPage(page)
        }

        if (scope.includesB01) {
            drawStatementPdf(
                formCode = "Mẫu số B01-DN",
                reportTitle = "BÁO CÁO TÌNH HÌNH TÀI CHÍNH",
                subtitle = "Thay thế Bảng Cân đối kế toán theo Thông tư 99",
                includeOpening = true,
                lines = data.reports.balanceSheet.lines
            )
        }
        if (scope.includesB02) {
            drawStatementPdf(
                formCode = "Mẫu số B02-DN",
                reportTitle = "BÁO CÁO KẾT QUẢ HOẠT ĐỘNG KINH DOANH",
                subtitle = "Tự động tổng hợp từ hệ thống tài khoản Loại 5, 6, 7, 8",
                includeOpening = false,
                lines = data.reports.incomeStatement.lines
            )
        }
        if (scope.includesB03) {
            drawStatementPdf(
                formCode = "Mẫu số B03-DN",
                reportTitle = "BÁO CÁO LƯU CHUYỂN TIỀN TỆ",
                subtitle = "Phương pháp trực tiếp (TK 111, 112, 113, 1281)",
                includeOpening = false,
                lines = data.reports.cashFlowStatement.lines
            )
        }
        if (scope.includesTrialBalance) {
            drawTrialBalancePdf()
        }
        if (scope.includesTimesheet) {
            drawTimesheetPdf()
        }
        if (scope.includesPartnerDebt) {
            drawPartnerDebtPdf()
        }
        if (scope.includesProducts) {
            drawProductsPdf()
        }

        val out = ByteArrayOutputStream()
        pdf.writeTo(out)
        pdf.close()
        return out.toByteArray()
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end -= 1
        }
        return text.substring(0, end) + ellipsis
    }

    // =========================================================================
    // 3. STRUCTURED VIETNAMESE CIRCULAR 99 XML GENERATOR
    // =========================================================================

    fun generateXml(
        data: AccountingDashboardModel,
        scope: ReportExportScope
    ): String = buildString {
        val periodLabel = data.selectedPeriod.displayLabel(data.profile.fiscalYear)
        val exportedAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
        val bs = data.reports.balanceSheet
        val pl = data.reports.incomeStatement
        val cf = data.reports.cashFlowStatement
        val tb = data.reports.trialBalance

        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<HoSoBaoCaoTaiChinh chuanKeToan="TT99/2025/TT-BTC" ngayKetXuat="$exportedAt" donViTinh="VND">""")
        appendLine("  <ThongTinDoanhNghiep>")
        appendLine("    <TenDoanhNghiep>${xmlEsc(data.profile.companyName)}</TenDoanhNghiep>")
        appendLine("    <MaSoThue>${xmlEsc(data.profile.taxCode)}</MaSoThue>")
        appendLine("    <DiaChi>${xmlEsc(data.profile.address)}</DiaChi>")
        appendLine("    <NamTaiChinh>${data.profile.fiscalYear}</NamTaiChinh>")
        appendLine("    <KyBaoCao maKy=\"${xmlEsc(data.selectedPeriod.shortCode)}\">${xmlEsc(periodLabel)}</KyBaoCao>")
        appendLine("    <ThueSuatTNDN>${data.profile.corporateTaxRate}</ThueSuatTNDN>")
        appendLine("  </ThongTinDoanhNghiep>")

        appendLine("  <KiemTraDoiChieu>")
        appendLine("    <B01CanDoi>${bs.isBalanced}</B01CanDoi>")
        appendLine("    <TongTaiSanMa270>${bs.totalAssets}</TongTaiSanMa270>")
        appendLine("    <TongNguonVonMa440>${bs.totalResources}</TongNguonVonMa440>")
        appendLine("    <LoiNhuanSauThueMa60>${pl.netProfitAfterTax}</LoiNhuanSauThueMa60>")
        appendLine("    <B03KhopTienB01>${cf.matchesBalanceSheetCash}</B03KhopTienB01>")
        appendLine("    <TienCuoiKyMa70>${cf.closingCash}</TienCuoiKyMa70>")
        appendLine("  </KiemTraDoiChieu>")

        if (scope.includesB01) {
            appendLine("""  <BaoCaoTinhHinhTaiChinh mauSo="B01-DN">""")
            bs.lines.forEach { item ->
                appendLine(
                    """    <ChiTieu maSo="${xmlEsc(item.code)}" ten="${xmlEsc(item.name)}" soCuoiKy="${item.currentAmount}" soDauNam="${item.openingAmount}" congThuc="${xmlEsc(item.formula)}"/>"""
                )
            }
            appendLine("  </BaoCaoTinhHinhTaiChinh>")
        }

        if (scope.includesB02) {
            appendLine("""  <BaoCaoKetQuaHoatDongKinhDoanh mauSo="B02-DN">""")
            pl.lines.forEach { item ->
                appendLine(
                    """    <ChiTieu maSo="${xmlEsc(item.code)}" ten="${xmlEsc(item.name)}" kyNay="${item.currentAmount}" congThuc="${xmlEsc(item.formula)}"/>"""
                )
            }
            appendLine("  </BaoCaoKetQuaHoatDongKinhDoanh>")
        }

        if (scope.includesB03) {
            appendLine("""  <BaoCaoLuuChuyenTienTe mauSo="B03-DN" phuongPhap="TrucTiep">""")
            cf.lines.forEach { item ->
                appendLine(
                    """    <ChiTieu maSo="${xmlEsc(item.code)}" ten="${xmlEsc(item.name)}" kyNay="${item.currentAmount}" congThuc="${xmlEsc(item.formula)}"/>"""
                )
            }
            appendLine("  </BaoCaoLuuChuyenTienTe>")
        }

        if (scope.includesTrialBalance) {
            appendLine("""  <BangCanDoiPhatSinh canDoi="${tb.isClosingBalanced}">""")
            tb.rows.filter { it.hasActivityOrBalance }.forEach { r ->
                appendLine(
                    """    <TaiKhoan maTK="${xmlEsc(r.accountCode)}" tenTK="${xmlEsc(r.accountName)}" dauKyNo="${r.openingDebit}" dauKyCo="${r.openingCredit}" phatSinhNo="${r.periodDebit}" phatSinhCo="${r.periodCredit}" cuoiKyNo="${r.closingDebit}" cuoiKyCo="${r.closingCredit}"/>"""
                )
            }
            appendLine(
                """    <TongCong dauKyNo="${tb.totalOpeningDebit}" dauKyCo="${tb.totalOpeningCredit}" phatSinhNo="${tb.totalPeriodDebit}" phatSinhCo="${tb.totalPeriodCredit}" cuoiKyNo="${tb.totalClosingDebit}" cuoiKyCo="${tb.totalClosingCredit}"/>"""
            )
            appendLine("  </BangCanDoiPhatSinh>")
        }

        if (scope.includesTimesheet) {
            val year = data.profile.fiscalYear
            val month = data.selectedPayrollMonth
            val daysCount = PayrollEngine.daysInMonth(year, month)
            val activeEmployees = data.employees.filter { it.active }
            val attendanceByEmp = data.attendanceRecords
                .filter { it.year == year && it.month == month.toLong() }
                .associateBy { it.employeeId }

            appendLine("""  <BangChamCong mauSo="01a-LDTL" thang="$month" nam="$year" soNgayTrongThang="$daysCount">""")
            activeEmployees.forEach { emp ->
                val rec = attendanceByEmp[emp.id] ?: PayrollEngine.defaultAttendance(emp.id, year, month)
                appendLine(
                    """    <NhanVien maNV="${xmlEsc(emp.employeeCode)}" hoTen="${xmlEsc(emp.fullName)}" boPhan="${xmlEsc(emp.resolvedDepartment().labelVi)}" congChuan="${rec.standardWorkDays}" congDiLam="${rec.workedDays}" phepHuongLuong="${rec.paidLeaveDays}" nghiKhongLuong="${rec.unpaidLeaveDays}" tongGioOT="${rec.totalOvertimeHours}" donGiaOTThoaThuan="${rec.agreedOvertimeHourlyRate.takeIf { it > 0L } ?: emp.overtimeHourlyRate}">"""
                )
                for (d in 1..daysCount) {
                    val mark = rec.markForDay(d)
                    val ot = rec.overtimeForDay(d)
                    if (mark != null || ot > 0.0) {
                        appendLine(
                            """      <Ngay soNgay="$d" kyHieu="${xmlEsc(mark?.name.orEmpty())}" hienThi="${xmlEsc(mark?.shortSymbol.orEmpty())}" gioTangCa="$ot"/>"""
                        )
                    }
                }
                appendLine("    </NhanVien>")
            }
            appendLine("  </BangChamCong>")
        }

        if (scope.includesPartnerDebt) {
            appendLine("""  <TongHopCongNo taiKhoan="131,331">""")
            data.partnerDebts.forEach { d ->
                appendLine(
                    """    <DoiTuong maDT="${xmlEsc(d.partner.partnerCode)}" ten="${xmlEsc(d.partner.name)}" loai="${xmlEsc(d.partner.partnerType)}" phaiThuDauKy="${d.openingReceivable131}" phaiThuTang="${d.periodReceivableIncrease131}" phaiThuGiam="${d.periodReceivableDecrease131}" phaiThuCuoiKy="${d.receivableBalance131}" phaiTraDauKy="${d.openingPayable331}" phaiTraTang="${d.periodPayableIncrease331}" phaiTraGiam="${d.periodPayableDecrease331}" phaiTraCuoiKy="${d.payableBalance331}"/>"""
                )
            }
            appendLine("  </TongHopCongNo>")
        }

        if (scope.includesProducts) {
            appendLine("""  <DanhMucSanPham tongSo="${data.products.size}">""")
            data.products.forEach { prod ->
                appendLine(
                    """    <SanPham maSP="${xmlEsc(prod.productCode)}" ten="${xmlEsc(prod.name)}" trongLuong="${prod.weightValue}" donViTrongLuong="${xmlEsc(prod.resolvedWeightUnit().labelVi)}" khachHang="${xmlEsc(prod.customerName)}" donViTinh="${xmlEsc(prod.unitLabel)}" donGia="${prod.unitPrice}" lienKetAnhDrive="${xmlEsc(prod.imageDriveUrl)}" coHinhAnh="${prod.hasImage()}" ghiChu="${xmlEsc(prod.notes)}"/>"""
                )
            }
            appendLine("  </DanhMucSanPham>")
        }

        appendLine("</HoSoBaoCaoTaiChinh>")
    }

    private fun xmlEsc(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private const val ROOT_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private const val XLSX_STYLES_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<numFmts count="1"><numFmt numFmtId="164" formatCode="#,##0;(#,##0);&quot;-&quot;"/></numFmts>""" +
            """<fonts count="4">""" +
            """<font><sz val="10"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="12"/><color rgb="FF0D3B2E"/><name val="Calibri"/></font>""" +
            """<font><i/><sz val="10"/><color rgb="FF556660"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>""" +
            """</fonts>""" +
            """<fills count="4">""" +
            """<fill><patternFill patternType="none"/></fill>""" +
            """<fill><patternFill patternType="gray125"/></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FF0D3B2E"/><bgColor indexed="64"/></patternFill></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FFE6F4EE"/><bgColor indexed="64"/></patternFill></fill>""" +
            """</fills>""" +
            """<borders count="2">""" +
            """<border><left/><right/><top/><bottom/><diagonal/></border>""" +
            """<border><left style="thin"><color rgb="FFD0DDD7"/></left><right style="thin"><color rgb="FFD0DDD7"/></right><top style="thin"><color rgb="FFD0DDD7"/></top><bottom style="thin"><color rgb="FFD0DDD7"/></bottom><diagonal/></border>""" +
            """</borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="9">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="1" applyBorder="1"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" applyFont="1"/>""" +
            """<xf numFmtId="0" fontId="2" fillId="0" borderId="0" applyFont="1"/>""" +
            """<xf numFmtId="0" fontId="3" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="0" borderId="1" applyFont="1" applyBorder="1"/>""" +
            """<xf numFmtId="164" fontId="0" fillId="0" borderId="1" applyNumberFormat="1" applyBorder="1"/>""" +
            """<xf numFmtId="164" fontId="1" fillId="0" borderId="1" applyNumberFormat="1" applyFont="1" applyBorder="1"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="3" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>""" +
            """<xf numFmtId="164" fontId="1" fillId="3" borderId="1" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1"/>""" +
            """</cellXfs>""" +
            """</styleSheet>"""
}
