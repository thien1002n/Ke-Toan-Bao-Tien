package com.example

import com.example.data.network.VietnamTaxCodeLookupService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VietnamTaxCodeLookupServiceTest {

    @Test
    fun `normalizeTaxCode validates 10-digit and 13-digit branch MST formats`() {
        assertEquals("0316956049", VietnamTaxCodeLookupService.normalizeTaxCode(" 0316956049 "))
        assertEquals("0316956049-001", VietnamTaxCodeLookupService.normalizeTaxCode("0316956049-001"))
        assertEquals("0316956049-001", VietnamTaxCodeLookupService.normalizeTaxCode("0316956049001"))
        assertNull(VietnamTaxCodeLookupService.normalizeTaxCode("12345"))
        assertNull(VietnamTaxCodeLookupService.normalizeTaxCode("0316956049-01"))
        assertNull(VietnamTaxCodeLookupService.normalizeTaxCode("ABC1234567"))
    }

    @Test
    fun `parseGdtPublicResponse extracts official Tổng cục Thuế fields and maps status codes`() {
        val gdtPayload = """
            {
              "mst": "0100109106",
              "tennnt": "TẬP ĐOÀN CÔNG NGHIỆP - VIỄN THÔNG QUÂN ĐỘI",
              "dchinnt": "Lô D26 Khu đô thị mới Cầu Giấy, Phường Yên Hòa, Quận Cầu Giấy, Hà Nội",
              "tthai": "00",
              "tenCqt": "Cục Thuế Thành phố Hà Nội"
            }
        """.trimIndent()

        val parsed = VietnamTaxCodeLookupService.parseGdtPublicResponse(gdtPayload, "0100109106")
        assertNotNull(parsed)
        assertEquals("0100109106", parsed!!.taxCode)
        assertEquals("TẬP ĐOÀN CÔNG NGHIỆP - VIỄN THÔNG QUÂN ĐỘI", parsed.name)
        assertEquals("Lô D26 Khu đô thị mới Cầu Giấy, Phường Yên Hòa, Quận Cầu Giấy, Hà Nội", parsed.address)
        assertEquals("Cục Thuế Thành phố Hà Nội", parsed.taxAuthority)
        assertEquals("Tổng cục Thuế", parsed.sourceLabel)
        assertTrue(parsed.isOfficialGdt)
        assertFalse(parsed.isInactiveStatus)
        assertTrue(parsed.status.contains("đang hoạt động"))

        val suspendedPayload = """
            {
              "success": true,
              "data": {
                "taxcode": "0316956049",
                "tenNNT": "CÔNG TY TNHH ABC",
                "dctsdchi": "Quận 1, TP.HCM",
                "tthai": "06"
              }
            }
        """.trimIndent()
        val suspended = VietnamTaxCodeLookupService.parseGdtPublicResponse(suspendedPayload, "0316956049")
        assertNotNull(suspended)
        assertTrue(suspended!!.isInactiveStatus)
        assertTrue(suspended.status.contains("không hoạt động"))
    }

    @Test
    fun `parseVietQrResponse extracts enterprise name and address accurately`() {
        val sample = """
            {
              "code": "00",
              "desc": "Success - Thành công",
              "data": {
                "id": "0100109106",
                "name": "TẬP ĐOÀN CÔNG NGHIỆP - VIỄN THÔNG QUÂN ĐỘI",
                "internationalName": "VIETTEL GROUP",
                "shortName": "VIETTEL",
                "address": "Số 1 phố Giang Văn Minh, Phường Kim Mã, Quận Ba Đình, Hà Nội"
              }
            }
        """.trimIndent()

        val parsed = VietnamTaxCodeLookupService.parseVietQrResponse(sample, "0100109106")
        assertNotNull(parsed)
        assertEquals("0100109106", parsed!!.taxCode)
        assertEquals("TẬP ĐOÀN CÔNG NGHIỆP - VIỄN THÔNG QUÂN ĐỘI", parsed.name)
        assertEquals("Số 1 phố Giang Văn Minh, Phường Kim Mã, Quận Ba Đình, Hà Nội", parsed.address)
        assertEquals("VIETTEL", parsed.shortName)
        assertEquals("VietQR", parsed.sourceLabel)
    }

    @Test
    fun `parseEsgooResponse decodes unicode escapes and extracts business fields`() {
        val sample = """
            {
              "error": 0,
              "error_text": "L\u1ea5y d\u1eef li\u1ec7u th\u00e0nh c\u00f4ng",
              "data": {
                "ten": "C\u00d4NG TY TNHH C\u01a0 KH\u00cd B\u1ea2O TI\u1ebeN",
                "mst": "0316956049",
                "dc": "490A \u0110i\u1ec7n Bi\u00ean Ph\u1ee7, Qu\u1eadn B\u00ecnh Th\u1ea1nh, TP.HCM",
                "daidien": "NGUY\u1ec4N V\u0102N AN",
                "tinhtrang": "\u0110ang ho\u1ea1t \u0111\u1ed9ng"
              }
            }
        """.trimIndent()

        val parsed = VietnamTaxCodeLookupService.parseEsgooResponse(sample, "0316956049")
        assertNotNull(parsed)
        assertEquals("0316956049", parsed!!.taxCode)
        assertEquals("CÔNG TY TNHH CƠ KHÍ BẢO TIẾN", parsed.name)
        assertEquals("490A Điện Biên Phủ, Quận Bình Thạnh, TP.HCM", parsed.address)
        assertEquals("NGUYỄN VĂN AN", parsed.representative)
        assertEquals("Đang hoạt động", parsed.status)
        assertEquals("Dữ liệu TCT (Esgoo)", parsed.sourceLabel)
    }

    @Test
    fun `parsers return null on non-zero error codes`() {
        assertNull(
            VietnamTaxCodeLookupService.parseGdtPublicResponse(
                """{"error":"Not found"}""",
                "9999999999"
            )
        )
        assertNull(
            VietnamTaxCodeLookupService.parseVietQrResponse(
                """{"code":"404","desc":"Not found","data":null}""",
                "9999999999"
            )
        )
        assertNull(
            VietnamTaxCodeLookupService.parseEsgooResponse(
                """{"error":1,"error_text":"Không tìm thấy","data":null}""",
                "9999999999"
            )
        )
    }
}
