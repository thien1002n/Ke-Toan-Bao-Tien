package com.example.domain

import com.example.data.model.WarehouseIssueSlip
import com.example.data.model.WarehouseOrder
import com.example.data.model.WarehouseOrderLine
import com.example.data.model.WarehouseOrderStatus
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

enum class OrderFulfillmentStatus(val labelVi: String) {
    NOT_ISSUED("Chưa xuất kho"),
    PARTIAL("Đang xuất dở"),
    COMPLETED("Đã xuất đủ"),
    CANCELLED("Đã hủy")
}

data class OrderLineFulfillment(
    val line: WarehouseOrderLine,
    val orderedQty: Double,
    val issuedQty: Double,
    val remainingQty: Double,
    val orderedValue: Long,
    val issuedValue: Long,
    val remainingValue: Long
) {
    val fulfillmentRatio: Float
        get() = if (orderedQty <= 0.0) 1f else (issuedQty / orderedQty).toFloat().coerceIn(0f, 1f)
}

data class OrderFulfillmentSummary(
    val order: WarehouseOrder,
    val lines: List<OrderLineFulfillment>,
    val issueSlips: List<WarehouseIssueSlip>,
    val totalOrderedQty: Double,
    val totalIssuedQty: Double,
    val totalRemainingQty: Double,
    val totalOrderedValue: Long,
    val totalIssuedValue: Long,
    val totalRemainingValue: Long,
    val computedStatus: OrderFulfillmentStatus,
    val isOverdueDelivery: Boolean
) {
    val fulfillmentPercent: Int
        get() = if (totalOrderedQty <= 0.0) {
            0
        } else {
            ((totalIssuedQty / totalOrderedQty) * 100.0).roundToLong().toInt().coerceIn(0, 100)
        }

    val hasRemainingQty: Boolean
        get() = computedStatus != OrderFulfillmentStatus.CANCELLED && totalRemainingQty > 0.0001
}

data class CustomerBacklogSummary(
    val customerKey: String,
    val customerId: String,
    val customerName: String,
    val customerAddress: String,
    val customerTaxCode: String,
    val orders: List<OrderFulfillmentSummary>,
    val openOrderCount: Int,
    val totalOrderCount: Int,
    val totalOrderedQty: Double,
    val totalIssuedQty: Double,
    val totalRemainingQty: Double,
    val totalRemainingValue: Long
)

data class WarehouseBacklogReport(
    val customers: List<CustomerBacklogSummary>,
    val allOrderSummaries: List<OrderFulfillmentSummary>,
    val openOrderCount: Int,
    val completedOrderCount: Int,
    val cancelledOrderCount: Int,
    val totalIssueSlipCount: Int,
    val totalOrderedQty: Double,
    val totalIssuedQty: Double,
    val totalRemainingQty: Double,
    val totalIssuedValue: Long,
    val totalRemainingValue: Long
) {
    companion object {
        val EMPTY = WarehouseBacklogReport(
            customers = emptyList(),
            allOrderSummaries = emptyList(),
            openOrderCount = 0,
            completedOrderCount = 0,
            cancelledOrderCount = 0,
            totalIssueSlipCount = 0,
            totalOrderedQty = 0.0,
            totalIssuedQty = 0.0,
            totalRemainingQty = 0.0,
            totalIssuedValue = 0L,
            totalRemainingValue = 0L
        )
    }
}

object WarehouseEngine {
    private const val EPS = 0.0001

    fun todayIso(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun computeBacklogReport(
        orders: List<WarehouseOrder>,
        issues: List<WarehouseIssueSlip>,
        todayIso: String = todayIso()
    ): WarehouseBacklogReport {
        val issuesByOrderId = issues.groupBy { it.orderId }
        val orderSummaries = orders.map { order ->
            val orderIssues = issuesByOrderId[order.id].orEmpty()
                .sortedWith(compareByDescending<WarehouseIssueSlip> { it.issueDate }.thenByDescending { it.slipNo })
            computeOrderFulfillment(order, orderIssues, todayIso)
        }.sortedWith(
            compareBy<OrderFulfillmentSummary> {
                when (it.computedStatus) {
                    OrderFulfillmentStatus.PARTIAL -> 0
                    OrderFulfillmentStatus.NOT_ISSUED -> 1
                    OrderFulfillmentStatus.COMPLETED -> 2
                    OrderFulfillmentStatus.CANCELLED -> 3
                }
            }.thenByDescending { it.order.orderDate }
                .thenByDescending { it.order.orderNo }
        )

        val customers = orderSummaries
            .groupBy { it.order.customerGroupKey() }
            .map { (key, custOrders) ->
                val latest = custOrders.first().order
                val activeOrders = custOrders.filter { it.computedStatus != OrderFulfillmentStatus.CANCELLED }
                CustomerBacklogSummary(
                    customerKey = key,
                    customerId = latest.customerId,
                    customerName = latest.customerName.ifBlank { "Khách hàng lẻ" },
                    customerAddress = custOrders.firstNotNullOfOrNull { it.order.customerAddress.takeIf(String::isNotBlank) }.orEmpty(),
                    customerTaxCode = custOrders.firstNotNullOfOrNull { it.order.customerTaxCode.takeIf(String::isNotBlank) }.orEmpty(),
                    orders = custOrders,
                    openOrderCount = activeOrders.count { it.hasRemainingQty },
                    totalOrderCount = custOrders.size,
                    totalOrderedQty = activeOrders.sumOf { it.totalOrderedQty },
                    totalIssuedQty = activeOrders.sumOf { it.totalIssuedQty },
                    totalRemainingQty = activeOrders.sumOf { it.totalRemainingQty },
                    totalRemainingValue = activeOrders.sumOf { it.totalRemainingValue }
                )
            }
            .sortedWith(
                compareByDescending<CustomerBacklogSummary> { it.totalRemainingQty > EPS }
                    .thenByDescending { it.totalRemainingValue }
                    .thenBy { it.customerName.lowercase(Locale.forLanguageTag("vi-VN")) }
            )

        val activeSummaries = orderSummaries.filter { it.computedStatus != OrderFulfillmentStatus.CANCELLED }
        return WarehouseBacklogReport(
            customers = customers,
            allOrderSummaries = orderSummaries,
            openOrderCount = activeSummaries.count { it.hasRemainingQty },
            completedOrderCount = orderSummaries.count { it.computedStatus == OrderFulfillmentStatus.COMPLETED },
            cancelledOrderCount = orderSummaries.count { it.computedStatus == OrderFulfillmentStatus.CANCELLED },
            totalIssueSlipCount = issues.size,
            totalOrderedQty = activeSummaries.sumOf { it.totalOrderedQty },
            totalIssuedQty = activeSummaries.sumOf { it.totalIssuedQty },
            totalRemainingQty = activeSummaries.sumOf { it.totalRemainingQty },
            totalIssuedValue = activeSummaries.sumOf { it.totalIssuedValue },
            totalRemainingValue = activeSummaries.sumOf { it.totalRemainingValue }
        )
    }

    fun computeOrderFulfillment(
        order: WarehouseOrder,
        orderIssues: List<WarehouseIssueSlip>,
        todayIso: String = todayIso()
    ): OrderFulfillmentSummary {
        val issuedQtyByLineId = computeIssuedQtyByOrderLine(order, orderIssues)
        val lineFulfillments = order.lines.map { line ->
            val ordered = line.orderedQty.coerceAtLeast(0.0)
            val issued = (issuedQtyByLineId[line.lineId] ?: 0.0).coerceAtLeast(0.0)
            val remaining = max(0.0, ordered - issued)
            val orderedVal = (ordered * line.unitPrice.toDouble()).roundToLong().coerceAtLeast(0L)
            val issuedVal = (minOf(ordered, issued) * line.unitPrice.toDouble()).roundToLong().coerceAtLeast(0L)
            val remainingVal = (remaining * line.unitPrice.toDouble()).roundToLong().coerceAtLeast(0L)
            OrderLineFulfillment(
                line = line,
                orderedQty = ordered,
                issuedQty = issued,
                remainingQty = remaining,
                orderedValue = orderedVal,
                issuedValue = issuedVal,
                remainingValue = remainingVal
            )
        }

        val totalOrdered = lineFulfillments.sumOf { it.orderedQty }
        val totalIssued = lineFulfillments.sumOf { it.issuedQty }
        val totalRemaining = lineFulfillments.sumOf { it.remainingQty }
        val totalOrderedVal = lineFulfillments.sumOf { it.orderedValue }
        val totalIssuedVal = orderIssues.sumOf { it.computedTotalAmount() }
        val totalRemainingVal = lineFulfillments.sumOf { it.remainingValue }

        val computedStatus = when {
            order.resolvedStatus() == WarehouseOrderStatus.CANCELLED -> OrderFulfillmentStatus.CANCELLED
            totalRemaining <= EPS && totalOrdered > EPS -> OrderFulfillmentStatus.COMPLETED
            order.resolvedStatus() == WarehouseOrderStatus.COMPLETED && totalRemaining <= EPS -> OrderFulfillmentStatus.COMPLETED
            totalIssued > EPS -> OrderFulfillmentStatus.PARTIAL
            else -> OrderFulfillmentStatus.NOT_ISSUED
        }

        val isOverdue = computedStatus != OrderFulfillmentStatus.CANCELLED &&
            computedStatus != OrderFulfillmentStatus.COMPLETED &&
            order.expectedDeliveryDate.isNotBlank() &&
            order.expectedDeliveryDate < todayIso

        return OrderFulfillmentSummary(
            order = order,
            lines = lineFulfillments,
            issueSlips = orderIssues,
            totalOrderedQty = totalOrdered,
            totalIssuedQty = totalIssued,
            totalRemainingQty = totalRemaining,
            totalOrderedValue = totalOrderedVal,
            totalIssuedValue = totalIssuedVal,
            totalRemainingValue = totalRemainingVal,
            computedStatus = computedStatus,
            isOverdueDelivery = isOverdue
        )
    }

    /**
     * Computes remaining quantity available to issue per [WarehouseOrderLine.lineId],
     * optionally excluding an issue slip currently being edited so its quantities can be adjusted cleanly.
     */
    fun computeRemainingQtyByLineForOrder(
        order: WarehouseOrder,
        allIssues: List<WarehouseIssueSlip>,
        excludeIssueId: String = ""
    ): Map<String, Double> {
        val relevantIssues = allIssues.filter {
            it.orderId == order.id && (excludeIssueId.isBlank() || it.id != excludeIssueId)
        }
        val issuedByLine = computeIssuedQtyByOrderLine(order, relevantIssues)
        return order.lines.associate { line ->
            val issued = issuedByLine[line.lineId] ?: 0.0
            line.lineId to max(0.0, line.orderedQty - issued)
        }
    }

    private fun computeIssuedQtyByOrderLine(
        order: WarehouseOrder,
        orderIssues: List<WarehouseIssueSlip>
    ): Map<String, Double> {
        val issuedMap = mutableMapOf<String, Double>()
        val validLineIds = order.lines.map { it.lineId }.toSet()
        for (slip in orderIssues) {
            for (issueLine in slip.lines) {
                val qty = issueLine.actualQty.coerceAtLeast(0.0)
                if (qty <= 0.0) continue
                val matchedId = when {
                    issueLine.orderLineId in validLineIds -> issueLine.orderLineId
                    else -> order.lines.firstOrNull {
                        it.productCode.isNotBlank() && it.productCode.equals(issueLine.productCode, ignoreCase = true)
                    }?.lineId ?: order.lines.firstOrNull {
                        it.productName.equals(issueLine.productName, ignoreCase = true)
                    }?.lineId
                }
                if (matchedId != null) {
                    issuedMap[matchedId] = (issuedMap[matchedId] ?: 0.0) + qty
                }
            }
        }
        return issuedMap
    }

    fun suggestNextOrderNo(orders: List<WarehouseOrder>, fiscalYear: Long): String {
        val prefix = "DH-$fiscalYear-"
        val maxSeq = orders.mapNotNull { order ->
            if (order.orderNo.startsWith(prefix, ignoreCase = true)) {
                order.orderNo.substringAfter(prefix).toIntOrNull()
            } else {
                null
            }
        }.maxOrNull() ?: 0
        return "$prefix${String.format(Locale.US, "%03d", maxSeq + 1)}"
    }

    fun suggestNextIssueSlipNo(issues: List<WarehouseIssueSlip>, fiscalYear: Long): String {
        val prefix = "PXK-$fiscalYear-"
        val maxSeq = issues.mapNotNull { slip ->
            if (slip.slipNo.startsWith(prefix, ignoreCase = true)) {
                slip.slipNo.substringAfter(prefix).toIntOrNull()
            } else {
                null
            }
        }.maxOrNull() ?: 0
        return "$prefix${String.format(Locale.US, "%03d", maxSeq + 1)}"
    }

    fun formatQty(qty: Double): String {
        val clean = if (abs(qty) < EPS) 0.0 else qty
        val symbols = DecimalFormatSymbols(Locale.forLanguageTag("vi-VN")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
        return if (abs(clean - clean.roundToLong().toDouble()) < EPS) {
            DecimalFormat("#,##0", symbols).format(clean.roundToLong())
        } else {
            DecimalFormat("#,##0.##", symbols).format(clean)
        }
    }

    /**
     * Converts a VND integer amount into official Vietnamese accounting text for Circular 99/2025/TT-BTC slips.
     * Example: 49_000_000 -> "Bốn mươi chín triệu đồng chẵn."
     */
    fun readVietnameseAmountInWords(amount: Long): String {
        if (amount == 0L) return "Không đồng."
        val isNegative = amount < 0L
        var value = abs(amount)
        val unitScales = arrayOf("", "nghìn", "triệu", "tỷ", "nghìn tỷ", "triệu tỷ")
        val groups = mutableListOf<Int>()
        while (value > 0L) {
            groups.add((value % 1000L).toInt())
            value /= 1000L
        }

        val parts = mutableListOf<String>()
        for (i in groups.lastIndex downTo 0) {
            val g = groups[i]
            if (g == 0) continue
            val isHighestGroup = (i == groups.lastIndex)
            val groupText = readThreeDigits(g, showZeroHundred = !isHighestGroup)
            val scale = unitScales.getOrElse(i) { "" }
            if (scale.isNotEmpty()) {
                parts.add("$groupText $scale")
            } else {
                parts.add(groupText)
            }
        }
        val raw = parts.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        val prefixed = if (isNegative) "Âm $raw" else raw
        val capitalized = prefixed.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.forLanguageTag("vi-VN")) else ch.toString()
        }
        return "$capitalized đồng chẵn."
    }

    private fun readThreeDigits(number: Int, showZeroHundred: Boolean): String {
        val digits = arrayOf("không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín")
        val hundreds = number / 100
        val tens = (number % 100) / 10
        val ones = number % 10
        val sb = StringBuilder()

        if (hundreds > 0 || showZeroHundred) {
            sb.append(digits[hundreds]).append(" trăm")
        }

        when {
            tens > 1 -> {
                if (sb.isNotEmpty()) sb.append(" ")
                sb.append(digits[tens]).append(" mươi")
                when (ones) {
                    1 -> sb.append(" mốt")
                    4 -> sb.append(" tư")
                    5 -> sb.append(" lăm")
                    in 2..9 -> sb.append(" ").append(digits[ones])
                }
            }
            tens == 1 -> {
                if (sb.isNotEmpty()) sb.append(" ")
                sb.append("mười")
                when (ones) {
                    5 -> sb.append(" lăm")
                    in 1..9 -> sb.append(" ").append(digits[ones])
                }
            }
            else -> {
                if (ones > 0) {
                    if (sb.isNotEmpty()) {
                        sb.append(" linh ")
                    }
                    sb.append(digits[ones])
                }
            }
        }
        return sb.toString().trim()
    }
}
