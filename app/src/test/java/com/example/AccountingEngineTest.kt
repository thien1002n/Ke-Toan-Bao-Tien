package com.example

import com.example.data.model.AccountingVoucher
import com.example.data.model.BusinessPartner
import com.example.data.model.Circular99ChartOfAccounts
import com.example.data.model.LedgerAccount
import com.example.data.model.PartnerType
import com.example.data.model.ReportPeriod
import com.example.data.model.VoucherStatus
import com.example.data.model.VoucherType
import com.example.domain.AccountingEngine
import com.example.domain.AutoOperationType
import com.example.domain.AutoPostingEngine
import com.example.domain.PaymentChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountingEngineTest {

    private fun buildSampleLedgerAccounts(): List<LedgerAccount> {
        val opening = Circular99ChartOfAccounts.sampleOpeningBalances
        return Circular99ChartOfAccounts.defaultAccounts.map { seed ->
            val bal = opening[seed.code]
            LedgerAccount(
                id = seed.code,
                code = seed.code,
                name = seed.name,
                parentCode = seed.parentCode,
                accountClass = seed.accountClass,
                nature = seed.nature.name,
                openingDebit = bal?.first ?: 0L,
                openingCredit = bal?.second ?: 0L,
                tt99Note = seed.tt99Note
            )
        }
    }

    @Test
    fun circular99FinancialStatements_balanceAndReconcile_beforeAndAfterClosing() {
        val accounts = buildSampleLedgerAccounts()
        val vouchers = Circular99ChartOfAccounts.buildSampleVouchers(2026L)

        // 1. Before closing entries (Q1 / Full Year 2026)
        val bundleBefore = AccountingEngine.computeFullReportBundle(
            accounts = accounts,
            vouchers = vouchers,
            fiscalYear = 2026L,
            period = ReportPeriod.FULL_YEAR
        )

        // Trial balance checks
        assertTrue(bundleBefore.trialBalance.isOpeningBalanced)
        assertTrue(bundleBefore.trialBalance.isPeriodBalanced)
        assertTrue(bundleBefore.trialBalance.isClosingBalanced)
        assertTrue(bundleBefore.hasUnclosedPnL)

        // B01-DN: Total Assets (Mã 270) == Total Resources (Mã 440)
        assertTrue(
            "B01-DN must balance before closing: assets=${bundleBefore.balanceSheet.totalAssets}, resources=${bundleBefore.balanceSheet.totalResources}",
            bundleBefore.balanceSheet.isBalanced
        )
        assertEquals(bundleBefore.balanceSheet.totalAssets, bundleBefore.balanceSheet.totalResources)

        // Verify Circular 99 Biological Asset (TK 215 -> Mã 235) = 120,000,000 VND
        val bioAssetLine = bundleBefore.balanceSheet.lines.first { it.code == "235" }
        assertEquals(120_000_000L, bioAssetLine.currentAmount)

        // B02-DN Income Statement assertions
        // Revenue 5111 = 700M, COGS 632 = 420M -> Gross Profit = 280M
        // Fin Rev 515 = 5M, Fin Exp 635 = 10M, Selling 641 = 40M, Admin 642 = 55M + 35M + 25M = 115M
        // Profit Before Tax = 280 + 5 - 10 - 40 - 115 = 120M
        assertEquals(700_000_000L, bundleBefore.incomeStatement.netRevenue)
        assertEquals(280_000_000L, bundleBefore.incomeStatement.grossProfit)
        assertEquals(120_000_000L, bundleBefore.incomeStatement.profitBeforeTax)
        assertEquals(120_000_000L, bundleBefore.incomeStatement.netProfitAfterTax)

        // B03-DN Cash Flow reconciliation: Mã 70 == B01-DN Mã 110
        assertTrue(
            "B03-DN closing cash (${bundleBefore.cashFlowStatement.closingCash}) must match B01-DN cash (${bundleBefore.balanceSheet.cashAndEquivalentsClosing})",
            bundleBefore.cashFlowStatement.matchesBalanceSheetCash
        )
        assertEquals(
            bundleBefore.balanceSheet.cashAndEquivalentsClosing,
            bundleBefore.cashFlowStatement.closingCash
        )

        // 2. Automated Period-End Closing (TK 911 + 20% CIT on TK 82111 -> TK 4212)
        val closingLines = AccountingEngine.generateClosingVoucherLines(
            accounts = accounts,
            vouchers = vouchers,
            fiscalYear = 2026L,
            period = ReportPeriod.FULL_YEAR,
            corporateTaxRate = 20.0
        )
        assertTrue(closingLines.isNotEmpty())
        assertTrue(closingLines.any { it.debitAccount == "82111" && it.creditAccount == "3334" && it.amount == 24_000_000L })
        assertTrue(closingLines.any { it.debitAccount == "911" && it.creditAccount == "4212" && it.amount == 96_000_000L })

        val closingVoucher = AccountingVoucher(
            id = "kc-2026",
            voucherNo = "KC-2026-001",
            voucherType = VoucherType.KC.name,
            voucherDate = "2026-12-31",
            description = "Kết chuyển cuối kỳ TT99",
            status = VoucherStatus.POSTED.name,
            totalAmount = closingLines.sumOf { it.amount },
            lines = closingLines
        )

        val bundleAfter = AccountingEngine.computeFullReportBundle(
            accounts = accounts,
            vouchers = vouchers + closingVoucher,
            fiscalYear = 2026L,
            period = ReportPeriod.FULL_YEAR
        )

        // After closing: No unclosed P&L accounts, B01 still balanced, B02 shows CIT 24M & Net Profit 96M, B03 still matches
        assertFalse(bundleAfter.hasUnclosedPnL)
        assertTrue(bundleAfter.balanceSheet.isBalanced)
        assertEquals(bundleAfter.balanceSheet.totalAssets, bundleAfter.balanceSheet.totalResources)
        assertEquals(700_000_000L, bundleAfter.incomeStatement.netRevenue)
        assertEquals(120_000_000L, bundleAfter.incomeStatement.profitBeforeTax)
        assertEquals(96_000_000L, bundleAfter.incomeStatement.netProfitAfterTax)
        assertTrue(bundleAfter.cashFlowStatement.matchesBalanceSheetCash)
    }

    @Test
    fun autoPostingEngine_generatesBalancedEntriesAndPartnerBalances() {
        val sale = AutoPostingEngine.generatePosting(
            operation = AutoOperationType.SALE_GOODS,
            paymentChannel = PaymentChannel.ON_CREDIT,
            baseAmount = 100_000_000L,
            vatRatePercent = 10,
            cogsAmount = 60_000_000L,
            partnerName = "Công ty A"
        )
        assertEquals(VoucherType.BH, sale.voucherType)
        assertEquals(10_000_000L, sale.vatAmount)
        assertEquals("", sale.cashFlowCode) // On credit -> no immediate cash movement
        assertEquals(3, sale.lines.size)
        assertEquals("131", sale.lines[0].debitAccount)
        assertEquals("5111", sale.lines[0].creditAccount)
        assertEquals("3331", sale.lines[1].creditAccount)
        assertEquals("632", sale.lines[2].debitAccount)
        assertEquals("156", sale.lines[2].creditAccount)

        val receipt = AutoPostingEngine.generatePosting(
            operation = AutoOperationType.CASH_RECEIPT_AR,
            paymentChannel = PaymentChannel.BANK_DEMAND,
            baseAmount = 50_000_000L,
            vatRatePercent = 0,
            cogsAmount = 0L,
            partnerName = "Công ty A"
        )
        assertEquals(VoucherType.BC, receipt.voucherType)
        assertEquals("01", receipt.cashFlowCode)
        assertEquals("1121", receipt.lines[0].debitAccount)
        assertEquals("131", receipt.lines[0].creditAccount)

        val partner = BusinessPartner(
            id = "kh1",
            partnerCode = "KH001",
            name = "Công ty A",
            partnerType = PartnerType.CUSTOMER.name
        )
        val vouchers = listOf(
            AccountingVoucher(
                voucherNo = "BH-001",
                voucherType = sale.voucherType.name,
                voucherDate = "2026-04-01",
                partnerName = "Công ty A",
                status = VoucherStatus.POSTED.name,
                totalAmount = sale.grandTotal,
                lines = sale.lines
            ),
            AccountingVoucher(
                voucherNo = "BC-001",
                voucherType = receipt.voucherType.name,
                voucherDate = "2026-04-05",
                partnerName = "Công ty A",
                status = VoucherStatus.POSTED.name,
                totalAmount = receipt.grandTotal,
                lines = receipt.lines
            )
        )
        val debt = AutoPostingEngine.computePartnerDebtSummaries(listOf(partner), vouchers).first()
        // Sold 100M + 10M VAT on credit = 110M AR, collected 50M -> 60M remaining AR
        assertEquals(60_000_000L, debt.receivableBalance131)
        assertEquals(0L, debt.payableBalance331)
        assertEquals(2, debt.voucherCount)
    }
}
