package com.example.domain

import com.example.data.model.PartnerDebtSummary
import com.example.data.model.PartnerType
import java.text.Normalizer
import java.util.Locale

enum class PartnerDebtFilter(val labelVi: String) {
    ALL("Tất cả công nợ"),
    HAS_DEBT("Có công nợ"),
    RECEIVABLE_131("Phải thu 131"),
    PAYABLE_331("Phải trả 331")
}

enum class PartnerSortOption(val labelVi: String) {
    NAME_ASC("Tên A → Z"),
    DEBT_DESC("Công nợ cao → thấp"),
    CODE_ASC("Mã đối tượng")
}

object PartnerDirectoryFilter {

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

    /**
     * Normalizes Vietnamese strings for accent-insensitive search
     * (e.g. "CÔNG TY CƠ KHÍ ĐÔNG Á" -> "cong ty co khi dong a").
     */
    fun normalizeForSearch(text: String): String {
        if (text.isBlank()) return ""
        val lowered = text.trim()
            .lowercase(Locale.ROOT)
            .replace('đ', 'd')
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "")
    }

    /**
     * Filters and sorts partners in the Đối tượng KH/NCC directory.
     * Supports multi-token accent-insensitive search across:
     * partnerCode, name, taxCode, phone, address, and defaultAccount.
     */
    fun filterAndSort(
        items: List<PartnerDebtSummary>,
        query: String,
        partnerType: PartnerType? = null,
        debtFilter: PartnerDebtFilter = PartnerDebtFilter.ALL,
        onlyWithTaxCode: Boolean = false,
        sortOption: PartnerSortOption = PartnerSortOption.NAME_ASC
    ): List<PartnerDebtSummary> {
        val normalizedQuery = normalizeForSearch(query)
        val tokens = if (normalizedQuery.isEmpty()) {
            emptyList()
        } else {
            normalizedQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
        }
        val compactQueryDigits = query.filter { it.isDigit() }

        val filtered = items.filter { item ->
            val p = item.partner

            val matchType = partnerType == null || p.resolvedType() == partnerType
            if (!matchType) return@filter false

            val matchDebt = when (debtFilter) {
                PartnerDebtFilter.ALL -> true
                PartnerDebtFilter.HAS_DEBT -> item.hasAnyOpenDebt
                PartnerDebtFilter.RECEIVABLE_131 -> item.receivableBalance131 > 0L
                PartnerDebtFilter.PAYABLE_331 -> item.payableBalance331 > 0L
            }
            if (!matchDebt) return@filter false

            if (onlyWithTaxCode && p.taxCode.isBlank()) return@filter false

            if (tokens.isEmpty()) return@filter true

            val searchableHaystack = buildString {
                append(normalizeForSearch(p.partnerCode))
                append(' ')
                append(normalizeForSearch(p.name))
                append(' ')
                append(normalizeForSearch(p.taxCode))
                append(' ')
                append(normalizeForSearch(p.phone))
                append(' ')
                append(normalizeForSearch(p.address))
                append(' ')
                append(normalizeForSearch(p.defaultAccount))
            }

            val allTokensMatched = tokens.all { token -> searchableHaystack.contains(token) }
            if (allTokensMatched) return@filter true

            // Also match tax code or phone ignoring hyphens/spaces when user pastes raw digits
            if (compactQueryDigits.length >= 3) {
                val taxDigits = p.taxCode.filter { it.isDigit() }
                val phoneDigits = p.phone.filter { it.isDigit() }
                if (taxDigits.contains(compactQueryDigits) || phoneDigits.contains(compactQueryDigits)) {
                    return@filter true
                }
            }

            false
        }

        return when (sortOption) {
            PartnerSortOption.NAME_ASC -> filtered.sortedWith(
                compareBy<PartnerDebtSummary> { normalizeForSearch(it.partner.name) }
                    .thenBy { it.partner.partnerCode.uppercase(Locale.ROOT) }
            )
            PartnerSortOption.DEBT_DESC -> filtered.sortedWith(
                compareByDescending<PartnerDebtSummary> {
                    kotlin.math.abs(it.receivableBalance131) + kotlin.math.abs(it.payableBalance331)
                }.thenBy { normalizeForSearch(it.partner.name) }
            )
            PartnerSortOption.CODE_ASC -> filtered.sortedWith(
                compareBy<PartnerDebtSummary> { it.partner.partnerCode.uppercase(Locale.ROOT) }
                    .thenBy { normalizeForSearch(it.partner.name) }
            )
        }
    }
}
