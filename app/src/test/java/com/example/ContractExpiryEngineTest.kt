package com.example

import com.example.data.model.ContractCategory
import com.example.data.model.ContractRecord
import com.example.data.model.ContractStatus
import com.example.data.model.ContractTermType
import com.example.data.model.SalesContractDirection
import com.example.domain.CalendarDate
import com.example.domain.ContractAlertSeverity
import com.example.domain.ContractExpiryEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContractExpiryEngineTest {

    @Test
    fun `fixed-term sales and labor contracts alert within lead window while indefinite labor is excluded`() {
        val today = CalendarDate(2026, 6, 1)

        val contracts = listOf(
            // Expired sales contract (5 days ago)
            ContractRecord(
                id = "c_sales_exp",
                contractNo = "HDMB-2026/001",
                title = "HĐ cung cấp thép hình",
                contractCategory = ContractCategory.SALES_PURCHASE.name,
                salesDirection = SalesContractDirection.SALES.name,
                termType = ContractTermType.FIXED_TERM.name,
                partyName = "Công ty CP Nam Việt",
                startDate = "2025-05-27",
                endDate = "2026-05-27",
                contractValue = 500_000_000L,
                reminderDaysBefore = 30L,
                status = ContractStatus.ACTIVE.name
            ),
            // Fixed-term labor contract expiring in 15 days
            ContractRecord(
                id = "c_labor_soon",
                contractNo = "HDLD-2026-001",
                title = "HĐLĐ xác định thời hạn 12 tháng",
                contractCategory = ContractCategory.LABOR.name,
                salesDirection = SalesContractDirection.NONE.name,
                termType = ContractTermType.FIXED_TERM.name,
                partyName = "Nguyễn Minh Quân",
                startDate = "2025-06-16",
                endDate = "2026-06-16",
                contractValue = 16_000_000L,
                reminderDaysBefore = 0L, // uses defaultLeadDaysBefore = 30
                status = ContractStatus.ACTIVE.name
            ),
            // Indefinite labor contract — MUST NEVER trigger expiry alert
            ContractRecord(
                id = "c_labor_indef",
                contractNo = "HDLD-2024-002",
                title = "HĐLĐ không xác định thời hạn",
                contractCategory = ContractCategory.LABOR.name,
                salesDirection = SalesContractDirection.NONE.name,
                termType = ContractTermType.INDEFINITE.name,
                partyName = "Lê Thị Thu Hà",
                startDate = "2024-03-01",
                endDate = "",
                contractValue = 22_000_000L,
                reminderDaysBefore = 0L,
                status = ContractStatus.ACTIVE.name
            ),
            // Already liquidated fixed-term contract — MUST NOT alert
            ContractRecord(
                id = "c_sales_done",
                contractNo = "HDMB-2025/099",
                title = "HĐ đã thanh lý",
                contractCategory = ContractCategory.SALES_PURCHASE.name,
                salesDirection = SalesContractDirection.PURCHASE.name,
                termType = ContractTermType.FIXED_TERM.name,
                partyName = "NCC Hòa Phát",
                startDate = "2025-01-01",
                endDate = "2026-06-05",
                contractValue = 120_000_000L,
                reminderDaysBefore = 30L,
                status = ContractStatus.LIQUIDATED.name
            ),
            // Far future fixed-term contract (not due within 30 days)
            ContractRecord(
                id = "c_labor_far",
                contractNo = "HDLD-2026-010",
                title = "HĐLĐ 24 tháng",
                contractCategory = ContractCategory.LABOR.name,
                salesDirection = SalesContractDirection.NONE.name,
                termType = ContractTermType.FIXED_TERM.name,
                partyName = "Phạm Văn Tùng",
                startDate = "2026-01-01",
                endDate = "2027-12-31",
                contractValue = 14_000_000L,
                reminderDaysBefore = 30L,
                status = ContractStatus.ACTIVE.name
            )
        )

        val overview = ContractExpiryEngine.computeContractAlertOverview(
            contracts = contracts,
            today = today,
            defaultLeadDaysBefore = 30
        )

        assertEquals(2, overview.totalAlertCount)
        assertEquals(1, overview.expiredCount)
        assertEquals(1, overview.expiringSoonCount)
        assertEquals(1, overview.expiringSalesPurchaseCount)
        assertEquals(1, overview.expiringLaborCount)
        assertTrue(overview.hasAnyExpired)
        // Sorted by urgency: expired first (-5 days), then expiring in 15 days
        assertEquals("HDMB-2026/001", overview.alerts[0].contractNo)
        assertEquals(ContractAlertSeverity.EXPIRED, overview.alerts[0].severity)
        assertEquals(-5, overview.alerts[0].daysRemaining)
        assertEquals("HDLD-2026-001", overview.alerts[1].contractNo)
        assertEquals(ContractAlertSeverity.EXPIRING_SOON, overview.alerts[1].severity)
        assertEquals(15, overview.alerts[1].daysRemaining)
        // Snapshots contain all 3 active FIXED_TERM contracts (including far future), excluding INDEFINITE and LIQUIDATED
        assertEquals(3, overview.activeFixedTermSnapshots.size)
        assertFalse(overview.activeFixedTermSnapshots.any { it.contractId == "c_labor_indef" })
    }

    @Test
    fun `cached contract schedule json round-trips accurately for background WorkManager`() {
        val today = CalendarDate(2026, 11, 20)
        val contract = ContractRecord(
            id = "ctr_99",
            contractNo = "HDLD-2026/099",
            title = "HĐLĐ \"Kỹ thuật viên\" xưởng A",
            contractCategory = ContractCategory.LABOR.name,
            salesDirection = SalesContractDirection.NONE.name,
            termType = ContractTermType.FIXED_TERM.name,
            partyName = "Trần Hoàng Nam",
            partyPhone = "0909888777",
            startDate = "2025-12-01",
            endDate = "2026-12-01",
            contractValue = 15_500_000L,
            reminderDaysBefore = 15L,
            status = ContractStatus.ACTIVE.name
        )

        val overview = ContractExpiryEngine.computeContractAlertOverview(
            contracts = listOf(contract),
            today = today,
            defaultLeadDaysBefore = 30
        )
        val json = ContractExpiryEngine.encodeActiveScheduleJson(overview.activeFixedTermSnapshots)
        val decodedAlerts = ContractExpiryEngine.decodeAndEvaluateCachedAlerts(
            json = json,
            today = today,
            defaultLeadDaysBefore = 30
        )

        assertEquals(1, decodedAlerts.size)
        val alert = decodedAlerts.first()
        assertEquals("ctr_99", alert.contractId)
        assertEquals("HDLD-2026/099", alert.contractNo)
        assertEquals("HĐLĐ \"Kỹ thuật viên\" xưởng A", alert.title)
        assertEquals(ContractCategory.LABOR, alert.category)
        assertEquals(11, alert.daysRemaining)
        assertEquals(ContractAlertSeverity.EXPIRING_SOON, alert.severity)
    }

    @Test
    fun `addMonthsIso clamps end-of-month dates cleanly`() {
        assertEquals("2026-02-28", ContractExpiryEngine.addMonthsIso("2026-01-31", 1))
        assertEquals("2027-01-15", ContractExpiryEngine.addMonthsIso("2026-01-15", 12))
        assertEquals("2028-02-29", ContractExpiryEngine.addMonthsIso("2026-01-31", 25))
    }
}
