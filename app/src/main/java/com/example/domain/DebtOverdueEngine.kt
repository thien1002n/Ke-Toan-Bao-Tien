package com.example.domain

import com.example.data.model.AccountingVoucher
import com.example.data.model.BusinessPartner
import com.example.data.model.PartnerType
import com.example.data.model.VoucherStatus

enum class DebtDirection(
    val accountCode: String,
    val labelVi: String,
    val shortLabelVi: String,
    val actionLabelVi: String
) {
    RECEIVABLE_131(
        accountCode = "131",
        labelVi = "Phải thu khách hàng (TK 131)",
        shortLabelVi = "Phải thu KH",
        actionLabelVi = "Thu nợ"
    ),
    PAYABLE_331(
        accountCode = "331",
        labelVi = "Phải trả nhà cung cấp (TK 331)",
        shortLabelVi = "Phải trả NCC",
        actionLabelVi = "Trả nợ"
    )
}

enum class DebtAlertSeverity(val priority: Int, val labelVi: String) {
    OVERDUE(0, "Quá hạn thanh toán"),
    DUE_TODAY(1, "Đến hạn hôm nay"),
    DUE_SOON(2, "Sắp đến hạn"),
    ON_TRACK(3, "Trong hạn thanh toán")
}

data class OpenDebtInvoiceItem(
    val voucherId: String,
    val voucherNo: String,
    val voucherDate: String,
    val dueDate: CalendarDate,
    val description: String,
    val originalAmount: Long,
    val remainingAmount: Long,
    val daysUntilDue: Int,
    val severity: DebtAlertSeverity
)

data class DebtOverdueAlert(
    val id: String,
    val partnerKey: String,
    val partnerId: String,
    val partnerCode: String,
    val partnerName: String,
    val partnerPhone: String,
    val direction: DebtDirection,
    val totalOpenBalance: Long,
    val overdueAmount: Long,
    val dueTodayAmount: Long,
    val dueSoonAmount: Long,
    val earliestDueDate: CalendarDate,
    val maxOverdueDays: Int,
    val daysUntilNextDue: Int,
    val overdueInvoiceCount: Int,
    val openItems: List<OpenDebtInvoiceItem>,
    val severity: DebtAlertSeverity,
    val paymentTermDays: Int
) {
    val requiresAttention: Boolean
        get() = severity == DebtAlertSeverity.OVERDUE ||
            severity == DebtAlertSeverity.DUE_TODAY ||
            severity == DebtAlertSeverity.DUE_SOON

    val urgentAmount: Long
        get() = when (severity) {
            DebtAlertSeverity.OVERDUE -> overdueAmount
            DebtAlertSeverity.DUE_TODAY -> dueTodayAmount
            DebtAlertSeverity.DUE_SOON -> dueSoonAmount
            DebtAlertSeverity.ON_TRACK -> totalOpenBalance
        }
}

data class PartnerDebtAgingSummary(
    val partnerKey: String,
    val receivableAlert: DebtOverdueAlert? = null,
    val payableAlert: DebtOverdueAlert? = null
) {
    val worstSeverity: DebtAlertSeverity?
        get() = listOfNotNull(receivableAlert?.severity, payableAlert?.severity)
            .minByOrNull { it.priority }

    val hasOverdueOrDueSoon: Boolean
        get() = (receivableAlert?.requiresAttention == true) ||
            (payableAlert?.requiresAttention == true)

    val hasOverdue: Boolean
        get() = receivableAlert?.severity == DebtAlertSeverity.OVERDUE ||
            payableAlert?.severity == DebtAlertSeverity.OVERDUE

    val maxOverdueDays: Int
        get() = maxOf(receivableAlert?.maxOverdueDays ?: 0, payableAlert?.maxOverdueDays ?: 0)
}

/**
 * Lightweight persisted snapshot of an open unpaid AR/AP item so background WorkManager
 * can accurately re-evaluate overdue/due-soon alerts against today's date even when closed.
 */
data class CachedDebtScheduleItem(
    val partnerKey: String,
    val partnerId: String,
    val partnerCode: String,
    val partnerName: String,
    val partnerPhone: String,
    val direction: DebtDirection,
    val voucherNo: String,
    val voucherDate: String,
    val dueDateIso: String,
    val description: String,
    val remainingAmount: Long,
    val paymentTermDays: Int
)

data class DebtAlertOverview(
    val alerts: List<DebtOverdueAlert> = emptyList(),
    val overdueAlerts: List<DebtOverdueAlert> = emptyList(),
    val dueSoonAlerts: List<DebtOverdueAlert> = emptyList(),
    val agingByPartnerKey: Map<String, PartnerDebtAgingSummary> = emptyMap(),
    val overdueReceivableCount: Int = 0,
    val overdueReceivableAmount: Long = 0L,
    val overduePayableCount: Int = 0,
    val overduePayableAmount: Long = 0L,
    val dueSoonCount: Int = 0,
    val dueSoonAmount: Long = 0L,
    val totalAlertCount: Int = 0,
    val openScheduleSnapshots: List<CachedDebtScheduleItem> = emptyList()
) {
    val totalOverdueCount: Int get() = overdueReceivableCount + overduePayableCount
    val totalOverdueAmount: Long get() = overdueReceivableAmount + overduePayableAmount
    val hasAnyOverdue: Boolean get() = totalOverdueCount > 0
    val hasAnyAlert: Boolean get() = totalAlertCount > 0

    companion object {
        val EMPTY = DebtAlertOverview()
    }
}

/**
 * FIFO Accounts Receivable (TK 131) & Accounts Payable (TK 331) Aging & Overdue Engine.
 * Evaluates unpaid opening balances and posted credit vouchers against explicit voucher due dates
 * (or partner default paymentTermDays fallback) to produce real-time alerts and push reminders.
 */
object DebtOverdueEngine {

    const val DEFAULT_PAYMENT_TERM_DAYS = 30

    fun normalizePartnerKey(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    fun computeDefaultDueDateIso(voucherDateIso: String, paymentTermDays: Int): String {
        val parsed = CalendarDate.parseIso(voucherDateIso) ?: return ""
        return parsed.plusDays(paymentTermDays.coerceIn(0, 365)).toIsoString()
    }

    fun computeDebtAlertOverview(
        partners: List<BusinessPartner>,
        vouchers: List<AccountingVoucher>,
        fiscalYear: Long,
        today: CalendarDate = CalendarDate.today(),
        leadDaysBefore: Int = 3,
        includeReceivable: Boolean = true,
        includePayable: Boolean = true
    ): DebtAlertOverview {
        val safeLead = leadDaysBefore.coerceIn(0, 30)
        val posted = vouchers
            .filter { it.resolvedStatus() == VoucherStatus.POSTED }
            .sortedWith(compareBy<AccountingVoucher> { it.voucherDate }.thenBy { it.voucherNo })

        val directoryByName = partners.associateBy { normalizePartnerKey(it.name) }
        val directoryByCode = partners.associateBy { normalizePartnerKey(it.partnerCode) }

        val virtualPartners = linkedMapOf<String, BusinessPartner>()
        var virtualIndex = 1
        posted.forEach { v ->
            val hasDebtLine = v.lines.any {
                it.debitAccount.startsWith("131") || it.creditAccount.startsWith("131") ||
                    it.debitAccount.startsWith("331") || it.creditAccount.startsWith("331")
            }
            if (!hasDebtLine) return@forEach
            val rawName = v.partnerName.trim().ifBlank { "Đối tượng chưa định danh" }
            val key = normalizePartnerKey(rawName)
            if (key !in directoryByName && key !in directoryByCode && key !in virtualPartners) {
                val has131 = v.lines.any { it.debitAccount.startsWith("131") || it.creditAccount.startsWith("131") }
                val has331 = v.lines.any { it.debitAccount.startsWith("331") || it.creditAccount.startsWith("331") }
                val inferredType = when {
                    has131 && has331 -> PartnerType.BOTH
                    has331 -> PartnerType.SUPPLIER
                    else -> PartnerType.CUSTOMER
                }
                virtualPartners[key] = BusinessPartner(
                    id = "virtual_$virtualIndex",
                    partnerCode = if (inferredType == PartnerType.SUPPLIER) "NCC-TD$virtualIndex" else "KH-TD$virtualIndex",
                    name = rawName,
                    partnerType = inferredType.name,
                    defaultAccount = inferredType.defaultAccount,
                    paymentTermDays = DEFAULT_PAYMENT_TERM_DAYS.toLong()
                )
                virtualIndex++
            }
        }

        val allPartners = partners.sortedBy { it.partnerCode } + virtualPartners.values
        val openingOriginIso = "%04d-01-01".format(fiscalYear.coerceIn(2020L, 2100L))
        val openingOriginDate = CalendarDate.parseIso(openingOriginIso) ?: CalendarDate(today.year, 1, 1)

        val allPartnerAging = linkedMapOf<String, PartnerDebtAgingSummary>()
        val activeAlerts = mutableListOf<DebtOverdueAlert>()
        val openSnapshots = mutableListOf<CachedDebtScheduleItem>()

        allPartners.forEach { partner ->
            val partnerKey = normalizePartnerKey(partner.name)
            val codeKey = normalizePartnerKey(partner.partnerCode)
            val termDays = partner.paymentTermDays.toInt().coerceIn(0, 365)

            val matchedVouchers = posted.filter { v ->
                val vKey = normalizePartnerKey(v.partnerName.trim().ifBlank { "Đối tượng chưa định danh" })
                vKey == partnerKey || (codeKey.isNotBlank() && vKey == codeKey)
            }

            // Build FIFO Receivable (131) queue
            val arCharges = mutableListOf<RawDebtCharge>()
            var arPayments = 0L
            if (partner.openingReceivable > 0L) {
                arCharges += RawDebtCharge(
                    voucherId = "opening_ar_${partner.id}",
                    voucherNo = "SDĐK-131",
                    voucherDate = openingOriginIso,
                    dueDate = openingOriginDate.plusDays(termDays),
                    description = "Công nợ phải thu đầu kỳ năm $fiscalYear",
                    amount = partner.openingReceivable
                )
            }

            // Build FIFO Payable (331) queue
            val apCharges = mutableListOf<RawDebtCharge>()
            var apPayments = 0L
            if (partner.openingPayable > 0L) {
                apCharges += RawDebtCharge(
                    voucherId = "opening_ap_${partner.id}",
                    voucherNo = "SDĐK-331",
                    voucherDate = openingOriginIso,
                    dueDate = openingOriginDate.plusDays(termDays),
                    description = "Công nợ phải trả đầu kỳ năm $fiscalYear",
                    amount = partner.openingPayable
                )
            }

            matchedVouchers.forEach { v ->
                val vDate = CalendarDate.parseIso(v.voucherDate) ?: today
                val resolvedDueDate = CalendarDate.parseIso(v.dueDate) ?: vDate.plusDays(termDays)

                var voucherArDebit = 0L
                var voucherApCredit = 0L
                v.lines.forEach { line ->
                    if (line.debitAccount.startsWith("131")) voucherArDebit += line.amount
                    if (line.creditAccount.startsWith("131")) arPayments += line.amount
                    if (line.creditAccount.startsWith("331")) voucherApCredit += line.amount
                    if (line.debitAccount.startsWith("331")) apPayments += line.amount
                }

                if (voucherArDebit > 0L) {
                    arCharges += RawDebtCharge(
                        voucherId = v.id,
                        voucherNo = v.voucherNo,
                        voucherDate = v.voucherDate,
                        dueDate = resolvedDueDate,
                        description = v.description.ifBlank { "Phát sinh phải thu TK 131" },
                        amount = voucherArDebit
                    )
                }
                if (voucherApCredit > 0L) {
                    apCharges += RawDebtCharge(
                        voucherId = v.id,
                        voucherNo = v.voucherNo,
                        voucherDate = v.voucherDate,
                        dueDate = resolvedDueDate,
                        description = v.description.ifBlank { "Phát sinh phải trả TK 331" },
                        amount = voucherApCredit
                    )
                }
            }

            val arAlert = evaluateDirection(
                partner = partner,
                partnerKey = partnerKey,
                direction = DebtDirection.RECEIVABLE_131,
                charges = arCharges,
                totalSettled = arPayments,
                today = today,
                leadDaysBefore = safeLead,
                termDays = termDays
            )
            val apAlert = evaluateDirection(
                partner = partner,
                partnerKey = partnerKey,
                direction = DebtDirection.PAYABLE_331,
                charges = apCharges,
                totalSettled = apPayments,
                today = today,
                leadDaysBefore = safeLead,
                termDays = termDays
            )

            if (arAlert != null || apAlert != null) {
                allPartnerAging[partnerKey] = PartnerDebtAgingSummary(
                    partnerKey = partnerKey,
                    receivableAlert = arAlert,
                    payableAlert = apAlert
                )
            }

            if (arAlert != null) {
                arAlert.openItems.forEach { item ->
                    openSnapshots += CachedDebtScheduleItem(
                        partnerKey = partnerKey,
                        partnerId = partner.id,
                        partnerCode = partner.partnerCode,
                        partnerName = partner.name,
                        partnerPhone = partner.phone,
                        direction = DebtDirection.RECEIVABLE_131,
                        voucherNo = item.voucherNo,
                        voucherDate = item.voucherDate,
                        dueDateIso = item.dueDate.toIsoString(),
                        description = item.description,
                        remainingAmount = item.remainingAmount,
                        paymentTermDays = termDays
                    )
                }
                if (includeReceivable && arAlert.requiresAttention) {
                    activeAlerts += arAlert
                }
            }

            if (apAlert != null) {
                apAlert.openItems.forEach { item ->
                    openSnapshots += CachedDebtScheduleItem(
                        partnerKey = partnerKey,
                        partnerId = partner.id,
                        partnerCode = partner.partnerCode,
                        partnerName = partner.name,
                        partnerPhone = partner.phone,
                        direction = DebtDirection.PAYABLE_331,
                        voucherNo = item.voucherNo,
                        voucherDate = item.voucherDate,
                        dueDateIso = item.dueDate.toIsoString(),
                        description = item.description,
                        remainingAmount = item.remainingAmount,
                        paymentTermDays = termDays
                    )
                }
                if (includePayable && apAlert.requiresAttention) {
                    activeAlerts += apAlert
                }
            }
        }

        val sortedAlerts = activeAlerts.sortedWith(
            compareBy<DebtOverdueAlert> { it.severity.priority }
                .thenByDescending { it.maxOverdueDays }
                .thenBy { it.daysUntilNextDue }
                .thenByDescending { it.urgentAmount }
        )

        val overdueList = sortedAlerts.filter {
            it.severity == DebtAlertSeverity.OVERDUE || it.severity == DebtAlertSeverity.DUE_TODAY
        }
        val dueSoonList = sortedAlerts.filter { it.severity == DebtAlertSeverity.DUE_SOON }

        val overdueAr = overdueList.filter { it.direction == DebtDirection.RECEIVABLE_131 }
        val overdueAp = overdueList.filter { it.direction == DebtDirection.PAYABLE_331 }

        return DebtAlertOverview(
            alerts = sortedAlerts,
            overdueAlerts = overdueList,
            dueSoonAlerts = dueSoonList,
            agingByPartnerKey = allPartnerAging,
            overdueReceivableCount = overdueAr.size,
            overdueReceivableAmount = overdueAr.sumOf { it.overdueAmount + it.dueTodayAmount },
            overduePayableCount = overdueAp.size,
            overduePayableAmount = overdueAp.sumOf { it.overdueAmount + it.dueTodayAmount },
            dueSoonCount = dueSoonList.size,
            dueSoonAmount = dueSoonList.sumOf { it.dueSoonAmount },
            totalAlertCount = sortedAlerts.size,
            openScheduleSnapshots = openSnapshots
        )
    }

    private data class RawDebtCharge(
        val voucherId: String,
        val voucherNo: String,
        val voucherDate: String,
        val dueDate: CalendarDate,
        val description: String,
        val amount: Long
    )

    private fun evaluateDirection(
        partner: BusinessPartner,
        partnerKey: String,
        direction: DebtDirection,
        charges: List<RawDebtCharge>,
        totalSettled: Long,
        today: CalendarDate,
        leadDaysBefore: Int,
        termDays: Int
    ): DebtOverdueAlert? {
        if (charges.isEmpty()) return null
        val sortedCharges = charges.sortedWith(
            compareBy<RawDebtCharge> { it.dueDate }.thenBy { it.voucherDate }.thenBy { it.voucherNo }
        )

        var paymentPool = totalSettled.coerceAtLeast(0L)
        val openItems = mutableListOf<OpenDebtInvoiceItem>()

        sortedCharges.forEach { charge ->
            val applied = minOf(paymentPool, charge.amount)
            paymentPool -= applied
            val remaining = charge.amount - applied
            if (remaining > 0L) {
                val daysUntil = today.daysUntil(charge.dueDate)
                val severity = classifyDaysUntilDue(daysUntil, leadDaysBefore)
                openItems += OpenDebtInvoiceItem(
                    voucherId = charge.voucherId,
                    voucherNo = charge.voucherNo,
                    voucherDate = charge.voucherDate,
                    dueDate = charge.dueDate,
                    description = charge.description,
                    originalAmount = charge.amount,
                    remainingAmount = remaining,
                    daysUntilDue = daysUntil,
                    severity = severity
                )
            }
        }

        if (openItems.isEmpty()) return null
        return aggregateOpenItems(
            partnerKey = partnerKey,
            partnerId = partner.id,
            partnerCode = partner.partnerCode,
            partnerName = partner.name,
            partnerPhone = partner.phone,
            direction = direction,
            openItems = openItems,
            termDays = termDays
        )
    }

    private fun classifyDaysUntilDue(daysUntilDue: Int, leadDaysBefore: Int): DebtAlertSeverity = when {
        daysUntilDue < 0 -> DebtAlertSeverity.OVERDUE
        daysUntilDue == 0 -> DebtAlertSeverity.DUE_TODAY
        daysUntilDue <= leadDaysBefore -> DebtAlertSeverity.DUE_SOON
        else -> DebtAlertSeverity.ON_TRACK
    }

    private fun aggregateOpenItems(
        partnerKey: String,
        partnerId: String,
        partnerCode: String,
        partnerName: String,
        partnerPhone: String,
        direction: DebtDirection,
        openItems: List<OpenDebtInvoiceItem>,
        termDays: Int
    ): DebtOverdueAlert {
        val sorted = openItems.sortedBy { it.dueDate }
        val earliest = sorted.first()
        val overdueItems = sorted.filter { it.severity == DebtAlertSeverity.OVERDUE }
        val dueTodayItems = sorted.filter { it.severity == DebtAlertSeverity.DUE_TODAY }
        val dueSoonItems = sorted.filter { it.severity == DebtAlertSeverity.DUE_SOON }

        val worstSeverity = sorted.minBy { it.severity.priority }.severity
        val maxOverdueDays = overdueItems.maxOfOrNull { -it.daysUntilDue } ?: 0
        val alertId = "debt_${direction.accountCode}_${partnerCode.ifBlank { partnerKey.hashCode().toString() }}"

        return DebtOverdueAlert(
            id = alertId,
            partnerKey = partnerKey,
            partnerId = partnerId,
            partnerCode = partnerCode,
            partnerName = partnerName,
            partnerPhone = partnerPhone,
            direction = direction,
            totalOpenBalance = sorted.sumOf { it.remainingAmount },
            overdueAmount = overdueItems.sumOf { it.remainingAmount },
            dueTodayAmount = dueTodayItems.sumOf { it.remainingAmount },
            dueSoonAmount = dueSoonItems.sumOf { it.remainingAmount },
            earliestDueDate = earliest.dueDate,
            maxOverdueDays = maxOverdueDays,
            daysUntilNextDue = earliest.daysUntilDue,
            overdueInvoiceCount = overdueItems.size + dueTodayItems.size,
            openItems = sorted,
            severity = worstSeverity,
            paymentTermDays = termDays
        )
    }

    fun formatSeverityCountdown(alert: DebtOverdueAlert): String = when (alert.severity) {
        DebtAlertSeverity.OVERDUE -> "Quá hạn ${alert.maxOverdueDays} ngày"
        DebtAlertSeverity.DUE_TODAY -> "Đến hạn hôm nay!"
        DebtAlertSeverity.DUE_SOON -> if (alert.daysUntilNextDue == 1) "Còn 1 ngày (Ngày mai)" else "Còn ${alert.daysUntilNextDue} ngày"
        DebtAlertSeverity.ON_TRACK -> "Còn ${alert.daysUntilNextDue} ngày"
    }

    fun formatInvoiceCountdown(item: OpenDebtInvoiceItem): String = when (item.severity) {
        DebtAlertSeverity.OVERDUE -> "Quá hạn ${-item.daysUntilDue} ngày"
        DebtAlertSeverity.DUE_TODAY -> "Hạn hôm nay"
        DebtAlertSeverity.DUE_SOON -> "Còn ${item.daysUntilDue} ngày"
        DebtAlertSeverity.ON_TRACK -> "Hạn ${item.dueDate.toDisplayVi()}"
    }

    private fun escapeField(raw: String): String = buildString(raw.length) {
        raw.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unescapeField(raw: String): String = buildString(raw.length) {
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (raw[i + 1]) {
                    '\\' -> append('\\')
                    't' -> append('\t')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(raw[i + 1])
                }
                i += 2
            } else {
                append(ch)
                i += 1
            }
        }
    }

    fun encodeOpenScheduleJson(items: List<CachedDebtScheduleItem>): String {
        if (items.isEmpty()) return ""
        return items.take(200).joinToString(separator = "\n") { item ->
            listOf(
                escapeField(item.partnerKey),
                escapeField(item.partnerId),
                escapeField(item.partnerCode),
                escapeField(item.partnerName),
                escapeField(item.partnerPhone),
                item.direction.name,
                escapeField(item.voucherNo),
                escapeField(item.voucherDate),
                escapeField(item.dueDateIso),
                escapeField(item.description),
                item.remainingAmount.toString(),
                item.paymentTermDays.toString()
            ).joinToString(separator = "\t")
        }
    }

    /**
     * Re-evaluates cached open debt chunks against the current calendar date inside background
     * WorkManager without requiring an active foreground listener.
     */
    fun decodeAndEvaluateCachedAlerts(
        json: String,
        today: CalendarDate = CalendarDate.today(),
        settings: ReminderSettings = ReminderSettings()
    ): List<DebtOverdueAlert> {
        if (json.isBlank()) return emptyList()
        val grouped = linkedMapOf<Pair<String, DebtDirection>, MutableList<CachedDebtScheduleItem>>()

        json.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = line.split('\t')
            if (parts.size < 12) return@forEach
            val direction = DebtDirection.entries.firstOrNull { it.name == parts[5] } ?: return@forEach
            if (direction == DebtDirection.RECEIVABLE_131 && !settings.remindOverdueReceivable) return@forEach
            if (direction == DebtDirection.PAYABLE_331 && !settings.remindOverduePayable) return@forEach
            val remaining = parts[10].toLongOrNull() ?: 0L
            if (remaining <= 0L) return@forEach
            val dueIso = unescapeField(parts[8])
            if (CalendarDate.parseIso(dueIso) == null) return@forEach

            val item = CachedDebtScheduleItem(
                partnerKey = unescapeField(parts[0]),
                partnerId = unescapeField(parts[1]),
                partnerCode = unescapeField(parts[2]),
                partnerName = unescapeField(parts[3]),
                partnerPhone = unescapeField(parts[4]),
                direction = direction,
                voucherNo = unescapeField(parts[6]),
                voucherDate = unescapeField(parts[7]),
                dueDateIso = dueIso,
                description = unescapeField(parts[9]),
                remainingAmount = remaining,
                paymentTermDays = parts[11].toIntOrNull() ?: DEFAULT_PAYMENT_TERM_DAYS
            )
            grouped.getOrPut(item.partnerKey to direction) { mutableListOf() }.add(item)
        }

        val leadDays = settings.debtLeadDaysBefore.coerceIn(0, 30)
        return grouped.values.mapNotNull { list ->
            val head = list.firstOrNull() ?: return@mapNotNull null
            val openItems = list.mapNotNull { snap ->
                val dueDate = CalendarDate.parseIso(snap.dueDateIso) ?: return@mapNotNull null
                val daysUntil = today.daysUntil(dueDate)
                OpenDebtInvoiceItem(
                    voucherId = snap.voucherNo,
                    voucherNo = snap.voucherNo,
                    voucherDate = snap.voucherDate,
                    dueDate = dueDate,
                    description = snap.description,
                    originalAmount = snap.remainingAmount,
                    remainingAmount = snap.remainingAmount,
                    daysUntilDue = daysUntil,
                    severity = classifyDaysUntilDue(daysUntil, leadDays)
                )
            }
            if (openItems.isEmpty()) return@mapNotNull null
            aggregateOpenItems(
                partnerKey = head.partnerKey,
                partnerId = head.partnerId,
                partnerCode = head.partnerCode,
                partnerName = head.partnerName,
                partnerPhone = head.partnerPhone,
                direction = head.direction,
                openItems = openItems,
                termDays = head.paymentTermDays
            ).takeIf { it.requiresAttention }
        }.sortedWith(
            compareBy<DebtOverdueAlert> { it.severity.priority }
                .thenByDescending { it.maxOverdueDays }
                .thenBy { it.daysUntilNextDue }
                .thenByDescending { it.urgentAmount }
        )
    }
}
