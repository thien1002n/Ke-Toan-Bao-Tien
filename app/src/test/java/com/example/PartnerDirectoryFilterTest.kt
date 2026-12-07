package com.example

import com.example.data.model.BusinessPartner
import com.example.data.model.PartnerDebtSummary
import com.example.data.model.PartnerType
import com.example.domain.PartnerDebtFilter
import com.example.domain.PartnerDirectoryFilter
import com.example.domain.PartnerSortOption
import org.junit.Assert.assertEquals
import org.junit.Test

class PartnerDirectoryFilterTest {

    private val samplePartners = listOf(
        PartnerDebtSummary(
            partner = BusinessPartner(
                id = "1",
                partnerCode = "KH001",
                name = "CÔNG TY TNHH CƠ KHÍ BẢO TIẾN",
                partnerType = PartnerType.CUSTOMER.name,
                taxCode = "0316956049",
                phone = "0909 123 456",
                address = "490A Điện Biên Phủ, Quận Bình Thạnh, TP.HCM",
                defaultAccount = "131"
            ),
            receivableBalance131 = 15_000_000L,
            payableBalance331 = 0L
        ),
        PartnerDebtSummary(
            partner = BusinessPartner(
                id = "2",
                partnerCode = "NCC001",
                name = "Công ty Cổ phần Thép Đông Á",
                partnerType = PartnerType.SUPPLIER.name,
                taxCode = "3700560000-001",
                phone = "0274-373-2369",
                address = "KCN Sóng Thần 2, Dĩ An, Bình Dương",
                defaultAccount = "331"
            ),
            receivableBalance131 = 0L,
            payableBalance331 = 42_000_000L
        ),
        PartnerDebtSummary(
            partner = BusinessPartner(
                id = "3",
                partnerCode = "NV001",
                name = "Nguyễn Văn Đạt",
                partnerType = PartnerType.EMPLOYEE.name,
                taxCode = "",
                phone = "0912345678",
                address = "Quận 1, TP.HCM",
                defaultAccount = "141"
            ),
            receivableBalance131 = 0L,
            payableBalance331 = 0L
        )
    )

    @Test
    fun `accent insensitive multi-token search matches name, address, tax code, and phone`() {
        val byNameNoAccent = PartnerDirectoryFilter.filterAndSort(samplePartners, "bao tien")
        assertEquals(listOf("KH001"), byNameNoAccent.map { it.partner.partnerCode })

        val byVietnameseD = PartnerDirectoryFilter.filterAndSort(samplePartners, "dong a binh duong")
        assertEquals(listOf("NCC001"), byVietnameseD.map { it.partner.partnerCode })

        val byRawTaxDigits = PartnerDirectoryFilter.filterAndSort(samplePartners, "3700560000001")
        assertEquals(listOf("NCC001"), byRawTaxDigits.map { it.partner.partnerCode })

        val byPhoneDigits = PartnerDirectoryFilter.filterAndSort(samplePartners, "0909123456")
        assertEquals(listOf("KH001"), byPhoneDigits.map { it.partner.partnerCode })
    }

    @Test
    fun `type, debt, and tax code filters narrow partners accurately`() {
        val onlyReceivable = PartnerDirectoryFilter.filterAndSort(
            items = samplePartners,
            query = "",
            debtFilter = PartnerDebtFilter.RECEIVABLE_131
        )
        assertEquals(listOf("KH001"), onlyReceivable.map { it.partner.partnerCode })

        val onlyPayable = PartnerDirectoryFilter.filterAndSort(
            items = samplePartners,
            query = "",
            debtFilter = PartnerDebtFilter.PAYABLE_331
        )
        assertEquals(listOf("NCC001"), onlyPayable.map { it.partner.partnerCode })

        val withMst = PartnerDirectoryFilter.filterAndSort(
            items = samplePartners,
            query = "",
            onlyWithTaxCode = true
        )
        assertEquals(2, withMst.size)

        val employeesOnly = PartnerDirectoryFilter.filterAndSort(
            items = samplePartners,
            query = "dat",
            partnerType = PartnerType.EMPLOYEE
        )
        assertEquals(listOf("NV001"), employeesOnly.map { it.partner.partnerCode })
    }

    @Test
    fun `sort options order partners by debt descending and partner code`() {
        val byDebt = PartnerDirectoryFilter.filterAndSort(
            items = samplePartners,
            query = "",
            sortOption = PartnerSortOption.DEBT_DESC
        )
        assertEquals(listOf("NCC001", "KH001", "NV001"), byDebt.map { it.partner.partnerCode })

        val byCode = PartnerDirectoryFilter.filterAndSort(
            items = samplePartners,
            query = "",
            sortOption = PartnerSortOption.CODE_ASC
        )
        assertEquals(listOf("KH001", "NCC001", "NV001"), byCode.map { it.partner.partnerCode })
    }
}
