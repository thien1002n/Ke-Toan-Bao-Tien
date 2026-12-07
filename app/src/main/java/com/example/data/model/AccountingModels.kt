package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CompanyProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyName: String = "Công Ty TNHH Dịch Vụ Phát Triển Cơ Khí Bảo Tiến",
    val taxCode: String = "",
    val address: String = "",
    val fiscalYear: Long = 2026L,
    val accountingCurrency: String = "VND",
    val corporateTaxRate: Double = 20.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LedgerAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val code: String = "",
    val name: String = "",
    val parentCode: String = "",
    val accountClass: Long = 1L,
    val nature: String = AccountNature.DEBIT.name,
    val openingDebit: Long = 0L,
    val openingCredit: Long = 0L,
    val customAccount: Boolean = false,
    val tt99Note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedNature(): AccountNature =
        AccountNature.entries.firstOrNull { it.name == nature } ?: AccountNature.DEBIT
}

@Keep
@IgnoreExtraProperties
data class JournalLine(
    val debitAccount: String = "",
    val creditAccount: String = "",
    val amount: Long = 0L,
    val lineNote: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "debitAccount" to debitAccount.trim(),
        "creditAccount" to creditAccount.trim(),
        "amount" to amount,
        "lineNote" to lineNote.trim()
    )
}

@Keep
@IgnoreExtraProperties
data class AccountingVoucher(
    @DocumentId val id: String = "",
    val userId: String = "",
    val voucherNo: String = "",
    val voucherType: String = VoucherType.PKT.name,
    val voucherDate: String = "2026-01-01",
    val dueDate: String = "",
    val description: String = "",
    val partnerName: String = "",
    val referenceNo: String = "",
    val cashFlowCode: String = "",
    val status: String = VoucherStatus.POSTED.name,
    val totalAmount: Long = 0L,
    val lines: List<JournalLine> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): VoucherType =
        VoucherType.entries.firstOrNull { it.name == voucherType } ?: VoucherType.PKT

    fun resolvedStatus(): VoucherStatus =
        VoucherStatus.entries.firstOrNull { it.name == status } ?: VoucherStatus.POSTED
}

@Keep
@IgnoreExtraProperties
data class BusinessPartner(
    @DocumentId val id: String = "",
    val userId: String = "",
    val partnerCode: String = "",
    val name: String = "",
    val partnerType: String = PartnerType.CUSTOMER.name,
    val taxCode: String = "",
    val phone: String = "",
    val address: String = "",
    val defaultAccount: String = "131",
    val openingReceivable: Long = 0L,
    val openingPayable: Long = 0L,
    val paymentTermDays: Long = 30L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): PartnerType =
        PartnerType.entries.firstOrNull { it.name == partnerType } ?: PartnerType.CUSTOMER
}

enum class PartnerType(val labelVi: String, val defaultAccount: String) {
    CUSTOMER("Khách hàng", "131"),
    SUPPLIER("Nhà cung cấp", "331"),
    BOTH("Khách hàng & NCC", "131"),
    EMPLOYEE("Nhân viên", "334")
}

enum class WorkspaceRole(
    val labelVi: String,
    val shortLabelVi: String,
    val permissionsSummaryVi: String
) {
    OWNER(
        labelVi = "Chủ sở hữu",
        shortLabelVi = "Chủ sở hữu",
        permissionsSummaryVi = "Toàn quyền sổ sách, thông tin doanh nghiệp và liên kết phân quyền thành viên"
    ),
    CHIEF_ACCOUNTANT(
        labelVi = "Kế toán trưởng",
        shortLabelVi = "KT trưởng",
        permissionsSummaryVi = "Ghi/sửa/xóa chứng từ, kết chuyển cuối kỳ 911, quản lý hệ thống tài khoản, đối tượng và xuất BCTC"
    ),
    ACCOUNTANT(
        labelVi = "Kế toán viên",
        shortLabelVi = "KT viên",
        permissionsSummaryVi = "Lập và sửa chứng từ thường, đối tượng, xuất BCTC; giới hạn xóa, kết chuyển 911 và sửa tài khoản"
    ),
    VIEWER(
        labelVi = "Chỉ xem",
        shortLabelVi = "Chỉ xem",
        permissionsSummaryVi = "Chỉ được xem sổ sách, Báo cáo tài chính và xuất tệp; không có quyền ghi hay chỉnh sửa"
    ),
    CUSTOM(
        labelVi = "Tùy chỉnh",
        shortLabelVi = "Tùy chỉnh",
        permissionsSummaryVi = "Phân quyền chi tiết từng chức năng theo lựa chọn riêng của Chủ sở hữu"
    );

    val canEditCompanyProfile: Boolean get() = this == OWNER
    val canManageMembers: Boolean get() = this == OWNER

    companion object {
        val presetRoles: List<WorkspaceRole> = listOf(CHIEF_ACCOUNTANT, ACCOUNTANT, VIEWER)
        val assignableRoles: List<WorkspaceRole> = listOf(CHIEF_ACCOUNTANT, ACCOUNTANT, VIEWER, CUSTOM)
    }
}

@Keep
@IgnoreExtraProperties
data class WorkspacePermissions(
    val canWriteVouchers: Boolean = false,
    val canDeleteVouchers: Boolean = false,
    val canClosePeriod: Boolean = false,
    val canManageAccounts: Boolean = false,
    val canWritePartners: Boolean = false,
    val canDeletePartners: Boolean = false,
    val canExportReports: Boolean = true
) {
    fun toMap(): Map<String, Any> = mapOf(
        "canWriteVouchers" to canWriteVouchers,
        "canDeleteVouchers" to canDeleteVouchers,
        "canClosePeriod" to canClosePeriod,
        "canManageAccounts" to canManageAccounts,
        "canWritePartners" to canWritePartners,
        "canDeletePartners" to canDeletePartners,
        "canExportReports" to canExportReports
    )

    fun enabledCount(): Int = listOf(
        canWriteVouchers,
        canDeleteVouchers,
        canClosePeriod,
        canManageAccounts,
        canWritePartners,
        canDeletePartners,
        canExportReports
    ).count { it }

    fun summaryVi(): String {
        val items = buildList {
            if (canWriteVouchers) add("Lập/sửa CT")
            if (canDeleteVouchers) add("Xóa CT")
            if (canClosePeriod) add("Kết chuyển 911")
            if (canManageAccounts) add("Quản lý TK")
            if (canWritePartners) add("Thêm/sửa KH-NCC")
            if (canDeletePartners) add("Xóa KH-NCC")
            if (canExportReports) add("Xuất BCTC")
        }
        return if (items.isEmpty()) "Chỉ xem sổ sách & báo cáo trên ứng dụng" else items.joinToString(" • ")
    }

    fun matchingPresetRole(): WorkspaceRole = when (this) {
        CHIEF_ACCOUNTANT_DEFAULTS -> WorkspaceRole.CHIEF_ACCOUNTANT
        ACCOUNTANT_DEFAULTS -> WorkspaceRole.ACCOUNTANT
        VIEWER_DEFAULTS -> WorkspaceRole.VIEWER
        else -> WorkspaceRole.CUSTOM
    }

    companion object {
        val OWNER_DEFAULTS = WorkspacePermissions(
            canWriteVouchers = true,
            canDeleteVouchers = true,
            canClosePeriod = true,
            canManageAccounts = true,
            canWritePartners = true,
            canDeletePartners = true,
            canExportReports = true
        )
        val CHIEF_ACCOUNTANT_DEFAULTS = WorkspacePermissions(
            canWriteVouchers = true,
            canDeleteVouchers = true,
            canClosePeriod = true,
            canManageAccounts = true,
            canWritePartners = true,
            canDeletePartners = true,
            canExportReports = true
        )
        val ACCOUNTANT_DEFAULTS = WorkspacePermissions(
            canWriteVouchers = true,
            canDeleteVouchers = false,
            canClosePeriod = false,
            canManageAccounts = false,
            canWritePartners = true,
            canDeletePartners = false,
            canExportReports = true
        )
        val VIEWER_DEFAULTS = WorkspacePermissions(
            canWriteVouchers = false,
            canDeleteVouchers = false,
            canClosePeriod = false,
            canManageAccounts = false,
            canWritePartners = false,
            canDeletePartners = false,
            canExportReports = true
        )

        fun forRole(role: WorkspaceRole): WorkspacePermissions = when (role) {
            WorkspaceRole.OWNER -> OWNER_DEFAULTS
            WorkspaceRole.CHIEF_ACCOUNTANT -> CHIEF_ACCOUNTANT_DEFAULTS
            WorkspaceRole.ACCOUNTANT -> ACCOUNTANT_DEFAULTS
            WorkspaceRole.VIEWER -> VIEWER_DEFAULTS
            WorkspaceRole.CUSTOM -> VIEWER_DEFAULTS
        }
    }
}

enum class LinkStatus(val labelVi: String) {
    PENDING("Chờ xác nhận"),
    ACTIVE("Đang liên kết"),
    REVOKED("Đã thu hồi")
}

@Keep
@IgnoreExtraProperties
data class WorkspaceLink(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerEmail: String = "",
    val companyName: String = "",
    val memberEmail: String = "",
    val memberUid: String = "",
    val memberDisplayName: String = "",
    val role: String = WorkspaceRole.VIEWER.name,
    val permissions: WorkspacePermissions? = null,
    val status: String = LinkStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedRole(): WorkspaceRole =
        WorkspaceRole.assignableRoles.firstOrNull { it.name == role } ?: WorkspaceRole.VIEWER

    fun resolvedPermissions(): WorkspacePermissions =
        permissions ?: WorkspacePermissions.forRole(resolvedRole())

    fun resolvedStatus(): LinkStatus =
        LinkStatus.entries.firstOrNull { it.name == status } ?: LinkStatus.PENDING
}

@Keep
@IgnoreExtraProperties
data class WorkspaceMember(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUid: String = "",
    val memberEmail: String = "",
    val linkId: String = "",
    val role: String = WorkspaceRole.VIEWER.name,
    val permissions: WorkspacePermissions? = null,
    val status: String = LinkStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedRole(): WorkspaceRole =
        WorkspaceRole.assignableRoles.firstOrNull { it.name == role } ?: WorkspaceRole.VIEWER

    fun resolvedPermissions(): WorkspacePermissions =
        permissions ?: WorkspacePermissions.forRole(resolvedRole())

    fun isActive(): Boolean = status == LinkStatus.ACTIVE.name
}

data class PartnerDebtLedgerEntry(
    val voucherId: String,
    val voucherNo: String,
    val voucherDate: String,
    val dueDate: String = "",
    val voucherType: VoucherType,
    val description: String,
    val accountCode: String,
    val correspondentAccount: String,
    val debitAmount: Long,
    val creditAmount: Long,
    val runningBalance: Long
)

data class PartnerDebtSummary(
    val partner: BusinessPartner,
    val openingReceivable131: Long = 0L,
    val periodReceivableIncrease131: Long = 0L,
    val periodReceivableDecrease131: Long = 0L,
    val receivableBalance131: Long = 0L,
    val openingPayable331: Long = 0L,
    val periodPayableIncrease331: Long = 0L,
    val periodPayableDecrease331: Long = 0L,
    val payableBalance331: Long = 0L,
    val voucherCount: Int = 0,
    val lastVoucherDate: String = "",
    val isDirectoryPartner: Boolean = true,
    val receivableEntries: List<PartnerDebtLedgerEntry> = emptyList(),
    val payableEntries: List<PartnerDebtLedgerEntry> = emptyList()
) {
    val hasReceivableActivity: Boolean
        get() = openingReceivable131 != 0L ||
            periodReceivableIncrease131 != 0L ||
            periodReceivableDecrease131 != 0L ||
            receivableBalance131 != 0L

    val hasPayableActivity: Boolean
        get() = openingPayable331 != 0L ||
            periodPayableIncrease331 != 0L ||
            periodPayableDecrease331 != 0L ||
            payableBalance331 != 0L

    val hasAnyOpenDebt: Boolean
        get() = receivableBalance131 != 0L || payableBalance331 != 0L
}

enum class AccountNature(val labelVi: String) {
    DEBIT("Dư Nợ"),
    CREDIT("Dư Có"),
    BOTH("Lưỡng tính")
}

enum class VoucherType(val code: String, val shortLabel: String, val fullLabel: String) {
    PT("PT", "Phiếu thu", "Phiếu thu tiền mặt"),
    PC("PC", "Phiếu chi", "Phiếu chi tiền mặt"),
    BC("BC", "Báo có", "Giấy báo Có (Thu TG không kỳ hạn)"),
    BN("BN", "Báo nợ", "Giấy báo Nợ (Chi TG không kỳ hạn)"),
    BH("BH", "Bán hàng", "Chứng từ bán hàng & doanh thu"),
    MH("MH", "Mua hàng", "Chứng từ mua hàng & nhập kho"),
    PKT("PKT", "Phiếu KT", "Phiếu kế toán tổng hợp"),
    KC("KC", "Kết chuyển", "Bút toán kết chuyển cuối kỳ")
}

enum class VoucherStatus(val labelVi: String) {
    POSTED("Đã ghi sổ"),
    DRAFT("Nháp")
}

enum class ReportPeriod(
    val labelVi: String,
    val shortCode: String,
    val startMonth: Int,
    val endMonth: Int
) {
    FULL_YEAR("Cả năm", "CN", 1, 12),
    Q1("Quý I (T1–T3)", "Q1", 1, 3),
    Q2("Quý II (T4–T6)", "Q2", 4, 6),
    Q3("Quý III (T7–T9)", "Q3", 7, 9),
    Q4("Quý IV (T10–T12)", "Q4", 10, 12),
    M01("Tháng 01", "T01", 1, 1),
    M02("Tháng 02", "T02", 2, 2),
    M03("Tháng 03", "T03", 3, 3),
    M04("Tháng 04", "T04", 4, 4),
    M05("Tháng 05", "T05", 5, 5),
    M06("Tháng 06", "T06", 6, 6),
    M07("Tháng 07", "T07", 7, 7),
    M08("Tháng 08", "T08", 8, 8),
    M09("Tháng 09", "T09", 9, 9),
    M10("Tháng 10", "T10", 10, 10),
    M11("Tháng 11", "T11", 11, 11),
    M12("Tháng 12", "T12", 12, 12);

    fun startDate(year: Long): String = "%04d-%02d-01".format(year, startMonth)
    fun endDate(year: Long): String = "%04d-%02d-31".format(year, endMonth)
    fun displayLabel(year: Long): String = "$labelVi/$year"
}

// Computed Trial Balance, General Ledger & Circular 99 Financial Statements

data class TrialBalanceRow(
    val accountCode: String,
    val accountName: String,
    val accountClass: Int,
    val openingDebit: Long,
    val openingCredit: Long,
    val periodDebit: Long,
    val periodCredit: Long,
    val closingDebit: Long,
    val closingCredit: Long,
    val tt99Note: String = ""
) {
    val hasActivityOrBalance: Boolean
        get() = openingDebit != 0L || openingCredit != 0L ||
            periodDebit != 0L || periodCredit != 0L ||
            closingDebit != 0L || closingCredit != 0L
}

data class TrialBalanceSummary(
    val rows: List<TrialBalanceRow>,
    val totalOpeningDebit: Long,
    val totalOpeningCredit: Long,
    val totalPeriodDebit: Long,
    val totalPeriodCredit: Long,
    val totalClosingDebit: Long,
    val totalClosingCredit: Long
) {
    val isOpeningBalanced: Boolean get() = totalOpeningDebit == totalOpeningCredit
    val isPeriodBalanced: Boolean get() = totalPeriodDebit == totalPeriodCredit
    val isClosingBalanced: Boolean get() = totalClosingDebit == totalClosingCredit
}

data class GeneralLedgerEntry(
    val voucherId: String,
    val voucherNo: String,
    val voucherDate: String,
    val description: String,
    val partnerName: String,
    val correspondentAccount: String,
    val debitAmount: Long,
    val creditAmount: Long,
    val runningNetBalance: Long
)

data class GeneralLedgerReport(
    val accountCode: String,
    val accountName: String,
    val openingDebit: Long,
    val openingCredit: Long,
    val entries: List<GeneralLedgerEntry>,
    val totalPeriodDebit: Long,
    val totalPeriodCredit: Long,
    val closingDebit: Long,
    val closingCredit: Long
)

data class StatementDrilldownItem(
    val label: String,
    val reference: String,
    val amount: Long
)

data class StatementLineItem(
    val code: String,
    val name: String,
    val currentAmount: Long,
    val openingAmount: Long = 0L,
    val formula: String,
    val isSectionHeader: Boolean = false,
    val isMajorTotal: Boolean = false,
    val isSubTotal: Boolean = false,
    val indentLevel: Int = 0,
    val tt99Highlight: String = "",
    val drilldown: List<StatementDrilldownItem> = emptyList()
)

data class BalanceSheetReport(
    val lines: List<StatementLineItem>,
    val totalAssets: Long,
    val totalAssetsOpening: Long,
    val totalLiabilities: Long,
    val totalEquity: Long,
    val totalResources: Long,
    val totalResourcesOpening: Long,
    val cashAndEquivalentsClosing: Long,
    val cashAndEquivalentsOpening: Long,
    val unclosedNetProfitIncluded: Long
) {
    val isBalanced: Boolean get() = totalAssets == totalResources
    val difference: Long get() = totalAssets - totalResources
}

data class IncomeStatementReport(
    val lines: List<StatementLineItem>,
    val grossRevenue: Long,
    val netRevenue: Long,
    val costOfGoodsSold: Long,
    val grossProfit: Long,
    val operatingExpenses: Long,
    val profitBeforeTax: Long,
    val corporateIncomeTax: Long,
    val netProfitAfterTax: Long
)

data class CashFlowStatementReport(
    val lines: List<StatementLineItem>,
    val operatingCashFlow: Long,
    val investingCashFlow: Long,
    val financingCashFlow: Long,
    val netCashChange: Long,
    val openingCash: Long,
    val fxImpact: Long,
    val closingCash: Long,
    val matchesBalanceSheetCash: Boolean
)

data class FinancialReportBundle(
    val trialBalance: TrialBalanceSummary,
    val balanceSheet: BalanceSheetReport,
    val incomeStatement: IncomeStatementReport,
    val cashFlowStatement: CashFlowStatementReport,
    val postedVoucherCount: Int,
    val draftVoucherCount: Int,
    val hasUnclosedPnL: Boolean
)

data class CashFlowOption(
    val code: String,
    val label: String,
    val section: String
)

enum class WeightUnit(val code: String, val labelVi: String) {
    KG("KG", "kg"),
    GRAM("GRAM", "g"),
    TON("TON", "tấn")
}

@Keep
@IgnoreExtraProperties
data class ProductItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productCode: String = "",
    val name: String = "",
    val weightValue: Double = 0.0,
    val weightUnit: String = WeightUnit.KG.name,
    val imageBase64: String = "",
    val imageDriveUrl: String = "",
    val imageDriveFileId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val unitLabel: String = "Cái",
    val unitPrice: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedWeightUnit(): WeightUnit =
        WeightUnit.entries.firstOrNull { it.name == weightUnit } ?: WeightUnit.KG

    fun weightInKg(): Double = when (resolvedWeightUnit()) {
        WeightUnit.KG -> weightValue
        WeightUnit.GRAM -> weightValue / 1000.0
        WeightUnit.TON -> weightValue * 1000.0
    }

    fun hasImage(): Boolean = imageDriveUrl.isNotBlank() || imageBase64.isNotBlank()
}

enum class ContractCategory(val code: String, val labelVi: String, val shortLabelVi: String) {
    SALES_PURCHASE("SALES_PURCHASE", "Hợp đồng mua bán", "HĐ Mua bán"),
    LABOR("LABOR", "Hợp đồng lao động", "HĐ Lao động")
}

enum class SalesContractDirection(val code: String, val labelVi: String, val shortLabelVi: String) {
    NONE("NONE", "Không áp dụng", "—"),
    SALES("SALES", "Hợp đồng bán ra (Khách hàng)", "Bán ra"),
    PURCHASE("PURCHASE", "Hợp đồng mua vào (Nhà cung cấp)", "Mua vào")
}

enum class ContractTermType(val code: String, val labelVi: String, val shortLabelVi: String) {
    FIXED_TERM("FIXED_TERM", "Xác định thời hạn", "Có thời hạn"),
    INDEFINITE("INDEFINITE", "Không xác định thời hạn (Vô thời hạn)", "Vô thời hạn")
}

enum class ContractStatus(val code: String, val labelVi: String) {
    ACTIVE("ACTIVE", "Đang hiệu lực"),
    RENEWED("RENEWED", "Đã gia hạn"),
    LIQUIDATED("LIQUIDATED", "Đã thanh lý"),
    TERMINATED("TERMINATED", "Đã chấm dứt")
}

@Keep
@IgnoreExtraProperties
data class ContractRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contractNo: String = "",
    val title: String = "",
    val contractCategory: String = ContractCategory.SALES_PURCHASE.name,
    val salesDirection: String = SalesContractDirection.SALES.name,
    val termType: String = ContractTermType.FIXED_TERM.name,
    val partyId: String = "",
    val partyName: String = "",
    val partyPhone: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val contractValue: Long = 0L,
    val reminderDaysBefore: Long = 30L,
    val status: String = ContractStatus.ACTIVE.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): ContractCategory =
        ContractCategory.entries.firstOrNull { it.name == contractCategory }
            ?: ContractCategory.SALES_PURCHASE

    fun resolvedSalesDirection(): SalesContractDirection =
        if (resolvedCategory() == ContractCategory.LABOR) {
            SalesContractDirection.NONE
        } else {
            SalesContractDirection.entries.firstOrNull {
                it.name == salesDirection && it != SalesContractDirection.NONE
            } ?: SalesContractDirection.SALES
        }

    fun resolvedTermType(): ContractTermType =
        ContractTermType.entries.firstOrNull { it.name == termType }
            ?: ContractTermType.FIXED_TERM

    fun resolvedStatus(): ContractStatus =
        ContractStatus.entries.firstOrNull { it.name == status }
            ?: ContractStatus.ACTIVE

    fun isIndefiniteTerm(): Boolean = resolvedTermType() == ContractTermType.INDEFINITE

    fun isActive(): Boolean = resolvedStatus() == ContractStatus.ACTIVE
}


