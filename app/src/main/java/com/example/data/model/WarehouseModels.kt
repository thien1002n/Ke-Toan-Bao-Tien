package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WarehouseOrderStatus(val code: String, val labelVi: String) {
    OPEN("OPEN", "Đang theo dõi xuất"),
    COMPLETED("COMPLETED", "Đã hoàn thành"),
    CANCELLED("CANCELLED", "Đã hủy")
}

@Keep
@IgnoreExtraProperties
data class WarehouseOrderLine(
    val lineId: String = "",
    val productId: String = "",
    val productCode: String = "",
    val productName: String = "",
    val unitLabel: String = "Cái",
    val orderedQty: Double = 0.0,
    val unitPrice: Long = 0L,
    val lineNote: String = ""
) {
    fun lineTotalValue(): Long = kotlin.math.round(orderedQty * unitPrice.toDouble()).toLong().coerceAtLeast(0L)

    fun toMap(): Map<String, Any> = mapOf(
        "lineId" to lineId.trim().take(64),
        "productId" to productId.trim().take(128),
        "productCode" to productCode.trim().take(32),
        "productName" to productName.trim().take(160),
        "unitLabel" to unitLabel.trim().ifBlank { "Cái" }.take(30),
        "orderedQty" to orderedQty.coerceIn(0.0, 100_000_000.0),
        "unitPrice" to unitPrice.coerceIn(0L, 1_000_000_000_000L),
        "lineNote" to lineNote.trim().take(200)
    )
}

@Keep
@IgnoreExtraProperties
data class WarehouseOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderNo: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerAddress: String = "",
    val customerTaxCode: String = "",
    val orderDate: String = "",
    val expectedDeliveryDate: String = "",
    val status: String = WarehouseOrderStatus.OPEN.name,
    val notes: String = "",
    val lines: List<WarehouseOrderLine> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): WarehouseOrderStatus =
        WarehouseOrderStatus.entries.firstOrNull { it.name == status }
            ?: WarehouseOrderStatus.OPEN

    fun customerGroupKey(): String =
        customerId.trim().ifBlank { customerName.trim().lowercase() }
}

@Keep
@IgnoreExtraProperties
data class WarehouseIssueLine(
    val orderLineId: String = "",
    val productCode: String = "",
    val productName: String = "",
    val unitLabel: String = "Cái",
    val requestedQty: Double = 0.0,
    val actualQty: Double = 0.0,
    val unitPrice: Long = 0L,
    val amount: Long = 0L
) {
    fun computedAmount(): Long =
        if (amount > 0L) amount else kotlin.math.round(actualQty * unitPrice.toDouble()).toLong().coerceAtLeast(0L)

    fun toMap(): Map<String, Any> {
        val safeRequested = requestedQty.coerceIn(0.0, 100_000_000.0)
        val safeActual = actualQty.coerceIn(0.0, 100_000_000.0)
        val safePrice = unitPrice.coerceIn(0L, 1_000_000_000_000L)
        val safeAmount = kotlin.math.round(safeActual * safePrice.toDouble()).toLong().coerceAtLeast(0L)
        return mapOf(
            "orderLineId" to orderLineId.trim().take(64),
            "productCode" to productCode.trim().take(32),
            "productName" to productName.trim().take(160),
            "unitLabel" to unitLabel.trim().ifBlank { "Cái" }.take(30),
            "requestedQty" to safeRequested,
            "actualQty" to safeActual,
            "unitPrice" to safePrice,
            "amount" to safeAmount
        )
    }
}

@Keep
@IgnoreExtraProperties
data class WarehouseIssueSlip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val slipNo: String = "",
    val issueDate: String = "",
    val orderId: String = "",
    val orderNo: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerAddress: String = "",
    val receiverName: String = "",
    val reason: String = "",
    val warehouseName: String = "Kho thành phẩm",
    val warehouseAddress: String = "",
    val debitAccount: String = "632",
    val creditAccount: String = "155",
    val attachedDocs: String = "",
    val totalAmount: Long = 0L,
    val lines: List<WarehouseIssueLine> = emptyList(),
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun totalRequestedQty(): Double = lines.sumOf { it.requestedQty }

    fun totalActualQty(): Double = lines.sumOf { it.actualQty }

    fun computedTotalAmount(): Long =
        lines.sumOf { it.computedAmount() }.takeIf { it > 0L } ?: totalAmount.coerceAtLeast(0L)
}
