package com.example.data.model

/**
 * Authoritative Chart of Accounts under Circular 99/2025/TT-BTC (effective 01/01/2026),
 * replacing Circular 200/2014/TT-BTC.
 *
 * Key Circular 99 highlights embedded:
 * - Renamed 112: "Tiền gửi không kỳ hạn" (from "Tiền gửi ngân hàng")
 * - Added 1383: "Thuế tiêu thụ đặc biệt của hàng nhập khẩu"
 * - Updated 158: "Nguyên liệu, vật tư tại kho bảo thuế"
 * - Added 215 (2151, 2152, 2153): "Tài sản sinh học"
 * - Added 2295: "Dự phòng tổn thất tài sản sinh học"
 * - Added 82111 & 82112: Current CIT & Pillar 2 Global Minimum Tax
 * - Abolished 161, 417, 441, 461, 466, 611, 631 (441/466 balances transfer to 4118)
 */
object Circular99ChartOfAccounts {

    data class AccountSeed(
        val code: String,
        val name: String,
        val parentCode: String,
        val accountClass: Long,
        val nature: AccountNature,
        val tt99Note: String = ""
    )

    val defaultAccounts: List<AccountSeed> = listOf(
        // LOẠI 1: TÀI SẢN NGẮN HẠN
        AccountSeed("111", "Tiền mặt", "", 1, AccountNature.DEBIT),
        AccountSeed("1111", "Tiền Việt Nam", "111", 1, AccountNature.DEBIT),
        AccountSeed("1112", "Ngoại tệ", "111", 1, AccountNature.DEBIT),
        AccountSeed("112", "Tiền gửi không kỳ hạn", "", 1, AccountNature.DEBIT, "Đổi tên từ 'Tiền gửi ngân hàng' (TT99)"),
        AccountSeed("1121", "Tiền Việt Nam", "112", 1, AccountNature.DEBIT),
        AccountSeed("1122", "Ngoại tệ", "112", 1, AccountNature.DEBIT),
        AccountSeed("113", "Tiền đang chuyển", "", 1, AccountNature.DEBIT),
        AccountSeed("121", "Chứng khoán kinh doanh", "", 1, AccountNature.DEBIT),
        AccountSeed("128", "Đầu tư nắm giữ đến ngày đáo hạn", "", 1, AccountNature.DEBIT),
        AccountSeed("1281", "Tiền gửi có kỳ hạn", "128", 1, AccountNature.DEBIT),
        AccountSeed("1282", "Trái phiếu", "128", 1, AccountNature.DEBIT),
        AccountSeed("1283", "Cho vay", "128", 1, AccountNature.DEBIT),
        AccountSeed("131", "Phải thu của khách hàng", "", 1, AccountNature.BOTH),
        AccountSeed("133", "Thuế GTGT được khấu trừ", "", 1, AccountNature.DEBIT),
        AccountSeed("1331", "Thuế GTGT được khấu trừ của hàng hóa, dịch vụ", "133", 1, AccountNature.DEBIT),
        AccountSeed("1332", "Thuế GTGT được khấu trừ của TSCĐ", "133", 1, AccountNature.DEBIT),
        AccountSeed("136", "Phải thu nội bộ", "", 1, AccountNature.DEBIT),
        AccountSeed("138", "Phải thu khác", "", 1, AccountNature.BOTH),
        AccountSeed("1383", "Thuế tiêu thụ đặc biệt của hàng nhập khẩu", "138", 1, AccountNature.DEBIT, "Bổ sung chi tiết theo TT99"),
        AccountSeed("1388", "Phải thu khác", "138", 1, AccountNature.BOTH),
        AccountSeed("141", "Tạm ứng", "", 1, AccountNature.DEBIT),
        AccountSeed("151", "Hàng mua đang đi đường", "", 1, AccountNature.DEBIT),
        AccountSeed("152", "Nguyên liệu, vật liệu", "", 1, AccountNature.DEBIT),
        AccountSeed("153", "Công cụ, dụng cụ", "", 1, AccountNature.DEBIT),
        AccountSeed("154", "Chi phí sản xuất, kinh doanh dở dang", "", 1, AccountNature.DEBIT),
        AccountSeed("155", "Thành phẩm", "", 1, AccountNature.DEBIT),
        AccountSeed("156", "Hàng hóa", "", 1, AccountNature.DEBIT),
        AccountSeed("157", "Hàng gửi đi bán", "", 1, AccountNature.DEBIT),
        AccountSeed("158", "Nguyên liệu, vật tư tại kho bảo thuế", "", 1, AccountNature.DEBIT, "Cập nhật tên gọi theo TT99"),

        // LOẠI 2: TÀI SẢN DÀI HẠN
        AccountSeed("211", "Tài sản cố định hữu hình", "", 2, AccountNature.DEBIT),
        AccountSeed("212", "Tài sản cố định thuê tài chính", "", 2, AccountNature.DEBIT),
        AccountSeed("213", "Tài sản cố định vô hình", "", 2, AccountNature.DEBIT),
        AccountSeed("214", "Hao mòn tài sản cố định", "", 2, AccountNature.CREDIT),
        AccountSeed("2141", "Hao mòn TSCĐ hữu hình", "214", 2, AccountNature.CREDIT),
        AccountSeed("2142", "Hao mòn TSCĐ thuê tài chính", "214", 2, AccountNature.CREDIT),
        AccountSeed("2143", "Hao mòn TSCĐ vô hình", "214", 2, AccountNature.CREDIT),
        AccountSeed("2147", "Hao mòn bất động sản đầu tư", "214", 2, AccountNature.CREDIT),
        AccountSeed("215", "Tài sản sinh học", "", 2, AccountNature.DEBIT, "Tài khoản cấp 1 mới theo TT99"),
        AccountSeed("2151", "Súc vật nuôi cho sản phẩm định kỳ", "215", 2, AccountNature.DEBIT, "Bổ sung mới theo TT99"),
        AccountSeed("2152", "Súc vật nuôi lấy sản phẩm một lần", "215", 2, AccountNature.DEBIT, "Bổ sung mới theo TT99"),
        AccountSeed("2153", "Cây trồng theo mùa vụ hoặc lấy sản phẩm một lần", "215", 2, AccountNature.DEBIT, "Bổ sung mới theo TT99"),
        AccountSeed("217", "Bất động sản đầu tư", "", 2, AccountNature.DEBIT),
        AccountSeed("221", "Đầu tư vào công ty con", "", 2, AccountNature.DEBIT),
        AccountSeed("222", "Đầu tư vào công ty liên doanh, liên kết", "", 2, AccountNature.DEBIT),
        AccountSeed("228", "Đầu tư khác", "", 2, AccountNature.DEBIT),
        AccountSeed("229", "Dự phòng tổn thất tài sản", "", 2, AccountNature.CREDIT),
        AccountSeed("2291", "Dự phòng giảm giá chứng khoán kinh doanh", "229", 2, AccountNature.CREDIT),
        AccountSeed("2292", "Dự phòng tổn thất đầu tư vào đơn vị khác", "229", 2, AccountNature.CREDIT),
        AccountSeed("2293", "Dự phòng phải thu khó đòi", "229", 2, AccountNature.CREDIT),
        AccountSeed("2294", "Dự phòng giảm giá hàng tồn kho", "229", 2, AccountNature.CREDIT),
        AccountSeed("2295", "Dự phòng tổn thất tài sản sinh học", "229", 2, AccountNature.CREDIT, "Bổ sung mới theo TT99"),
        AccountSeed("241", "Xây dựng cơ bản dở dang", "", 2, AccountNature.DEBIT),
        AccountSeed("242", "Chi phí trả trước", "", 2, AccountNature.DEBIT),
        AccountSeed("243", "Tài sản thuế thu nhập hoãn lại", "", 2, AccountNature.DEBIT),
        AccountSeed("244", "Cầm cố, thế chấp, ký quỹ, ký cược", "", 2, AccountNature.DEBIT),

        // LOẠI 3: NỢ PHẢI TRẢ
        AccountSeed("331", "Phải trả cho người bán", "", 3, AccountNature.BOTH),
        AccountSeed("333", "Thuế và các khoản phải nộp Nhà nước", "", 3, AccountNature.BOTH),
        AccountSeed("3331", "Thuế giá trị gia tăng phải nộp", "333", 3, AccountNature.CREDIT),
        AccountSeed("3334", "Thuế thu nhập doanh nghiệp", "333", 3, AccountNature.BOTH),
        AccountSeed("3335", "Thuế thu nhập cá nhân", "333", 3, AccountNature.CREDIT),
        AccountSeed("3338", "Thuế bảo vệ môi trường và các loại thuế khác", "333", 3, AccountNature.CREDIT),
        AccountSeed("334", "Phải trả người lao động", "", 3, AccountNature.CREDIT),
        AccountSeed("335", "Chi phí phải trả", "", 3, AccountNature.CREDIT),
        AccountSeed("336", "Phải trả nội bộ", "", 3, AccountNature.CREDIT),
        AccountSeed("338", "Phải trả, phải nộp khác", "", 3, AccountNature.BOTH),
        AccountSeed("3382", "Kinh phí công đoàn", "338", 3, AccountNature.CREDIT),
        AccountSeed("3383", "Bảo hiểm xã hội", "338", 3, AccountNature.CREDIT),
        AccountSeed("3384", "Bảo hiểm y tế", "338", 3, AccountNature.CREDIT),
        AccountSeed("3386", "Bảo hiểm thất nghiệp", "338", 3, AccountNature.CREDIT),
        AccountSeed("3387", "Doanh thu chưa thực hiện", "338", 3, AccountNature.CREDIT),
        AccountSeed("3388", "Phải trả, phải nộp khác", "338", 3, AccountNature.CREDIT),
        AccountSeed("341", "Vay và nợ thuê tài chính", "", 3, AccountNature.CREDIT),
        AccountSeed("3411", "Các khoản đi vay", "341", 3, AccountNature.CREDIT),
        AccountSeed("3412", "Nợ thuê tài chính", "341", 3, AccountNature.CREDIT),
        AccountSeed("343", "Trái phiếu phát hành", "", 3, AccountNature.CREDIT),
        AccountSeed("344", "Nhận ký quỹ, ký cược", "", 3, AccountNature.CREDIT),
        AccountSeed("347", "Thuế thu nhập hoãn lại phải trả", "", 3, AccountNature.CREDIT),
        AccountSeed("352", "Dự phòng phải trả", "", 3, AccountNature.CREDIT),
        AccountSeed("353", "Quỹ khen thưởng, phúc lợi", "", 3, AccountNature.CREDIT),
        AccountSeed("356", "Quỹ phát triển khoa học và công nghệ", "", 3, AccountNature.CREDIT),

        // LOẠI 4: VỐN CHỦ SỞ HỮU
        AccountSeed("411", "Vốn đầu tư của chủ sở hữu", "", 4, AccountNature.CREDIT),
        AccountSeed("4111", "Vốn góp của chủ sở hữu", "411", 4, AccountNature.CREDIT),
        AccountSeed("4112", "Thặng dư vốn cổ phần", "411", 4, AccountNature.CREDIT),
        AccountSeed("4118", "Vốn khác", "411", 4, AccountNature.CREDIT, "Nhận kết chuyển số dư TK 441, 466 đã bãi bỏ (TT99)"),
        AccountSeed("412", "Chênh lệch đánh giá lại tài sản", "", 4, AccountNature.BOTH),
        AccountSeed("413", "Chênh lệch tỷ giá hối đoái", "", 4, AccountNature.BOTH),
        AccountSeed("414", "Quỹ đầu tư phát triển", "", 4, AccountNature.CREDIT),
        AccountSeed("418", "Các quỹ khác thuộc vốn chủ sở hữu", "", 4, AccountNature.CREDIT),
        AccountSeed("419", "Cổ phiếu quỹ", "", 4, AccountNature.DEBIT),
        AccountSeed("421", "Lợi nhuận sau thuế chưa phân phối", "", 4, AccountNature.BOTH),
        AccountSeed("4211", "Lợi nhuận sau thuế chưa phân phối năm trước", "421", 4, AccountNature.BOTH),
        AccountSeed("4212", "Lợi nhuận sau thuế chưa phân phối năm nay", "421", 4, AccountNature.BOTH),

        // LOẠI 5: DOANH THU
        AccountSeed("511", "Doanh thu bán hàng và cung cấp dịch vụ", "", 5, AccountNature.CREDIT),
        AccountSeed("5111", "Doanh thu bán hàng hóa", "511", 5, AccountNature.CREDIT),
        AccountSeed("5112", "Doanh thu bán các thành phẩm", "511", 5, AccountNature.CREDIT),
        AccountSeed("5113", "Doanh thu cung cấp dịch vụ", "511", 5, AccountNature.CREDIT),
        AccountSeed("515", "Doanh thu hoạt động tài chính", "", 5, AccountNature.CREDIT),
        AccountSeed("521", "Các khoản giảm trừ doanh thu", "", 5, AccountNature.DEBIT),
        AccountSeed("5211", "Chiết khấu thương mại", "521", 5, AccountNature.DEBIT),
        AccountSeed("5212", "Giảm giá hàng bán", "521", 5, AccountNature.DEBIT),
        AccountSeed("5213", "Hàng bán bị trả lại", "521", 5, AccountNature.DEBIT),

        // LOẠI 6: CHI PHÍ SẢN XUẤT, KINH DOANH (TT99 bãi bỏ TK 611, 631)
        AccountSeed("621", "Chi phí nguyên liệu, vật liệu trực tiếp", "", 6, AccountNature.DEBIT),
        AccountSeed("622", "Chi phí nhân công trực tiếp", "", 6, AccountNature.DEBIT),
        AccountSeed("623", "Chi phí sử dụng máy thi công", "", 6, AccountNature.DEBIT),
        AccountSeed("627", "Chi phí sản xuất chung", "", 6, AccountNature.DEBIT),
        AccountSeed("632", "Giá vốn hàng bán", "", 6, AccountNature.DEBIT),
        AccountSeed("635", "Chi phí tài chính", "", 6, AccountNature.DEBIT),
        AccountSeed("641", "Chi phí bán hàng", "", 6, AccountNature.DEBIT),
        AccountSeed("642", "Chi phí quản lý doanh nghiệp", "", 6, AccountNature.DEBIT),

        // LOẠI 7: THU NHẬP KHÁC
        AccountSeed("711", "Thu nhập khác", "", 7, AccountNature.CREDIT),

        // LOẠI 8: CHI PHÍ KHÁC & CHI PHÍ THUẾ TNDN
        AccountSeed("811", "Chi phí khác", "", 8, AccountNature.DEBIT),
        AccountSeed("821", "Chi phí thuế thu nhập doanh nghiệp", "", 8, AccountNature.DEBIT),
        AccountSeed("8211", "Chi phí thuế thu nhập doanh nghiệp hiện hành", "821", 8, AccountNature.DEBIT),
        AccountSeed("82111", "Chi phí thuế TNDN hiện hành theo Luật thuế TNDN", "8211", 8, AccountNature.DEBIT, "Chia tiểu khoản cấp 3 theo TT99"),
        AccountSeed("82112", "Chi phí thuế TNDN bổ sung theo Thuế tối thiểu toàn cầu", "8211", 8, AccountNature.DEBIT, "Thuế tối thiểu toàn cầu — Trụ cột 2 (TT99)"),
        AccountSeed("8212", "Chi phí thuế thu nhập doanh nghiệp hoãn lại", "821", 8, AccountNature.DEBIT),

        // LOẠI 9: XÁC ĐỊNH KẾT QUẢ KINH DOANH
        AccountSeed("911", "Xác định kết quả kinh doanh", "", 9, AccountNature.BOTH)
    )

    val cashFlowOptions: List<CashFlowOption> = listOf(
        CashFlowOption("", "Tự động phân loại theo TK đối ứng", "Tự động"),
        CashFlowOption("01", "01 — Thu từ bán hàng, CCDV & DT khác", "HĐ Kinh doanh"),
        CashFlowOption("02", "02 — Chi trả cho người cung cấp HHDV", "HĐ Kinh doanh"),
        CashFlowOption("03", "03 — Chi trả cho người lao động", "HĐ Kinh doanh"),
        CashFlowOption("04", "04 — Tiền lãi vay đã trả", "HĐ Kinh doanh"),
        CashFlowOption("05", "05 — Thuế TNDN đã nộp", "HĐ Kinh doanh"),
        CashFlowOption("06", "06 — Tiền thu khác từ HĐ kinh doanh", "HĐ Kinh doanh"),
        CashFlowOption("07", "07 — Tiền chi khác cho HĐ kinh doanh", "HĐ Kinh doanh"),
        CashFlowOption("21", "21 — Chi mua sắm TSCĐ, TS sinh học & TSDH", "HĐ Đầu tư"),
        CashFlowOption("22", "22 — Thu thanh lý, nhượng bán TSCĐ & TSDH", "HĐ Đầu tư"),
        CashFlowOption("23", "23 — Chi cho vay, mua công cụ nợ", "HĐ Đầu tư"),
        CashFlowOption("24", "24 — Thu hồi cho vay, bán công cụ nợ", "HĐ Đầu tư"),
        CashFlowOption("25", "25 — Chi đầu tư góp vốn vào đơn vị khác", "HĐ Đầu tư"),
        CashFlowOption("26", "26 — Thu hồi đầu tư góp vốn", "HĐ Đầu tư"),
        CashFlowOption("27", "27 — Thu lãi cho vay, cổ tức, lợi nhuận", "HĐ Đầu tư"),
        CashFlowOption("31", "31 — Thu phát hành CP, nhận vốn góp CSH", "HĐ Tài chính"),
        CashFlowOption("32", "32 — Chi trả vốn góp CSH, mua CP quỹ", "HĐ Tài chính"),
        CashFlowOption("33", "33 — Tiền thu từ đi vay", "HĐ Tài chính"),
        CashFlowOption("34", "34 — Tiền trả nợ gốc vay", "HĐ Tài chính"),
        CashFlowOption("35", "35 — Tiền trả nợ gốc thuê tài chính", "HĐ Tài chính"),
        CashFlowOption("36", "36 — Cổ tức, lợi nhuận đã trả cho CSH", "HĐ Tài chính")
    )

    data class VoucherTemplate(
        val title: String,
        val voucherType: VoucherType,
        val description: String,
        val defaultLines: List<JournalLine>
    )

    val quickTemplates: List<VoucherTemplate> = listOf(
        VoucherTemplate(
            title = "Bán hàng thu chuyển khoản + GTGT 10%",
            voucherType = VoucherType.BH,
            description = "Bán hàng hóa thu tiền gửi không kỳ hạn (TK 112)",
            defaultLines = listOf(
                JournalLine("1121", "5111", 0L, "Doanh thu bán hàng hóa"),
                JournalLine("1121", "3331", 0L, "Thuế GTGT đầu ra 10%")
            )
        ),
        VoucherTemplate(
            title = "Xuất kho giá vốn hàng bán",
            voucherType = VoucherType.PKT,
            description = "Ghi nhận giá vốn hàng hóa xuất bán",
            defaultLines = listOf(
                JournalLine("632", "156", 0L, "Giá vốn hàng xuất kho")
            )
        ),
        VoucherTemplate(
            title = "Mua hàng hóa nhập kho + GTGT 10%",
            voucherType = VoucherType.MH,
            description = "Mua hàng hóa nhập kho thanh toán chuyển khoản",
            defaultLines = listOf(
                JournalLine("156", "1121", 0L, "Giá trị hàng hóa nhập kho"),
                JournalLine("1331", "1121", 0L, "Thuế GTGT đầu vào được khấu trừ")
            )
        ),
        VoucherTemplate(
            title = "Chi lương người lao động",
            voucherType = VoucherType.BN,
            description = "Thanh toán tiền lương nhân viên qua TK không kỳ hạn",
            defaultLines = listOf(
                JournalLine("334", "1121", 0L, "Chi trả lương kỳ này")
            )
        ),
        VoucherTemplate(
            title = "Mua TSCĐ / Tài sản sinh học (TT99)",
            voucherType = VoucherType.BN,
            description = "Đầu tư mua sắm tài sản cố định hoặc tài sản sinh học TK 215",
            defaultLines = listOf(
                JournalLine("211", "1121", 0L, "Nguyên giá tài sản đầu tư")
            )
        ),
        VoucherTemplate(
            title = "Chi phí QLDN / Bán hàng",
            voucherType = VoucherType.PC,
            description = "Chi phí thuê văn phòng, điện nước, dịch vụ mua ngoài",
            defaultLines = listOf(
                JournalLine("642", "1111", 0L, "Chi phí quản lý doanh nghiệp")
            )
        ),
        VoucherTemplate(
            title = "Nhận vốn góp CSH / Vay ngân hàng",
            voucherType = VoucherType.BC,
            description = "Nhận vốn góp của chủ sở hữu bằng tiền gửi không kỳ hạn",
            defaultLines = listOf(
                JournalLine("1121", "4111", 0L, "Góp vốn điều lệ")
            )
        ),
        VoucherTemplate(
            title = "Nộp thuế TNDN vào NSNN",
            voucherType = VoucherType.BN,
            description = "Nộp thuế thu nhập doanh nghiệp tạm tính",
            defaultLines = listOf(
                JournalLine("3334", "1121", 0L, "Nộp thuế TNDN")
            )
        )
    )

    /**
     * Optional sample dataset triggered ONLY when the user explicitly clicks
     * "Nạp dữ liệu mẫu 1 kỳ kế toán TT99" to test the automated B01/B02/B03 formulas.
     * Opening balances are strictly balanced (Total Debit = Total Credit = 1,800,000,000 VND).
     */
    val samplePartners: List<BusinessPartner> = listOf(
        BusinessPartner(
            partnerCode = "KH001",
            name = "Công ty TNHH Thương Mại Sao Mai",
            partnerType = PartnerType.CUSTOMER.name,
            taxCode = "0315556677",
            phone = "02838221100",
            address = "45 Lê Lợi, Quận 1, TP. Hồ Chí Minh",
            defaultAccount = "131"
        ),
        BusinessPartner(
            partnerCode = "NCC001",
            name = "Công ty CP Phân Phối Đông Á",
            partnerType = PartnerType.SUPPLIER.name,
            taxCode = "0102223344",
            phone = "02439112233",
            address = "88 Trần Hưng Đạo, Hoàn Kiếm, Hà Nội",
            defaultAccount = "331"
        ),
        BusinessPartner(
            partnerCode = "NCC002",
            name = "Trang trại Công nghệ Cao Tây Nguyên",
            partnerType = PartnerType.SUPPLIER.name,
            taxCode = "6001112233",
            phone = "02623889900",
            address = "TP. Buôn Ma Thuột, Đắk Lắk",
            defaultAccount = "331"
        ),
        BusinessPartner(
            partnerCode = "NCC003",
            name = "Ban Quản lý Tòa nhà Văn phòng Việt",
            partnerType = PartnerType.SUPPLIER.name,
            taxCode = "0318889900",
            phone = "02838990011",
            address = "Quận 3, TP. Hồ Chí Minh",
            defaultAccount = "331"
        )
    )

    val sampleOpeningBalances: Map<String, Pair<Long, Long>> = mapOf(
        "1111" to (150_000_000L to 0L),
        "1121" to (650_000_000L to 0L),
        "131" to (120_000_000L to 0L),
        "156" to (380_000_000L to 0L),
        "211" to (500_000_000L to 0L),
        "2141" to (0L to 100_000_000L),
        "331" to (0L to 150_000_000L),
        "3411" to (0L to 250_000_000L),
        "4111" to (0L to 1_200_000_000L),
        "4211" to (0L to 100_000_000L)
    )

    fun buildSampleVouchers(year: Long): List<AccountingVoucher> = listOf(
        AccountingVoucher(
            voucherNo = "MH-$year-001",
            voucherType = VoucherType.MH.name,
            voucherDate = "$year-01-10",
            description = "Mua hàng hóa nhập kho thanh toán chuyển khoản",
            partnerName = "Công ty CP Phân Phối Đông Á",
            referenceNo = "HD001025",
            status = VoucherStatus.POSTED.name,
            totalAmount = 330_000_000L,
            lines = listOf(
                JournalLine("156", "1121", 300_000_000L, "Nhập kho hàng hóa lô 01"),
                JournalLine("1331", "1121", 30_000_000L, "Thuế GTGT đầu vào 10%")
            )
        ),
        AccountingVoucher(
            voucherNo = "BH-$year-001",
            voucherType = VoucherType.BH.name,
            voucherDate = "$year-01-18",
            description = "Bán hàng hóa thu ngay qua Tiền gửi không kỳ hạn (TK 1121)",
            partnerName = "Công ty TNHH Thương Mại Sao Mai",
            referenceNo = "HD-BAN-001",
            status = VoucherStatus.POSTED.name,
            totalAmount = 770_000_000L,
            lines = listOf(
                JournalLine("1121", "5111", 700_000_000L, "Doanh thu bán hàng hóa"),
                JournalLine("1121", "3331", 70_000_000L, "Thuế GTGT đầu ra 10%")
            )
        ),
        AccountingVoucher(
            voucherNo = "PKT-$year-001",
            voucherType = VoucherType.PKT.name,
            voucherDate = "$year-01-18",
            description = "Kết chuyển giá vốn hàng hóa xuất bán lô HD-BAN-001",
            partnerName = "Kho trung tâm",
            referenceNo = "PXK-001",
            status = VoucherStatus.POSTED.name,
            totalAmount = 420_000_000L,
            lines = listOf(
                JournalLine("632", "156", 420_000_000L, "Giá vốn hàng xuất bán")
            )
        ),
        AccountingVoucher(
            voucherNo = "BN-$year-001",
            voucherType = VoucherType.BN.name,
            voucherDate = "$year-02-05",
            description = "Đầu tư tài sản sinh học mới theo Thông tư 99 (TK 2151)",
            partnerName = "Trang trại Công nghệ Cao Tây Nguyên",
            referenceNo = "HD-SH-09",
            status = VoucherStatus.POSTED.name,
            totalAmount = 120_000_000L,
            lines = listOf(
                JournalLine("2151", "1121", 120_000_000L, "Đầu tư súc vật nuôi cho sản phẩm định kỳ")
            )
        ),
        AccountingVoucher(
            voucherNo = "PKT-$year-002",
            voucherType = VoucherType.PKT.name,
            voucherDate = "$year-02-25",
            description = "Hạch toán lương bộ phận bán hàng & quản lý doanh nghiệp",
            partnerName = "Cán bộ nhân viên",
            referenceNo = "BL-02-$year",
            status = VoucherStatus.POSTED.name,
            totalAmount = 95_000_000L,
            lines = listOf(
                JournalLine("641", "334", 40_000_000L, "Lương bộ phận kinh doanh"),
                JournalLine("642", "334", 55_000_000L, "Lương bộ phận quản lý")
            )
        ),
        AccountingVoucher(
            voucherNo = "BN-$year-002",
            voucherType = VoucherType.BN.name,
            voucherDate = "$year-02-28",
            description = "Chi trả lương nhân viên qua tài khoản ngân hàng",
            partnerName = "Cán bộ nhân viên",
            referenceNo = "UNC-028",
            status = VoucherStatus.POSTED.name,
            totalAmount = 95_000_000L,
            lines = listOf(
                JournalLine("334", "1121", 95_000_000L, "Thanh toán lương kỳ")
            )
        ),
        AccountingVoucher(
            voucherNo = "PC-$year-001",
            voucherType = VoucherType.PC.name,
            voucherDate = "$year-03-08",
            description = "Chi tiền mặt trả chi phí thuê văn phòng & điện nước",
            partnerName = "Ban Quản lý Tòa nhà Văn phòng Việt",
            referenceNo = "PC-0308",
            status = VoucherStatus.POSTED.name,
            totalAmount = 35_000_000L,
            lines = listOf(
                JournalLine("642", "1111", 35_000_000L, "Chi phí thuê văn phòng & tiện ích")
            )
        ),
        AccountingVoucher(
            voucherNo = "PKT-$year-003",
            voucherType = VoucherType.PKT.name,
            voucherDate = "$year-03-15",
            description = "Trích khấu hao tài sản cố định hữu hình trong kỳ",
            partnerName = "Nội bộ",
            referenceNo = "BKH-Q1",
            status = VoucherStatus.POSTED.name,
            totalAmount = 25_000_000L,
            lines = listOf(
                JournalLine("642", "2141", 25_000_000L, "Khấu hao TSCĐ bộ phận quản lý")
            )
        ),
        AccountingVoucher(
            voucherNo = "BN-$year-003",
            voucherType = VoucherType.BN.name,
            voucherDate = "$year-03-20",
            description = "Trả nợ gốc vay ngân hàng và chi phí lãi vay kỳ hạn",
            partnerName = "Ngân hàng TMCP Ngoại thương",
            referenceNo = "UNC-0320",
            status = VoucherStatus.POSTED.name,
            totalAmount = 60_000_000L,
            lines = listOf(
                JournalLine("3411", "1121", 50_000_000L, "Trả nợ gốc vay ngân hàng"),
                JournalLine("635", "1121", 10_000_000L, "Chi phí lãi vay ngân hàng")
            )
        ),
        AccountingVoucher(
            voucherNo = "BC-$year-001",
            voucherType = VoucherType.BC.name,
            voucherDate = "$year-03-25",
            description = "Thu lãi tiền gửi không kỳ hạn và thu hồi công nợ khách hàng",
            partnerName = "Khách hàng & Ngân hàng",
            referenceNo = "GBC-0325",
            status = VoucherStatus.POSTED.name,
            totalAmount = 85_000_000L,
            lines = listOf(
                JournalLine("1121", "131", 80_000_000L, "Khách hàng thanh toán công nợ cũ"),
                JournalLine("1121", "515", 5_000_000L, "Lãi tiền gửi ngân hàng")
            )
        )
    )
}
