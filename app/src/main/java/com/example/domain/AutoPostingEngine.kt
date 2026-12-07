package com.example.domain

import com.example.data.model.AccountingVoucher
import com.example.data.model.BusinessPartner
import com.example.data.model.JournalLine
import com.example.data.model.PartnerDebtLedgerEntry
import com.example.data.model.PartnerDebtSummary
import com.example.data.model.PartnerType
import com.example.data.model.ReportPeriod
import com.example.data.model.VoucherStatus
import com.example.data.model.VoucherType
import kotlin.math.roundToLong

enum class AutoOperationType(
    val labelVi: String,
    val categoryVi: String,
    val voucherType: VoucherType,
    val supportsVat: Boolean,
    val supportsCogs: Boolean,
    val supportsPaymentMethod: Boolean,
    val defaultCashFlowCode: String,
    val ruleSummary: String
) {
    SALE_GOODS(
        labelVi = "Bán hàng hóa",
        categoryVi = "Bán hàng",
        voucherType = VoucherType.BH,
        supportsVat = true,
        supportsCogs = true,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "01",
        ruleSummary = "Nợ 1111/1121/131 — Có 5111 (DT), Có 3331 (GTGT); nếu có giá vốn: Nợ 632 — Có 156"
    ),
    SALE_SERVICE(
        labelVi = "Cung cấp dịch vụ",
        categoryVi = "Bán hàng",
        voucherType = VoucherType.BH,
        supportsVat = true,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "01",
        ruleSummary = "Nợ 1111/1121/131 — Có 5113 (DT dịch vụ), Có 3331 (GTGT đầu ra)"
    ),
    PURCHASE_GOODS(
        labelVi = "Mua hàng hóa nhập kho",
        categoryVi = "Mua hàng",
        voucherType = VoucherType.MH,
        supportsVat = true,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "02",
        ruleSummary = "Nợ 156 (Hàng hóa), Nợ 1331 (GTGT đầu vào) — Có 1111/1121/331"
    ),
    PURCHASE_MATERIAL(
        labelVi = "Mua nguyên liệu, vật liệu",
        categoryVi = "Mua hàng",
        voucherType = VoucherType.MH,
        supportsVat = true,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "02",
        ruleSummary = "Nợ 152 (NVL), Nợ 1331 (GTGT đầu vào) — Có 1111/1121/331"
    ),
    CASH_RECEIPT_AR(
        labelVi = "Thu công nợ khách hàng",
        categoryVi = "Thu tiền",
        voucherType = VoucherType.BC,
        supportsVat = false,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "01",
        ruleSummary = "Nợ 1111/1121 — Có 131 (Phải thu khách hàng)"
    ),
    CASH_PAYMENT_AP(
        labelVi = "Thanh toán công nợ NCC",
        categoryVi = "Chi tiền",
        voucherType = VoucherType.BN,
        supportsVat = false,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "02",
        ruleSummary = "Nợ 331 (Phải trả người bán) — Có 1111/1121"
    ),
    OPERATING_EXPENSE_ADMIN(
        labelVi = "Chi phí quản lý DN (TK 642)",
        categoryVi = "Chi phí",
        voucherType = VoucherType.PC,
        supportsVat = true,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "02",
        ruleSummary = "Nợ 642 (CP QLDN), Nợ 1331 (GTGT) — Có 1111/1121/331"
    ),
    OPERATING_EXPENSE_SELLING(
        labelVi = "Chi phí bán hàng (TK 641)",
        categoryVi = "Chi phí",
        voucherType = VoucherType.PC,
        supportsVat = true,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "02",
        ruleSummary = "Nợ 641 (CP bán hàng), Nợ 1331 (GTGT) — Có 1111/1121/331"
    ),
    PAY_SALARY(
        labelVi = "Trả lương người lao động",
        categoryVi = "Thu chi",
        voucherType = VoucherType.BN,
        supportsVat = false,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "03",
        ruleSummary = "Nợ 334 (Phải trả NLĐ) — Có 1111/1121"
    ),
    PURCHASE_BIOLOGICAL_ASSET(
        labelVi = "Mua Tài sản sinh học (TK 215 TT99)",
        categoryVi = "Đầu tư TT99",
        voucherType = VoucherType.BN,
        supportsVat = false,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "21",
        ruleSummary = "Nợ 2151 (Tài sản sinh học - mới TT99) — Có 1111/1121/331"
    ),
    PAY_CIT_TAX(
        labelVi = "Nộp thuế TNDN (TK 3334)",
        categoryVi = "Thuế",
        voucherType = VoucherType.BN,
        supportsVat = false,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "05",
        ruleSummary = "Nợ 3334 (Thuế TNDN) — Có 1111/1121"
    ),
    RECEIVE_CAPITAL(
        labelVi = "Nhận vốn góp CSH (TK 4111)",
        categoryVi = "Tài chính",
        voucherType = VoucherType.BC,
        supportsVat = false,
        supportsCogs = false,
        supportsPaymentMethod = true,
        defaultCashFlowCode = "31",
        ruleSummary = "Nợ 1111/1121 — Có 4111 (Vốn góp chủ sở hữu)"
    )
}

enum class PaymentChannel(val labelVi: String, val accountCode: String) {
    BANK_DEMAND("Tiền gửi không kỳ hạn (1121)", "1121"),
    CASH("Tiền mặt (1111)", "1111"),
    ON_CREDIT("Công nợ chưa thanh toán (131/331)", "")
}

/**
 * Automatic Double-Entry Posting Engine under Circular 99/2025/TT-BTC.
 * Translates high-level Vietnamese business transactions into balanced Debit/Credit lines
 * and determines voucher type & B03-DN cash flow classification automatically.
 */
object AutoPostingEngine {

    data class AutoPostingPreview(
        val voucherType: VoucherType,
        val cashFlowCode: String,
        val lines: List<JournalLine>,
        val vatAmount: Long,
        val grandTotal: Long
    )

    fun generatePosting(
        operation: AutoOperationType,
        paymentChannel: PaymentChannel,
        baseAmount: Long,
        vatRatePercent: Int,
        cogsAmount: Long,
        partnerName: String
    ): AutoPostingPreview {
        if (baseAmount <= 0L) {
            return AutoPostingPreview(operation.voucherType, "", emptyList(), 0L, 0L)
        }

        val vatAmount = if (operation.supportsVat && vatRatePercent > 0) {
            (baseAmount * vatRatePercent / 100.0).roundToLong()
        } else 0L

        val effectivePaymentAccount = when (paymentChannel) {
            PaymentChannel.CASH -> "1111"
            PaymentChannel.BANK_DEMAND -> "1121"
            PaymentChannel.ON_CREDIT -> when (operation) {
                AutoOperationType.SALE_GOODS, AutoOperationType.SALE_SERVICE -> "131"
                AutoOperationType.PURCHASE_GOODS, AutoOperationType.PURCHASE_MATERIAL,
                AutoOperationType.OPERATING_EXPENSE_ADMIN, AutoOperationType.OPERATING_EXPENSE_SELLING,
                AutoOperationType.PURCHASE_BIOLOGICAL_ASSET -> "331"
                else -> "1121"
            }
        }

        val effectiveVoucherType = when {
            operation == AutoOperationType.CASH_RECEIPT_AR || operation == AutoOperationType.RECEIVE_CAPITAL ->
                if (effectivePaymentAccount == "1111") VoucherType.PT else VoucherType.BC
            operation == AutoOperationType.CASH_PAYMENT_AP || operation == AutoOperationType.PAY_SALARY ||
                operation == AutoOperationType.PAY_CIT_TAX ->
                if (effectivePaymentAccount == "1111") VoucherType.PC else VoucherType.BN
            operation == AutoOperationType.OPERATING_EXPENSE_ADMIN || operation == AutoOperationType.OPERATING_EXPENSE_SELLING ->
                when (effectivePaymentAccount) {
                    "1111" -> VoucherType.PC
                    "1121" -> VoucherType.BN
                    else -> VoucherType.PKT
                }
            else -> operation.voucherType
        }

        val lines = mutableListOf<JournalLine>()
        val partnerSuffix = if (partnerName.isNotBlank()) " — $partnerName" else ""

        when (operation) {
            AutoOperationType.SALE_GOODS -> {
                lines.add(JournalLine(effectivePaymentAccount, "5111", baseAmount, "Doanh thu bán hàng hóa$partnerSuffix"))
                if (vatAmount > 0L) {
                    lines.add(JournalLine(effectivePaymentAccount, "3331", vatAmount, "Thuế GTGT đầu ra $vatRatePercent%"))
                }
                if (cogsAmount > 0L) {
                    lines.add(JournalLine("632", "156", cogsAmount, "Giá vốn hàng hóa xuất bán"))
                }
            }
            AutoOperationType.SALE_SERVICE -> {
                lines.add(JournalLine(effectivePaymentAccount, "5113", baseAmount, "Doanh thu cung cấp dịch vụ$partnerSuffix"))
                if (vatAmount > 0L) {
                    lines.add(JournalLine(effectivePaymentAccount, "3331", vatAmount, "Thuế GTGT đầu ra $vatRatePercent%"))
                }
            }
            AutoOperationType.PURCHASE_GOODS -> {
                lines.add(JournalLine("156", effectivePaymentAccount, baseAmount, "Mua hàng hóa nhập kho$partnerSuffix"))
                if (vatAmount > 0L) {
                    lines.add(JournalLine("1331", effectivePaymentAccount, vatAmount, "Thuế GTGT đầu vào $vatRatePercent%"))
                }
            }
            AutoOperationType.PURCHASE_MATERIAL -> {
                lines.add(JournalLine("152", effectivePaymentAccount, baseAmount, "Mua nguyên vật liệu nhập kho$partnerSuffix"))
                if (vatAmount > 0L) {
                    lines.add(JournalLine("1331", effectivePaymentAccount, vatAmount, "Thuế GTGT đầu vào $vatRatePercent%"))
                }
            }
            AutoOperationType.CASH_RECEIPT_AR -> {
                val cashAcc = if (paymentChannel == PaymentChannel.CASH) "1111" else "1121"
                lines.add(JournalLine(cashAcc, "131", baseAmount, "Thu hồi công nợ khách hàng$partnerSuffix"))
            }
            AutoOperationType.CASH_PAYMENT_AP -> {
                val cashAcc = if (paymentChannel == PaymentChannel.CASH) "1111" else "1121"
                lines.add(JournalLine("331", cashAcc, baseAmount, "Thanh toán công nợ nhà cung cấp$partnerSuffix"))
            }
            AutoOperationType.OPERATING_EXPENSE_ADMIN -> {
                lines.add(JournalLine("642", effectivePaymentAccount, baseAmount, "Chi phí quản lý doanh nghiệp$partnerSuffix"))
                if (vatAmount > 0L) {
                    lines.add(JournalLine("1331", effectivePaymentAccount, vatAmount, "Thuế GTGT đầu vào $vatRatePercent%"))
                }
            }
            AutoOperationType.OPERATING_EXPENSE_SELLING -> {
                lines.add(JournalLine("641", effectivePaymentAccount, baseAmount, "Chi phí bán hàng$partnerSuffix"))
                if (vatAmount > 0L) {
                    lines.add(JournalLine("1331", effectivePaymentAccount, vatAmount, "Thuế GTGT đầu vào $vatRatePercent%"))
                }
            }
            AutoOperationType.PAY_SALARY -> {
                val cashAcc = if (paymentChannel == PaymentChannel.CASH) "1111" else "1121"
                lines.add(JournalLine("334", cashAcc, baseAmount, "Chi trả lương người lao động$partnerSuffix"))
            }
            AutoOperationType.PURCHASE_BIOLOGICAL_ASSET -> {
                lines.add(JournalLine("2151", effectivePaymentAccount, baseAmount, "Đầu tư tài sản sinh học (TT99)$partnerSuffix"))
            }
            AutoOperationType.PAY_CIT_TAX -> {
                val cashAcc = if (paymentChannel == PaymentChannel.CASH) "1111" else "1121"
                lines.add(JournalLine("3334", cashAcc, baseAmount, "Nộp thuế TNDN vào NSNN"))
            }
            AutoOperationType.RECEIVE_CAPITAL -> {
                val cashAcc = if (paymentChannel == PaymentChannel.CASH) "1111" else "1121"
                lines.add(JournalLine(cashAcc, "4111", baseAmount, "Nhận vốn góp của chủ sở hữu$partnerSuffix"))
            }
        }

        val cashInvolved = lines.any {
            AccountingEngine.isCashEquivalentAccount(it.debitAccount) ||
                AccountingEngine.isCashEquivalentAccount(it.creditAccount)
        }
        val cashFlow = if (cashInvolved) operation.defaultCashFlowCode else ""

        return AutoPostingPreview(
            voucherType = effectiveVoucherType,
            cashFlowCode = cashFlow,
            lines = lines,
            vatAmount = vatAmount,
            grandTotal = lines.sumOf { it.amount }
        )
    }

    /**
     * Computes period-aware Accounts Receivable (TK 131) and Accounts Payable (TK 331) summaries
     * and itemized chronological ledger statements for all directory partners as well as any
     * counterparty names referenced on posted TK 131/331 vouchers.
     */
    fun computePartnerDebtSummaries(
        partners: List<BusinessPartner>,
        vouchers: List<AccountingVoucher>,
        fiscalYear: Long? = null,
        period: ReportPeriod = ReportPeriod.FULL_YEAR
    ): List<PartnerDebtSummary> {
        val posted = vouchers
            .filter { it.resolvedStatus() == VoucherStatus.POSTED }
            .sortedWith(compareBy<AccountingVoucher> { it.voucherDate }.thenBy { it.voucherNo })

        val startDate = fiscalYear?.let { period.startDate(it) }
        val endDate = fiscalYear?.let { period.endDate(it) }

        fun normalizeKey(raw: String): String =
            raw.trim().lowercase().replace(Regex("\\s+"), " ")

        val directoryByName = partners.associateBy { normalizeKey(it.name) }
        val directoryByCode = partners.associateBy { normalizeKey(it.partnerCode) }

        // Build virtual partners for any posted 131/331 voucher referencing a counterparty not in directory
        val virtualPartners = linkedMapOf<String, BusinessPartner>()
        var virtualIndex = 1
        posted.forEach { v ->
            val hasDebtLine = v.lines.any {
                it.debitAccount.startsWith("131") || it.creditAccount.startsWith("131") ||
                    it.debitAccount.startsWith("331") || it.creditAccount.startsWith("331")
            }
            if (!hasDebtLine) return@forEach
            val rawName = v.partnerName.trim().ifBlank { "Đối tượng chưa định danh" }
            val key = normalizeKey(rawName)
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
                    defaultAccount = inferredType.defaultAccount
                )
                virtualIndex++
            }
        }

        val allEntries: List<Pair<BusinessPartner, Boolean>> =
            partners.sortedBy { it.partnerCode }.map { it to true } +
                virtualPartners.values.map { it to false }

        return allEntries.map { (partner, isDirectory) ->
            val nameKey = normalizeKey(partner.name)
            val codeKey = normalizeKey(partner.partnerCode)

            val matched = posted.filter { v ->
                val vKey = normalizeKey(v.partnerName.trim().ifBlank { "Đối tượng chưa định danh" })
                vKey == nameKey || (isDirectory && codeKey.isNotBlank() && vKey == codeKey)
            }

            var openingAr131 = partner.openingReceivable
            var periodArIncrease = 0L
            var periodArDecrease = 0L

            var openingAp331 = partner.openingPayable
            var periodApIncrease = 0L
            var periodApDecrease = 0L

            val arEntries = mutableListOf<PartnerDebtLedgerEntry>()
            val apEntries = mutableListOf<PartnerDebtLedgerEntry>()
            var lastDate = ""
            var debtVoucherCount = 0

            // First pass: accumulate prior-period movements into opening balances
            if (startDate != null) {
                matched.filter { it.voucherDate.isNotBlank() && it.voucherDate < startDate }.forEach { v ->
                    v.lines.forEach { l ->
                        if (l.debitAccount.startsWith("131")) openingAr131 += l.amount
                        if (l.creditAccount.startsWith("131")) openingAr131 -= l.amount
                        if (l.creditAccount.startsWith("331")) openingAp331 += l.amount
                        if (l.debitAccount.startsWith("331")) openingAp331 -= l.amount
                    }
                }
            }

            var runningAr = openingAr131
            var runningAp = openingAp331

            // Second pass: current period movements & running statement entries
            val inPeriodVouchers = matched.filter { v ->
                if (startDate == null || endDate == null) {
                    true
                } else {
                    v.voucherDate >= startDate && v.voucherDate <= endDate
                }
            }

            inPeriodVouchers.forEach { v ->
                var voucherTouchedDebt = false
                v.lines.forEach { l ->
                    val desc = l.lineNote.ifBlank { v.description }
                    if (l.debitAccount.startsWith("131")) {
                        periodArIncrease += l.amount
                        runningAr += l.amount
                        voucherTouchedDebt = true
                        arEntries.add(
                            PartnerDebtLedgerEntry(
                                voucherId = v.id,
                                voucherNo = v.voucherNo,
                                voucherDate = v.voucherDate,
                                dueDate = v.dueDate,
                                voucherType = v.resolvedType(),
                                description = desc,
                                accountCode = l.debitAccount,
                                correspondentAccount = l.creditAccount,
                                debitAmount = l.amount,
                                creditAmount = 0L,
                                runningBalance = runningAr
                            )
                        )
                    }
                    if (l.creditAccount.startsWith("131")) {
                        periodArDecrease += l.amount
                        runningAr -= l.amount
                        voucherTouchedDebt = true
                        arEntries.add(
                            PartnerDebtLedgerEntry(
                                voucherId = v.id,
                                voucherNo = v.voucherNo,
                                voucherDate = v.voucherDate,
                                dueDate = v.dueDate,
                                voucherType = v.resolvedType(),
                                description = desc,
                                accountCode = l.creditAccount,
                                correspondentAccount = l.debitAccount,
                                debitAmount = 0L,
                                creditAmount = l.amount,
                                runningBalance = runningAr
                            )
                        )
                    }
                    if (l.creditAccount.startsWith("331")) {
                        periodApIncrease += l.amount
                        runningAp += l.amount
                        voucherTouchedDebt = true
                        apEntries.add(
                            PartnerDebtLedgerEntry(
                                voucherId = v.id,
                                voucherNo = v.voucherNo,
                                voucherDate = v.voucherDate,
                                dueDate = v.dueDate,
                                voucherType = v.resolvedType(),
                                description = desc,
                                accountCode = l.creditAccount,
                                correspondentAccount = l.debitAccount,
                                debitAmount = 0L,
                                creditAmount = l.amount,
                                runningBalance = runningAp
                            )
                        )
                    }
                    if (l.debitAccount.startsWith("331")) {
                        periodApDecrease += l.amount
                        runningAp -= l.amount
                        voucherTouchedDebt = true
                        apEntries.add(
                            PartnerDebtLedgerEntry(
                                voucherId = v.id,
                                voucherNo = v.voucherNo,
                                voucherDate = v.voucherDate,
                                dueDate = v.dueDate,
                                voucherType = v.resolvedType(),
                                description = desc,
                                accountCode = l.debitAccount,
                                correspondentAccount = l.creditAccount,
                                debitAmount = l.amount,
                                creditAmount = 0L,
                                runningBalance = runningAp
                            )
                        )
                    }
                }
                if (voucherTouchedDebt) {
                    debtVoucherCount++
                    if (v.voucherDate > lastDate) lastDate = v.voucherDate
                }
            }

            PartnerDebtSummary(
                partner = partner,
                openingReceivable131 = openingAr131,
                periodReceivableIncrease131 = periodArIncrease,
                periodReceivableDecrease131 = periodArDecrease,
                receivableBalance131 = runningAr,
                openingPayable331 = openingAp331,
                periodPayableIncrease331 = periodApIncrease,
                periodPayableDecrease331 = periodApDecrease,
                payableBalance331 = runningAp,
                voucherCount = if (debtVoucherCount > 0) debtVoucherCount else inPeriodVouchers.size,
                lastVoucherDate = lastDate.ifBlank { inPeriodVouchers.lastOrNull()?.voucherDate.orEmpty() },
                isDirectoryPartner = isDirectory,
                receivableEntries = arEntries,
                payableEntries = apEntries
            )
        }
    }

    /**
     * Builds a ready-to-post Circular 99/2025/TT-BTC voucher for settling Customer Receivable (131)
     * or Supplier Payable (331) via Bank (1121) or Cash (1111).
     */
    fun buildDebtSettlementVoucher(
        partnerName: String,
        isReceivable131: Boolean,
        amount: Long,
        payByBank: Boolean,
        voucherDate: String,
        note: String,
        nextSequence: Int
    ): AccountingVoucher {
        require(amount > 0L) { "Số tiền thanh toán công nợ phải lớn hơn 0." }
        val cashAccount = if (payByBank) "1121" else "1111"
        val voucherType = if (isReceivable131) {
            if (payByBank) VoucherType.BC else VoucherType.PT
        } else {
            if (payByBank) VoucherType.BN else VoucherType.PC
        }
        val yearPart = voucherDate.take(4).ifBlank { "2026" }
        val voucherNo = "${voucherType.code}-$yearPart-${nextSequence.toString().padStart(3, '0')}"
        val defaultDesc = if (isReceivable131) {
            "Thu tiền công nợ khách hàng — $partnerName"
        } else {
            "Thanh toán công nợ nhà cung cấp — $partnerName"
        }
        val finalDesc = note.trim().ifBlank { defaultDesc }
        val line = if (isReceivable131) {
            JournalLine(
                debitAccount = cashAccount,
                creditAccount = "131",
                amount = amount,
                lineNote = finalDesc
            )
        } else {
            JournalLine(
                debitAccount = "331",
                creditAccount = cashAccount,
                amount = amount,
                lineNote = finalDesc
            )
        }
        return AccountingVoucher(
            voucherNo = voucherNo,
            voucherType = voucherType.name,
            voucherDate = voucherDate,
            description = finalDesc,
            partnerName = partnerName.trim(),
            referenceNo = "",
            cashFlowCode = if (isReceivable131) "01" else "02",
            status = VoucherStatus.POSTED.name,
            totalAmount = amount,
            lines = listOf(line)
        )
    }
}

