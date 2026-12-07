package com.example.domain

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Lightweight API-24-compatible date representation for Vietnamese statutory tax & BHXH schedules.
 */
data class CalendarDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) : Comparable<CalendarDate> {

    override fun compareTo(other: CalendarDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun toIsoString(): String = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun toDisplayVi(): String = String.format(Locale.US, "%02d/%02d/%04d", day, month, year)

    fun toEpochDay(): Long {
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }
        return (cal.timeInMillis.toDouble() / 86_400_000.0).roundToInt().toLong()
    }

    fun daysUntil(target: CalendarDate): Int = (target.toEpochDay() - this.toEpochDay()).toInt()

    fun plusDays(days: Int): CalendarDate {
        val cal = GregorianCalendar(year, month - 1, day).apply {
            add(Calendar.DAY_OF_MONTH, days)
        }
        return CalendarDate(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun isWeekend(): Boolean {
        val cal = GregorianCalendar(year, month - 1, day)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
    }

    companion object {
        fun today(): CalendarDate {
            val cal = Calendar.getInstance()
            return CalendarDate(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1,
                day = cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun parseIso(iso: String): CalendarDate? {
            val trimmed = iso.trim()
            if (trimmed.length != 10 || trimmed[4] != '-' || trimmed[7] != '-') return null
            val y = trimmed.substring(0, 4).toIntOrNull() ?: return null
            val m = trimmed.substring(5, 7).toIntOrNull() ?: return null
            val d = trimmed.substring(8, 10).toIntOrNull() ?: return null
            if (y !in 1970..2200 || m !in 1..12) return null
            val maxDay = lastDayOfMonth(y, m)
            if (d !in 1..maxDay) return null
            return CalendarDate(y, m, d)
        }

        fun lastDayOfMonth(year: Int, month: Int): Int {
            val cal = GregorianCalendar(year, month - 1, 1)
            return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
    }
}

enum class ComplianceCategory(
    val labelVi: String,
    val shortLabelVi: String,
    val isSocialInsurance: Boolean,
    val isLaborReport: Boolean = false
) {
    SOCIAL_INSURANCE("Bảo hiểm xã hội (BHXH/BHYT/BHTN)", "BHXH", true, false),
    TAX_QUARTERLY("Kê khai & Tạm nộp thuế theo Quý", "Thuế Quý", false, false),
    TAX_MONTHLY("Kê khai & Nộp thuế theo Tháng", "Thuế Tháng", false, false),
    TAX_ANNUAL("Lệ phí môn bài & Quyết toán năm", "Thuế Năm", false, false),
    LABOR_REPORT("Báo cáo tình hình sử dụng lao động", "Lao động", false, true)
}

data class ReminderSettings(
    val notificationsEnabled: Boolean = true,
    val remindSocialInsurance: Boolean = true,
    val remindTaxQuarterly: Boolean = true,
    val remindTaxMonthly: Boolean = false,
    val remindTaxAnnual: Boolean = true,
    val remindLaborReport: Boolean = true,
    val remindOverdueReceivable: Boolean = true,
    val remindOverduePayable: Boolean = true,
    val remindContractExpiry: Boolean = true,
    val contractLeadDaysBefore: Int = 30,
    val debtLeadDaysBefore: Int = 3,
    val leadDaysBefore: Int = 5,
    val reminderHour: Int = 8,
    val completedDeadlineIds: Set<String> = emptySet()
)

data class ComplianceDeadline(
    val id: String,
    val category: ComplianceCategory,
    val title: String,
    val description: String,
    val legalBasis: String,
    val dueDate: CalendarDate,
    val daysRemaining: Int,
    val isCompleted: Boolean,
    val suggestedAccounts: String
) {
    val isOverdue: Boolean get() = !isCompleted && daysRemaining < 0
    val isDueToday: Boolean get() = !isCompleted && daysRemaining == 0

    fun isUrgent(leadDaysBefore: Int): Boolean =
        !isCompleted && daysRemaining <= leadDaysBefore
}

/**
 * Computes Vietnamese statutory tax filing, payment, and social insurance remittance deadlines
 * according to Luật Quản lý thuế 38/2019/QH14, Nghị định 126/2020/NĐ-CP, Thông tư 99/2025/TT-BTC,
 * and Quyết định 595/QĐ-BHXH.
 */
object ComplianceDeadlineEngine {

    private const val PAST_LOOKBACK_DAYS = 15
    private const val FUTURE_LOOKAHEAD_DAYS = 135
    private const val LABOR_REPORT_LOOKAHEAD_DAYS = 195

    fun computeDeadlines(
        today: CalendarDate = CalendarDate.today(),
        settings: ReminderSettings = ReminderSettings()
    ): List<ComplianceDeadline> {
        val candidates = mutableListOf<ComplianceDeadline>()
        val years = listOf(today.year - 1, today.year, today.year + 1)

        // 1. Monthly BHXH / BHYT / BHTN / KPCĐ (Hạn cuối: ngày cuối cùng của tháng)
        if (settings.remindSocialInsurance) {
            for (y in years) {
                for (m in 1..12) {
                    val due = CalendarDate(y, m, CalendarDate.lastDayOfMonth(y, m))
                    val diff = today.daysUntil(due)
                    if (diff in -PAST_LOOKBACK_DAYS..FUTURE_LOOKAHEAD_DAYS) {
                        val id = "bhxh_${y}_%02d".format(m)
                        candidates += ComplianceDeadline(
                            id = id,
                            category = ComplianceCategory.SOCIAL_INSURANCE,
                            title = "Đóng BHXH, BHYT, BHTN & KPCĐ tháng $m/$y",
                            description = "Chậm nhất ngày cuối cùng của tháng $m/$y doanh nghiệp phải trích nộp đủ BHXH (25,5%), BHYT (4,5%), BHTN (2%) và KPCĐ (2%) vào tài khoản cơ quan BHXH.",
                            legalBasis = "Điều 7 QĐ 595/QĐ-BHXH & Luật BHXH",
                            dueDate = due,
                            daysRemaining = diff,
                            isCompleted = id in settings.completedDeadlineIds,
                            suggestedAccounts = "Nợ TK 3383, 3384, 3386, 3382 / Có TK 1121"
                        )
                    }
                }
            }
        }

        // 2. Monthly VAT & PIT Filing (Hạn cuối: ngày 20 của tháng tiếp theo)
        if (settings.remindTaxMonthly) {
            for (y in years) {
                for (m in 1..12) {
                    val filingMonth = if (m == 12) 1 else m + 1
                    val filingYear = if (m == 12) y + 1 else y
                    val due = CalendarDate(filingYear, filingMonth, 20)
                    val diff = today.daysUntil(due)
                    if (diff in -PAST_LOOKBACK_DAYS..FUTURE_LOOKAHEAD_DAYS) {
                        val id = "tax_month_${y}_%02d".format(m)
                        candidates += ComplianceDeadline(
                            id = id,
                            category = ComplianceCategory.TAX_MONTHLY,
                            title = "Kê khai & nộp thuế GTGT, TNCN tháng $m/$y",
                            description = "Hạn chót nộp tờ khai thuế GTGT (mẫu 01/GTGT), tờ khai khấu trừ thuế TNCN (05/KK-TNCN) và nộp tiền thuế phát sinh kỳ tháng $m/$y.",
                            legalBasis = "Khoản 1 Điều 44 Luật QLT 38/2019/QH14",
                            dueDate = due,
                            daysRemaining = diff,
                            isCompleted = id in settings.completedDeadlineIds,
                            suggestedAccounts = "Nợ TK 3331, 3335 / Có TK 1121"
                        )
                    }
                }
            }
        }

        // 3. Quarterly VAT, PIT & Provisional CIT (Hạn cuối: ngày cuối tháng đầu quý sau)
        if (settings.remindTaxQuarterly) {
            for (y in years) {
                val quarterSpecs = listOf(
                    Triple(1, CalendarDate(y, 4, 30), "Quý 1/$y"),
                    Triple(2, CalendarDate(y, 7, 31), "Quý 2/$y"),
                    Triple(3, CalendarDate(y, 10, 31), "Quý 3/$y"),
                    Triple(4, CalendarDate(y + 1, 1, 31), "Quý 4/$y")
                )
                for ((q, due, qLabel) in quarterSpecs) {
                    val diff = today.daysUntil(due)
                    if (diff in -PAST_LOOKBACK_DAYS..FUTURE_LOOKAHEAD_DAYS) {
                        val id = "tax_q${q}_$y"
                        val extraCitNote = if (q == 4) {
                            " Lưu ý tổng tạm nộp TNDN 4 quý đạt tối thiểu 80% số thuế TNDN cả năm (NĐ 91/2022/NĐ-CP)."
                        } else {
                            ""
                        }
                        candidates += ComplianceDeadline(
                            id = id,
                            category = ComplianceCategory.TAX_QUARTERLY,
                            title = "Kê khai thuế GTGT, TNCN & tạm nộp TNDN $qLabel",
                            description = "Hạn nộp tờ khai thuế GTGT, thuế TNCN và tạm nộp thuế TNDN $qLabel chậm nhất ngày cuối cùng của tháng đầu quý tiếp theo.$extraCitNote",
                            legalBasis = "Điều 44 Luật QLT 38/2019 & NĐ 126/2020/NĐ-CP",
                            dueDate = due,
                            daysRemaining = diff,
                            isCompleted = id in settings.completedDeadlineIds,
                            suggestedAccounts = "Nợ TK 3331, 3334, 3335 / Có TK 1121"
                        )
                    }
                }
            }
        }

        // 4. Annual Statutory Deadlines (Lệ phí môn bài 30/01 & BCTC Thông tư 99 + Quyết toán thuế 31/03)
        if (settings.remindTaxAnnual) {
            for (y in years) {
                // 30/01: Lệ phí môn bài
                val licenseDue = CalendarDate(y, 1, 30)
                val licenseDiff = today.daysUntil(licenseDue)
                if (licenseDiff in -PAST_LOOKBACK_DAYS..FUTURE_LOOKAHEAD_DAYS) {
                    val id = "tax_license_$y"
                    candidates += ComplianceDeadline(
                        id = id,
                        category = ComplianceCategory.TAX_ANNUAL,
                        title = "Nộp Lệ phí môn bài năm $y",
                        description = "Hạn nộp lệ phí môn bài hàng năm đối với doanh nghiệp (bậc 1: 3 triệu, bậc 2: 2 triệu; đơn vị phụ thuộc: 1 triệu đồng).",
                        legalBasis = "Khoản 9 Điều 18 NĐ 126/2020/NĐ-CP",
                        dueDate = licenseDue,
                        daysRemaining = licenseDiff,
                        isCompleted = id in settings.completedDeadlineIds,
                        suggestedAccounts = "Nợ TK 6425 / Có TK 3338; Nợ TK 3338 / Có TK 1121"
                    )
                }

                // 31/03: BCTC năm Thông tư 99 & Quyết toán thuế TNDN, TNCN năm (y - 1)
                val annualDue = CalendarDate(y, 3, 31)
                val annualDiff = today.daysUntil(annualDue)
                if (annualDiff in -PAST_LOOKBACK_DAYS..FUTURE_LOOKAHEAD_DAYS) {
                    val reportYear = y - 1
                    val id = "tax_annual_bctc_$reportYear"
                    candidates += ComplianceDeadline(
                        id = id,
                        category = ComplianceCategory.TAX_ANNUAL,
                        title = "Nộp BCTC Thông tư 99 & Quyết toán thuế năm $reportYear",
                        description = "Hạn chót nộp bộ BCTC năm $reportYear (B01-DN, B02-DN, B03-DN), hồ sơ Quyết toán thuế TNDN (03/TNDN) và Quyết toán thuế TNCN (05/QTT-TNCN).",
                        legalBasis = "Điều 44 Luật QLT 38/2019 & Thông tư 99/2025/TT-BTC",
                        dueDate = annualDue,
                        daysRemaining = annualDiff,
                        isCompleted = id in settings.completedDeadlineIds,
                        suggestedAccounts = "Kết chuyển TK 911 • Nộp TK 3334, 3335"
                    )
                }
            }
        }

        // 5. Semi-Annual Labor Usage Reports (Báo cáo tình hình sử dụng lao động: 05/06 & 05/12 hàng năm)
        if (settings.remindLaborReport) {
            for (y in years) {
                val laborSpecs = listOf(
                    Triple(
                        "labor_report_h1_$y",
                        CalendarDate(y, 6, 5),
                        Pair(
                            "Nộp Báo cáo tình hình sử dụng lao động 6 tháng đầu năm $y",
                            "Hạn chót ngày 05/06/$y nộp Báo cáo tình hình sử dụng lao động 6 tháng đầu năm (Mẫu số 01/PLI) tới Sở Nội vụ / Sở LĐTBXH và cơ quan BHXH (hoặc nộp trực tuyến qua Cổng Dịch vụ công Quốc gia)."
                        )
                    ),
                    Triple(
                        "labor_report_h2_$y",
                        CalendarDate(y, 12, 5),
                        Pair(
                            "Nộp Báo cáo tình hình sử dụng lao động năm $y",
                            "Hạn chót ngày 05/12/$y nộp Báo cáo tình hình sử dụng lao động định kỳ cả năm $y (Mẫu số 01/PLI) tới Sở Nội vụ / Sở LĐTBXH và cơ quan BHXH (hoặc nộp trực tuyến qua Cổng Dịch vụ công Quốc gia)."
                        )
                    )
                )
                for ((id, due, textPair) in laborSpecs) {
                    val diff = today.daysUntil(due)
                    if (diff in -PAST_LOOKBACK_DAYS..LABOR_REPORT_LOOKAHEAD_DAYS) {
                        candidates += ComplianceDeadline(
                            id = id,
                            category = ComplianceCategory.LABOR_REPORT,
                            title = textPair.first,
                            description = textPair.second,
                            legalBasis = "Điều 4 NĐ 145/2020/NĐ-CP & NĐ 35/2022/NĐ-CP",
                            dueDate = due,
                            daysRemaining = diff,
                            isCompleted = id in settings.completedDeadlineIds,
                            suggestedAccounts = "Mẫu 01/PLI • Đối chiếu danh sách nhân sự & BHXH"
                        )
                    }
                }
            }
        }

        return candidates.sortedWith(
            compareBy<ComplianceDeadline> { it.isCompleted }
                .thenBy { it.dueDate }
                .thenBy { it.category.ordinal }
        )
    }

    /**
     * Returns active uncompleted deadlines that fall inside the push notification reminder window.
     */
    fun selectDueForNotification(
        deadlines: List<ComplianceDeadline>,
        leadDaysBefore: Int
    ): List<ComplianceDeadline> =
        deadlines.filter { !it.isCompleted && it.daysRemaining in -7..leadDaysBefore }

    fun formatCountdownLabel(deadline: ComplianceDeadline): String = when {
        deadline.isCompleted -> "Đã nộp"
        deadline.daysRemaining < 0 -> "Quá hạn ${-deadline.daysRemaining} ngày"
        deadline.daysRemaining == 0 -> "Hạn chót hôm nay!"
        deadline.daysRemaining == 1 -> "Còn 1 ngày (Ngày mai)"
        else -> "Còn ${deadline.daysRemaining} ngày"
    }
}
