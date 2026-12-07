package com.example

import com.example.data.drive.DriveBridgePreferencesStore
import com.example.data.drive.GoogleDriveImageService
import com.example.data.model.AccountingVoucher
import com.example.data.model.AttendanceRecord
import com.example.data.model.BusinessPartner
import com.example.data.model.Circular99ChartOfAccounts
import com.example.data.model.CompanyProfile
import com.example.data.model.EmployeeRecord
import com.example.data.model.JournalLine
import com.example.data.model.LedgerAccount
import com.example.data.model.PartnerType
import com.example.data.model.ProductItem
import com.example.data.model.ReportPeriod
import com.example.data.model.VoucherStatus
import com.example.data.model.VoucherType
import com.example.data.model.WeightUnit
import com.example.data.model.WorkspacePermissions
import com.example.data.model.WorkspaceRole
import com.example.domain.AccountingBackupExportEngine
import com.example.domain.AccountingEngine
import com.example.domain.AutoPostingEngine
import com.example.domain.CalendarDate
import com.example.domain.CashFlowForecastEngine
import com.example.domain.DebtAlertSeverity
import com.example.domain.DebtDirection
import com.example.domain.DebtOverdueEngine
import com.example.domain.ForecastScenario
import com.example.domain.ReminderSettings
import com.example.domain.ReportExportEngine
import com.example.domain.ReportExportFormat
import com.example.domain.ReportExportScope
import com.example.ui.components.DashboardExecutiveCalculator
import com.example.ui.viewmodel.AccountingDashboardModel
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PartnerDebtAndProductTest {

    @Test
    fun `computePartnerDebtSummaries rolls opening balances and prior periods accurately for 131 and 331`() {
        val customer = BusinessPartner(
            id = "p_kh1",
            partnerCode = "KH001",
            name = "Công ty CP Cơ Khí Đại Nam",
            partnerType = PartnerType.CUSTOMER.name,
            openingReceivable = 50_000_000L
        )
        val supplier = BusinessPartner(
            id = "p_ncc1",
            partnerCode = "NCC001",
            name = "Công ty Thép Hòa Phát",
            partnerType = PartnerType.SUPPLIER.name,
            openingPayable = 30_000_000L
        )

        val vouchers = listOf(
            // Q1 prior-period sale on credit to KH001 (+20M -> Q2 opening becomes 70M)
            AccountingVoucher(
                id = "v1",
                voucherNo = "BH-2026-001",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-02-10",
                description = "Bán khung thép Q1",
                partnerName = "Công ty CP Cơ Khí Đại Nam",
                status = VoucherStatus.POSTED.name,
                totalAmount = 20_000_000L,
                lines = listOf(JournalLine("131", "5111", 20_000_000L, "Bán chịu Q1"))
            ),
            // Q2 in-period sale (+40M) & partial collection (-60M) => Q2 closing = 70 + 40 - 60 = 50M
            AccountingVoucher(
                id = "v2",
                voucherNo = "BH-2026-002",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-04-15",
                description = "Bán chi tiết CNC Q2",
                partnerName = "Công ty CP Cơ Khí Đại Nam",
                status = VoucherStatus.POSTED.name,
                totalAmount = 40_000_000L,
                lines = listOf(JournalLine("131", "5111", 40_000_000L, "Bán chịu Q2"))
            ),
            AccountingVoucher(
                id = "v3",
                voucherNo = "BC-2026-003",
                voucherType = VoucherType.BC.name,
                voucherDate = "2026-05-05",
                description = "Thu nợ chuyển khoản",
                partnerName = "Công ty CP Cơ Khí Đại Nam",
                status = VoucherStatus.POSTED.name,
                totalAmount = 60_000_000L,
                lines = listOf(JournalLine("1121", "131", 60_000_000L, "Khách hàng thanh toán"))
            ),
            // Q2 supplier purchase (+25M) and payment (-15M) => Q2 closing = 30 + 25 - 15 = 40M
            AccountingVoucher(
                id = "v4",
                voucherNo = "MH-2026-004",
                voucherType = VoucherType.MH.name,
                voucherDate = "2026-04-20",
                description = "Mua thép tấm",
                partnerName = "Công ty Thép Hòa Phát",
                status = VoucherStatus.POSTED.name,
                totalAmount = 25_000_000L,
                lines = listOf(JournalLine("152", "331", 25_000_000L, "Nhập NVL thép"))
            ),
            AccountingVoucher(
                id = "v5",
                voucherNo = "BN-2026-005",
                voucherType = VoucherType.BN.name,
                voucherDate = "2026-05-12",
                description = "Trả nợ nhà cung cấp",
                partnerName = "Công ty Thép Hòa Phát",
                status = VoucherStatus.POSTED.name,
                totalAmount = 15_000_000L,
                lines = listOf(JournalLine("331", "1121", 15_000_000L, "Thanh toán một phần"))
            ),
            // Unlisted counterparty on posted 131 voucher must still be discovered!
            AccountingVoucher(
                id = "v6",
                voucherNo = "BH-2026-006",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-05-18",
                description = "Gia công lẻ cho đối tác mới",
                partnerName = "Xưởng Cơ Khí Tân Phát",
                status = VoucherStatus.POSTED.name,
                totalAmount = 12_000_000L,
                lines = listOf(JournalLine("131", "5113", 12_000_000L, "Dịch vụ gia công"))
            )
        )

        val summaries = AutoPostingEngine.computePartnerDebtSummaries(
            partners = listOf(customer, supplier),
            vouchers = vouchers,
            fiscalYear = 2026L,
            period = ReportPeriod.Q2
        )

        assertEquals(3, summaries.size)

        val kh1 = summaries.first { it.partner.partnerCode == "KH001" }
        assertEquals(70_000_000L, kh1.openingReceivable131)
        assertEquals(40_000_000L, kh1.periodReceivableIncrease131)
        assertEquals(60_000_000L, kh1.periodReceivableDecrease131)
        assertEquals(50_000_000L, kh1.receivableBalance131)
        assertEquals(2, kh1.receivableEntries.size)
        assertEquals(110_000_000L, kh1.receivableEntries[0].runningBalance)
        assertEquals(50_000_000L, kh1.receivableEntries[1].runningBalance)

        val ncc1 = summaries.first { it.partner.partnerCode == "NCC001" }
        assertEquals(30_000_000L, ncc1.openingPayable331)
        assertEquals(25_000_000L, ncc1.periodPayableIncrease331)
        assertEquals(15_000_000L, ncc1.periodPayableDecrease331)
        assertEquals(40_000_000L, ncc1.payableBalance331)
        assertEquals(2, ncc1.payableEntries.size)

        val virtualKh = summaries.first { it.partner.name == "Xưởng Cơ Khí Tân Phát" }
        assertFalse(virtualKh.isDirectoryPartner)
        assertEquals(12_000_000L, virtualKh.receivableBalance131)
    }

    @Test
    fun `buildDebtSettlementVoucher posts balanced Circular 99 vouchers for AR and AP`() {
        val arVoucher = AutoPostingEngine.buildDebtSettlementVoucher(
            partnerName = "Công ty CP Cơ Khí Đại Nam",
            isReceivable131 = true,
            amount = 25_000_000L,
            payByBank = true,
            voucherDate = "2026-06-01",
            note = "",
            nextSequence = 7
        )
        assertEquals(VoucherType.BC.name, arVoucher.voucherType)
        assertEquals("BC-2026-007", arVoucher.voucherNo)
        assertEquals("01", arVoucher.cashFlowCode)
        assertEquals("1121", arVoucher.lines.first().debitAccount)
        assertEquals("131", arVoucher.lines.first().creditAccount)
        assertEquals(25_000_000L, arVoucher.totalAmount)

        val apVoucher = AutoPostingEngine.buildDebtSettlementVoucher(
            partnerName = "Công ty Thép Hòa Phát",
            isReceivable131 = false,
            amount = 18_000_000L,
            payByBank = false,
            voucherDate = "2026-06-02",
            note = "Chi tiền mặt trả NCC",
            nextSequence = 8
        )
        assertEquals(VoucherType.PC.name, apVoucher.voucherType)
        assertEquals("PC-2026-008", apVoucher.voucherNo)
        assertEquals("02", apVoucher.cashFlowCode)
        assertEquals("331", apVoucher.lines.first().debitAccount)
        assertEquals("1111", apVoucher.lines.first().creditAccount)
    }

    @Test
    fun `ProductItem weightInKg converts gram kg and ton accurately and exports to Excel and XML`() {
        val p1 = ProductItem(
            id = "p1",
            productCode = "SP-001",
            name = "Khung thép CNC BT-01",
            weightValue = 18.5,
            weightUnit = WeightUnit.KG.name,
            customerName = "Công ty CP Cơ Khí Đại Nam",
            unitLabel = "Bộ",
            unitPrice = 2_450_000L,
            notes = "Thép SS400"
        )
        val p2 = ProductItem(
            id = "p2",
            productCode = "SP-002",
            name = "Bạc đạn dẫn hướng",
            weightValue = 500.0,
            weightUnit = WeightUnit.GRAM.name,
            customerName = "Công ty TNHH Sao Mai"
        )
        val p3 = ProductItem(
            id = "p3",
            productCode = "SP-003",
            name = "Dầm thép nhà xưởng",
            weightValue = 1.2,
            weightUnit = WeightUnit.TON.name,
            customerName = "Công ty CP Cơ Khí Đại Nam"
        )

        assertEquals(18.5, p1.weightInKg(), 0.001)
        assertEquals(0.5, p2.weightInKg(), 0.001)
        assertEquals(1200.0, p3.weightInKg(), 0.001)

        val accounts = Circular99ChartOfAccounts.defaultAccounts.map { seed ->
            LedgerAccount(
                id = seed.code,
                code = seed.code,
                name = seed.name,
                parentCode = seed.parentCode,
                accountClass = seed.accountClass,
                nature = seed.nature.name,
                tt99Note = seed.tt99Note
            )
        }
        val partners = listOf(
            BusinessPartner(
                id = "kh1",
                partnerCode = "KH001",
                name = "Công ty CP Cơ Khí Đại Nam",
                partnerType = PartnerType.CUSTOMER.name,
                openingReceivable = 45_000_000L
            )
        )
        val reports = AccountingEngine.computeFullReportBundle(accounts, emptyList(), 2026L, ReportPeriod.FULL_YEAR)
        val debts = AutoPostingEngine.computePartnerDebtSummaries(partners, emptyList(), 2026L, ReportPeriod.FULL_YEAR)
        val dashboard = AccountingDashboardModel(
            activeWorkspaceOwnerId = "u1",
            isOwnWorkspace = true,
            currentRole = WorkspaceRole.OWNER,
            currentPermissions = WorkspacePermissions.OWNER_DEFAULTS,
            currentUserEmail = "ketoan@baotien.vn",
            profile = CompanyProfile(userId = "u1", companyName = "Công Ty TNHH Dịch Vụ Phát Triển Cơ Khí Bảo Tiến", fiscalYear = 2026L),
            accounts = accounts,
            partners = partners,
            partnerDebts = debts,
            vouchers = emptyList(),
            selectedPeriod = ReportPeriod.FULL_YEAR,
            reports = reports,
            ownedLinks = emptyList(),
            incomingLinks = emptyList(),
            pendingInviteCount = 0,
            products = listOf(p1, p2, p3)
        )

        // Verify Partner Debt XML + XLSX
        val debtXml = ReportExportEngine.generateXml(dashboard, ReportExportScope.PARTNER_DEBT_ONLY)
        assertTrue(debtXml.contains("<TongHopCongNo"))
        assertTrue(debtXml.contains("phaiThuCuoiKy=\"45000000\""))

        val debtXlsx = ReportExportEngine.generateBytes(dashboard, ReportExportFormat.EXCEL, ReportExportScope.PARTNER_DEBT_ONLY)
        assertTrue(extractZipEntries(debtXlsx).contains("xl/worksheets/sheet1.xml"))

        // Verify Products XML + XLSX
        val prodXml = ReportExportEngine.generateXml(dashboard, ReportExportScope.PRODUCTS_ONLY)
        assertTrue(prodXml.contains("<DanhMucSanPham tongSo=\"3\">"))
        assertTrue(prodXml.contains("Khung thép CNC BT-01"))

        val prodXlsx = ReportExportEngine.generateBytes(dashboard, ReportExportFormat.EXCEL, ReportExportScope.PRODUCTS_ONLY)
        assertTrue(extractZipEntries(prodXlsx).contains("xl/worksheets/sheet1.xml"))
    }

    @Test
    fun `GoogleDriveImageService parses valid Drive URLs and blocks unsafe or non-Drive URLs`() {
        val viewShare = "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view?usp=sharing"
        val openLink = "https://drive.google.com/open?id=1AbCdEfGhIjKlMnOpQrStUvWxYz"
        val ucLink = "https://drive.google.com/uc?export=view&id=1AbCdEfGhIjKlMnOpQrStUvWxYz"

        val norm1 = GoogleDriveImageService.validateAndNormalizeDriveUrl(viewShare).getOrThrow()!!
        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz", norm1.fileId)
        assertEquals("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view", norm1.viewUrl)
        assertEquals("https://drive.google.com/thumbnail?id=1AbCdEfGhIjKlMnOpQrStUvWxYz&sz=w800", norm1.thumbnailUrl)

        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz", GoogleDriveImageService.extractDriveFileId(openLink))
        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz", GoogleDriveImageService.extractDriveFileId(ucLink))

        // Blank is allowed (image cleared)
        assertEquals(null, GoogleDriveImageService.validateAndNormalizeDriveUrl("   ").getOrThrow())

        // Unsafe schemes & non-Google-Drive domains MUST be rejected
        assertTrue(GoogleDriveImageService.validateAndNormalizeDriveUrl("http://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view").isFailure)
        assertTrue(GoogleDriveImageService.validateAndNormalizeDriveUrl("javascript:alert(1)").isFailure)
        assertTrue(GoogleDriveImageService.validateAndNormalizeDriveUrl("https://evil.example.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view").isFailure)
        assertTrue(GoogleDriveImageService.validateAndNormalizeDriveUrl("https://127.0.0.1/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz").isFailure)
    }

    @Test
    fun `DebtOverdueEngine computes FIFO overdue due-today and due-soon alerts for AR 131 and AP 331`() {
        val khOverdue = BusinessPartner(
            id = "p_kh_od",
            partnerCode = "KH001",
            name = "Công ty CP Cơ Khí Đại Nam",
            partnerType = PartnerType.CUSTOMER.name,
            paymentTermDays = 30L
        )
        val nccDueToday = BusinessPartner(
            id = "p_ncc_td",
            partnerCode = "NCC001",
            name = "Công ty Thép Hòa Phát",
            partnerType = PartnerType.SUPPLIER.name,
            paymentTermDays = 15L
        )
        val khDueSoon = BusinessPartner(
            id = "p_kh_soon",
            partnerCode = "KH002",
            name = "Công ty TNHH Sao Mai",
            partnerType = PartnerType.CUSTOMER.name,
            paymentTermDays = 30L
        )
        val khOnTrack = BusinessPartner(
            id = "p_kh_ok",
            partnerCode = "KH003",
            name = "Công ty Xây Dựng Minh An",
            partnerType = PartnerType.CUSTOMER.name,
            paymentTermDays = 45L
        )

        val today = CalendarDate(2026, 6, 20)
        val vouchers = listOf(
            // KH001 invoice #1: 2026-05-01, explicit dueDate 2026-05-20 (31 days overdue on 06-20), 30M
            AccountingVoucher(
                id = "v_ar1",
                voucherNo = "BH-2026-001",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-05-01",
                dueDate = "2026-05-20",
                description = "Bán lô 1",
                partnerName = "Công ty CP Cơ Khí Đại Nam",
                status = VoucherStatus.POSTED.name,
                totalAmount = 30_000_000L,
                lines = listOf(JournalLine("131", "5111", 30_000_000L, "Bán chịu lô 1"))
            ),
            // KH001 invoice #2: 2026-05-10, fallback term 30 days => due 2026-06-09 (11 days overdue), 40M
            AccountingVoucher(
                id = "v_ar2",
                voucherNo = "BH-2026-002",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-05-10",
                dueDate = "",
                description = "Bán lô 2",
                partnerName = "Công ty CP Cơ Khí Đại Nam",
                status = VoucherStatus.POSTED.name,
                totalAmount = 40_000_000L,
                lines = listOf(JournalLine("131", "5111", 40_000_000L, "Bán chịu lô 2"))
            ),
            // KH001 partial payment of 35M => FIFO settles all 30M of invoice #1 and 5M of invoice #2 (leaving 35M overdue 11 days)
            AccountingVoucher(
                id = "v_ar_pay",
                voucherNo = "BC-2026-003",
                voucherType = VoucherType.BC.name,
                voucherDate = "2026-05-25",
                description = "Thu nợ một phần",
                partnerName = "Công ty CP Cơ Khí Đại Nam",
                status = VoucherStatus.POSTED.name,
                totalAmount = 35_000_000L,
                lines = listOf(JournalLine("1121", "131", 35_000_000L, "Thu một phần"))
            ),
            // NCC001 purchase: 2026-06-05, term 15 days => due 2026-06-20 (DUE_TODAY), 25M
            AccountingVoucher(
                id = "v_ap1",
                voucherNo = "MH-2026-004",
                voucherType = VoucherType.MH.name,
                voucherDate = "2026-06-05",
                dueDate = "",
                description = "Mua thép tấm",
                partnerName = "Công ty Thép Hòa Phát",
                status = VoucherStatus.POSTED.name,
                totalAmount = 25_000_000L,
                lines = listOf(JournalLine("152", "331", 25_000_000L, "Nhập thép"))
            ),
            // KH002 sale: explicit due 2026-06-22 (2 days left <= leadDays 3 => DUE_SOON), 18M
            AccountingVoucher(
                id = "v_ar_soon",
                voucherNo = "BH-2026-005",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-06-01",
                dueDate = "2026-06-22",
                description = "Gia công CNC",
                partnerName = "Công ty TNHH Sao Mai",
                status = VoucherStatus.POSTED.name,
                totalAmount = 18_000_000L,
                lines = listOf(JournalLine("131", "5113", 18_000_000L, "Gia công"))
            ),
            // KH003 sale: 2026-06-15, term 45 days => due 2026-07-30 (ON_TRACK, no alert), 50M
            AccountingVoucher(
                id = "v_ar_ok",
                voucherNo = "BH-2026-006",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-06-15",
                description = "Hợp đồng mới",
                partnerName = "Công ty Xây Dựng Minh An",
                status = VoucherStatus.POSTED.name,
                totalAmount = 50_000_000L,
                lines = listOf(JournalLine("131", "5111", 50_000_000L, "Bán chịu"))
            )
        )

        val overview = DebtOverdueEngine.computeDebtAlertOverview(
            partners = listOf(khOverdue, nccDueToday, khDueSoon, khOnTrack),
            vouchers = vouchers,
            fiscalYear = 2026L,
            today = today,
            leadDaysBefore = 3
        )

        assertEquals(3, overview.totalAlertCount)
        assertEquals(1, overview.overdueReceivableCount)
        assertEquals(35_000_000L, overview.overdueReceivableAmount)
        assertEquals(1, overview.overduePayableCount)
        assertEquals(25_000_000L, overview.overduePayableAmount)
        assertEquals(1, overview.dueSoonCount)
        assertEquals(18_000_000L, overview.dueSoonAmount)

        // Alert ordering: OVERDUE -> DUE_TODAY -> DUE_SOON
        val first = overview.alerts[0]
        assertEquals("KH001", first.partnerCode)
        assertEquals(DebtDirection.RECEIVABLE_131, first.direction)
        assertEquals(DebtAlertSeverity.OVERDUE, first.severity)
        assertEquals(11, first.maxOverdueDays)
        assertEquals(35_000_000L, first.urgentAmount)
        assertEquals(1, first.openItems.size)
        assertEquals("BH-2026-002", first.openItems.first().voucherNo)

        val second = overview.alerts[1]
        assertEquals("NCC001", second.partnerCode)
        assertEquals(DebtDirection.PAYABLE_331, second.direction)
        assertEquals(DebtAlertSeverity.DUE_TODAY, second.severity)
        assertEquals(25_000_000L, second.urgentAmount)

        val third = overview.alerts[2]
        assertEquals("KH002", third.partnerCode)
        assertEquals(DebtAlertSeverity.DUE_SOON, third.severity)
        assertEquals(2, third.daysUntilNextDue)

        // Verify background WorkManager schedule cache round-trip respects toggles & advances over time
        val encodedJson = DebtOverdueEngine.encodeOpenScheduleJson(overview.openScheduleSnapshots)
        val cachedSameDay = DebtOverdueEngine.decodeAndEvaluateCachedAlerts(
            json = encodedJson,
            today = today,
            settings = ReminderSettings(
                remindOverdueReceivable = true,
                remindOverduePayable = false,
                debtLeadDaysBefore = 3
            )
        )
        assertEquals(2, cachedSameDay.size)
        assertTrue(cachedSameDay.all { it.direction == DebtDirection.RECEIVABLE_131 })

        // On 2026-08-05, KH003 (due 2026-07-30) also becomes overdue in cached background evaluation!
        val cachedLater = DebtOverdueEngine.decodeAndEvaluateCachedAlerts(
            json = encodedJson,
            today = CalendarDate(2026, 8, 5),
            settings = ReminderSettings(
                remindOverdueReceivable = true,
                remindOverduePayable = true,
                debtLeadDaysBefore = 3
            )
        )
        assertEquals(4, cachedLater.size)
        assertTrue(cachedLater.any { it.partnerCode == "KH003" && it.severity == DebtAlertSeverity.OVERDUE })
    }

    @Test
    fun `CashFlowForecastEngine projects 6-month trend across year boundary and detects cash deficit`() {
        val customer = BusinessPartner(
            id = "p_cf_kh",
            partnerCode = "KH100",
            name = "Công ty CP Cơ Khí Đại Nam",
            partnerType = PartnerType.CUSTOMER.name,
            paymentTermDays = 30L
        )
        val supplier = BusinessPartner(
            id = "p_cf_ncc",
            partnerCode = "NCC100",
            name = "Công ty Thép Hòa Phát",
            partnerType = PartnerType.SUPPLIER.name,
            paymentTermDays = 30L
        )

        val baseDate = CalendarDate(2026, 11, 15) // 6 months => T11/26, T12/26, T1/27, T2/27, T3/27, T4/27
        val vouchers = listOf(
            // Overdue AR: due 2026-10-20 => recovered in M0 (T11/26), 20M
            AccountingVoucher(
                id = "cf_v1",
                voucherNo = "BH-2026-101",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-09-20",
                dueDate = "2026-10-20",
                partnerName = customer.name,
                status = VoucherStatus.POSTED.name,
                totalAmount = 20_000_000L,
                lines = listOf(JournalLine("131", "5111", 20_000_000L, "Bán chịu quá hạn"))
            ),
            // Future AR due in Jan 2027 (M2): 100M
            AccountingVoucher(
                id = "cf_v2",
                voucherNo = "BH-2026-102",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-11-10",
                dueDate = "2027-01-15",
                partnerName = customer.name,
                status = VoucherStatus.POSTED.name,
                totalAmount = 100_000_000L,
                lines = listOf(JournalLine("131", "5111", 100_000_000L, "Bán chịu kỳ hạn T1/27"))
            ),
            // Large AP due in Dec 2026 (M1): 90M -> causes temporary cash deficit when opening cash is 50M!
            AccountingVoucher(
                id = "cf_v3",
                voucherNo = "MH-2026-103",
                voucherType = VoucherType.MH.name,
                voucherDate = "2026-11-05",
                dueDate = "2026-12-20",
                partnerName = supplier.name,
                status = VoucherStatus.POSTED.name,
                totalAmount = 90_000_000L,
                lines = listOf(JournalLine("152", "331", 90_000_000L, "Mua thép kỳ hạn T12/26"))
            ),
            // Long-term AR beyond 6 months (due 2027-06-15): 40M
            AccountingVoucher(
                id = "cf_v4",
                voucherNo = "BH-2026-104",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-11-12",
                dueDate = "2027-06-15",
                partnerName = customer.name,
                status = VoucherStatus.POSTED.name,
                totalAmount = 40_000_000L,
                lines = listOf(JournalLine("131", "5111", 40_000_000L, "Hợp đồng dài hạn"))
            )
        )

        val baseReport = CashFlowForecastEngine.computeSixMonthForecast(
            partners = listOf(customer, supplier),
            vouchers = vouchers,
            fiscalYear = 2026L,
            openingCashBalance = 50_000_000L,
            baseDate = baseDate,
            scenario = ForecastScenario.CONTRACTED_ONLY
        )

        assertEquals(6, baseReport.months.size)
        assertEquals(11, baseReport.months[0].month)
        assertEquals(2026, baseReport.months[0].year)
        assertEquals(1, baseReport.months[2].month)
        assertEquals(2027, baseReport.months[2].year)
        assertEquals(4, baseReport.months[5].month)
        assertEquals(2027, baseReport.months[5].year)

        // M0 (T11/26): 50M + 20M overdue AR = 70M
        assertEquals(20_000_000L, baseReport.months[0].overdueReceivableRecovery)
        assertEquals(70_000_000L, baseReport.months[0].closingCashBalance)
        // M1 (T12/26): 70M - 90M AP = -20M (Deficit!)
        assertEquals(90_000_000L, baseReport.months[1].scheduledPayableOutflow)
        assertEquals(-20_000_000L, baseReport.months[1].closingCashBalance)
        assertTrue(baseReport.months[1].isDeficit)
        assertTrue(baseReport.hasCashDeficitRisk)
        assertEquals(-20_000_000L, baseReport.lowestCashBalance)
        assertEquals(1, baseReport.deficitMonthsCount)
        // M2 (T01/27): -20M + 100M AR = +80M
        assertEquals(80_000_000L, baseReport.months[2].closingCashBalance)
        assertEquals(80_000_000L, baseReport.projectedClosingCash)
        assertEquals(40_000_000L, baseReport.beyondHorizonReceivable)

        // Realistic scenario delays 30% of overdue AR (6M) to M1 and 15% of M2 AR (15M) to M3
        val realisticReport = CashFlowForecastEngine.computeSixMonthForecast(
            partners = listOf(customer, supplier),
            vouchers = vouchers,
            fiscalYear = 2026L,
            openingCashBalance = 50_000_000L,
            baseDate = baseDate,
            scenario = ForecastScenario.REALISTIC_COLLECTION
        )
        assertEquals(14_000_000L, realisticReport.months[0].totalInflow)
        assertEquals(6_000_000L, realisticReport.months[1].totalInflow)
        assertEquals(85_000_000L, realisticReport.months[2].totalInflow)
        assertEquals(15_000_000L, realisticReport.months[3].totalInflow)

        // Payroll overlay deducts monthly payroll across all 6 months
        val payrollReport = CashFlowForecastEngine.computeSixMonthForecast(
            partners = listOf(customer, supplier),
            vouchers = vouchers,
            fiscalYear = 2026L,
            openingCashBalance = 50_000_000L,
            baseDate = baseDate,
            scenario = ForecastScenario.CONTRACTED_ONLY,
            includePayroll = true,
            estimatedMonthlyPayrollOutflow = 10_000_000L
        )
        assertEquals(baseReport.projectedClosingCash - 60_000_000L, payrollReport.projectedClosingCash)
    }

    @Test
    fun `manual backup exports complete accounting dataset to valid JSON and UTF-8 BOM CSV`() {
        val accounts = Circular99ChartOfAccounts.defaultAccounts.map { seed ->
            LedgerAccount(
                id = seed.code,
                code = seed.code,
                name = seed.name,
                parentCode = seed.parentCode,
                accountClass = seed.accountClass,
                nature = seed.nature.name,
                openingDebit = if (seed.code == "1121") 150_000_000L else 0L,
                openingCredit = if (seed.code == "4111") 150_000_000L else 0L,
                tt99Note = seed.tt99Note
            )
        }
        val partner = BusinessPartner(
            id = "p_kh_01",
            partnerCode = "KH001",
            name = "Công ty CP Cơ Khí \"Đại Nam\", Bình Dương",
            partnerType = PartnerType.CUSTOMER.name,
            taxCode = "3701234567",
            openingReceivable = 40_000_000L,
            paymentTermDays = 45L
        )
        val voucher = AccountingVoucher(
            id = "v_backup_1",
            voucherNo = "BH-2026-099",
            voucherType = VoucherType.BH.name,
            voucherDate = "2026-10-15",
            dueDate = "2026-11-29",
            description = "Gia công khung \"CNC\"\nLô #1\\A, giao xưởng",
            partnerName = partner.name,
            referenceNo = "HD-099",
            cashFlowCode = "01",
            status = VoucherStatus.POSTED.name,
            totalAmount = 65_000_000L,
            lines = listOf(JournalLine("131", "5111", 65_000_000L, "Doanh thu gia công"))
        )
        val product = ProductItem(
            id = "sp_1",
            productCode = "SP-CNC-01",
            name = "Khung thép chịu lực, loại A",
            weightValue = 22.5,
            weightUnit = WeightUnit.KG.name,
            customerId = partner.id,
            customerName = partner.name,
            unitLabel = "Bộ",
            unitPrice = 3_200_000L,
            imageDriveUrl = "https://drive.google.com/file/d/abc123/view",
            imageDriveFileId = "abc123",
            notes = "Sơn tĩnh điện"
        )
        val employee = EmployeeRecord(
            id = "emp_1",
            employeeCode = "NV001",
            fullName = "Nguyễn Văn Hùng",
            position = "Tổ trưởng CNC",
            baseSalary = 18_000_000L,
            insuranceSalary = 12_000_000L,
            overtimeHourlyRate = 125_000L,
            dependentsCount = 1L
        )
        val attendance = AttendanceRecord(
            id = "att_1",
            employeeId = employee.id,
            year = 2026L,
            month = 10L,
            workedDays = 25.0,
            overtimeHoursWeekday = 10.0,
            agreedOvertimeHourlyRate = 130_000L,
            dailyMarks = mapOf("1" to "X", "2" to "X")
        )
        val reports = AccountingEngine.computeFullReportBundle(accounts, listOf(voucher), 2026L, ReportPeriod.FULL_YEAR)
        val debts = AutoPostingEngine.computePartnerDebtSummaries(listOf(partner), listOf(voucher), 2026L, ReportPeriod.FULL_YEAR)
        val forecast = CashFlowForecastEngine.computeSixMonthForecast(
            partners = listOf(partner),
            vouchers = listOf(voucher),
            fiscalYear = 2026L,
            openingCashBalance = 150_000_000L,
            baseDate = CalendarDate(2026, 11, 1)
        )
        val dashboard = AccountingDashboardModel(
            activeWorkspaceOwnerId = "u1",
            isOwnWorkspace = true,
            currentRole = WorkspaceRole.OWNER,
            currentPermissions = WorkspacePermissions.OWNER_DEFAULTS,
            currentUserEmail = "ketoan@baotien.vn",
            profile = CompanyProfile(
                userId = "u1",
                companyName = "Công Ty TNHH Dịch Vụ Phát Triển Cơ Khí Bảo Tiến",
                taxCode = "0316-888-999",
                fiscalYear = 2026L
            ),
            accounts = accounts,
            partners = listOf(partner),
            partnerDebts = debts,
            vouchers = listOf(voucher),
            selectedPeriod = ReportPeriod.FULL_YEAR,
            reports = reports,
            ownedLinks = emptyList(),
            incomingLinks = emptyList(),
            pendingInviteCount = 0,
            employees = listOf(employee),
            attendanceRecords = listOf(attendance),
            products = listOf(product),
            selectedPayrollMonth = 10,
            cashFlowForecast = forecast
        )

        // 1. Timestamped filename for manual backup
        val jsonName = ReportExportEngine.suggestedFileName(dashboard, ReportExportFormat.JSON, ReportExportScope.FULL_BACKUP)
        val csvName = ReportExportEngine.suggestedFileName(dashboard, ReportExportFormat.CSV, ReportExportScope.FULL_BACKUP)
        assertTrue(jsonName.startsWith("SaoLuu_KeToan99_0316888999_2026_"))
        assertTrue(jsonName.endsWith(".json"))
        assertTrue(csvName.startsWith("SaoLuu_KeToan99_0316888999_2026_"))
        assertTrue(csvName.endsWith(".csv"))

        // 2. Full backup JSON verification & RFC-8259 escaping
        val jsonText = ReportExportEngine.generateBytes(
            dashboard,
            ReportExportFormat.JSON,
            ReportExportScope.FULL_BACKUP
        ).toString(Charsets.UTF_8)
        assertTrue(jsonText.startsWith("{"))
        assertTrue(jsonText.trimEnd().endsWith("}"))
        assertTrue(jsonText.contains("\"schemaVersion\": \"1.0\""))
        assertTrue(jsonText.contains("\"accounts\": ["))
        assertTrue(jsonText.contains("\"vouchers\": ["))
        assertTrue(jsonText.contains("\"dueDate\": \"2026-11-29\""))
        assertTrue(jsonText.contains("\"description\": \"Gia công khung \\\"CNC\\\"\\nLô #1\\\\A, giao xưởng\""))
        assertTrue(jsonText.contains("\"partners\": ["))
        assertTrue(jsonText.contains("\"paymentTermDays\": 45"))
        assertTrue(jsonText.contains("\"products\": ["))
        assertTrue(jsonText.contains("\"imageDriveUrl\": \"https://drive.google.com/file/d/abc123/view\""))
        assertTrue(jsonText.contains("\"employees\": ["))
        assertTrue(jsonText.contains("\"attendanceRecords\": ["))
        assertTrue(jsonText.contains("\"cashFlowForecast6Months\": {"))

        // 3. Full backup CSV verification (UTF-8 BOM + RFC-4180 quoting + all sections)
        val csvText = ReportExportEngine.generateBytes(
            dashboard,
            ReportExportFormat.CSV,
            ReportExportScope.FULL_BACKUP
        ).toString(Charsets.UTF_8)
        assertTrue(csvText.startsWith(AccountingBackupExportEngine.UTF8_BOM))
        assertTrue(csvText.contains("[THONG_TIN_SAO_LUU_DOANH_NGHIEP]"))
        assertTrue(csvText.contains("[HE_THONG_TAI_KHOAN]"))
        assertTrue(csvText.contains("[CHUNG_TU_KE_TOAN]"))
        assertTrue(csvText.contains("[DOI_TUONG_KH_NCC]"))
        assertTrue(csvText.contains("[TONG_HOP_CONG_NO_131_331]"))
        assertTrue(csvText.contains("[DANH_MUC_SAN_PHAM]"))
        assertTrue(csvText.contains("[NHAN_VIEN_LUONG_BHXH]"))
        assertTrue(csvText.contains("[BANG_CHAM_CONG]"))
        assertTrue(csvText.contains("[B01_DN_TINH_HINH_TAI_CHINH]"))
        assertTrue(csvText.contains("[DU_BAO_DONG_TIEN_6T]"))
        // Comma & double quotes properly escaped per RFC 4180
        assertTrue(csvText.contains("\"Công ty CP Cơ Khí \"\"Đại Nam\"\", Bình Dương\""))
        assertTrue(csvText.contains("\"Khung thép chịu lực, loại A\""))

        // 4. Scoped flat CSV exports (ready for direct spreadsheet opening)
        val productsCsv = ReportExportEngine.generateBytes(
            dashboard,
            ReportExportFormat.CSV,
            ReportExportScope.PRODUCTS_ONLY
        ).toString(Charsets.UTF_8)
        assertTrue(productsCsv.startsWith(AccountingBackupExportEngine.UTF8_BOM + "MaSP,TenSanPham,"))
        assertTrue(productsCsv.contains("SP-CNC-01"))
        assertFalse(productsCsv.contains("[HE_THONG_TAI_KHOAN]"))
    }

    @Test
    fun `DashboardExecutiveCalculator computes Total Assets, Total Liabilities, Net Profit and ratios accurately`() {
        val accounts = Circular99ChartOfAccounts.defaultAccounts.map { seed ->
            LedgerAccount(
                id = seed.code,
                code = seed.code,
                name = seed.name,
                parentCode = seed.parentCode,
                accountClass = seed.accountClass,
                nature = seed.nature.name,
                openingDebit = if (seed.code == "1121") 200_000_000L else 0L,
                openingCredit = when (seed.code) {
                    "331" -> 50_000_000L
                    "4111" -> 150_000_000L
                    else -> 0L
                },
                tt99Note = seed.tt99Note
            )
        }
        val vouchers = listOf(
            // Revenue 100M on credit (131 / 5111) and cost 60M payable to supplier (632 / 331) -> Net Profit = 40M
            AccountingVoucher(
                id = "v_exec_1",
                voucherNo = "BH-2026-001",
                voucherType = VoucherType.BH.name,
                voucherDate = "2026-11-10",
                status = VoucherStatus.POSTED.name,
                totalAmount = 100_000_000L,
                lines = listOf(JournalLine("131", "5111", 100_000_000L, "Doanh thu"))
            ),
            AccountingVoucher(
                id = "v_exec_2",
                voucherNo = "MH-2026-002",
                voucherType = VoucherType.MH.name,
                voucherDate = "2026-11-12",
                status = VoucherStatus.POSTED.name,
                totalAmount = 60_000_000L,
                lines = listOf(JournalLine("632", "331", 60_000_000L, "Giá vốn mua ngoài"))
            )
        )
        val reports = AccountingEngine.computeFullReportBundle(accounts, vouchers, 2026L, ReportPeriod.M11)
        val dashboard = AccountingDashboardModel(
            activeWorkspaceOwnerId = "u1",
            isOwnWorkspace = true,
            currentRole = WorkspaceRole.OWNER,
            currentPermissions = WorkspacePermissions.OWNER_DEFAULTS,
            currentUserEmail = "ketoan@baotien.vn",
            profile = CompanyProfile(userId = "u1", fiscalYear = 2026L),
            accounts = accounts,
            partners = emptyList(),
            partnerDebts = emptyList(),
            vouchers = vouchers,
            selectedPeriod = ReportPeriod.M11,
            reports = reports,
            ownedLinks = emptyList(),
            incomingLinks = emptyList(),
            pendingInviteCount = 0
        )

        val metrics = DashboardExecutiveCalculator.compute(dashboard)
        // Assets: 200M cash + 100M AR = 300M (opening = 200M -> +50.0%)
        assertEquals(300_000_000L, metrics.totalAssets)
        assertEquals(200_000_000L, metrics.totalAssetsOpening)
        assertEquals(50.0, metrics.assetsChangePercent ?: 0.0, 0.01)
        // Liabilities: 50M opening AP + 60M new AP = 110M (36.7% of 300M)
        assertEquals(110_000_000L, metrics.totalLiabilities)
        assertEquals(36.67, metrics.debtToAssetsPercent ?: 0.0, 0.05)
        // Net Profit: 100M revenue - 60M COGS = 40M (40.0% margin)
        assertEquals(40_000_000L, metrics.netProfitAfterTax)
        assertEquals(40.0, metrics.netProfitMarginPercent ?: 0.0, 0.01)
        assertTrue(metrics.isBalanceSheetBalanced)
    }

    @Test
    fun `GoogleDriveImageService configures default product folder and extracts folder IDs safely`() {
        val sharedFolderUrl = "https://drive.google.com/drive/folders/1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N?usp=sharing"
        assertEquals("1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N", GoogleDriveImageService.DEFAULT_PRODUCTS_FOLDER_ID)
        assertEquals(
            "https://drive.google.com/drive/folders/1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N",
            GoogleDriveImageService.DEFAULT_PRODUCTS_FOLDER_URL
        )
        assertEquals(
            GoogleDriveImageService.DEFAULT_PRODUCTS_FOLDER_ID,
            GoogleDriveImageService.extractDriveFolderId(sharedFolderUrl)
        )
        // Pasting the folder link into an individual product image field returns a clear Vietnamese hint
        val validation = GoogleDriveImageService.validateAndNormalizeDriveUrl(sharedFolderUrl)
        assertTrue(validation.isFailure)
        assertTrue(validation.exceptionOrNull()?.message.orEmpty().contains("thư mục Google Drive"))
    }

    @Test
    fun `GoogleDriveImageService validates Apps Script bridge URLs, prevents SSRF, and parses upload JSON`() {
        val validBridge = "https://script.google.com/macros/s/AKfycbx9A8B7C6D5E4F3G2H1I0J_K-L2M3N4O5P6Q7/exec"
        assertEquals(validBridge, GoogleDriveImageService.validateAppsScriptBridgeUrl(validBridge).getOrThrow())
        assertTrue(GoogleDriveImageService.isAutoUploadBridgeConfigured(validBridge))

        // Reject placeholder, HTTP, non-Google domains, localhost, and custom ports (anti-SSRF)
        assertFalse(GoogleDriveImageService.isAutoUploadBridgeConfigured("https://script.google.com/macros/s/YOUR_SCRIPT_ID/exec"))
        assertTrue(GoogleDriveImageService.validateAppsScriptBridgeUrl("http://script.google.com/macros/s/AKfycbx9A8B7C6D5E4F3G2H1I0J_K-L2M3N4O5P6Q7/exec").isFailure)
        assertTrue(GoogleDriveImageService.validateAppsScriptBridgeUrl("https://evil.example.com/macros/s/AKfycbx9A8B7C6D5E4F3G2H1I0J_K-L2M3N4O5P6Q7/exec").isFailure)
        assertTrue(GoogleDriveImageService.validateAppsScriptBridgeUrl("https://127.0.0.1/macros/s/AKfycbx9A8B7C6D5E4F3G2H1I0J_K-L2M3N4O5P6Q7/exec").isFailure)
        assertTrue(GoogleDriveImageService.validateAppsScriptBridgeUrl("https://script.google.com:8443/macros/s/AKfycbx9A8B7C6D5E4F3G2H1I0J_K-L2M3N4O5P6Q7/exec").isFailure)

        // Redirect allowlist permits ONLY HTTPS script.google.com and script.googleusercontent.com
        val googleEchoRedirect = "https://script.googleusercontent.com/macros/echo?user_content_key=abc123&lib=xyz"
        assertEquals(googleEchoRedirect, GoogleDriveImageService.validateAppsScriptRedirectUrl(googleEchoRedirect))
        assertEquals(null, GoogleDriveImageService.validateAppsScriptRedirectUrl("https://attacker.com/steal"))
        assertEquals(null, GoogleDriveImageService.validateAppsScriptRedirectUrl("http://script.googleusercontent.com/macros/echo"))

        // Token normalization ignores placeholder
        assertEquals("", GoogleDriveImageService.normalizeUploadToken("CHANGE_ME_UPLOAD_TOKEN"))
        assertEquals("secret-token-99", GoogleDriveImageService.normalizeUploadToken("  secret-token-99  "))

        // Apps Script snippet binds directly to the default folder and checks UPLOAD_TOKEN
        val snippet = GoogleDriveImageService.buildAutoUploadAppsScriptSnippet()
        assertTrue(snippet.contains("1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N"))
        assertTrue(snippet.contains("UPLOAD_TOKEN"))
        assertTrue(snippet.contains("DriveApp.getFolderById(FOLDER_ID)"))

        // Pure-Kotlin JSON upload payload & response parsing
        val payload = GoogleDriveImageService.buildUploadPayloadJson(
            fileName = "SP-001_123.jpg",
            imageBase64 = "AAAA",
            uploadToken = "tok123"
        )
        assertTrue(payload.contains("\"folderId\":\"1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N\""))
        assertTrue(payload.contains("\"token\":\"tok123\""))

        val parsedOk = GoogleDriveImageService.parseBridgeUploadResponse(
            """{"ok":true,"fileId":"1ZzYyXxWwVvUuTtSsRrQqPp","viewUrl":"https://drive.google.com/file/d/1ZzYyXxWwVvUuTtSsRrQqPp/view"}"""
        ).getOrThrow()
        assertEquals("1ZzYyXxWwVvUuTtSsRrQqPp", parsedOk.fileId)
        assertEquals("https://drive.google.com/file/d/1ZzYyXxWwVvUuTtSsRrQqPp/view", parsedOk.viewUrl)

        val parsedErr = GoogleDriveImageService.parseBridgeUploadResponse(
            """{"ok":false,"error":"Sai mã xác thực UPLOAD_TOKEN"}"""
        )
        assertTrue(parsedErr.isFailure)
        assertTrue(parsedErr.exceptionOrNull()?.message.orEmpty().contains("UPLOAD_TOKEN"))

        val htmlAuthPage = GoogleDriveImageService.parseBridgeUploadResponse("<!DOCTYPE html><html>Sign in</html>")
        assertTrue(htmlAuthPage.isFailure)
        assertTrue(htmlAuthPage.exceptionOrNull()?.message.orEmpty().contains("Anyone"))

        // Workspace Apps Script path & quoted input normalization
        val workspaceBridge = "https://script.google.com/a/macros/baotien.vn/s/AKfycbx9A8B7C6D5E4F3G2H1I0J_K-L2M3N4O5P6Q7/exec"
        assertEquals(workspaceBridge, GoogleDriveImageService.validateAppsScriptBridgeUrl(" \"$workspaceBridge\" ").getOrThrow())

        val statusConfigured = GoogleDriveImageService.getBridgeConfigStatus(validBridge, "my-secret-token")
        assertTrue(statusConfigured.isBridgeUrlConfigured)
        assertTrue(statusConfigured.isUploadTokenConfigured)

        // Ping verification supports both new pong JSON and earlier script empty-image response
        assertTrue(GoogleDriveImageService.parseBridgePingResponse("""{"ok":true,"pong":true}""").isSuccess)
        assertTrue(GoogleDriveImageService.parseBridgePingResponse("""{"ok":false,"error":"Không nhận được dữ liệu ảnh"}""").isSuccess)
        assertTrue(GoogleDriveImageService.parseBridgePingResponse("""{"ok":false,"error":"Sai mã xác thực UPLOAD_TOKEN"}""").isFailure)

        // DriveBridgePreferencesStore resolution: custom override (including intentionally empty token) vs Secrets fallback
        val customWithEmptyToken = DriveBridgePreferencesStore.resolveValues(
            hasCustomOverride = true,
            customBridgeUrl = validBridge,
            customUploadToken = "",
            buildBridgeUrl = workspaceBridge,
            buildUploadToken = "old-secret-token"
        )
        assertTrue(customWithEmptyToken.isCustomOverride)
        assertEquals(validBridge, customWithEmptyToken.bridgeUrl)
        assertEquals("", customWithEmptyToken.uploadToken)
        assertFalse(customWithEmptyToken.isUploadTokenConfigured)

        val fallbackToBuildSecrets = DriveBridgePreferencesStore.resolveValues(
            hasCustomOverride = false,
            customBridgeUrl = null,
            customUploadToken = null,
            buildBridgeUrl = workspaceBridge,
            buildUploadToken = "build-secret-token"
        )
        assertFalse(fallbackToBuildSecrets.isCustomOverride)
        assertEquals(workspaceBridge, fallbackToBuildSecrets.bridgeUrl)
        assertEquals("build-secret-token", fallbackToBuildSecrets.uploadToken)
        assertTrue(fallbackToBuildSecrets.isUploadTokenConfigured)

        // DriveApp Access Denied remediation, appsscript.json manifest, and Drive REST API v3 fallback checks
        assertTrue(snippet.contains("function authorizeDrive()"))
        assertTrue(snippet.indexOf("function authorizeDrive()") < snippet.indexOf("function doPost(e)"))
        assertTrue(snippet.contains("catch (_shareErr)"))
        assertTrue(snippet.contains("folderName: resolveFolderName()"))
        assertTrue(snippet.contains("uploadViaDriveRestApiV3"))
        assertTrue(snippet.contains("supportsAllDrives=true"))

        val manifest = GoogleDriveImageService.buildAutoUploadAppsScriptManifestJson()
        assertTrue(manifest.contains("https://www.googleapis.com/auth/drive"))
        assertTrue(manifest.contains("https://www.googleapis.com/auth/script.external_request"))
        assertTrue(manifest.contains("USER_DEPLOYING"))
        assertTrue(manifest.contains("ANYONE_ANONYMOUS"))

        val pingWithFolder = GoogleDriveImageService.parseBridgePingResponse(
            """{"ok":true,"pong":true,"folderName":"Anh San Pham"}"""
        ).getOrThrow()
        assertTrue(pingWithFolder.contains("Anh San Pham"))

        val driveAppDeniedVi = GoogleDriveImageService.parseBridgeUploadResponse(
            """{"ok":false,"error":"Exception: Truy cập bị từ chối: DriveApp","ownerEmail":"ketoan@baotien.vn"}"""
        )
        assertTrue(driveAppDeniedVi.isFailure)
        val deniedViMsg = driveAppDeniedVi.exceptionOrNull()?.message.orEmpty()
        assertTrue(deniedViMsg.contains("authorizeDrive"))
        assertTrue(deniedViMsg.contains("ketoan@baotien.vn"))
        assertTrue(deniedViMsg.contains("appsscript.json"))

        val driveAppDeniedEn = GoogleDriveImageService.parseBridgePingResponse(
            """{"ok":false,"error":"Exception: Access denied: DriveApp"}"""
        )
        assertTrue(driveAppDeniedEn.isFailure)
        assertTrue(driveAppDeniedEn.exceptionOrNull()?.message.orEmpty().contains("authorizeDrive"))

        val driveApi403 = GoogleDriveImageService.parseBridgeUploadResponse(
            """{"ok":false,"error":"DriveApp & Drive API HTTP 403: insufficientPermissions"}"""
        )
        assertTrue(driveApi403.isFailure)
        assertTrue(driveApi403.exceptionOrNull()?.message.orEmpty().contains("Phiên bản mới"))
    }

    private fun extractZipEntries(bytes: ByteArray): Set<String> {
        val names = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                names.add(entry.name)
                entry = zis.nextEntry
            }
        }
        return names
    }
}
