package com.example

import com.example.data.model.Circular99ChartOfAccounts
import com.example.data.model.CompanyProfile
import com.example.data.model.DailyAttendanceCode
import com.example.data.model.LedgerAccount
import com.example.data.model.ReportPeriod
import com.example.data.model.WorkspacePermissions
import com.example.data.model.WorkspaceRole
import com.example.domain.AccountingEngine
import com.example.domain.PayrollEngine
import com.example.domain.ReportExportEngine
import com.example.domain.ReportExportFormat
import com.example.domain.ReportExportScope
import com.example.ui.viewmodel.AccountingDashboardModel
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportExportEngineTest {

    private fun buildSampleModel(): AccountingDashboardModel {
        val opening = Circular99ChartOfAccounts.sampleOpeningBalances
        val accounts = Circular99ChartOfAccounts.defaultAccounts.map { seed ->
            val bal = opening[seed.code]
            LedgerAccount(
                id = seed.code,
                code = seed.code,
                name = seed.name,
                parentCode = seed.parentCode,
                accountClass = seed.accountClass,
                nature = seed.nature.name,
                openingDebit = bal?.first ?: 0L,
                openingCredit = bal?.second ?: 0L,
                tt99Note = seed.tt99Note
            )
        }
        val vouchers = Circular99ChartOfAccounts.buildSampleVouchers(2026L)
        val reports = AccountingEngine.computeFullReportBundle(
            accounts = accounts,
            vouchers = vouchers,
            fiscalYear = 2026L,
            period = ReportPeriod.FULL_YEAR
        )
        return AccountingDashboardModel(
            profile = CompanyProfile(
                userId = "uid1",
                companyName = "Công Ty TNHH Dịch Vụ Phát Triển Cơ Khí Bảo Tiến",
                taxCode = "0109988776",
                address = "Hà Nội",
                fiscalYear = 2026L
            ),
            accounts = accounts,
            vouchers = vouchers,
            partners = emptyList(),
            partnerDebts = emptyList(),
            selectedPeriod = ReportPeriod.FULL_YEAR,
            reports = reports,
            activeWorkspaceOwnerId = "uid1",
            isOwnWorkspace = true,
            currentRole = WorkspaceRole.OWNER,
            currentPermissions = WorkspacePermissions.OWNER_DEFAULTS,
            currentUserEmail = "owner@gmail.com",
            ownedLinks = emptyList(),
            incomingLinks = emptyList(),
            pendingInviteCount = 0
        )
    }

    @Test
    fun excelExportCreatesValidMultiSheetXlsxWorkbook() {
        val model = buildSampleModel()
        val xlsxBytes = ReportExportEngine.generateBytes(
            data = model,
            format = ReportExportFormat.EXCEL,
            scope = ReportExportScope.FULL_PACKAGE
        )
        assertTrue("XLSX must be non-empty", xlsxBytes.size > 500)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                entry = zis.nextEntry
            }
        }

        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet3.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet4.xml"))

        val sheet1 = entries["xl/worksheets/sheet1.xml"]!!
        assertTrue(sheet1.contains("Công Ty TNHH Dịch Vụ Phát Triển Cơ Khí Bảo Tiến"))
        assertTrue(sheet1.contains("BÁO CÁO TÌNH HÌNH TÀI CHÍNH"))
    }

    @Test
    fun xmlExportIsWellFormedAndContainsAllStatements() {
        val model = buildSampleModel()
        val xmlBytes = ReportExportEngine.generateBytes(
            data = model,
            format = ReportExportFormat.XML,
            scope = ReportExportScope.FULL_PACKAGE
        )
        val xml = xmlBytes.toString(Charsets.UTF_8)
        assertTrue(xml.contains("Công Ty TNHH Dịch Vụ Phát Triển Cơ Khí Bảo Tiến"))
        assertTrue(xml.contains("<BaoCaoTinhHinhTaiChinh mauSo=\"B01-DN\">"))
        assertTrue(xml.contains("<BaoCaoKetQuaHoatDongKinhDoanh mauSo=\"B02-DN\">"))
        assertTrue(xml.contains("<BaoCaoLuuChuyenTienTe mauSo=\"B03-DN\" phuongPhap=\"TrucTiep\">"))
        assertTrue(xml.contains("<BangCanDoiPhatSinh"))

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(xmlBytes))
        assertTrue(doc.documentElement.tagName == "HoSoBaoCaoTaiChinh")
    }

    @Test
    fun timesheetExportGeneratesValidXlsxAndXml() {
        val employees = PayrollEngine.sampleEmployees.mapIndexed { idx, e -> e.copy(id = "emp_$idx") }
        val baseAtt = PayrollEngine.defaultAttendance("emp_0", 2026L, 3)
            .copy(dailyMarks = PayrollEngine.buildDefaultDailyMarks(2026L, 3))
        val attWithOt = PayrollEngine.applyDailyCellChange(baseAtt, day = 2, code = DailyAttendanceCode.X, overtimeHours = 2.0)
        val model = buildSampleModel().copy(
            employees = employees,
            attendanceRecords = listOf(attWithOt),
            selectedPayrollMonth = 3
        )

        val xlsxBytes = ReportExportEngine.generateBytes(
            data = model,
            format = ReportExportFormat.EXCEL,
            scope = ReportExportScope.TIMESHEET_ONLY
        )
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                entry = zis.nextEntry
            }
        }
        val sheet1 = entries["xl/worksheets/sheet1.xml"]!!
        assertTrue(sheet1.contains("BẢNG CHẤM CÔNG NHÂN VIÊN THÁNG 3/2026"))
        assertTrue(sheet1.contains("NV001"))
        assertTrue(sheet1.contains("X+2h"))

        val xmlBytes = ReportExportEngine.generateBytes(
            data = model,
            format = ReportExportFormat.XML,
            scope = ReportExportScope.TIMESHEET_ONLY
        )
        val xml = xmlBytes.toString(Charsets.UTF_8)
        assertTrue(xml.contains("<BangChamCong mauSo=\"01a-LDTL\" thang=\"3\" nam=\"2026\""))
        assertTrue(xml.contains("maNV=\"NV001\""))
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(xmlBytes))
        assertTrue(doc.documentElement.tagName == "HoSoBaoCaoTaiChinh")
    }
}
