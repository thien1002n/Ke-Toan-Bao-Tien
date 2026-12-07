package com.example

import com.example.domain.CalendarDate
import com.example.domain.ComplianceCategory
import com.example.domain.ComplianceDeadlineEngine
import com.example.domain.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComplianceDeadlineEngineTest {

    @Test
    fun computesMonthlyBhxhAndQuarterlyTaxDeadlinesAccurately() {
        // Reference date: 2026-11-26 (4 days before Nov 30 BHXH deadline)
        val today = CalendarDate(2026, 11, 26)
        val settings = ReminderSettings(
            remindSocialInsurance = true,
            remindTaxQuarterly = true,
            remindTaxMonthly = false,
            remindTaxAnnual = true,
            leadDaysBefore = 5
        )

        val deadlines = ComplianceDeadlineEngine.computeDeadlines(today, settings)

        val novBhxh = deadlines.firstOrNull { it.id == "bhxh_2026_11" }
        assertTrue(novBhxh != null)
        assertEquals(CalendarDate(2026, 11, 30), novBhxh!!.dueDate)
        assertEquals(4, novBhxh.daysRemaining)
        assertEquals(ComplianceCategory.SOCIAL_INSURANCE, novBhxh.category)

        val q4Tax = deadlines.firstOrNull { it.id == "tax_q4_2026" }
        assertTrue(q4Tax != null)
        assertEquals(CalendarDate(2027, 1, 31), q4Tax!!.dueDate)

        val licenseFee = deadlines.firstOrNull { it.id == "tax_license_2027" }
        assertTrue(licenseFee != null)
        assertEquals(CalendarDate(2027, 1, 30), licenseFee!!.dueDate)

        val annualBctc = deadlines.firstOrNull { it.id == "tax_annual_bctc_2026" }
        assertTrue(annualBctc != null)
        assertEquals(CalendarDate(2027, 3, 31), annualBctc!!.dueDate)

        val dueNow = ComplianceDeadlineEngine.selectDueForNotification(deadlines, settings.leadDaysBefore)
        assertEquals(listOf("bhxh_2026_11"), dueNow.map { it.id })
    }

    @Test
    fun handlesLeapYearFebruaryAndCompletedDeadlineSuppression() {
        // 2028 is a leap year (Feb has 29 days)
        val today = CalendarDate(2028, 2, 26)
        val settings = ReminderSettings(
            remindSocialInsurance = true,
            remindTaxQuarterly = false,
            remindTaxMonthly = true,
            remindTaxAnnual = false,
            leadDaysBefore = 5,
            completedDeadlineIds = setOf("bhxh_2028_02")
        )

        val deadlines = ComplianceDeadlineEngine.computeDeadlines(today, settings)
        val febBhxh = deadlines.first { it.id == "bhxh_2028_02" }
        assertEquals(CalendarDate(2028, 2, 29), febBhxh.dueDate)
        assertTrue(febBhxh.isCompleted)

        // Monthly VAT/PIT for Feb 2028 due on 2028-03-20
        val febMonthlyTax = deadlines.first { it.id == "tax_month_2028_02" }
        assertEquals(CalendarDate(2028, 3, 20), febMonthlyTax.dueDate)

        // Completed BHXH deadline must NOT be selected for push notifications
        val dueNow = ComplianceDeadlineEngine.selectDueForNotification(deadlines, settings.leadDaysBefore)
        assertFalse(dueNow.any { it.id == "bhxh_2028_02" })
    }

    @Test
    fun schedulesSemiAnnualLaborUsageReportsOnJune5AndDecember5EveryYear() {
        val settings = ReminderSettings(
            remindSocialInsurance = false,
            remindTaxQuarterly = false,
            remindTaxMonthly = false,
            remindTaxAnnual = false,
            remindLaborReport = true,
            leadDaysBefore = 5
        )

        // 1. Mid-year check: 2026-06-01 (4 days before 05/06/2026) -> should trigger notification & also show 05/12/2026
        val juneCheck = ComplianceDeadlineEngine.computeDeadlines(CalendarDate(2026, 6, 1), settings)
        val h1 = juneCheck.firstOrNull { it.id == "labor_report_h1_2026" }
        assertTrue(h1 != null)
        assertEquals(CalendarDate(2026, 6, 5), h1!!.dueDate)
        assertEquals(4, h1.daysRemaining)
        assertEquals(ComplianceCategory.LABOR_REPORT, h1.category)
        assertTrue(h1.category.isLaborReport)
        assertTrue(h1.title.contains("Báo cáo tình hình sử dụng lao động"))

        val h2Upcoming = juneCheck.firstOrNull { it.id == "labor_report_h2_2026" }
        assertTrue(h2Upcoming != null)
        assertEquals(CalendarDate(2026, 12, 5), h2Upcoming!!.dueDate)

        val dueJune = ComplianceDeadlineEngine.selectDueForNotification(juneCheck, settings.leadDaysBefore)
        assertEquals(listOf("labor_report_h1_2026"), dueJune.map { it.id })

        // 2. Year-end check: 2026-12-01 (4 days before 05/12/2026) -> should trigger notification & also show 05/06/2027
        val decCheck = ComplianceDeadlineEngine.computeDeadlines(CalendarDate(2026, 12, 1), settings)
        val h2 = decCheck.firstOrNull { it.id == "labor_report_h2_2026" }
        assertTrue(h2 != null)
        assertEquals(CalendarDate(2026, 12, 5), h2!!.dueDate)
        assertEquals(4, h2.daysRemaining)

        val nextYearH1 = decCheck.firstOrNull { it.id == "labor_report_h1_2027" }
        assertTrue(nextYearH1 != null)
        assertEquals(CalendarDate(2027, 6, 5), nextYearH1!!.dueDate)

        val dueDec = ComplianceDeadlineEngine.selectDueForNotification(decCheck, settings.leadDaysBefore)
        assertEquals(listOf("labor_report_h2_2026"), dueDec.map { it.id })

        // 3. Disabling remindLaborReport omits both 05/06 and 05/12
        val disabled = ComplianceDeadlineEngine.computeDeadlines(
            CalendarDate(2026, 12, 1),
            settings.copy(remindLaborReport = false)
        )
        assertTrue(disabled.none { it.category == ComplianceCategory.LABOR_REPORT })
    }
}
