package com.example.domain

import com.example.data.model.AccountingVoucher
import com.example.data.model.BusinessPartner
import com.example.data.model.VoucherStatus
import kotlin.math.roundToLong

enum class ForecastScenario(
    val shortLabelVi: String,
    val descriptionVi: String
) {
    CONTRACTED_ONLY(
        shortLabelVi = "Công nợ hiện hữu",
        descriptionVi = "Dự báo 100% theo hạn thanh toán công nợ phải thu (131) và phải trả (331) đang mở."
    ),
    REALISTIC_COLLECTION(
        shortLabelVi = "Thận trọng (Thu 85%)",
        descriptionVi = "Giả định thu đúng hạn 85% (15% chậm sang tháng sau), nợ quá hạn thu 70% tháng đầu; phải trả thanh toán đủ 100% đúng hạn."
    ),
    WITH_RECURRING_RUNRATE(
        shortLabelVi = "Kèm xu hướng định kỳ",
        descriptionVi = "Kết hợp công nợ hiện hữu cùng bình quân phát sinh phải thu/phải trả hàng tháng cho các tháng chưa phát hành hóa đơn."
    )
}

enum class ForecastItemSource(val labelVi: String) {
    SCHEDULED_AR("Phải thu KH đến hạn (131)"),
    OVERDUE_AR_RECOVERY("Thu hồi nợ quá hạn (131)"),
    RECURRING_AR("Dự phóng bán chịu (131)"),
    SCHEDULED_AP("Phải trả NCC đến hạn (331)"),
    OVERDUE_AP_SETTLEMENT("Thanh toán nợ quá hạn (331)"),
    RECURRING_AP("Dự phóng mua chịu (331)"),
    ESTIMATED_PAYROLL("Dự chi lương & BHXH")
}

data class ForecastLineItem(
    val id: String,
    val partnerName: String,
    val partnerCode: String,
    val referenceNo: String,
    val dueDateDisplay: String,
    val isInflow: Boolean,
    val amount: Long,
    val source: ForecastItemSource,
    val isOverdueCarried: Boolean = false
)

data class MonthlyCashFlowPoint(
    val monthIndex: Int,
    val year: Int,
    val month: Int,
    val shortLabel: String,
    val fullLabel: String,
    val scheduledReceivableInflow: Long,
    val overdueReceivableRecovery: Long,
    val projectedRecurringInflow: Long,
    val scheduledPayableOutflow: Long,
    val overduePayableSettlement: Long,
    val projectedRecurringOutflow: Long,
    val estimatedPayrollOutflow: Long,
    val openingCashBalance: Long,
    val closingCashBalance: Long,
    val items: List<ForecastLineItem>
) {
    val totalInflow: Long
        get() = scheduledReceivableInflow + overdueReceivableRecovery + projectedRecurringInflow

    val totalOutflow: Long
        get() = scheduledPayableOutflow + overduePayableSettlement + projectedRecurringOutflow + estimatedPayrollOutflow

    val netCashFlow: Long
        get() = totalInflow - totalOutflow

    val isDeficit: Boolean
        get() = closingCashBalance < 0L
}

data class CashFlowForecastReport(
    val baseDate: CalendarDate = CalendarDate.today(),
    val scenario: ForecastScenario = ForecastScenario.CONTRACTED_ONLY,
    val includePayroll: Boolean = false,
    val openingCashBalance: Long = 0L,
    val months: List<MonthlyCashFlowPoint> = emptyList(),
    val total6MonthInflow: Long = 0L,
    val total6MonthOutflow: Long = 0L,
    val net6MonthCashFlow: Long = 0L,
    val projectedClosingCash: Long = 0L,
    val lowestCashBalance: Long = 0L,
    val lowestCashMonthLabel: String = "",
    val deficitMonthsCount: Int = 0,
    val totalOpenReceivable: Long = 0L,
    val totalOpenPayable: Long = 0L,
    val beyondHorizonReceivable: Long = 0L,
    val beyondHorizonPayable: Long = 0L,
    val avgMonthlyHistoricalAr: Long = 0L,
    val avgMonthlyHistoricalAp: Long = 0L
) {
    val hasCashDeficitRisk: Boolean
        get() = deficitMonthsCount > 0 || lowestCashBalance < 0L

    val hasAnyForecastActivity: Boolean
        get() = total6MonthInflow > 0L || total6MonthOutflow > 0L || openingCashBalance != 0L

    companion object {
        val EMPTY = CashFlowForecastReport()
    }
}

/**
 * Deterministic 6-month Cash Flow Forecasting Engine grounded in real open Accounts Receivable
 * (TK 131), Accounts Payable (TK 331) FIFO maturity schedules, current Cash & Equivalents (Mã 110),
 * and optional historical AR/AP run-rate & monthly payroll obligations.
 */
object CashFlowForecastEngine {

    const val HORIZON_MONTHS = 6

    private class MutableMonthBucket(
        val monthIndex: Int,
        val year: Int,
        val month: Int,
        val shortLabel: String,
        val fullLabel: String
    ) {
        var scheduledAr: Long = 0L
        var overdueAr: Long = 0L
        var recurringAr: Long = 0L
        var scheduledAp: Long = 0L
        var overdueAp: Long = 0L
        var recurringAp: Long = 0L
        var payrollOut: Long = 0L
        val items: MutableList<ForecastLineItem> = mutableListOf()
    }

    fun computeSixMonthForecast(
        partners: List<BusinessPartner>,
        vouchers: List<AccountingVoucher>,
        fiscalYear: Long,
        openingCashBalance: Long,
        baseDate: CalendarDate = CalendarDate.today(),
        scenario: ForecastScenario = ForecastScenario.CONTRACTED_ONLY,
        includePayroll: Boolean = false,
        estimatedMonthlyPayrollOutflow: Long = 0L
    ): CashFlowForecastReport {
        val debtOverview = DebtOverdueEngine.computeDebtAlertOverview(
            partners = partners,
            vouchers = vouchers,
            fiscalYear = fiscalYear,
            today = baseDate,
            leadDaysBefore = 7,
            includeReceivable = true,
            includePayable = true
        )

        // Build 6 consecutive calendar month buckets starting from baseDate's month
        val buckets = (0 until HORIZON_MONTHS).map { offset ->
            val (y, m) = addMonths(baseDate.year, baseDate.month, offset)
            val shortLabel = if (offset == 0 || m == 1) {
                "T$m/${y % 100}"
            } else {
                "T$m"
            }
            MutableMonthBucket(
                monthIndex = offset,
                year = y,
                month = m,
                shortLabel = shortLabel,
                fullLabel = "Tháng %02d/%04d".format(m, y)
            )
        }

        val startYearMonth = baseDate.year * 12 + (baseDate.month - 1)
        var totalOpenAr = 0L
        var totalOpenAp = 0L
        var beyondAr = 0L
        var beyondAp = 0L

        debtOverview.agingByPartnerKey.values.forEach { summary ->
            summary.receivableAlert?.let { alert ->
                alert.openItems.forEach { item ->
                    if (item.remainingAmount <= 0L) return@forEach
                    totalOpenAr += item.remainingAmount
                    val itemYm = item.dueDate.year * 12 + (item.dueDate.month - 1)
                    val offset = itemYm - startYearMonth
                    val isOverdue = item.dueDate < baseDate

                    if (offset >= HORIZON_MONTHS) {
                        beyondAr += item.remainingAmount
                    } else {
                        val targetIdx = offset.coerceIn(0, HORIZON_MONTHS - 1)
                        when (scenario) {
                            ForecastScenario.REALISTIC_COLLECTION -> {
                                if (isOverdue) {
                                    val m0Part = (item.remainingAmount * 0.70).roundToLong()
                                    val m1Part = item.remainingAmount - m0Part
                                    if (m0Part > 0L) {
                                        buckets[0].overdueAr += m0Part
                                        buckets[0].items += ForecastLineItem(
                                            id = "ar_od0_${alert.partnerCode}_${item.voucherNo}",
                                            partnerName = alert.partnerName,
                                            partnerCode = alert.partnerCode,
                                            referenceNo = "${item.voucherNo} (70%)",
                                            dueDateDisplay = item.dueDate.toDisplayVi(),
                                            isInflow = true,
                                            amount = m0Part,
                                            source = ForecastItemSource.OVERDUE_AR_RECOVERY,
                                            isOverdueCarried = true
                                        )
                                    }
                                    if (m1Part > 0L && HORIZON_MONTHS > 1) {
                                        buckets[1].overdueAr += m1Part
                                        buckets[1].items += ForecastLineItem(
                                            id = "ar_od1_${alert.partnerCode}_${item.voucherNo}",
                                            partnerName = alert.partnerName,
                                            partnerCode = alert.partnerCode,
                                            referenceNo = "${item.voucherNo} (30% trễ)",
                                            dueDateDisplay = item.dueDate.toDisplayVi(),
                                            isInflow = true,
                                            amount = m1Part,
                                            source = ForecastItemSource.OVERDUE_AR_RECOVERY,
                                            isOverdueCarried = true
                                        )
                                    }
                                } else {
                                    val onTimePart = (item.remainingAmount * 0.85).roundToLong()
                                    val delayedPart = item.remainingAmount - onTimePart
                                    if (onTimePart > 0L) {
                                        buckets[targetIdx].scheduledAr += onTimePart
                                        buckets[targetIdx].items += ForecastLineItem(
                                            id = "ar_on_${alert.partnerCode}_${item.voucherNo}",
                                            partnerName = alert.partnerName,
                                            partnerCode = alert.partnerCode,
                                            referenceNo = "${item.voucherNo} (85%)",
                                            dueDateDisplay = item.dueDate.toDisplayVi(),
                                            isInflow = true,
                                            amount = onTimePart,
                                            source = ForecastItemSource.SCHEDULED_AR
                                        )
                                    }
                                    if (delayedPart > 0L) {
                                        val nextIdx = targetIdx + 1
                                        if (nextIdx < HORIZON_MONTHS) {
                                            buckets[nextIdx].scheduledAr += delayedPart
                                            buckets[nextIdx].items += ForecastLineItem(
                                                id = "ar_dl_${alert.partnerCode}_${item.voucherNo}",
                                                partnerName = alert.partnerName,
                                                partnerCode = alert.partnerCode,
                                                referenceNo = "${item.voucherNo} (15% trễ)",
                                                dueDateDisplay = item.dueDate.toDisplayVi(),
                                                isInflow = true,
                                                amount = delayedPart,
                                                source = ForecastItemSource.SCHEDULED_AR
                                            )
                                        } else {
                                            beyondAr += delayedPart
                                        }
                                    }
                                }
                            }

                            ForecastScenario.CONTRACTED_ONLY,
                            ForecastScenario.WITH_RECURRING_RUNRATE -> {
                                if (isOverdue) {
                                    buckets[0].overdueAr += item.remainingAmount
                                    buckets[0].items += ForecastLineItem(
                                        id = "ar_od_${alert.partnerCode}_${item.voucherNo}",
                                        partnerName = alert.partnerName,
                                        partnerCode = alert.partnerCode,
                                        referenceNo = item.voucherNo,
                                        dueDateDisplay = item.dueDate.toDisplayVi(),
                                        isInflow = true,
                                        amount = item.remainingAmount,
                                        source = ForecastItemSource.OVERDUE_AR_RECOVERY,
                                        isOverdueCarried = true
                                    )
                                } else {
                                    buckets[targetIdx].scheduledAr += item.remainingAmount
                                    buckets[targetIdx].items += ForecastLineItem(
                                        id = "ar_sc_${alert.partnerCode}_${item.voucherNo}",
                                        partnerName = alert.partnerName,
                                        partnerCode = alert.partnerCode,
                                        referenceNo = item.voucherNo,
                                        dueDateDisplay = item.dueDate.toDisplayVi(),
                                        isInflow = true,
                                        amount = item.remainingAmount,
                                        source = ForecastItemSource.SCHEDULED_AR
                                    )
                                }
                            }
                        }
                    }
                }
            }

            summary.payableAlert?.let { alert ->
                alert.openItems.forEach { item ->
                    if (item.remainingAmount <= 0L) return@forEach
                    totalOpenAp += item.remainingAmount
                    val itemYm = item.dueDate.year * 12 + (item.dueDate.month - 1)
                    val offset = itemYm - startYearMonth
                    val isOverdue = item.dueDate < baseDate

                    if (offset >= HORIZON_MONTHS) {
                        beyondAp += item.remainingAmount
                    } else {
                        val targetIdx = offset.coerceIn(0, HORIZON_MONTHS - 1)
                        if (isOverdue) {
                            buckets[0].overdueAp += item.remainingAmount
                            buckets[0].items += ForecastLineItem(
                                id = "ap_od_${alert.partnerCode}_${item.voucherNo}",
                                partnerName = alert.partnerName,
                                partnerCode = alert.partnerCode,
                                referenceNo = item.voucherNo,
                                dueDateDisplay = item.dueDate.toDisplayVi(),
                                isInflow = false,
                                amount = item.remainingAmount,
                                source = ForecastItemSource.OVERDUE_AP_SETTLEMENT,
                                isOverdueCarried = true
                            )
                        } else {
                            buckets[targetIdx].scheduledAp += item.remainingAmount
                            buckets[targetIdx].items += ForecastLineItem(
                                id = "ap_sc_${alert.partnerCode}_${item.voucherNo}",
                                partnerName = alert.partnerName,
                                partnerCode = alert.partnerCode,
                                referenceNo = item.voucherNo,
                                dueDateDisplay = item.dueDate.toDisplayVi(),
                                isInflow = false,
                                amount = item.remainingAmount,
                                source = ForecastItemSource.SCHEDULED_AP
                            )
                        }
                    }
                }
            }
        }

        // Historical monthly AR/AP credit turnover averages from posted vouchers
        val (avgAr, avgAp) = computeHistoricalMonthlyDebtRunRate(vouchers)

        if (scenario == ForecastScenario.WITH_RECURRING_RUNRATE) {
            // For months 1..5 (next 5 months), top up to historical monthly run-rate where contracted invoices are lighter
            for (idx in 1 until HORIZON_MONTHS) {
                val b = buckets[idx]
                val extraAr = (avgAr - b.scheduledAr).coerceAtLeast(0L)
                if (extraAr > 0L) {
                    b.recurringAr = extraAr
                    b.items += ForecastLineItem(
                        id = "rec_ar_${b.year}_${b.month}",
                        partnerName = "Doanh thu bán chịu dự phóng",
                        partnerCode = "TK 131",
                        referenceNo = "Bình quân lịch sử",
                        dueDateDisplay = b.fullLabel,
                        isInflow = true,
                        amount = extraAr,
                        source = ForecastItemSource.RECURRING_AR
                    )
                }
                val extraAp = (avgAp - b.scheduledAp).coerceAtLeast(0L)
                if (extraAp > 0L) {
                    b.recurringAp = extraAp
                    b.items += ForecastLineItem(
                        id = "rec_ap_${b.year}_${b.month}",
                        partnerName = "Mua hàng công nợ dự phóng",
                        partnerCode = "TK 331",
                        referenceNo = "Bình quân lịch sử",
                        dueDateDisplay = b.fullLabel,
                        isInflow = false,
                        amount = extraAp,
                        source = ForecastItemSource.RECURRING_AP
                    )
                }
            }
        }

        if (includePayroll && estimatedMonthlyPayrollOutflow > 0L) {
            buckets.forEach { b ->
                b.payrollOut = estimatedMonthlyPayrollOutflow
                b.items += ForecastLineItem(
                    id = "payroll_${b.year}_${b.month}",
                    partnerName = "Chi lương thực lĩnh & trích nộp BHXH",
                    partnerCode = "TK 334/338",
                    referenceNo = "Bảng lương tháng",
                    dueDateDisplay = b.fullLabel,
                    isInflow = false,
                    amount = estimatedMonthlyPayrollOutflow,
                    source = ForecastItemSource.ESTIMATED_PAYROLL
                )
            }
        }

        // Roll forward cumulative cash position month by month
        var runningCash = openingCashBalance
        val monthPoints = buckets.map { b ->
            val monthOpen = runningCash
            val inflow = b.scheduledAr + b.overdueAr + b.recurringAr
            val outflow = b.scheduledAp + b.overdueAp + b.recurringAp + b.payrollOut
            val monthClose = monthOpen + inflow - outflow
            runningCash = monthClose

            MonthlyCashFlowPoint(
                monthIndex = b.monthIndex,
                year = b.year,
                month = b.month,
                shortLabel = b.shortLabel,
                fullLabel = b.fullLabel,
                scheduledReceivableInflow = b.scheduledAr,
                overdueReceivableRecovery = b.overdueAr,
                projectedRecurringInflow = b.recurringAr,
                scheduledPayableOutflow = b.scheduledAp,
                overduePayableSettlement = b.overdueAp,
                projectedRecurringOutflow = b.recurringAp,
                estimatedPayrollOutflow = b.payrollOut,
                openingCashBalance = monthOpen,
                closingCashBalance = monthClose,
                items = b.items.sortedWith(
                    compareByDescending<ForecastLineItem> { it.isOverdueCarried }
                        .thenByDescending { it.amount }
                )
            )
        }

        val totalIn = monthPoints.sumOf { it.totalInflow }
        val totalOut = monthPoints.sumOf { it.totalOutflow }
        val lowestPoint = monthPoints.minByOrNull { it.closingCashBalance }

        return CashFlowForecastReport(
            baseDate = baseDate,
            scenario = scenario,
            includePayroll = includePayroll,
            openingCashBalance = openingCashBalance,
            months = monthPoints,
            total6MonthInflow = totalIn,
            total6MonthOutflow = totalOut,
            net6MonthCashFlow = totalIn - totalOut,
            projectedClosingCash = runningCash,
            lowestCashBalance = lowestPoint?.closingCashBalance ?: openingCashBalance,
            lowestCashMonthLabel = lowestPoint?.fullLabel.orEmpty(),
            deficitMonthsCount = monthPoints.count { it.isDeficit },
            totalOpenReceivable = totalOpenAr,
            totalOpenPayable = totalOpenAp,
            beyondHorizonReceivable = beyondAr,
            beyondHorizonPayable = beyondAp,
            avgMonthlyHistoricalAr = avgAr,
            avgMonthlyHistoricalAp = avgAp
        )
    }

    private fun computeHistoricalMonthlyDebtRunRate(vouchers: List<AccountingVoucher>): Pair<Long, Long> {
        val posted = vouchers.filter { it.resolvedStatus() == VoucherStatus.POSTED }
        if (posted.isEmpty()) return 0L to 0L

        val arByMonth = mutableMapOf<String, Long>()
        val apByMonth = mutableMapOf<String, Long>()

        posted.forEach { v ->
            val ym = if (v.voucherDate.length >= 7) v.voucherDate.substring(0, 7) else return@forEach
            v.lines.forEach { line ->
                if (line.debitAccount.startsWith("131") && line.amount > 0L) {
                    arByMonth[ym] = (arByMonth[ym] ?: 0L) + line.amount
                }
                if (line.creditAccount.startsWith("331") && line.amount > 0L) {
                    apByMonth[ym] = (apByMonth[ym] ?: 0L) + line.amount
                }
            }
        }

        val avgAr = if (arByMonth.isEmpty()) 0L else arByMonth.values.sum() / arByMonth.size
        val avgAp = if (apByMonth.isEmpty()) 0L else apByMonth.values.sum() / apByMonth.size
        return avgAr to avgAp
    }

    private fun addMonths(year: Int, month: Int, deltaMonths: Int): Pair<Int, Int> {
        val total = year * 12 + (month - 1) + deltaMonths
        val newYear = Math.floorDiv(total, 12)
        val newMonth = Math.floorMod(total, 12) + 1
        return newYear to newMonth
    }
}
