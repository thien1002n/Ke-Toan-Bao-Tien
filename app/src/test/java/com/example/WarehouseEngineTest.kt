package com.example

import com.example.data.model.WarehouseIssueLine
import com.example.data.model.WarehouseIssueSlip
import com.example.data.model.WarehouseOrder
import com.example.data.model.WarehouseOrderLine
import com.example.data.model.WarehouseOrderStatus
import com.example.domain.OrderFulfillmentStatus
import com.example.domain.WarehouseEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WarehouseEngineTest {

    @Test
    fun computeBacklogReport_separatesCustomersAndTracksPartialAndFullIssues() {
        val orderA = WarehouseOrder(
            id = "ord_a",
            orderNo = "DH-2026-001",
            customerId = "cust_1",
            customerName = "Công ty TNHH Sao Mai",
            orderDate = "2026-04-01",
            expectedDeliveryDate = "2026-04-10",
            status = WarehouseOrderStatus.OPEN.name,
            lines = listOf(
                WarehouseOrderLine(
                    lineId = "a1",
                    productCode = "SP-01",
                    productName = "Khung thép CNC",
                    unitLabel = "Bộ",
                    orderedQty = 50.0,
                    unitPrice = 2_000_000L
                ),
                WarehouseOrderLine(
                    lineId = "a2",
                    productCode = "SP-02",
                    productName = "Bản mã thép",
                    unitLabel = "Cái",
                    orderedQty = 100.0,
                    unitPrice = 100_000L
                )
            )
        )

        val orderB = WarehouseOrder(
            id = "ord_b",
            orderNo = "DH-2026-002",
            customerId = "cust_2",
            customerName = "Công ty CP Cơ Khí Đại Nam",
            orderDate = "2026-04-02",
            expectedDeliveryDate = "2026-04-25",
            status = WarehouseOrderStatus.OPEN.name,
            lines = listOf(
                WarehouseOrderLine(
                    lineId = "b1",
                    productCode = "SP-03",
                    productName = "Trục inox phi 40",
                    unitLabel = "Cây",
                    orderedQty = 30.0,
                    unitPrice = 500_000L
                )
            )
        )

        val orderCancelled = WarehouseOrder(
            id = "ord_c",
            orderNo = "DH-2026-003",
            customerId = "cust_2",
            customerName = "Công ty CP Cơ Khí Đại Nam",
            orderDate = "2026-04-03",
            status = WarehouseOrderStatus.CANCELLED.name,
            lines = listOf(
                WarehouseOrderLine(
                    lineId = "c1",
                    productCode = "SP-04",
                    productName = "Vỏ tủ điện",
                    unitLabel = "Cái",
                    orderedQty = 10.0,
                    unitPrice = 1_000_000L
                )
            )
        )

        // Two partial issue slips for Order A, one full issue slip for Order B
        val issueA1 = WarehouseIssueSlip(
            id = "pxk_1",
            slipNo = "PXK-2026-001",
            issueDate = "2026-04-04",
            orderId = "ord_a",
            orderNo = "DH-2026-001",
            customerId = "cust_1",
            customerName = "Công ty TNHH Sao Mai",
            totalAmount = 44_000_000L,
            lines = listOf(
                WarehouseIssueLine("a1", "SP-01", "Khung thép CNC", "Bộ", 20.0, 20.0, 2_000_000L, 40_000_000L),
                WarehouseIssueLine("a2", "SP-02", "Bản mã thép", "Cái", 40.0, 40.0, 100_000L, 4_000_000L)
            )
        )
        val issueA2 = WarehouseIssueSlip(
            id = "pxk_2",
            slipNo = "PXK-2026-002",
            issueDate = "2026-04-08",
            orderId = "ord_a",
            orderNo = "DH-2026-001",
            customerId = "cust_1",
            customerName = "Công ty TNHH Sao Mai",
            totalAmount = 20_000_000L,
            lines = listOf(
                WarehouseIssueLine("a1", "SP-01", "Khung thép CNC", "Bộ", 10.0, 10.0, 2_000_000L, 20_000_000L)
            )
        )
        val issueB1 = WarehouseIssueSlip(
            id = "pxk_3",
            slipNo = "PXK-2026-003",
            issueDate = "2026-04-09",
            orderId = "ord_b",
            orderNo = "DH-2026-002",
            customerId = "cust_2",
            customerName = "Công ty CP Cơ Khí Đại Nam",
            totalAmount = 15_000_000L,
            lines = listOf(
                WarehouseIssueLine("b1", "SP-03", "Trục inox phi 40", "Cây", 30.0, 30.0, 500_000L, 15_000_000L)
            )
        )

        val report = WarehouseEngine.computeBacklogReport(
            orders = listOf(orderA, orderB, orderCancelled),
            issues = listOf(issueA1, issueA2, issueB1),
            todayIso = "2026-04-12"
        )

        // 2 separate customers
        assertEquals(2, report.customers.size)
        assertEquals(1, report.openOrderCount)
        assertEquals(1, report.completedOrderCount)
        assertEquals(1, report.cancelledOrderCount)
        assertEquals(3, report.totalIssueSlipCount)

        // Active ordered = (50+100) + 30 = 180 (cancelled 10 excluded)
        assertEquals(180.0, report.totalOrderedQty, 0.0001)
        // Active issued = (20+40+10) + 30 = 100
        assertEquals(100.0, report.totalIssuedQty, 0.0001)
        // Remaining = 80 (20 Khung thép CNC + 60 Bản mã thép)
        assertEquals(80.0, report.totalRemainingQty, 0.0001)
        // Remaining value = 20 * 2,000,000 + 60 * 100,000 = 46,000,000
        assertEquals(46_000_000L, report.totalRemainingValue)

        val cust1Summary = report.customers.first { it.customerId == "cust_1" }
        val ordASummary = cust1Summary.orders.first()
        assertEquals(OrderFulfillmentStatus.PARTIAL, ordASummary.computedStatus)
        assertTrue(ordASummary.isOverdueDelivery)
        assertEquals(20.0, ordASummary.lines.first { it.line.lineId == "a1" }.remainingQty, 0.0001)
        assertEquals(60.0, ordASummary.lines.first { it.line.lineId == "a2" }.remainingQty, 0.0001)

        val cust2Summary = report.customers.first { it.customerId == "cust_2" }
        val ordBSummary = cust2Summary.orders.first { it.order.id == "ord_b" }
        assertEquals(OrderFulfillmentStatus.COMPLETED, ordBSummary.computedStatus)
        assertFalse(ordBSummary.hasRemainingQty)
        assertEquals(0.0, cust2Summary.totalRemainingQty, 0.0001)

        // Excluding issueA2 restores its 10 units to available remaining qty for editing
        val remainingWhileEditingA2 = WarehouseEngine.computeRemainingQtyByLineForOrder(
            order = orderA,
            allIssues = listOf(issueA1, issueA2),
            excludeIssueId = "pxk_2"
        )
        assertEquals(30.0, remainingWhileEditingA2["a1"] ?: 0.0, 0.0001)
        assertEquals(60.0, remainingWhileEditingA2["a2"] ?: 0.0, 0.0001)
    }

    @Test
    fun suggestNextNumbers_andVietnameseAmountInWords() {
        val orders = listOf(
            WarehouseOrder(orderNo = "DH-2026-001"),
            WarehouseOrder(orderNo = "DH-2026-009")
        )
        val issues = listOf(
            WarehouseIssueSlip(slipNo = "PXK-2026-004")
        )
        assertEquals("DH-2026-010", WarehouseEngine.suggestNextOrderNo(orders, 2026L))
        assertEquals("PXK-2026-005", WarehouseEngine.suggestNextIssueSlipNo(issues, 2026L))

        assertEquals("Không đồng.", WarehouseEngine.readVietnameseAmountInWords(0L))
        assertEquals(
            "Bốn mươi chín triệu đồng chẵn.",
            WarehouseEngine.readVietnameseAmountInWords(49_000_000L)
        )
        assertEquals(
            "Một triệu hai trăm linh năm nghìn đồng chẵn.",
            WarehouseEngine.readVietnameseAmountInWords(1_205_000L)
        )
        assertEquals(
            "Một trăm hai mươi mốt nghìn bốn trăm năm mươi đồng chẵn.",
            WarehouseEngine.readVietnameseAmountInWords(121_450L)
        )
    }
}
