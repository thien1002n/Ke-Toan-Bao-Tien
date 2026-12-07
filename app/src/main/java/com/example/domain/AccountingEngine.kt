package com.example.domain

import com.example.data.model.AccountNature
import com.example.data.model.AccountingVoucher
import com.example.data.model.BalanceSheetReport
import com.example.data.model.CashFlowStatementReport
import com.example.data.model.CompanyProfile
import com.example.data.model.FinancialReportBundle
import com.example.data.model.GeneralLedgerEntry
import com.example.data.model.GeneralLedgerReport
import com.example.data.model.IncomeStatementReport
import com.example.data.model.JournalLine
import com.example.data.model.LedgerAccount
import com.example.data.model.ReportPeriod
import com.example.data.model.StatementDrilldownItem
import com.example.data.model.StatementLineItem
import com.example.data.model.TrialBalanceRow
import com.example.data.model.TrialBalanceSummary
import com.example.data.model.VoucherStatus
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Pure deterministic General Accounting Engine compliant with Circular 99/2025/TT-BTC
 * (Ministry of Finance of Vietnam, effective 01/01/2026).
 *
 * Computes:
 * 1. Trial Balance (Bảng cân đối số phát sinh)
 * 2. General Ledger (Sổ cái chi tiết theo tài khoản đối ứng)
 * 3. Income Statement — Form B02-DN (Báo cáo kết quả hoạt động kinh doanh)
 * 4. Statement of Financial Position — Form B01-DN (Báo cáo tình hình tài chính / Bảng cân đối kế toán)
 * 5. Statement of Cash Flows — Form B03-DN (Báo cáo lưu chuyển tiền tệ - Phương pháp trực tiếp)
 * 6. Automated Period-End Closing Entries (Kết chuyển cuối kỳ TK 911 & Thuế TNDN TK 82111)
 */
object AccountingEngine {

    private data class CodeAccumulator(
        val code: String,
        val name: String,
        val accountClass: Int,
        val nature: AccountNature,
        val tt99Note: String,
        var openingDebit: Long = 0L,
        var openingCredit: Long = 0L,
        var periodDebit: Long = 0L,
        var periodCredit: Long = 0L
    ) {
        val openingNetDebit: Long get() = openingDebit - openingCredit
        val closingNetDebit: Long get() = (openingDebit + periodDebit) - (openingCredit + periodCredit)
        val closingDebit: Long get() = if (closingNetDebit > 0L) closingNetDebit else 0L
        val closingCredit: Long get() = if (closingNetDebit < 0L) -closingNetDebit else 0L
    }

    fun isCashEquivalentAccount(code: String): Boolean =
        code.startsWith("111") || code.startsWith("112") || code.startsWith("113") || code.startsWith("1281")

    private fun formatDateVi(isoDate: String): String {
        val parts = isoDate.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else isoDate
    }

    fun computeFullReportBundle(
        accounts: List<LedgerAccount>,
        vouchers: List<AccountingVoucher>,
        fiscalYear: Long,
        period: ReportPeriod
    ): FinancialReportBundle {
        val startDate = period.startDate(fiscalYear)
        val endDate = period.endDate(fiscalYear)

        val postedInYear = vouchers.filter {
            it.resolvedStatus() == VoucherStatus.POSTED &&
                it.voucherDate.startsWith(fiscalYear.toString())
        }
        val draftCount = vouchers.count {
            it.resolvedStatus() == VoucherStatus.DRAFT &&
                it.voucherDate >= startDate && it.voucherDate <= endDate
        }
        val priorPeriodPosted = postedInYear.filter { it.voucherDate < startDate }
        val currentPeriodPosted = postedInYear.filter { it.voucherDate in startDate..endDate }

        val accumulators = buildAccumulators(accounts, priorPeriodPosted, currentPeriodPosted)
        val trialBalance = buildTrialBalance(accumulators)
        val incomeStatement = computeIncomeStatementB02(currentPeriodPosted)
        val balanceSheet = computeBalanceSheetB01(accumulators, accounts, priorPeriodPosted, currentPeriodPosted)
        val cashFlow = computeCashFlowB03(accumulators, currentPeriodPosted, balanceSheet.cashAndEquivalentsClosing)

        val hasUnclosedPnL = accumulators.values
            .filter { it.accountClass in 5..9 }
            .any { it.closingNetDebit != 0L }

        return FinancialReportBundle(
            trialBalance = trialBalance,
            balanceSheet = balanceSheet,
            incomeStatement = incomeStatement,
            cashFlowStatement = cashFlow,
            postedVoucherCount = currentPeriodPosted.size,
            draftVoucherCount = draftCount,
            hasUnclosedPnL = hasUnclosedPnL
        )
    }

    private fun buildAccumulators(
        accounts: List<LedgerAccount>,
        priorPeriodPosted: List<AccountingVoucher>,
        currentPeriodPosted: List<AccountingVoucher>
    ): Map<String, CodeAccumulator> {
        val map = linkedMapOf<String, CodeAccumulator>()

        accounts.sortedBy { it.code }.forEach { acc ->
            map[acc.code] = CodeAccumulator(
                code = acc.code,
                name = acc.name,
                accountClass = acc.accountClass.toInt().coerceIn(1, 9),
                nature = acc.resolvedNature(),
                tt99Note = acc.tt99Note,
                openingDebit = acc.openingDebit,
                openingCredit = acc.openingCredit
            )
        }

        fun ensureAcc(code: String): CodeAccumulator {
            val clean = code.trim()
            return map.getOrPut(clean) {
                val cls = clean.firstOrNull()?.digitToIntOrNull()?.coerceIn(1, 9) ?: 1
                CodeAccumulator(
                    code = clean,
                    name = "Tài khoản $clean",
                    accountClass = cls,
                    nature = if (cls in listOf(1, 2, 6, 8)) AccountNature.DEBIT else AccountNature.CREDIT,
                    tt99Note = ""
                )
            }
        }

        // Roll prior-period transactions in the same fiscal year into the opening balance of the selected period
        priorPeriodPosted.forEach { voucher ->
            voucher.lines.forEach { line ->
                if (line.amount > 0L) {
                    val dAcc = ensureAcc(line.debitAccount)
                    val cAcc = ensureAcc(line.creditAccount)
                    val dNet = (dAcc.openingDebit - dAcc.openingCredit) + line.amount
                    dAcc.openingDebit = if (dNet > 0L) dNet else 0L
                    dAcc.openingCredit = if (dNet < 0L) -dNet else 0L

                    val cNet = (cAcc.openingDebit - cAcc.openingCredit) - line.amount
                    cAcc.openingDebit = if (cNet > 0L) cNet else 0L
                    cAcc.openingCredit = if (cNet < 0L) -cNet else 0L
                }
            }
        }

        // Accumulate current-period postings
        currentPeriodPosted.forEach { voucher ->
            voucher.lines.forEach { line ->
                if (line.amount > 0L) {
                    ensureAcc(line.debitAccount).periodDebit += line.amount
                    ensureAcc(line.creditAccount).periodCredit += line.amount
                }
            }
        }

        return map
    }

    private fun buildTrialBalance(accumulators: Map<String, CodeAccumulator>): TrialBalanceSummary {
        val rows = accumulators.values
            .sortedBy { it.code }
            .map { acc ->
                TrialBalanceRow(
                    accountCode = acc.code,
                    accountName = acc.name,
                    accountClass = acc.accountClass,
                    openingDebit = acc.openingDebit,
                    openingCredit = acc.openingCredit,
                    periodDebit = acc.periodDebit,
                    periodCredit = acc.periodCredit,
                    closingDebit = acc.closingDebit,
                    closingCredit = acc.closingCredit,
                    tt99Note = acc.tt99Note
                )
            }

        return TrialBalanceSummary(
            rows = rows,
            totalOpeningDebit = rows.sumOf { it.openingDebit },
            totalOpeningCredit = rows.sumOf { it.openingCredit },
            totalPeriodDebit = rows.sumOf { it.periodDebit },
            totalPeriodCredit = rows.sumOf { it.periodCredit },
            totalClosingDebit = rows.sumOf { it.closingDebit },
            totalClosingCredit = rows.sumOf { it.closingCredit }
        )
    }

    /**
     * Computes General Ledger (Sổ Cái) for a chosen account prefix (e.g. "112" includes "1121", "1122").
     */
    fun computeGeneralLedger(
        accountCode: String,
        accounts: List<LedgerAccount>,
        vouchers: List<AccountingVoucher>,
        fiscalYear: Long,
        period: ReportPeriod
    ): GeneralLedgerReport {
        val startDate = period.startDate(fiscalYear)
        val endDate = period.endDate(fiscalYear)
        val accountName = accounts.firstOrNull { it.code == accountCode }?.name ?: "Tài khoản $accountCode"

        val matchingAccounts = accounts.filter { it.code == accountCode || it.code.startsWith(accountCode) }
        var openingNet = matchingAccounts.sumOf { it.openingDebit - it.openingCredit }

        val postedInYear = vouchers
            .filter { it.resolvedStatus() == VoucherStatus.POSTED && it.voucherDate.startsWith(fiscalYear.toString()) }
            .sortedWith(compareBy<AccountingVoucher> { it.voucherDate }.thenBy { it.voucherNo })

        // Prior period roll-forward
        postedInYear.filter { it.voucherDate < startDate }.forEach { voucher ->
            voucher.lines.forEach { line ->
                val matchesDebit = line.debitAccount == accountCode || line.debitAccount.startsWith(accountCode)
                val matchesCredit = line.creditAccount == accountCode || line.creditAccount.startsWith(accountCode)
                if (matchesDebit && !matchesCredit) openingNet += line.amount
                if (matchesCredit && !matchesDebit) openingNet -= line.amount
            }
        }

        val openingDebit = if (openingNet > 0L) openingNet else 0L
        val openingCredit = if (openingNet < 0L) -openingNet else 0L

        var runningNet = openingNet
        var totalDebit = 0L
        var totalCredit = 0L
        val entries = mutableListOf<GeneralLedgerEntry>()

        postedInYear.filter { it.voucherDate in startDate..endDate }.forEach { voucher ->
            voucher.lines.forEach { line ->
                val matchesDebit = line.debitAccount == accountCode || line.debitAccount.startsWith(accountCode)
                val matchesCredit = line.creditAccount == accountCode || line.creditAccount.startsWith(accountCode)
                if (matchesDebit && line.amount > 0L) {
                    runningNet += line.amount
                    totalDebit += line.amount
                    entries.add(
                        GeneralLedgerEntry(
                            voucherId = voucher.id,
                            voucherNo = voucher.voucherNo,
                            voucherDate = voucher.voucherDate,
                            description = line.lineNote.ifBlank { voucher.description },
                            partnerName = voucher.partnerName,
                            correspondentAccount = line.creditAccount,
                            debitAmount = line.amount,
                            creditAmount = 0L,
                            runningNetBalance = runningNet
                        )
                    )
                }
                if (matchesCredit && line.amount > 0L) {
                    runningNet -= line.amount
                    totalCredit += line.amount
                    entries.add(
                        GeneralLedgerEntry(
                            voucherId = voucher.id,
                            voucherNo = voucher.voucherNo,
                            voucherDate = voucher.voucherDate,
                            description = line.lineNote.ifBlank { voucher.description },
                            partnerName = voucher.partnerName,
                            correspondentAccount = line.debitAccount,
                            debitAmount = 0L,
                            creditAmount = line.amount,
                            runningNetBalance = runningNet
                        )
                    )
                }
            }
        }

        val closingDebit = if (runningNet > 0L) runningNet else 0L
        val closingCredit = if (runningNet < 0L) -runningNet else 0L

        return GeneralLedgerReport(
            accountCode = accountCode,
            accountName = accountName,
            openingDebit = openingDebit,
            openingCredit = openingCredit,
            entries = entries,
            totalPeriodDebit = totalDebit,
            totalPeriodCredit = totalCredit,
            closingDebit = closingDebit,
            closingCredit = closingCredit
        )
    }

    /**
     * Báo cáo kết quả hoạt động kinh doanh — Mẫu số B02-DN (Thông tư 99/2025/TT-BTC).
     * Excludes closing transfers to/from TK 911 so figures are accurate both BEFORE and AFTER closing.
     */
    private fun computeIncomeStatementB02(
        periodVouchers: List<AccountingVoucher>
    ): IncomeStatementReport {
        val drilldowns = mutableMapOf<String, MutableList<StatementDrilldownItem>>()

        fun addDrill(code: String, voucher: AccountingVoucher, line: JournalLine, signedAmount: Long) {
            if (signedAmount == 0L) return
            drilldowns.getOrPut(code) { mutableListOf() }.add(
                StatementDrilldownItem(
                    label = line.lineNote.ifBlank { voucher.description },
                    reference = "${voucher.voucherNo} (${formatDateVi(voucher.voucherDate)}) • Nợ ${line.debitAccount}/Có ${line.creditAccount}",
                    amount = signedAmount
                )
            )
        }

        fun netCreditExcluding911(prefix: String, targetCode: String, excludeCorrPrefix: String? = null): Long {
            var total = 0L
            periodVouchers.forEach { v ->
                v.lines.forEach { l ->
                    val debitIs911 = l.debitAccount.startsWith("911")
                    val creditIs911 = l.creditAccount.startsWith("911")
                    val excludedCorr = excludeCorrPrefix != null &&
                        (l.debitAccount.startsWith(excludeCorrPrefix) || l.creditAccount.startsWith(excludeCorrPrefix))
                    if (!debitIs911 && !creditIs911 && !excludedCorr) {
                        if (l.creditAccount.startsWith(prefix)) {
                            total += l.amount
                            addDrill(targetCode, v, l, l.amount)
                        } else if (l.debitAccount.startsWith(prefix)) {
                            total -= l.amount
                            addDrill(targetCode, v, l, -l.amount)
                        }
                    }
                }
            }
            return total
        }

        fun netDebitExcluding911(prefix: String, targetCode: String, excludeCorrPrefix: String? = null): Long {
            var total = 0L
            periodVouchers.forEach { v ->
                v.lines.forEach { l ->
                    val debitIs911 = l.debitAccount.startsWith("911")
                    val creditIs911 = l.creditAccount.startsWith("911")
                    val excludedCorr = excludeCorrPrefix != null &&
                        (l.debitAccount.startsWith(excludeCorrPrefix) || l.creditAccount.startsWith(excludeCorrPrefix))
                    if (!debitIs911 && !creditIs911 && !excludedCorr) {
                        if (l.debitAccount.startsWith(prefix)) {
                            total += l.amount
                            addDrill(targetCode, v, l, l.amount)
                        } else if (l.creditAccount.startsWith(prefix)) {
                            total -= l.amount
                            addDrill(targetCode, v, l, -l.amount)
                        }
                    }
                }
            }
            return total
        }

        val m01 = netCreditExcluding911("511", "01", excludeCorrPrefix = "521")
        val m02 = netDebitExcluding911("521", "02", excludeCorrPrefix = "511")
        val m10 = m01 - m02
        val m11 = netDebitExcluding911("632", "11")
        val m20 = m10 - m11
        val m21 = netCreditExcluding911("515", "21")
        val m22 = netDebitExcluding911("635", "22")

        // Mã 23: Trong đó Chi phí lãi vay (TK 635 có từ khóa 'lãi vay' hoặc tiểu khoản 6351)
        var m23 = 0L
        periodVouchers.forEach { v ->
            v.lines.forEach { l ->
                if (!l.debitAccount.startsWith("911") && !l.creditAccount.startsWith("911") && l.debitAccount.startsWith("635")) {
                    val combinedText = "${v.description} ${l.lineNote}".lowercase()
                    if (l.debitAccount == "6351" || combinedText.contains("lãi vay") || combinedText.contains("lai vay")) {
                        m23 += l.amount
                        addDrill("23", v, l, l.amount)
                    }
                }
            }
        }

        val m25 = netDebitExcluding911("641", "25")
        val m26 = netDebitExcluding911("642", "26")
        val m30 = m20 + (m21 - m22) - (m25 + m26)
        val m31 = netCreditExcluding911("711", "31")
        val m32 = netDebitExcluding911("811", "32")
        val m40 = m31 - m32
        val m50 = m30 + m40

        // Circular 99 CIT split: 82111 (Standard CIT) + 82112 (Global Minimum Tax Pillar 2) + generic 8211
        val m51Standard = netDebitExcluding911("82111", "51.1")
        val m51Pillar2 = netDebitExcluding911("82112", "51.2")
        var m51Generic = 0L
        periodVouchers.forEach { v ->
            v.lines.forEach { l ->
                if (!l.debitAccount.startsWith("911") && !l.creditAccount.startsWith("911")) {
                    if (l.debitAccount == "8211" || l.debitAccount == "821") {
                        m51Generic += l.amount
                        addDrill("51", v, l, l.amount)
                    } else if (l.creditAccount == "8211" || l.creditAccount == "821") {
                        m51Generic -= l.amount
                        addDrill("51", v, l, -l.amount)
                    }
                }
            }
        }
        val m51 = m51Standard + m51Pillar2 + m51Generic
        val m52 = netDebitExcluding911("8212", "52")
        val m60 = m50 - m51 - m52

        val lines = listOf(
            StatementLineItem("01", "1. Doanh thu bán hàng và cung cấp dịch vụ", m01, 0L, "Phát sinh Có TK 511 (đối ứng ≠ 911, 521)", drilldown = drilldowns["01"].orEmpty()),
            StatementLineItem("02", "2. Các khoản giảm trừ doanh thu", m02, 0L, "Phát sinh Nợ TK 521 (5211, 5212, 5213)", drilldown = drilldowns["02"].orEmpty()),
            StatementLineItem("10", "3. Doanh thu thuần về bán hàng và CCDV", m10, 0L, "Mã 10 = Mã 01 - Mã 02", isSubTotal = true),
            StatementLineItem("11", "4. Giá vốn hàng bán", m11, 0L, "Phát sinh Nợ TK 632 - Phát sinh Có TK 632 (đối ứng ≠ 911)", drilldown = drilldowns["11"].orEmpty()),
            StatementLineItem("20", "5. Lợi nhuận gộp về bán hàng và CCDV", m20, 0L, "Mã 20 = Mã 10 - Mã 11", isSubTotal = true),
            StatementLineItem("21", "6. Doanh thu hoạt động tài chính", m21, 0L, "Phát sinh Có TK 515 (đối ứng ≠ 911)", drilldown = drilldowns["21"].orEmpty()),
            StatementLineItem("22", "7. Chi phí tài chính", m22, 0L, "Phát sinh Nợ TK 635 (đối ứng ≠ 911)", drilldown = drilldowns["22"].orEmpty()),
            StatementLineItem("23", "   - Trong đó: Chi phí lãi vay", m23, 0L, "Chi tiết TK 635 (chi phí lãi vay)", indentLevel = 1, drilldown = drilldowns["23"].orEmpty()),
            StatementLineItem("25", "8. Chi phí bán hàng", m25, 0L, "Phát sinh Nợ TK 641 (đối ứng ≠ 911)", drilldown = drilldowns["25"].orEmpty()),
            StatementLineItem("26", "9. Chi phí quản lý doanh nghiệp", m26, 0L, "Phát sinh Nợ TK 642 (đối ứng ≠ 911)", drilldown = drilldowns["26"].orEmpty()),
            StatementLineItem("30", "10. Lợi nhuận thuần từ hoạt động kinh doanh", m30, 0L, "Mã 30 = Mã 20 + (Mã 21 - Mã 22) - (Mã 25 + Mã 26)", isSubTotal = true),
            StatementLineItem("31", "11. Thu nhập khác", m31, 0L, "Phát sinh Có TK 711 (đối ứng ≠ 911)", drilldown = drilldowns["31"].orEmpty()),
            StatementLineItem("32", "12. Chi phí khác", m32, 0L, "Phát sinh Nợ TK 811 (đối ứng ≠ 911)", drilldown = drilldowns["32"].orEmpty()),
            StatementLineItem("40", "13. Lợi nhuận khác", m40, 0L, "Mã 40 = Mã 31 - Mã 32", isSubTotal = true),
            StatementLineItem("50", "14. Tổng lợi nhuận kế toán trước thuế", m50, 0L, "Mã 50 = Mã 30 + Mã 40", isMajorTotal = true),
            StatementLineItem("51", "15. Chi phí thuế TNDN hiện hành", m51, 0L, "Phát sinh Nợ TK 8211 (gồm TK 82111 + TK 82112 theo TT99)", tt99Highlight = "TT99 tách 82111 & 82112", drilldown = (drilldowns["51"].orEmpty() + drilldowns["51.1"].orEmpty() + drilldowns["51.2"].orEmpty())),
            StatementLineItem("51.1", "   - Thuế TNDN hiện hành theo Luật thuế TNDN", m51Standard + m51Generic, 0L, "TK 82111 (hoặc 8211)", indentLevel = 1, drilldown = drilldowns["51.1"].orEmpty()),
            StatementLineItem("51.2", "   - Thuế TNDN bổ sung (Thuế tối thiểu toàn cầu)", m51Pillar2, 0L, "TK 82112 — Thuế tối thiểu toàn cầu (Mới TT99)", indentLevel = 1, tt99Highlight = "Mới TT99", drilldown = drilldowns["51.2"].orEmpty()),
            StatementLineItem("52", "16. Chi phí thuế TNDN hoãn lại", m52, 0L, "Phát sinh Nợ TK 8212 - Phát sinh Có TK 8212", drilldown = drilldowns["52"].orEmpty()),
            StatementLineItem("60", "17. Lợi nhuận sau thuế thu nhập doanh nghiệp", m60, 0L, "Mã 60 = Mã 50 - Mã 51 - Mã 52", isMajorTotal = true)
        )

        return IncomeStatementReport(
            lines = lines,
            grossRevenue = m01,
            netRevenue = m10,
            costOfGoodsSold = m11,
            grossProfit = m20,
            operatingExpenses = m25 + m26,
            profitBeforeTax = m50,
            corporateIncomeTax = m51 + m52,
            netProfitAfterTax = m60
        )
    }

    /**
     * Báo cáo tình hình tài chính (Bảng cân đối kế toán) — Mẫu số B01-DN (Thông tư 99/2025/TT-BTC).
     * Guarantees exact accounting identity: Total Assets (Mã 270) == Total Resources (Mã 440),
     * including unclosed P&L (5xx..9xx) seamlessly bridged into Mã 421b before closing.
     */
    private fun computeBalanceSheetB01(
        accumulators: Map<String, CodeAccumulator>,
        accounts: List<LedgerAccount>,
        priorPeriodPosted: List<AccountingVoucher>,
        currentPeriodPosted: List<AccountingVoucher>
    ): BalanceSheetReport {
        // Compute per-partner sub-balances for dual-nature accounts 131 & 331
        val partner131Opening = computePartnerBuckets("131", accounts, priorPeriodPosted)
        val partner131Closing = computePartnerBuckets("131", accounts, priorPeriodPosted + currentPeriodPosted)
        val partner331Opening = computePartnerBuckets("331", accounts, priorPeriodPosted)
        val partner331Closing = computePartnerBuckets("331", accounts, priorPeriodPosted + currentPeriodPosted)

        fun sumNetDebit(predicate: (String) -> Boolean, useOpening: Boolean): Long =
            accumulators.values.filter { predicate(it.code) }.sumOf {
                if (useOpening) it.openingNetDebit else it.closingNetDebit
            }

        fun sumNetCredit(predicate: (String) -> Boolean, useOpening: Boolean): Long =
            -sumNetDebit(predicate, useOpening)

        fun drillFor(predicate: (String) -> Boolean, invertSign: Boolean = false): List<StatementDrilldownItem> =
            accumulators.values
                .filter { predicate(it.code) && it.closingNetDebit != 0L }
                .sortedBy { it.code }
                .map { acc ->
                    val amount = if (invertSign) -acc.closingNetDebit else acc.closingNetDebit
                    StatementDrilldownItem(
                        label = "${acc.code} — ${acc.name}",
                        reference = if (acc.closingNetDebit >= 0) "Dư Nợ cuối kỳ" else "Dư Có cuối kỳ",
                        amount = amount
                    )
                }

        // Unclosed P&L (Classes 5..9): Credit > Debit => positive profit added to Equity 421b
        val unclosedPnLOpening = sumNetCredit({ c -> c.firstOrNull() in '5'..'9' }, true)
        val unclosedPnLClosing = sumNetCredit({ c -> c.firstOrNull() in '5'..'9' }, false)

        // --- A. TÀI SẢN NGẮN HẠN (100) ---
        val p111: (String) -> Boolean = { it.startsWith("111") || it.startsWith("112") || it.startsWith("113") }
        val p112: (String) -> Boolean = { it.startsWith("1281") }
        val m111C = sumNetDebit(p111, false); val m111O = sumNetDebit(p111, true)
        val m112C = sumNetDebit(p112, false); val m112O = sumNetDebit(p112, true)
        val m110C = m111C + m112C; val m110O = m111O + m112O

        val p121: (String) -> Boolean = { it.startsWith("121") }
        val p122: (String) -> Boolean = { it.startsWith("2291") }
        val p123: (String) -> Boolean = { it.startsWith("128") && !it.startsWith("1281") }
        val m121C = sumNetDebit(p121, false); val m121O = sumNetDebit(p121, true)
        val m122C = sumNetDebit(p122, false); val m122O = sumNetDebit(p122, true) // Contra-asset: credit => negative
        val m123C = sumNetDebit(p123, false); val m123O = sumNetDebit(p123, true)
        val m120C = m121C + m122C + m123C; val m120O = m121O + m122O + m123O

        val m131C = partner131Closing.first; val m131O = partner131Opening.first
        val m132C = partner331Closing.first; val m132O = partner331Opening.first
        val p136: (String) -> Boolean = { it.startsWith("136") || it.startsWith("138") || it.startsWith("141") || it.startsWith("244") }
        val p137: (String) -> Boolean = { it.startsWith("2293") }
        val raw136C = sumNetDebit(p136, false); val raw136O = sumNetDebit(p136, true)
        val m136C = if (raw136C > 0L) raw136C else 0L
        val m136O = if (raw136O > 0L) raw136O else 0L
        val extraCredit136C = if (raw136C < 0L) -raw136C else 0L
        val extraCredit136O = if (raw136O < 0L) -raw136O else 0L
        val m137C = sumNetDebit(p137, false); val m137O = sumNetDebit(p137, true)
        val m130C = m131C + m132C + m136C + m137C; val m130O = m131O + m132O + m136O + m137O

        val p141: (String) -> Boolean = { c ->
            c.startsWith("151") || c.startsWith("152") || c.startsWith("153") || c.startsWith("154") ||
                c.startsWith("155") || c.startsWith("156") || c.startsWith("157") || c.startsWith("158")
        }
        val p149: (String) -> Boolean = { it.startsWith("2294") }
        val m141C = sumNetDebit(p141, false); val m141O = sumNetDebit(p141, true)
        val m149C = sumNetDebit(p149, false); val m149O = sumNetDebit(p149, true)
        val m140C = m141C + m149C; val m140O = m141O + m149O

        val p151: (String) -> Boolean = { it.startsWith("242") }
        val p152: (String) -> Boolean = { it.startsWith("133") }
        val p333: (String) -> Boolean = { it.startsWith("333") }
        val raw333C = sumNetDebit(p333, false); val raw333O = sumNetDebit(p333, true)
        val m151C = sumNetDebit(p151, false); val m151O = sumNetDebit(p151, true)
        val m152C = sumNetDebit(p152, false); val m152O = sumNetDebit(p152, true)
        val m153C = if (raw333C > 0L) raw333C else 0L; val m153O = if (raw333O > 0L) raw333O else 0L
        val m313C = if (raw333C < 0L) -raw333C else 0L; val m313O = if (raw333O < 0L) -raw333O else 0L

        // Catch-all for any custom Class 1 accounts not explicitly mapped above
        val p155: (String) -> Boolean = { c ->
            c.startsWith("1") && !p111(c) && !p112(c) && !p121(c) && !p123(c) &&
                !c.startsWith("131") && !p136(c) && !p141(c) && !p152(c)
        }
        val m155C = sumNetDebit(p155, false); val m155O = sumNetDebit(p155, true)
        val m150C = m151C + m152C + m153C + m155C; val m150O = m151O + m152O + m153O + m155O
        val m100C = m110C + m120C + m130C + m140C + m150C
        val m100O = m110O + m120O + m130O + m140O + m150O

        // --- B. TÀI SẢN DÀI HẠN (200) ---
        val p222: (String) -> Boolean = { it.startsWith("211") }
        val p223: (String) -> Boolean = { it == "214" || it.startsWith("2141") }
        val m222C = sumNetDebit(p222, false); val m222O = sumNetDebit(p222, true)
        val m223C = sumNetDebit(p223, false); val m223O = sumNetDebit(p223, true)
        val m221C = m222C + m223C; val m221O = m222O + m223O

        val p224: (String) -> Boolean = { it.startsWith("212") || it.startsWith("2142") }
        val p227: (String) -> Boolean = { it.startsWith("213") || it.startsWith("2143") }
        val m224C = sumNetDebit(p224, false); val m224O = sumNetDebit(p224, true)
        val m227C = sumNetDebit(p227, false); val m227O = sumNetDebit(p227, true)
        val m220C = m221C + m224C + m227C; val m220O = m221O + m224O + m227O

        // Circular 99: Biological Assets (Tài sản sinh học TK 215 & Dự phòng TK 2295)
        val p236: (String) -> Boolean = { it.startsWith("215") }
        val p237: (String) -> Boolean = { it.startsWith("2295") }
        val m236C = sumNetDebit(p236, false); val m236O = sumNetDebit(p236, true)
        val m237C = sumNetDebit(p237, false); val m237O = sumNetDebit(p237, true)
        val m235C = m236C + m237C; val m235O = m236O + m237O

        val p230: (String) -> Boolean = { it.startsWith("217") || it.startsWith("2147") }
        val p240: (String) -> Boolean = { it.startsWith("241") }
        val p250: (String) -> Boolean = { it.startsWith("221") || it.startsWith("222") || it.startsWith("228") || it.startsWith("2292") }
        val p260: (String) -> Boolean = { c ->
            c.startsWith("2") && !p222(c) && !p223(c) && !p224(c) && !p227(c) &&
                !p236(c) && !p237(c) && !p230(c) && !p240(c) && !p250(c) &&
                !p122(c) && !p137(c) && !p149(c) && !p151(c) && !c.startsWith("244")
        }
        val m230C = sumNetDebit(p230, false); val m230O = sumNetDebit(p230, true)
        val m240C = sumNetDebit(p240, false); val m240O = sumNetDebit(p240, true)
        val m250C = sumNetDebit(p250, false); val m250O = sumNetDebit(p250, true)
        val m260C = sumNetDebit(p260, false); val m260O = sumNetDebit(p260, true)

        val m200C = m220C + m235C + m230C + m240C + m250C + m260C
        val m200O = m220O + m235O + m230O + m240O + m250O + m260O

        val m270C = m100C + m200C
        val m270O = m100O + m200O

        // --- C. NỢ PHẢI TRẢ (300) ---
        val m311C = partner331Closing.second; val m311O = partner331Opening.second
        val m312C = partner131Closing.second; val m312O = partner131Opening.second
        val p314: (String) -> Boolean = { it.startsWith("334") }
        val p315: (String) -> Boolean = { it.startsWith("335") }
        val p318: (String) -> Boolean = { it.startsWith("3387") }
        val p320: (String) -> Boolean = { it.startsWith("341") || it.startsWith("343") }
        val p321: (String) -> Boolean = { it.startsWith("352") }
        val p322: (String) -> Boolean = { it.startsWith("353") }
        val p341: (String) -> Boolean = { it.startsWith("347") }
        val p343: (String) -> Boolean = { it.startsWith("356") }
        val p319: (String) -> Boolean = { c ->
            c.startsWith("3") && !c.startsWith("331") && !p333(c) && !p314(c) &&
                !p315(c) && !p318(c) && !p320(c) && !p321(c) && !p322(c) && !p341(c) && !p343(c)
        }

        val m314C = sumNetCredit(p314, false); val m314O = sumNetCredit(p314, true)
        val m315C = sumNetCredit(p315, false); val m315O = sumNetCredit(p315, true)
        val m318C = sumNetCredit(p318, false); val m318O = sumNetCredit(p318, true)
        val m319C = sumNetCredit(p319, false) + extraCredit136C; val m319O = sumNetCredit(p319, true) + extraCredit136O
        val m320C = sumNetCredit(p320, false); val m320O = sumNetCredit(p320, true)
        val m321C = sumNetCredit(p321, false); val m321O = sumNetCredit(p321, true)
        val m322C = sumNetCredit(p322, false); val m322O = sumNetCredit(p322, true)
        val m310C = m311C + m312C + m313C + m314C + m315C + m318C + m319C + m320C + m321C + m322C
        val m310O = m311O + m312O + m313O + m314O + m315O + m318O + m319O + m320O + m321O + m322O

        val m341C = sumNetCredit(p341, false); val m341O = sumNetCredit(p341, true)
        val m343C = sumNetCredit(p343, false); val m343O = sumNetCredit(p343, true)
        val m330C = m341C + m343C; val m330O = m341O + m343O
        val m300C = m310C + m330C; val m300O = m310O + m330O

        // --- D. VỐN CHỦ SỞ HỮU (400) ---
        val p411: (String) -> Boolean = { it == "411" || it.startsWith("4111") }
        val p412: (String) -> Boolean = { it.startsWith("4112") }
        val p414: (String) -> Boolean = { it.startsWith("4118") }
        val p415: (String) -> Boolean = { it.startsWith("419") }
        val p416: (String) -> Boolean = { it.startsWith("412") }
        val p417: (String) -> Boolean = { it.startsWith("413") }
        val p418: (String) -> Boolean = { it.startsWith("414") }
        val p421a: (String) -> Boolean = { it.startsWith("4211") }
        val p421b: (String) -> Boolean = { it == "421" || it.startsWith("4212") }
        val p420: (String) -> Boolean = { c ->
            c.startsWith("4") && !p411(c) && !p412(c) && !p414(c) && !p415(c) &&
                !p416(c) && !p417(c) && !p418(c) && !p421a(c) && !p421b(c)
        }

        val m411C = sumNetCredit(p411, false); val m411O = sumNetCredit(p411, true)
        val m412C = sumNetCredit(p412, false); val m412O = sumNetCredit(p412, true)
        val m414C = sumNetCredit(p414, false); val m414O = sumNetCredit(p414, true)
        val m415C = sumNetCredit(p415, false); val m415O = sumNetCredit(p415, true) // Debit => negative
        val m416C = sumNetCredit(p416, false); val m416O = sumNetCredit(p416, true)
        val m417C = sumNetCredit(p417, false); val m417O = sumNetCredit(p417, true)
        val m418C = sumNetCredit(p418, false); val m418O = sumNetCredit(p418, true)
        val m420C = sumNetCredit(p420, false); val m420O = sumNetCredit(p420, true)
        val m421aC = sumNetCredit(p421a, false); val m421aO = sumNetCredit(p421a, true)
        val m421bC = sumNetCredit(p421b, false) + unclosedPnLClosing
        val m421bO = sumNetCredit(p421b, true) + unclosedPnLOpening
        val m421C = m421aC + m421bC; val m421O = m421aO + m421bO

        val m400C = m411C + m412C + m414C + m415C + m416C + m417C + m418C + m420C + m421C
        val m400O = m411O + m412O + m414O + m415O + m416O + m417O + m418O + m420O + m421O

        val m440C = m300C + m400C
        val m440O = m300O + m400O

        val lines = listOf(
            StatementLineItem("100", "A. TÀI SẢN NGẮN HẠN", m100C, m100O, "Mã 100 = 110 + 120 + 130 + 140 + 150", isSectionHeader = true),
            StatementLineItem("110", "I. Tiền và các khoản tương đương tiền", m110C, m110O, "Mã 110 = 111 + 112 (Khớp B03-DN Mã 70)", isSubTotal = true),
            StatementLineItem("111", "1. Tiền (Tiền mặt & Tiền gửi không kỳ hạn)", m111C, m111O, "Dư Nợ TK 111 + TK 112 (Tiền gửi không kỳ hạn - TT99) + TK 113", indentLevel = 1, tt99Highlight = "TK 112 TT99", drilldown = drillFor(p111)),
            StatementLineItem("112", "2. Các khoản tương đương tiền", m112C, m112O, "Dư Nợ TK 1281 (Tiền gửi kỳ hạn ≤ 3 tháng)", indentLevel = 1, drilldown = drillFor(p112)),
            StatementLineItem("120", "II. Đầu tư tài chính ngắn hạn", m120C, m120O, "Mã 120 = 121 + 122 + 123", isSubTotal = true),
            StatementLineItem("121", "1. Chứng khoán kinh doanh", m121C, m121O, "Dư Nợ TK 121", indentLevel = 1, drilldown = drillFor(p121)),
            StatementLineItem("122", "2. Dự phòng giảm giá CKKD (*)", m122C, m122O, "Số âm: - Dư Có TK 2291", indentLevel = 1, drilldown = drillFor(p122)),
            StatementLineItem("123", "3. Đầu tư nắm giữ đến ngày đáo hạn", m123C, m123O, "Dư Nợ TK 1282 + TK 1283", indentLevel = 1, drilldown = drillFor(p123)),
            StatementLineItem("130", "III. Các khoản phải thu ngắn hạn", m130C, m130O, "Mã 130 = 131 + 132 + 136 + 137", isSubTotal = true),
            StatementLineItem("131", "1. Phải thu ngắn hạn của khách hàng", m131C, m131O, "Tổng Dư Nợ chi tiết theo đối tượng TK 131", indentLevel = 1, drilldown = drillFor({ it.startsWith("131") })),
            StatementLineItem("132", "2. Trả trước cho người bán ngắn hạn", m132C, m132O, "Tổng Dư Nợ chi tiết theo đối tượng TK 331", indentLevel = 1),
            StatementLineItem("136", "3. Phải thu ngắn hạn khác", m136C, m136O, "Dư Nợ TK 136 + TK 138 (gồm 1383 TT99) + TK 141 + TK 244", indentLevel = 1, drilldown = drillFor(p136)),
            StatementLineItem("137", "4. Dự phòng phải thu ngắn hạn khó đòi (*)", m137C, m137O, "Số âm: - Dư Có TK 2293", indentLevel = 1, drilldown = drillFor(p137)),
            StatementLineItem("140", "IV. Hàng tồn kho", m140C, m140O, "Mã 140 = 141 + 149", isSubTotal = true),
            StatementLineItem("141", "1. Hàng tồn kho", m141C, m141O, "Dư Nợ TK 151 + 152 + 153 + 154 + 155 + 156 + 157 + 158", indentLevel = 1, drilldown = drillFor(p141)),
            StatementLineItem("149", "2. Dự phòng giảm giá hàng tồn kho (*)", m149C, m149O, "Số âm: - Dư Có TK 2294", indentLevel = 1, drilldown = drillFor(p149)),
            StatementLineItem("150", "V. Tài sản ngắn hạn khác", m150C, m150O, "Mã 150 = 151 + 152 + 153 + 155", isSubTotal = true),
            StatementLineItem("151", "1. Chi phí trả trước", m151C, m151O, "Dư Nợ TK 242", indentLevel = 1, drilldown = drillFor(p151)),
            StatementLineItem("152", "2. Thuế GTGT được khấu trừ", m152C, m152O, "Dư Nợ TK 133 (1331 + 1332)", indentLevel = 1, drilldown = drillFor(p152)),
            StatementLineItem("153", "3. Thuế và các khoản khác phải thu NN", m153C, m153O, "Dư Nợ TK 333", indentLevel = 1),

            StatementLineItem("200", "B. TÀI SẢN DÀI HẠN", m200C, m200O, "Mã 200 = 220 + 235 + 230 + 240 + 250 + 260", isSectionHeader = true),
            StatementLineItem("220", "I. Tài sản cố định", m220C, m220O, "Mã 220 = 221 + 224 + 227", isSubTotal = true),
            StatementLineItem("221", "1. Tài sản cố định hữu hình", m221C, m221O, "Mã 221 = Nguyên giá (222) + Hao mòn lũy kế (223)", indentLevel = 1),
            StatementLineItem("222", "   - Nguyên giá", m222C, m222O, "Dư Nợ TK 211", indentLevel = 2, drilldown = drillFor(p222)),
            StatementLineItem("223", "   - Giá trị hao mòn lũy kế (*)", m223C, m223O, "Số âm: - Dư Có TK 2141", indentLevel = 2, drilldown = drillFor(p223)),
            StatementLineItem("224", "2. Tài sản cố định thuê tài chính", m224C, m224O, "Dư Nợ TK 212 - Dư Có TK 2142", indentLevel = 1, drilldown = drillFor(p224)),
            StatementLineItem("227", "3. Tài sản cố định vô hình", m227C, m227O, "Dư Nợ TK 213 - Dư Có TK 2143", indentLevel = 1, drilldown = drillFor(p227)),
            StatementLineItem("235", "II. Tài sản sinh học (TT99)", m235C, m235O, "Mã 235 = Nguyên giá TK 215 (236) - Dự phòng TK 2295 (237)", isSubTotal = true, tt99Highlight = "Mục mới TT99"),
            StatementLineItem("236", "1. Nguyên giá tài sản sinh học", m236C, m236O, "Dư Nợ TK 215 (2151, 2152, 2153)", indentLevel = 1, tt99Highlight = "TK 215 TT99", drilldown = drillFor(p236)),
            StatementLineItem("237", "2. Dự phòng tổn thất tài sản sinh học (*)", m237C, m237O, "Số âm: - Dư Có TK 2295", indentLevel = 1, tt99Highlight = "TK 2295 TT99", drilldown = drillFor(p237)),
            StatementLineItem("230", "III. Bất động sản đầu tư", m230C, m230O, "Dư Nợ TK 217 - Dư Có TK 2147", isSubTotal = true, drilldown = drillFor(p230)),
            StatementLineItem("240", "IV. Tài sản dở dang dài hạn", m240C, m240O, "Dư Nợ TK 241", isSubTotal = true, drilldown = drillFor(p240)),
            StatementLineItem("250", "V. Đầu tư tài chính dài hạn", m250C, m250O, "Dư Nợ TK 221 + 222 + 228 - Dư Có TK 2292", isSubTotal = true, drilldown = drillFor(p250)),
            StatementLineItem("260", "VI. Tài sản dài hạn khác", m260C, m260O, "Dư Nợ TK 243 và TSDH khác", isSubTotal = true, drilldown = drillFor(p260)),
            StatementLineItem("270", "TỔNG CỘNG TÀI SẢN", m270C, m270O, "Mã 270 = Mã 100 + Mã 200", isMajorTotal = true),

            StatementLineItem("300", "C. NỢ PHẢI TRẢ", m300C, m300O, "Mã 300 = Mã 310 + Mã 330", isSectionHeader = true),
            StatementLineItem("310", "I. Nợ ngắn hạn", m310C, m310O, "Tổng các khoản nợ ngắn hạn (311 -> 322)", isSubTotal = true),
            StatementLineItem("311", "1. Phải trả người bán ngắn hạn", m311C, m311O, "Tổng Dư Có chi tiết theo đối tượng TK 331", indentLevel = 1, drilldown = drillFor({ it.startsWith("331") }, invertSign = true)),
            StatementLineItem("312", "2. Người mua trả tiền trước ngắn hạn", m312C, m312O, "Tổng Dư Có chi tiết theo đối tượng TK 131", indentLevel = 1),
            StatementLineItem("313", "3. Thuế và các khoản phải nộp Nhà nước", m313C, m313O, "Dư Có TK 333 (3331, 3334, 3335, 3338)", indentLevel = 1, drilldown = drillFor(p333, invertSign = true)),
            StatementLineItem("314", "4. Phải trả người lao động", m314C, m314O, "Dư Có TK 334", indentLevel = 1, drilldown = drillFor(p314, invertSign = true)),
            StatementLineItem("315", "5. Chi phí phải trả ngắn hạn", m315C, m315O, "Dư Có TK 335", indentLevel = 1, drilldown = drillFor(p315, invertSign = true)),
            StatementLineItem("318", "6. Doanh thu chưa thực hiện", m318C, m318O, "Dư Có TK 3387", indentLevel = 1, drilldown = drillFor(p318, invertSign = true)),
            StatementLineItem("319", "7. Phải trả ngắn hạn khác", m319C, m319O, "Dư Có TK 336 + 338 (trừ 3387) + 344", indentLevel = 1, drilldown = drillFor(p319, invertSign = true)),
            StatementLineItem("320", "8. Vay và nợ thuê tài chính", m320C, m320O, "Dư Có TK 341 (3411 + 3412) + TK 343", indentLevel = 1, drilldown = drillFor(p320, invertSign = true)),
            StatementLineItem("321", "9. Dự phòng phải trả", m321C, m321O, "Dư Có TK 352", indentLevel = 1, drilldown = drillFor(p321, invertSign = true)),
            StatementLineItem("322", "10. Quỹ khen thưởng, phúc lợi", m322C, m322O, "Dư Có TK 353", indentLevel = 1, drilldown = drillFor(p322, invertSign = true)),
            StatementLineItem("330", "II. Nợ dài hạn", m330C, m330O, "Mã 330 = 341 + 343", isSubTotal = true),
            StatementLineItem("341", "1. Thuế thu nhập hoãn lại phải trả", m341C, m341O, "Dư Có TK 347", indentLevel = 1, drilldown = drillFor(p341, invertSign = true)),
            StatementLineItem("343", "2. Quỹ phát triển khoa học và công nghệ", m343C, m343O, "Dư Có TK 356", indentLevel = 1, drilldown = drillFor(p343, invertSign = true)),

            StatementLineItem("400", "D. VỐN CHỦ SỞ HỮU", m400C, m400O, "Tổng các khoản vốn chủ sở hữu (411 -> 421)", isSectionHeader = true),
            StatementLineItem("411", "1. Vốn góp của chủ sở hữu", m411C, m411O, "Dư Có TK 4111 (hoặc 411)", indentLevel = 1, drilldown = drillFor(p411, invertSign = true)),
            StatementLineItem("412", "2. Thặng dư vốn cổ phần", m412C, m412O, "Dư Có TK 4112", indentLevel = 1, drilldown = drillFor(p412, invertSign = true)),
            StatementLineItem("414", "3. Vốn khác của chủ sở hữu (TT99)", m414C, m414O, "Dư Có TK 4118 (gồm kết chuyển từ TK 441, 466 theo TT99)", indentLevel = 1, tt99Highlight = "TK 4118 TT99", drilldown = drillFor(p414, invertSign = true)),
            StatementLineItem("415", "4. Cổ phiếu quỹ (*)", m415C, m415O, "Số âm: - Dư Nợ TK 419", indentLevel = 1, drilldown = drillFor(p415, invertSign = true)),
            StatementLineItem("416", "5. Chênh lệch đánh giá lại tài sản", m416C, m416O, "Dư Có - Dư Nợ TK 412", indentLevel = 1, drilldown = drillFor(p416, invertSign = true)),
            StatementLineItem("417", "6. Chênh lệch tỷ giá hối đoái", m417C, m417O, "Dư Có - Dư Nợ TK 413", indentLevel = 1, drilldown = drillFor(p417, invertSign = true)),
            StatementLineItem("418", "7. Quỹ đầu tư phát triển", m418C, m418O, "Dư Có TK 414", indentLevel = 1, drilldown = drillFor(p418, invertSign = true)),
            StatementLineItem("420", "8. Quỹ khác thuộc vốn chủ sở hữu", m420C, m420O, "Dư Có TK 418", indentLevel = 1, drilldown = drillFor(p420, invertSign = true)),
            StatementLineItem("421", "9. Lợi nhuận sau thuế chưa phân phối", m421C, m421O, "Mã 421 = 421a + 421b (Bao gồm lãi/lỗ chưa kết chuyển)", isSubTotal = true),
            StatementLineItem("421a", "   - LNST chưa phân phối lũy kế đến cuối kỳ trước", m421aC, m421aO, "Dư Có - Dư Nợ TK 4211", indentLevel = 2, drilldown = drillFor(p421a, invertSign = true)),
            StatementLineItem(
                "421b",
                "   - LNST chưa phân phối kỳ này",
                m421bC,
                m421bO,
                "Dư Có - Dư Nợ TK 4212 + Lãi/lỗ chưa kết chuyển (Loại 5..9)",
                indentLevel = 2,
                drilldown = drillFor(p421b, invertSign = true) + if (unclosedPnLClosing != 0L) {
                    listOf(
                        StatementDrilldownItem(
                            label = "Lợi nhuận tạm tính chưa kết chuyển (TK 5xx..9xx)",
                            reference = "Chạy 'Kết chuyển cuối kỳ' để chuyển sang TK 4212",
                            amount = unclosedPnLClosing
                        )
                    )
                } else emptyList()
            ),
            StatementLineItem("440", "TỔNG CỘNG NGUỒN VỐN", m440C, m440O, "Mã 440 = Mã 300 + Mã 400 (Bắt buộc = Mã 270)", isMajorTotal = true)
        )

        return BalanceSheetReport(
            lines = lines,
            totalAssets = m270C,
            totalAssetsOpening = m270O,
            totalLiabilities = m300C,
            totalEquity = m400C,
            totalResources = m440C,
            totalResourcesOpening = m440O,
            cashAndEquivalentsClosing = m110C,
            cashAndEquivalentsOpening = m110O,
            unclosedNetProfitIncluded = unclosedPnLClosing
        )
    }

    /**
     * Splits dual-nature accounts (131, 331) into (Total Debit Balance, Total Credit Balance)
     * across counterparties so advances from customers (131 Credit -> Mã 312) and prepayments
     * to suppliers (331 Debit -> Mã 132) are not netted away improperly.
     */
    private fun computePartnerBuckets(
        prefix: String,
        accounts: List<LedgerAccount>,
        vouchers: List<AccountingVoucher>
    ): Pair<Long, Long> {
        val openingNet = accounts.filter { it.code.startsWith(prefix) }.sumOf { it.openingDebit - it.openingCredit }
        val partnerNets = linkedMapOf<String, Long>()
        if (openingNet != 0L) {
            partnerNets["__OPENING__"] = openingNet
        }
        vouchers.forEach { v ->
            val key = v.partnerName.trim().ifBlank { "__OPENING__" }
            v.lines.forEach { l ->
                if (l.debitAccount.startsWith(prefix)) {
                    partnerNets[key] = (partnerNets[key] ?: 0L) + l.amount
                }
                if (l.creditAccount.startsWith(prefix)) {
                    partnerNets[key] = (partnerNets[key] ?: 0L) - l.amount
                }
            }
        }
        var totalDebit = 0L
        var totalCredit = 0L
        partnerNets.values.forEach { net ->
            if (net > 0L) totalDebit += net else if (net < 0L) totalCredit += -net
        }
        return totalDebit to totalCredit
    }

    /**
     * Báo cáo lưu chuyển tiền tệ — Mẫu số B03-DN (Phương pháp trực tiếp — Thông tư 99/2025/TT-BTC).
     * Automatically classifies every cash & cash-equivalent line (TK 111, 112, 113, 1281)
     * via correspondent account analysis or explicit voucher cashFlowCode override.
     * Reconciles Mã 70 == B01-DN Mã 110.
     */
    private fun computeCashFlowB03(
        accumulators: Map<String, CodeAccumulator>,
        periodVouchers: List<AccountingVoucher>,
        balanceSheetClosingCash: Long
    ): CashFlowStatementReport {
        val buckets = mutableMapOf<String, Long>()
        val drills = mutableMapOf<String, MutableList<StatementDrilldownItem>>()

        fun record(code: String, signedAmount: Long, voucher: AccountingVoucher, line: JournalLine) {
            if (signedAmount == 0L) return
            buckets[code] = (buckets[code] ?: 0L) + signedAmount
            drills.getOrPut(code) { mutableListOf() }.add(
                StatementDrilldownItem(
                    label = line.lineNote.ifBlank { voucher.description },
                    reference = "${voucher.voucherNo} (${formatDateVi(voucher.voucherDate)}) • Nợ ${line.debitAccount}/Có ${line.creditAccount}",
                    amount = signedAmount
                )
            )
        }

        periodVouchers.forEach { voucher ->
            voucher.lines.forEach { line ->
                if (line.amount <= 0L) return@forEach
                val debitCash = isCashEquivalentAccount(line.debitAccount)
                val creditCash = isCashEquivalentAccount(line.creditAccount)
                if (debitCash && creditCash) {
                    // Internal cash transfer (e.g. Nợ 1121 / Có 1111): net cash flow is 0
                    return@forEach
                }
                if (debitCash) {
                    val code = classifyCashInflow(voucher.cashFlowCode, line.creditAccount)
                    record(code, line.amount, voucher, line)
                } else if (creditCash) {
                    val code = classifyCashOutflow(voucher.cashFlowCode, line.debitAccount)
                    record(code, -line.amount, voucher, line)
                }
            }
        }

        fun v(code: String): Long = buckets[code] ?: 0L

        val m01 = v("01"); val m02 = v("02"); val m03 = v("03"); val m04 = v("04")
        val m05 = v("05"); val m06 = v("06"); val m07 = v("07")
        val m20 = m01 + m02 + m03 + m04 + m05 + m06 + m07

        val m21 = v("21"); val m22 = v("22"); val m23 = v("23"); val m24 = v("24")
        val m25 = v("25"); val m26 = v("26"); val m27 = v("27")
        val m30 = m21 + m22 + m23 + m24 + m25 + m26 + m27

        val m31 = v("31"); val m32 = v("32"); val m33 = v("33")
        val m34 = v("34"); val m35 = v("35"); val m36 = v("36")
        val m40 = m31 + m32 + m33 + m34 + m35 + m36

        val m50 = m20 + m30 + m40
        val m60 = accumulators.values
            .filter { isCashEquivalentAccount(it.code) }
            .sumOf { it.openingNetDebit }
        val m61 = v("61")
        val m70 = m50 + m60 + m61

        val lines = listOf(
            StatementLineItem("I", "I. Lưu chuyển tiền từ hoạt động kinh doanh", m20, 0L, "Tổng các dòng tiền HĐKD (Mã 01 -> 07)", isSectionHeader = true),
            StatementLineItem("01", "1. Tiền thu từ bán hàng, CCDV và doanh thu khác", m01, 0L, "Nợ 111/112/113 — đối ứng Có 511, 131, 3331, 3387", indentLevel = 1, drilldown = drills["01"].orEmpty()),
            StatementLineItem("02", "2. Tiền chi trả cho người cung cấp hàng hóa và dịch vụ", m02, 0L, "Có 111/112/113 — đối ứng Nợ 331, 151..158, 1331, 621, 627, 632, 641, 642, 242", indentLevel = 1, drilldown = drills["02"].orEmpty()),
            StatementLineItem("03", "3. Tiền chi trả cho người lao động", m03, 0L, "Có 111/112/113 — đối ứng Nợ 334, 622", indentLevel = 1, drilldown = drills["03"].orEmpty()),
            StatementLineItem("04", "4. Tiền lãi vay đã trả", m04, 0L, "Có 111/112/113 — đối ứng Nợ 635, 335", indentLevel = 1, drilldown = drills["04"].orEmpty()),
            StatementLineItem("05", "5. Thuế thu nhập doanh nghiệp đã nộp", m05, 0L, "Có 111/112/113 — đối ứng Nợ 3334", indentLevel = 1, drilldown = drills["05"].orEmpty()),
            StatementLineItem("06", "6. Tiền thu khác từ hoạt động kinh doanh", m06, 0L, "Nợ 111/112/113 — đối ứng Có 711, 138, 141, 338, 133, 244, 344", indentLevel = 1, drilldown = drills["06"].orEmpty()),
            StatementLineItem("07", "7. Tiền chi khác cho hoạt động kinh doanh", m07, 0L, "Có 111/112/113 — đối ứng Nợ 333 (trừ 3334), 338, 138, 141, 353, 811, 244", indentLevel = 1, drilldown = drills["07"].orEmpty()),
            StatementLineItem("20", "Lưu chuyển tiền thuần từ hoạt động kinh doanh", m20, 0L, "Mã 20 = 01 + 02 + 03 + 04 + 05 + 06 + 07", isSubTotal = true),

            StatementLineItem("II", "II. Lưu chuyển tiền từ hoạt động đầu tư", m30, 0L, "Tổng các dòng tiền HĐĐT (Mã 21 -> 27)", isSectionHeader = true),
            StatementLineItem("21", "1. Tiền chi mua sắm, XD TSCĐ, TS sinh học & TSDH", m21, 0L, "Có 111/112/113 — đối ứng Nợ 211, 212, 213, 215 (TT99), 217, 241, 1332", indentLevel = 1, tt99Highlight = "Gồm TK 215 TT99", drilldown = drills["21"].orEmpty()),
            StatementLineItem("22", "2. Tiền thu từ thanh lý, nhượng bán TSCĐ & TSDH", m22, 0L, "Nợ 111/112/113 — đối ứng Có 211, 213, 215, 217 (hoặc mã 22)", indentLevel = 1, drilldown = drills["22"].orEmpty()),
            StatementLineItem("23", "3. Tiền chi cho vay, mua công cụ nợ của đơn vị khác", m23, 0L, "Có 111/112/113 — đối ứng Nợ 1282, 1283, 121", indentLevel = 1, drilldown = drills["23"].orEmpty()),
            StatementLineItem("24", "4. Tiền thu hồi cho vay, bán lại công cụ nợ", m24, 0L, "Nợ 111/112/113 — đối ứng Có 1282, 1283, 121", indentLevel = 1, drilldown = drills["24"].orEmpty()),
            StatementLineItem("25", "5. Tiền chi đầu tư góp vốn vào đơn vị khác", m25, 0L, "Có 111/112/113 — đối ứng Nợ 221, 222, 228", indentLevel = 1, drilldown = drills["25"].orEmpty()),
            StatementLineItem("26", "6. Tiền thu hồi đầu tư góp vốn vào đơn vị khác", m26, 0L, "Nợ 111/112/113 — đối ứng Có 221, 222, 228", indentLevel = 1, drilldown = drills["26"].orEmpty()),
            StatementLineItem("27", "7. Tiền thu lãi cho vay, cổ tức và lợi nhuận được chia", m27, 0L, "Nợ 111/112/113 — đối ứng Có 515", indentLevel = 1, drilldown = drills["27"].orEmpty()),
            StatementLineItem("30", "Lưu chuyển tiền thuần từ hoạt động đầu tư", m30, 0L, "Mã 30 = 21 + 22 + 23 + 24 + 25 + 26 + 27", isSubTotal = true),

            StatementLineItem("III", "III. Lưu chuyển tiền từ hoạt động tài chính", m40, 0L, "Tổng các dòng tiền HĐTC (Mã 31 -> 36)", isSectionHeader = true),
            StatementLineItem("31", "1. Tiền thu từ phát hành CP, nhận vốn góp CSH", m31, 0L, "Nợ 111/112/113 — đối ứng Có 411", indentLevel = 1, drilldown = drills["31"].orEmpty()),
            StatementLineItem("32", "2. Tiền trả lại vốn góp cho CSH, mua lại CP quỹ", m32, 0L, "Có 111/112/113 — đối ứng Nợ 411, 419", indentLevel = 1, drilldown = drills["32"].orEmpty()),
            StatementLineItem("33", "3. Tiền thu từ đi vay", m33, 0L, "Nợ 111/112/113 — đối ứng Có 341, 343", indentLevel = 1, drilldown = drills["33"].orEmpty()),
            StatementLineItem("34", "4. Tiền trả nợ gốc vay", m34, 0L, "Có 111/112/113 — đối ứng Nợ 3411, 343", indentLevel = 1, drilldown = drills["34"].orEmpty()),
            StatementLineItem("35", "5. Tiền trả nợ gốc thuê tài chính", m35, 0L, "Có 111/112/113 — đối ứng Nợ 3412", indentLevel = 1, drilldown = drills["35"].orEmpty()),
            StatementLineItem("36", "6. Cổ tức, lợi nhuận đã trả cho chủ sở hữu", m36, 0L, "Có 111/112/113 — đối ứng Nợ 421", indentLevel = 1, drilldown = drills["36"].orEmpty()),
            StatementLineItem("40", "Lưu chuyển tiền thuần từ hoạt động tài chính", m40, 0L, "Mã 40 = 31 + 32 + 33 + 34 + 35 + 36", isSubTotal = true),

            StatementLineItem("50", "Lưu chuyển tiền thuần trong kỳ", m50, 0L, "Mã 50 = Mã 20 + Mã 30 + Mã 40", isMajorTotal = true),
            StatementLineItem("60", "Tiền và tương đương tiền đầu kỳ", m60, 0L, "Dư Nợ đầu kỳ TK 111 + 112 + 113 + 1281 (B01-DN Mã 110 đầu kỳ)"),
            StatementLineItem("61", "Ảnh hưởng của thay đổi tỷ giá hối đoái", m61, 0L, "Đánh giá lại tiền ngoại tệ qua TK 413", drilldown = drills["61"].orEmpty()),
            StatementLineItem("70", "Tiền và tương đương tiền cuối kỳ", m70, 0L, "Mã 70 = Mã 50 + Mã 60 + Mã 61 (Đối chiếu B01-DN Mã 110)", isMajorTotal = true)
        )

        return CashFlowStatementReport(
            lines = lines,
            operatingCashFlow = m20,
            investingCashFlow = m30,
            financingCashFlow = m40,
            netCashChange = m50,
            openingCash = m60,
            fxImpact = m61,
            closingCash = m70,
            matchesBalanceSheetCash = (m70 == balanceSheetClosingCash)
        )
    }

    private fun classifyCashInflow(overrideCode: String, creditAccount: String): String {
        val trimmed = overrideCode.trim()
        if (trimmed in setOf("01", "06", "22", "24", "26", "27", "31", "33", "61")) return trimmed
        return when {
            creditAccount.startsWith("413") -> "61"
            creditAccount.startsWith("511") || creditAccount.startsWith("131") ||
                creditAccount.startsWith("3331") || creditAccount.startsWith("3387") -> "01"
            creditAccount.startsWith("515") -> "27"
            creditAccount.startsWith("411") -> "31"
            creditAccount.startsWith("341") || creditAccount.startsWith("343") -> "33"
            creditAccount.startsWith("211") || creditAccount.startsWith("212") ||
                creditAccount.startsWith("213") || creditAccount.startsWith("215") ||
                creditAccount.startsWith("217") -> "22"
            creditAccount.startsWith("128") || creditAccount.startsWith("121") -> "24"
            creditAccount.startsWith("221") || creditAccount.startsWith("222") ||
                creditAccount.startsWith("228") -> "26"
            else -> "06"
        }
    }

    private fun classifyCashOutflow(overrideCode: String, debitAccount: String): String {
        val trimmed = overrideCode.trim()
        if (trimmed in setOf("02", "03", "04", "05", "07", "21", "23", "25", "32", "34", "35", "36", "61")) return trimmed
        return when {
            debitAccount.startsWith("413") -> "61"
            debitAccount.startsWith("334") || debitAccount.startsWith("622") -> "03"
            debitAccount.startsWith("635") || debitAccount.startsWith("335") -> "04"
            debitAccount.startsWith("3334") -> "05"
            debitAccount.startsWith("211") || debitAccount.startsWith("212") ||
                debitAccount.startsWith("213") || debitAccount.startsWith("215") ||
                debitAccount.startsWith("217") || debitAccount.startsWith("241") ||
                debitAccount.startsWith("1332") -> "21"
            debitAccount.startsWith("128") || debitAccount.startsWith("121") -> "23"
            debitAccount.startsWith("221") || debitAccount.startsWith("222") ||
                debitAccount.startsWith("228") -> "25"
            debitAccount.startsWith("411") || debitAccount.startsWith("419") -> "32"
            debitAccount.startsWith("3412") -> "35"
            debitAccount.startsWith("341") || debitAccount.startsWith("343") -> "34"
            debitAccount.startsWith("421") -> "36"
            debitAccount.startsWith("331") || debitAccount.startsWith("151") ||
                debitAccount.startsWith("152") || debitAccount.startsWith("153") ||
                debitAccount.startsWith("154") || debitAccount.startsWith("155") ||
                debitAccount.startsWith("156") || debitAccount.startsWith("157") ||
                debitAccount.startsWith("158") || debitAccount.startsWith("1331") ||
                debitAccount.startsWith("621") || debitAccount.startsWith("623") ||
                debitAccount.startsWith("627") || debitAccount.startsWith("632") ||
                debitAccount.startsWith("641") || debitAccount.startsWith("642") ||
                debitAccount.startsWith("242") -> "02"
            else -> "07"
        }
    }

    /**
     * Generates automated Circular 99 period-end closing journal lines (Kết chuyển cuối kỳ -> TK 911 -> TK 4212),
     * including automatic Corporate Income Tax accrual on TK 82111 / TK 3334 if PBT > 0 and tax not yet accrued.
     */
    fun generateClosingVoucherLines(
        accounts: List<LedgerAccount>,
        vouchers: List<AccountingVoucher>,
        fiscalYear: Long,
        period: ReportPeriod,
        corporateTaxRate: Double
    ): List<JournalLine> {
        val startDate = period.startDate(fiscalYear)
        val endDate = period.endDate(fiscalYear)
        val postedInYear = vouchers.filter {
            it.resolvedStatus() == VoucherStatus.POSTED && it.voucherDate.startsWith(fiscalYear.toString())
        }
        val accs = buildAccumulators(
            accounts,
            postedInYear.filter { it.voucherDate < startDate },
            postedInYear.filter { it.voucherDate in startDate..endDate }
        )

        val lines = mutableListOf<JournalLine>()
        var totalRevenueClosed = 0L
        var totalExpenseClosed = 0L

        // 1. Close deductions (521*) -> 511
        val deductions = accs.values.filter { it.code.startsWith("521") && it.closingNetDebit > 0L }
        var totalDeductions = 0L
        deductions.forEach { d ->
            lines.add(JournalLine("511", d.code, d.closingNetDebit, "Kết chuyển giảm trừ doanh thu ${d.code}"))
            totalDeductions += d.closingNetDebit
        }

        // 2. Close Revenue (511*, 515*, 711*) -> 911
        accs.values.filter {
            (it.code.startsWith("511") || it.code.startsWith("515") || it.code.startsWith("711")) &&
                it.closingNetDebit < 0L
        }.forEach { rev ->
            val netRev = if (rev.code == "511") (-rev.closingNetDebit - totalDeductions) else -rev.closingNetDebit
            if (netRev > 0L) {
                lines.add(JournalLine(rev.code, "911", netRev, "Kết chuyển doanh thu/thu nhập ${rev.code}"))
                totalRevenueClosed += netRev
            }
        }
        // If deductions existed on 521* but 511 had no balance (all revenue on 5111), close 511 debit to 911
        if (totalDeductions > 0L && (accs["511"]?.closingNetDebit ?: 0L) == 0L) {
            lines.add(JournalLine("911", "511", totalDeductions, "Kết chuyển giảm trừ doanh thu sang 911"))
            totalExpenseClosed += totalDeductions
        }

        // 3. Close Operating & Other Expenses (632*, 635*, 641*, 642*, 811*) -> 911
        accs.values.filter {
            (it.code.startsWith("632") || it.code.startsWith("635") || it.code.startsWith("641") ||
                it.code.startsWith("642") || it.code.startsWith("811")) && it.closingNetDebit != 0L
        }.forEach { exp ->
            if (exp.closingNetDebit > 0L) {
                lines.add(JournalLine("911", exp.code, exp.closingNetDebit, "Kết chuyển chi phí ${exp.code}"))
                totalExpenseClosed += exp.closingNetDebit
            } else {
                lines.add(JournalLine(exp.code, "911", -exp.closingNetDebit, "Kết chuyển giảm chi phí ${exp.code}"))
                totalRevenueClosed += -exp.closingNetDebit
            }
        }

        // 4. Corporate Income Tax (821*): if already accrued, close it; otherwise compute using corporateTaxRate
        val existingTaxAccounts = accs.values.filter { it.code.startsWith("821") && it.closingNetDebit != 0L }
        var totalTaxClosed = 0L
        if (existingTaxAccounts.isNotEmpty()) {
            existingTaxAccounts.forEach { t ->
                if (t.closingNetDebit > 0L) {
                    lines.add(JournalLine("911", t.code, t.closingNetDebit, "Kết chuyển chi phí thuế TNDN ${t.code}"))
                    totalTaxClosed += t.closingNetDebit
                } else {
                    lines.add(JournalLine(t.code, "911", -t.closingNetDebit, "Kết chuyển giảm chi phí thuế TNDN ${t.code}"))
                    totalTaxClosed -= -t.closingNetDebit
                }
            }
        } else {
            val preTaxProfit = totalRevenueClosed - totalExpenseClosed
            if (preTaxProfit > 0L && corporateTaxRate > 0.0) {
                val citAmount = (preTaxProfit * (corporateTaxRate / 100.0)).roundToLong()
                if (citAmount > 0L) {
                    lines.add(
                        JournalLine(
                            "82111",
                            "3334",
                            citAmount,
                            "Trích thuế TNDN hiện hành (${corporateTaxRate}% theo TT99)"
                        )
                    )
                    lines.add(JournalLine("911", "82111", citAmount, "Kết chuyển chi phí thuế TNDN hiện hành"))
                    totalTaxClosed = citAmount
                }
            }
        }

        // 5. Close Net Profit/Loss (911) -> 4212
        val existing911NetCredit = -(accs["911"]?.closingNetDebit ?: 0L)
        val finalNetProfit = existing911NetCredit + totalRevenueClosed - totalExpenseClosed - totalTaxClosed
        if (finalNetProfit > 0L) {
            lines.add(JournalLine("911", "4212", finalNetProfit, "Kết chuyển lợi nhuận sau thuế kỳ này sang TK 4212"))
        } else if (finalNetProfit < 0L) {
            lines.add(JournalLine("4212", "911", abs(finalNetProfit), "Kết chuyển lỗ hoạt động kỳ này sang TK 4212"))
        }

        return lines
    }

    /**
     * Generates a complete CSV document containing B01-DN, B02-DN, and B03-DN
     * formatted according to Circular 99/2025/TT-BTC for export & sharing.
     */
    fun exportFinancialReportsCsv(
        profile: CompanyProfile,
        bundle: FinancialReportBundle,
        periodLabel: String
    ): String {
        val sb = StringBuilder()
        sb.appendLine("BỘ BÁO CÁO TÀI CHÍNH THEO THÔNG TƯ 99/2025/TT-BTC")
        sb.appendLine("Đơn vị:,\"${profile.companyName.replace("\"", "\"\"")}\"")
        sb.appendLine("Mã số thuế:,\"${profile.taxCode}\"")
        sb.appendLine("Kỳ kế toán:,\"$periodLabel\"")
        val currencyLabel = if (profile.accountingCurrency == "VND") "VNĐ" else profile.accountingCurrency
        sb.appendLine("Đơn vị tiền tệ:,\"$currencyLabel\"")
        sb.appendLine()

        sb.appendLine("=== MẪU SỐ B01-DN: BÁO CÁO TÌNH HÌNH TÀI CHÍNH ===")
        sb.appendLine("Mã số,Chỉ tiêu,Số cuối kỳ,Số đầu năm,Công thức TT99")
        bundle.balanceSheet.lines.forEach { item ->
            sb.appendLine("\"${item.code}\",\"${item.name}\",${item.currentAmount},${item.openingAmount},\"${item.formula}\"")
        }
        sb.appendLine()

        sb.appendLine("=== MẪU SỐ B02-DN: BÁO CÁO KẾT QUẢ HOẠT ĐỘNG KINH DOANH ===")
        sb.appendLine("Mã số,Chỉ tiêu,Kỳ này,Công thức TT99")
        bundle.incomeStatement.lines.forEach { item ->
            sb.appendLine("\"${item.code}\",\"${item.name}\",${item.currentAmount},\"${item.formula}\"")
        }
        sb.appendLine()

        sb.appendLine("=== MẪU SỐ B03-DN: BÁO CÁO LƯU CHUYỂN TIỀN TỆ (PHƯƠNG PHÁP TRỰC TIẾP) ===")
        sb.appendLine("Mã số,Chỉ tiêu,Kỳ này,Công thức TT99")
        bundle.cashFlowStatement.lines.forEach { item ->
            sb.appendLine("\"${item.code}\",\"${item.name}\",${item.currentAmount},\"${item.formula}\"")
        }
        return sb.toString()
    }
}
