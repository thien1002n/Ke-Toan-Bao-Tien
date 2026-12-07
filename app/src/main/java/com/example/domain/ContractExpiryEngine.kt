package com.example.domain

import com.example.data.model.ContractCategory
import com.example.data.model.ContractRecord
import com.example.data.model.ContractStatus
import com.example.data.model.ContractTermType
import com.example.data.model.SalesContractDirection

enum class ContractAlertSeverity(val labelVi: String) {
    EXPIRED("Đã hết hạn"),
    EXPIRING_TODAY("Hết hạn hôm nay"),
    EXPIRING_SOON("Sắp hết hạn")
}

data class ContractExpiryAlert(
    val contractId: String,
    val contractNo: String,
    val title: String,
    val category: ContractCategory,
    val salesDirection: SalesContractDirection,
    val partyName: String,
    val partyPhone: String,
    val startDate: CalendarDate,
    val endDate: CalendarDate,
    val daysRemaining: Int,
    val severity: ContractAlertSeverity,
    val contractValue: Long,
    val effectiveLeadDays: Int
) {
    val notificationKey: String
        get() = "contract_${contractId}_${endDate.toIsoString()}"

    val categoryBadgeVi: String
        get() = when (category) {
            ContractCategory.LABOR -> "HĐ Lao động (Có thời hạn)"
            ContractCategory.SALES_PURCHASE -> when (salesDirection) {
                SalesContractDirection.SALES -> "HĐ Bán ra"
                SalesContractDirection.PURCHASE -> "HĐ Mua vào"
                SalesContractDirection.NONE -> "HĐ Mua bán"
            }
        }

    fun urgencyLabelVi(): String = when {
        daysRemaining < 0 -> "Quá hạn ${-daysRemaining} ngày"
        daysRemaining == 0 -> "Hết hạn hôm nay"
        daysRemaining == 1 -> "Còn 1 ngày"
        else -> "Còn $daysRemaining ngày"
    }
}

data class CachedContractScheduleItem(
    val contractId: String,
    val contractNo: String,
    val title: String,
    val categoryName: String,
    val salesDirectionName: String,
    val partyName: String,
    val partyPhone: String,
    val startDateIso: String,
    val endDateIso: String,
    val contractValue: Long,
    val reminderDaysBefore: Int
)

data class ContractAlertOverview(
    val alerts: List<ContractExpiryAlert>,
    val expiredCount: Int,
    val expiringTodayCount: Int,
    val expiringSoonCount: Int,
    val expiringSalesPurchaseCount: Int,
    val expiringLaborCount: Int,
    val activeFixedTermSnapshots: List<CachedContractScheduleItem>
) {
    val totalAlertCount: Int get() = alerts.size
    val hasAnyExpired: Boolean get() = expiredCount > 0 || expiringTodayCount > 0
    val hasAnyAlert: Boolean get() = alerts.isNotEmpty()
    val urgentCount: Int get() = expiredCount + expiringTodayCount + expiringSoonCount

    companion object {
        val EMPTY = ContractAlertOverview(
            alerts = emptyList(),
            expiredCount = 0,
            expiringTodayCount = 0,
            expiringSoonCount = 0,
            expiringSalesPurchaseCount = 0,
            expiringLaborCount = 0,
            activeFixedTermSnapshots = emptyList()
        )
    }
}

object ContractExpiryEngine {

    const val DEFAULT_CONTRACT_LEAD_DAYS = 30

    /**
     * Evaluates all active FIXED_TERM contracts (Sales/Purchase and Labor) against [today]
     * and flags those already expired, expiring today, or expiring within their lead window.
     *
     * Indefinite-term contracts (Vô thời hạn) and non-active contracts (Đã gia hạn / Thanh lý / Chấm dứt)
     * never produce expiry alerts.
     */
    fun computeContractAlertOverview(
        contracts: List<ContractRecord>,
        today: CalendarDate = CalendarDate.today(),
        defaultLeadDaysBefore: Int = DEFAULT_CONTRACT_LEAD_DAYS,
        includeSalesPurchase: Boolean = true,
        includeLabor: Boolean = true
    ): ContractAlertOverview {
        val safeDefaultLead = defaultLeadDaysBefore.coerceIn(1, 365)
        val alerts = mutableListOf<ContractExpiryAlert>()
        val snapshots = mutableListOf<CachedContractScheduleItem>()

        contracts.forEach { contract ->
            if (contract.resolvedStatus() != ContractStatus.ACTIVE) return@forEach
            if (contract.resolvedTermType() != ContractTermType.FIXED_TERM) return@forEach
            val start = CalendarDate.parseIso(contract.startDate) ?: return@forEach
            val end = CalendarDate.parseIso(contract.endDate) ?: return@forEach

            val category = contract.resolvedCategory()
            val direction = contract.resolvedSalesDirection()
            val customLead = contract.reminderDaysBefore.toInt().coerceIn(0, 365)
            val effectiveLead = if (customLead > 0) customLead else safeDefaultLead

            snapshots += CachedContractScheduleItem(
                contractId = contract.id.ifBlank { contract.contractNo },
                contractNo = contract.contractNo,
                title = contract.title,
                categoryName = category.name,
                salesDirectionName = direction.name,
                partyName = contract.partyName,
                partyPhone = contract.partyPhone,
                startDateIso = start.toIsoString(),
                endDateIso = end.toIsoString(),
                contractValue = contract.contractValue,
                reminderDaysBefore = customLead
            )

            val categoryEnabled = when (category) {
                ContractCategory.SALES_PURCHASE -> includeSalesPurchase
                ContractCategory.LABOR -> includeLabor
            }
            if (!categoryEnabled) return@forEach

            val daysRemaining = today.daysUntil(end)
            if (daysRemaining <= effectiveLead) {
                val severity = when {
                    daysRemaining < 0 -> ContractAlertSeverity.EXPIRED
                    daysRemaining == 0 -> ContractAlertSeverity.EXPIRING_TODAY
                    else -> ContractAlertSeverity.EXPIRING_SOON
                }
                alerts += ContractExpiryAlert(
                    contractId = contract.id.ifBlank { contract.contractNo },
                    contractNo = contract.contractNo,
                    title = contract.title,
                    category = category,
                    salesDirection = direction,
                    partyName = contract.partyName,
                    partyPhone = contract.partyPhone,
                    startDate = start,
                    endDate = end,
                    daysRemaining = daysRemaining,
                    severity = severity,
                    contractValue = contract.contractValue,
                    effectiveLeadDays = effectiveLead
                )
            }
        }

        val sortedAlerts = alerts.sortedWith(
            compareBy<ContractExpiryAlert> { it.daysRemaining }
                .thenBy { it.contractNo }
        )

        return ContractAlertOverview(
            alerts = sortedAlerts,
            expiredCount = sortedAlerts.count { it.severity == ContractAlertSeverity.EXPIRED },
            expiringTodayCount = sortedAlerts.count { it.severity == ContractAlertSeverity.EXPIRING_TODAY },
            expiringSoonCount = sortedAlerts.count { it.severity == ContractAlertSeverity.EXPIRING_SOON },
            expiringSalesPurchaseCount = sortedAlerts.count { it.category == ContractCategory.SALES_PURCHASE },
            expiringLaborCount = sortedAlerts.count { it.category == ContractCategory.LABOR },
            activeFixedTermSnapshots = snapshots.sortedBy { it.endDateIso }
        )
    }

    /**
     * Adds [monthsToAdd] calendar months to an ISO date `YYYY-MM-DD`, clamping the day of month
     * cleanly (e.g., Jan 31 + 1 month -> Feb 28/29) without requiring java.time (API 24 safe).
     */
    fun addMonthsIso(startDateIso: String, monthsToAdd: Int): String? {
        val start = CalendarDate.parseIso(startDateIso) ?: return null
        val totalMonths = (start.year * 12 + (start.month - 1)) + monthsToAdd
        if (totalMonths < 0) return null
        val targetYear = totalMonths / 12
        val targetMonth = (totalMonths % 12) + 1
        val maxDay = CalendarDate.lastDayOfMonth(targetYear, targetMonth)
        val targetDay = start.day.coerceAtMost(maxDay)
        return CalendarDate(targetYear, targetMonth, targetDay).toIsoString()
    }

    /**
     * Pure-Kotlin compact JSON serializer (no org.json dependency so JVM unit tests run reliably)
     * used to cache active fixed-term contracts for offline/background WorkManager push reminders.
     */
    fun encodeActiveScheduleJson(items: List<CachedContractScheduleItem>): String {
        if (items.isEmpty()) return "[]"
        val sb = StringBuilder("[")
        items.take(80).forEachIndexed { index, item ->
            if (index > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":\"").append(escapeJson(item.contractId)).append("\",")
            sb.append("\"no\":\"").append(escapeJson(item.contractNo)).append("\",")
            sb.append("\"title\":\"").append(escapeJson(item.title)).append("\",")
            sb.append("\"cat\":\"").append(escapeJson(item.categoryName)).append("\",")
            sb.append("\"dir\":\"").append(escapeJson(item.salesDirectionName)).append("\",")
            sb.append("\"party\":\"").append(escapeJson(item.partyName)).append("\",")
            sb.append("\"phone\":\"").append(escapeJson(item.partyPhone)).append("\",")
            sb.append("\"start\":\"").append(escapeJson(item.startDateIso)).append("\",")
            sb.append("\"end\":\"").append(escapeJson(item.endDateIso)).append("\",")
            sb.append("\"val\":").append(item.contractValue).append(',')
            sb.append("\"lead\":").append(item.reminderDaysBefore)
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decodeAndEvaluateCachedAlerts(
        json: String,
        today: CalendarDate = CalendarDate.today(),
        defaultLeadDaysBefore: Int = DEFAULT_CONTRACT_LEAD_DAYS
    ): List<ContractExpiryAlert> {
        val raw = json.trim()
        if (raw.length < 2 || raw == "[]") return emptyList()
        val safeDefaultLead = defaultLeadDaysBefore.coerceIn(1, 365)
        val result = mutableListOf<ContractExpiryAlert>()

        val objectBlocks = extractJsonObjects(raw)
        for (block in objectBlocks) {
            val id = extractJsonString(block, "id")
            val no = extractJsonString(block, "no")
            val title = extractJsonString(block, "title")
            val catStr = extractJsonString(block, "cat")
            val dirStr = extractJsonString(block, "dir")
            val party = extractJsonString(block, "party")
            val phone = extractJsonString(block, "phone")
            val startIso = extractJsonString(block, "start")
            val endIso = extractJsonString(block, "end")
            val value = extractJsonLong(block, "val")
            val customLead = extractJsonLong(block, "lead").toInt().coerceIn(0, 365)

            val start = CalendarDate.parseIso(startIso) ?: continue
            val end = CalendarDate.parseIso(endIso) ?: continue
            val category = ContractCategory.entries.firstOrNull { it.name == catStr }
                ?: ContractCategory.SALES_PURCHASE
            val direction = if (category == ContractCategory.LABOR) {
                SalesContractDirection.NONE
            } else {
                SalesContractDirection.entries.firstOrNull { it.name == dirStr }
                    ?: SalesContractDirection.SALES
            }
            val effectiveLead = if (customLead > 0) customLead else safeDefaultLead
            val daysRemaining = today.daysUntil(end)
            if (daysRemaining <= effectiveLead) {
                val severity = when {
                    daysRemaining < 0 -> ContractAlertSeverity.EXPIRED
                    daysRemaining == 0 -> ContractAlertSeverity.EXPIRING_TODAY
                    else -> ContractAlertSeverity.EXPIRING_SOON
                }
                result += ContractExpiryAlert(
                    contractId = id.ifBlank { no },
                    contractNo = no,
                    title = title,
                    category = category,
                    salesDirection = direction,
                    partyName = party,
                    partyPhone = phone,
                    startDate = start,
                    endDate = end,
                    daysRemaining = daysRemaining,
                    severity = severity,
                    contractValue = value,
                    effectiveLeadDays = effectiveLead
                )
            }
        }
        return result.sortedWith(
            compareBy<ContractExpiryAlert> { it.daysRemaining }
                .thenBy { it.contractNo }
        )
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun unescapeJson(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    '\\' -> append('\\')
                    '"' -> append('"')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    else -> append(value[i + 1])
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }

    private fun extractJsonObjects(arrayJson: String): List<String> {
        val objects = mutableListOf<String>()
        var inQuotes = false
        var escaped = false
        var depth = 0
        var startIdx = -1
        for (i in arrayJson.indices) {
            val c = arrayJson[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inQuotes) {
                escaped = true
                continue
            }
            if (c == '"') {
                inQuotes = !inQuotes
                continue
            }
            if (!inQuotes) {
                if (c == '{') {
                    if (depth == 0) startIdx = i
                    depth++
                } else if (c == '}') {
                    depth--
                    if (depth == 0 && startIdx >= 0) {
                        objects += arrayJson.substring(startIdx, i + 1)
                        startIdx = -1
                    }
                }
            }
        }
        return objects
    }

    private fun extractJsonString(obj: String, key: String): String {
        val pattern = "\"$key\":\""
        val idx = obj.indexOf(pattern)
        if (idx < 0) return ""
        val start = idx + pattern.length
        val sb = StringBuilder()
        var i = start
        while (i < obj.length) {
            val c = obj[i]
            if (c == '\\' && i + 1 < obj.length) {
                sb.append(c).append(obj[i + 1])
                i += 2
            } else if (c == '"') {
                break
            } else {
                sb.append(c)
                i++
            }
        }
        return unescapeJson(sb.toString())
    }

    private fun extractJsonLong(obj: String, key: String): Long {
        val pattern = "\"$key\":"
        val idx = obj.indexOf(pattern)
        if (idx < 0) return 0L
        val start = idx + pattern.length
        var end = start
        while (end < obj.length && (obj[end].isDigit() || (end == start && obj[end] == '-'))) {
            end++
        }
        return obj.substring(start, end).toLongOrNull() ?: 0L
    }
}
