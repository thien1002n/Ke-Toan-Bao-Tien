package com.example.domain

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.model.CompanyProfile
import com.example.data.model.WarehouseIssueSlip
import java.io.File
import java.io.FileOutputStream
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Generates and prints official Circular 99/2025/TT-BTC Goods Issue Slips (Phiếu xuất kho - Mẫu số 02-VT)
 * and Customer Remaining-to-Dispatch Backlog Reports as crisp A4 vector PDFs via Android PrintManager or FileProvider.
 */
object WarehousePrintService {
    private const val PAGE_WIDTH = 595 // A4 portrait width in PostScript points (72 dpi)
    private const val PAGE_HEIGHT = 842 // A4 portrait height in PostScript points (72 dpi)
    private const val MARGIN_X = 34f
    private const val MARGIN_TOP = 32f
    private const val MARGIN_BOTTOM = 32f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2f

    private fun formatVndNumber(value: Long): String {
        val symbols = DecimalFormatSymbols(Locale.forLanguageTag("vi-VN")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
        return DecimalFormat("#,##0", symbols).format(value)
    }

    private fun parseDateParts(isoDate: String): Triple<String, String, String> {
        val parts = isoDate.trim().split("-")
        return if (parts.size == 3) {
            Triple(parts[2], parts[1], parts[0])
        } else {
            Triple("...", "...", "2026")
        }
    }

    fun printGoodsIssueSlip(
        context: Context,
        profile: CompanyProfile,
        slip: WarehouseIssueSlip
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Thiết bị không hỗ trợ dịch vụ in ấn Android.")
        val safeNo = slip.slipNo.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val jobName = "Phieu_Xuat_Kho_TT99_$safeNo"
        printManager.print(
            jobName,
            PdfBytesPrintAdapter(
                documentName = "$jobName.pdf",
                buildPdf = { buildGoodsIssueSlipPdf(profile, slip) }
            ),
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
        )
    }

    fun exportGoodsIssueSlipPdf(
        context: Context,
        profile: CompanyProfile,
        slip: WarehouseIssueSlip
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeNo = slip.slipNo.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val file = File(dir, "PhieuXuatKho_TT99_${safeNo}_${System.currentTimeMillis()}.pdf")
        val pdf = buildGoodsIssueSlipPdf(profile, slip)
        try {
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
        } finally {
            pdf.close()
        }
        file
    }

    fun printBacklogReport(
        context: Context,
        profile: CompanyProfile,
        report: WarehouseBacklogReport,
        filterCustomerLabel: String
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Thiết bị không hỗ trợ dịch vụ in ấn Android.")
        val jobName = "Bao_Cao_Con_Phai_Xuat_Kho"
        printManager.print(
            jobName,
            PdfBytesPrintAdapter(
                documentName = "$jobName.pdf",
                buildPdf = { buildBacklogReportPdf(profile, report, filterCustomerLabel) }
            ),
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
        )
    }

    fun exportBacklogReportPdf(
        context: Context,
        profile: CompanyProfile,
        report: WarehouseBacklogReport,
        filterCustomerLabel: String
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "BaoCao_HangConPhaiXuat_${System.currentTimeMillis()}.pdf")
        val pdf = buildBacklogReportPdf(profile, report, filterCustomerLabel)
        try {
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
        } finally {
            pdf.close()
        }
        file
    }

    /**
     * Renders official Form 02-VT — Goods Issue Slip (Phiếu xuất kho) per Circular 99/2025/TT-BTC (27/10/2025).
     */
    fun buildGoodsIssueSlipPdf(
        profile: CompanyProfile,
        slip: WarehouseIssueSlip
    ): PdfDocument {
        val pdf = PdfDocument()
        val regular = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val bold = Paint(regular).apply {
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val italic = Paint(regular).apply {
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }
        val small = Paint(regular).apply { textSize = 8.2f }
        val smallItalic = Paint(italic).apply { textSize = 8.0f }
        val smallBold = Paint(bold).apply { textSize = 8.4f }
        val titlePaint = Paint(bold).apply {
            textSize = 15f
            textAlign = Paint.Align.CENTER
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 0.7f
            style = Paint.Style.STROKE
        }
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(242, 245, 248)
            style = Paint.Style.FILL
        }

        // Column widths summing to CONTENT_WIDTH (527f):
        // STT | Ten hang hoa | Ma so | DVT | SL Yeu cau | SL Thuc xuat | Don gia | Thanh tien
        val colWidths = floatArrayOf(28f, 169f, 52f, 40f, 50f, 50f, 64f, 74f)
        val colStarts = FloatArray(colWidths.size + 1)
        colStarts[0] = MARGIN_X
        for (i in colWidths.indices) {
            colStarts[i + 1] = colStarts[i] + colWidths[i]
        }

        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        var y = MARGIN_TOP

        // --- Header block: Company Info (Left) & Circular 99 Form Code (Right) ---
        val leftMaxW = 305f
        val rightCenterX = PAGE_WIDTH - MARGIN_X - 105f

        val companyName = profile.companyName.ifBlank { "ĐƠN VỊ KINH DOANH" }
        var leftY = y
        val companyLines = wrapText("Đơn vị: $companyName", bold, leftMaxW)
        companyLines.forEach { line ->
            canvas.drawText(line, MARGIN_X, leftY + 9f, bold)
            leftY += 12f
        }
        if (profile.address.isNotBlank()) {
            wrapText("Địa chỉ: ${profile.address}", small, leftMaxW).forEach { line ->
                canvas.drawText(line, MARGIN_X, leftY + 8f, small)
                leftY += 11f
            }
        }
        if (profile.taxCode.isNotBlank()) {
            canvas.drawText("Mã số thuế: ${profile.taxCode}", MARGIN_X, leftY + 8f, small)
            leftY += 11f
        }

        var rightY = y
        val formCodePaint = Paint(bold).apply { textSize = 9.5f; textAlign = Paint.Align.CENTER }
        val formSubPaint = Paint(smallItalic).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText("Mẫu số 02 - VT", rightCenterX, rightY + 9f, formCodePaint)
        rightY += 12f
        canvas.drawText("(Ban hành kèm theo Thông tư số 99/2025/TT-BTC", rightCenterX, rightY + 8f, formSubPaint)
        rightY += 10.5f
        canvas.drawText("ngày 27/10/2025 của Bộ Tài chính)", rightCenterX, rightY + 8f, formSubPaint)
        rightY += 11f

        y = maxOf(leftY, rightY) + 12f

        // --- Centered Title & Debit/Credit Accounts ---
        val (dayStr, monthStr, yearStr) = parseDateParts(slip.issueDate)
        canvas.drawText("PHIẾU XUẤT KHO", PAGE_WIDTH / 2f, y + 12f, titlePaint)

        val accountBoxX = PAGE_WIDTH - MARGIN_X - 115f
        canvas.drawText("Nợ: ${slip.debitAccount.ifBlank { "632" }}", accountBoxX, y + 8f, bold)
        canvas.drawText("Có: ${slip.creditAccount.ifBlank { "155" }}", accountBoxX, y + 21f, bold)

        y += 22f
        val dateCenter = Paint(italic).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText("Ngày $dayStr tháng $monthStr năm $yearStr", PAGE_WIDTH / 2f, y + 8f, dateCenter)
        y += 14f
        val slipNoCenter = Paint(bold).apply { textAlign = Paint.Align.CENTER; textSize = 9.5f }
        canvas.drawText("Số: ${slip.slipNo}", PAGE_WIDTH / 2f, y + 8f, slipNoCenter)
        y += 20f

        // --- Recipient, Order Reference & Warehouse Metadata ---
        fun drawLabeledLine(label: String, value: String) {
            val combined = "$label $value"
            wrapText(combined, regular, CONTENT_WIDTH).forEach { line ->
                canvas.drawText(line, MARGIN_X, y + 9f, regular)
                y += 13.5f
            }
        }

        val customerBlock = buildString {
            append(slip.customerName)
            if (slip.customerAddress.isNotBlank()) {
                append(" — ")
                append(slip.customerAddress)
            }
        }
        drawLabeledLine("- Họ và tên người nhận hàng:", slip.receiverName.ifBlank { slip.customerName })
        drawLabeledLine("- Khách hàng / Địa chỉ (bộ phận):", customerBlock)
        val reasonWithOrder = if (slip.orderNo.isNotBlank() && !slip.reason.contains(slip.orderNo, ignoreCase = true)) {
            "${slip.reason} (Theo đơn hàng: ${slip.orderNo})"
        } else {
            slip.reason
        }
        drawLabeledLine("- Lý do xuất kho:", reasonWithOrder)
        val warehouseLine = buildString {
            append(slip.warehouseName.ifBlank { "Kho thành phẩm" })
            if (slip.warehouseAddress.isNotBlank()) {
                append("   •   Địa điểm: ")
                append(slip.warehouseAddress)
            }
        }
        drawLabeledLine("- Xuất tại kho (ngăn lô):", warehouseLine)
        y += 6f

        // --- Helper to Draw Circular 99 8-Column Table Header ---
        fun drawTableHeader(c: Canvas, startY: Float): Float {
            val row1H = 18f
            val row2H = 18f
            val codeRowH = 15f
            val totalHeaderH = row1H + row2H + codeRowH

            c.drawRect(MARGIN_X, startY, MARGIN_X + CONTENT_WIDTH, startY + totalHeaderH, headerBgPaint)
            c.drawRect(MARGIN_X, startY, MARGIN_X + CONTENT_WIDTH, startY + totalHeaderH, borderPaint)

            // Vertical dividers for columns 0..3 and 6..8 span full header
            for (idx in listOf(1, 2, 3, 4, 6, 7)) {
                c.drawLine(colStarts[idx], startY, colStarts[idx], startY + totalHeaderH, borderPaint)
            }
            // Inner divider between Requested (col 4) and Actual (col 5) starts at row2
            c.drawLine(colStarts[5], startY + row1H, colStarts[5], startY + totalHeaderH, borderPaint)
            // Horizontal divider under "Số lượng" merged header
            c.drawLine(colStarts[4], startY + row1H, colStarts[6], startY + row1H, borderPaint)
            // Horizontal divider above column code row (A, B, C, D, 1, 2, 3, 4)
            c.drawLine(MARGIN_X, startY + row1H + row2H, MARGIN_X + CONTENT_WIDTH, startY + row1H + row2H, borderPaint)

            val centerBold = Paint(smallBold).apply { textAlign = Paint.Align.CENTER }
            c.drawText("STT", (colStarts[0] + colStarts[1]) / 2f, startY + 21f, centerBold)
            c.drawText("Tên, nhãn hiệu, quy cách,", (colStarts[1] + colStarts[2]) / 2f, startY + 14f, centerBold)
            c.drawText("phẩm chất vật tư, hàng hóa", (colStarts[1] + colStarts[2]) / 2f, startY + 26f, centerBold)
            c.drawText("Mã số", (colStarts[2] + colStarts[3]) / 2f, startY + 21f, centerBold)
            c.drawText("Đơn vị", (colStarts[3] + colStarts[4]) / 2f, startY + 15f, centerBold)
            c.drawText("tính", (colStarts[3] + colStarts[4]) / 2f, startY + 26f, centerBold)
            c.drawText("Số lượng", (colStarts[4] + colStarts[6]) / 2f, startY + 12.5f, centerBold)
            c.drawText("Yêu cầu", (colStarts[4] + colStarts[5]) / 2f, startY + row1H + 12.5f, centerBold)
            c.drawText("Thực xuất", (colStarts[5] + colStarts[6]) / 2f, startY + row1H + 12.5f, centerBold)
            c.drawText("Đơn giá", (colStarts[6] + colStarts[7]) / 2f, startY + 21f, centerBold)
            c.drawText("Thành tiền", (colStarts[7] + colStarts[8]) / 2f, startY + 21f, centerBold)

            val codes = arrayOf("A", "B", "C", "D", "1", "2", "3", "4")
            val codeY = startY + row1H + row2H + 11f
            codes.forEachIndexed { idx, label ->
                c.drawText(label, (colStarts[idx] + colStarts[idx + 1]) / 2f, codeY, centerBold)
            }
            return startY + totalHeaderH
        }

        y = drawTableHeader(canvas, y)

        // --- Table Data Rows with Automatic Wrapping & Pagination ---
        val centerSmall = Paint(small).apply { textAlign = Paint.Align.CENTER }
        val rightSmall = Paint(small).apply { textAlign = Paint.Align.RIGHT }
        val rightBold = Paint(smallBold).apply { textAlign = Paint.Align.RIGHT }
        val centerBold = Paint(smallBold).apply { textAlign = Paint.Align.CENTER }

        slip.lines.forEachIndexed { index, line ->
            val nameLines = wrapText(line.productName.ifBlank { "Hàng hóa" }, small, colWidths[1] - 8f)
            val rowH = maxOf(20f, nameLines.size * 11f + 9f)
            if (y + rowH > PAGE_HEIGHT - MARGIN_BOTTOM - 40f) {
                pdf.finishPage(page)
                pageNumber += 1
                page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = drawTableHeader(canvas, MARGIN_TOP)
            }

            canvas.drawRect(MARGIN_X, y, MARGIN_X + CONTENT_WIDTH, y + rowH, borderPaint)
            for (colIdx in 1 until colWidths.size) {
                canvas.drawLine(colStarts[colIdx], y, colStarts[colIdx], y + rowH, borderPaint)
            }

            val midTextY = y + 13f
            canvas.drawText((index + 1).toString(), (colStarts[0] + colStarts[1]) / 2f, midTextY, centerSmall)
            var nameY = y + 11.5f
            nameLines.forEach { nLine ->
                canvas.drawText(nLine, colStarts[1] + 4f, nameY, small)
                nameY += 11f
            }
            canvas.drawText(line.productCode.take(14), (colStarts[2] + colStarts[3]) / 2f, midTextY, centerSmall)
            canvas.drawText(line.unitLabel.take(10), (colStarts[3] + colStarts[4]) / 2f, midTextY, centerSmall)
            canvas.drawText(WarehouseEngine.formatQty(line.requestedQty), colStarts[5] - 4f, midTextY, rightSmall)
            canvas.drawText(WarehouseEngine.formatQty(line.actualQty), colStarts[6] - 4f, midTextY, rightSmall)
            canvas.drawText(formatVndNumber(line.unitPrice), colStarts[7] - 4f, midTextY, rightSmall)
            canvas.drawText(formatVndNumber(line.computedAmount()), colStarts[8] - 4f, midTextY, rightSmall)

            y += rowH
        }

        // --- Cộng (Totals) Row ---
        val totalRowH = 22f
        if (y + totalRowH + 150f > PAGE_HEIGHT - MARGIN_BOTTOM) {
            pdf.finishPage(page)
            pageNumber += 1
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            canvas = page.canvas
            y = MARGIN_TOP
        }

        canvas.drawRect(MARGIN_X, y, MARGIN_X + CONTENT_WIDTH, y + totalRowH, headerBgPaint)
        canvas.drawRect(MARGIN_X, y, MARGIN_X + CONTENT_WIDTH, y + totalRowH, borderPaint)
        for (colIdx in 1 until colWidths.size) {
            canvas.drawLine(colStarts[colIdx], y, colStarts[colIdx], y + totalRowH, borderPaint)
        }
        val totalY = y + 14f
        canvas.drawText("Cộng", (colStarts[1] + colStarts[2]) / 2f, totalY, centerBold)
        canvas.drawText("x", (colStarts[2] + colStarts[3]) / 2f, totalY, centerBold)
        canvas.drawText("x", (colStarts[3] + colStarts[4]) / 2f, totalY, centerBold)
        canvas.drawText(WarehouseEngine.formatQty(slip.totalRequestedQty()), colStarts[5] - 4f, totalY, rightBold)
        canvas.drawText(WarehouseEngine.formatQty(slip.totalActualQty()), colStarts[6] - 4f, totalY, rightBold)
        canvas.drawText("x", (colStarts[6] + colStarts[7]) / 2f, totalY, centerBold)
        canvas.drawText(formatVndNumber(slip.computedTotalAmount()), colStarts[8] - 4f, totalY, rightBold)
        y += totalRowH + 14f

        // --- Official Footer: Amount in Words, Attached Docs & 5 Signatures ---
        val amountWords = WarehouseEngine.readVietnameseAmountInWords(slip.computedTotalAmount())
        wrapText("- Tổng số tiền (viết bằng chữ): $amountWords", italic, CONTENT_WIDTH).forEach { line ->
            canvas.drawText(line, MARGIN_X, y + 9f, italic)
            y += 13f
        }
        val docsText = slip.attachedDocs.ifBlank { "................................................................" }
        wrapText("- Số chứng từ gốc kèm theo: $docsText", regular, CONTENT_WIDTH).forEach { line ->
            canvas.drawText(line, MARGIN_X, y + 9f, regular)
            y += 13f
        }
        if (slip.notes.isNotBlank()) {
            wrapText("- Ghi chú: ${slip.notes}", smallItalic, CONTENT_WIDTH).forEach { line ->
                canvas.drawText(line, MARGIN_X, y + 8f, smallItalic)
                y += 12f
            }
        }
        y += 8f

        val dateRightPaint = Paint(italic).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Ngày $dayStr tháng $monthStr năm $yearStr", PAGE_WIDTH - MARGIN_X, y + 9f, dateRightPaint)
        y += 18f

        val signTitles = arrayOf(
            "Người lập phiếu",
            "Người nhận hàng",
            "Thủ kho",
            "Kế toán trưởng",
            "Giám đốc"
        )
        val signSubs = arrayOf(
            "(Ký, họ tên)",
            "(Ký, họ tên)",
            "(Ký, họ tên)",
            "(Hoặc phụ trách KT)",
            "(Ký, họ tên)"
        )
        val signColW = CONTENT_WIDTH / signTitles.size
        val sigTitlePaint = Paint(smallBold).apply { textAlign = Paint.Align.CENTER }
        val sigSubPaint = Paint(smallItalic).apply { textAlign = Paint.Align.CENTER }
        signTitles.forEachIndexed { idx, sTitle ->
            val cx = MARGIN_X + signColW * idx + signColW / 2f
            canvas.drawText(sTitle, cx, y + 9f, sigTitlePaint)
            canvas.drawText(signSubs[idx], cx, y + 20f, sigSubPaint)
        }

        pdf.finishPage(page)
        return pdf
    }

    /**
     * Renders an A4 Customer Remaining-to-Dispatch Backlog Report (Báo cáo số lượng hàng còn lại phải xuất).
     */
    fun buildBacklogReportPdf(
        profile: CompanyProfile,
        report: WarehouseBacklogReport,
        filterCustomerLabel: String
    ): PdfDocument {
        val pdf = PdfDocument()
        val regular = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 9.0f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val bold = Paint(regular).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val small = Paint(regular).apply { textSize = 8.0f }
        val smallBold = Paint(bold).apply { textSize = 8.2f }
        val titlePaint = Paint(bold).apply { textSize = 13.5f; textAlign = Paint.Align.CENTER }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 186, 194)
            strokeWidth = 0.6f
            style = Paint.Style.STROKE
        }
        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(236, 243, 249)
            style = Paint.Style.FILL
        }

        // Columns: Đơn hàng / Khách hàng | Hàng hóa | ĐVT | Đặt hàng | Đã xuất | Còn phải xuất | Giá trị còn lại
        val colW = floatArrayOf(110f, 152f, 35f, 52f, 52f, 56f, 70f)
        val colX = FloatArray(colW.size + 1)
        colX[0] = MARGIN_X
        for (i in colW.indices) colX[i + 1] = colX[i] + colW[i]

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = MARGIN_TOP

        canvas.drawText(profile.companyName.ifBlank { "DOANH NGHIỆP" }, MARGIN_X, y + 10f, bold)
        y += 14f
        if (profile.taxCode.isNotBlank() || profile.address.isNotBlank()) {
            canvas.drawText(
                "MST: ${profile.taxCode} • ${profile.address}".trim(' ', '•'),
                MARGIN_X,
                y + 8f,
                small
            )
            y += 14f
        }
        y += 6f
        canvas.drawText("BÁO CÁO SỐ LƯỢNG HÀNG CÒN LẠI PHẢI XUẤT KHO", PAGE_WIDTH / 2f, y + 12f, titlePaint)
        y += 18f
        val subCenter = Paint(small).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(
            "Phạm vi: $filterCustomerLabel • Ngày lập: ${WarehouseEngine.todayIso()}",
            PAGE_WIDTH / 2f,
            y + 8f,
            subCenter
        )
        y += 16f

        canvas.drawText(
            "Tổng đặt: ${WarehouseEngine.formatQty(report.totalOrderedQty)}  |  " +
                "Đã xuất: ${WarehouseEngine.formatQty(report.totalIssuedQty)}  |  " +
                "Còn phải xuất: ${WarehouseEngine.formatQty(report.totalRemainingQty)}  |  " +
                "Giá trị còn lại: ${formatVndNumber(report.totalRemainingValue)} đ",
            MARGIN_X,
            y + 9f,
            smallBold
        )
        y += 18f

        fun drawHeader(c: Canvas, startY: Float): Float {
            val h = 22f
            c.drawRect(MARGIN_X, startY, MARGIN_X + CONTENT_WIDTH, startY + h, headerBg)
            c.drawRect(MARGIN_X, startY, MARGIN_X + CONTENT_WIDTH, startY + h, borderPaint)
            for (i in 1 until colW.size) c.drawLine(colX[i], startY, colX[i], startY + h, borderPaint)
            val centerB = Paint(smallBold).apply { textAlign = Paint.Align.CENTER }
            val labels = arrayOf("Đơn hàng / KH", "Hàng hóa", "ĐVT", "Đặt hàng", "Đã xuất", "Còn xuất", "Giá trị còn")
            labels.forEachIndexed { idx, txt ->
                c.drawText(txt, (colX[idx] + colX[idx + 1]) / 2f, startY + 14f, centerB)
            }
            return startY + h
        }

        y = drawHeader(canvas, y)
        val rightS = Paint(small).apply { textAlign = Paint.Align.RIGHT }
        val rightB = Paint(smallBold).apply { textAlign = Paint.Align.RIGHT }
        val centerS = Paint(small).apply { textAlign = Paint.Align.CENTER }

        val pendingOrders = report.allOrderSummaries.filter { it.hasRemainingQty }
        if (pendingOrders.isEmpty()) {
            canvas.drawText("Không còn đơn hàng nào có số lượng tồn đọng cần xuất kho.", MARGIN_X + 6f, y + 18f, regular)
        } else {
            pendingOrders.forEach { orderSummary ->
                orderSummary.lines.filter { it.remainingQty > 0.0001 }.forEach { lineFul ->
                    val col0Lines = wrapText("${orderSummary.order.orderNo}\n${orderSummary.order.customerName}", small, colW[0] - 6f)
                    val col1Lines = wrapText("${lineFul.line.productCode} - ${lineFul.line.productName}".trim(' ', '-'), small, colW[1] - 6f)
                    val rowH = maxOf(22f, maxOf(col0Lines.size, col1Lines.size) * 10.5f + 8f)
                    if (y + rowH > PAGE_HEIGHT - MARGIN_BOTTOM) {
                        pdf.finishPage(page)
                        pageNum += 1
                        page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                        canvas = page.canvas
                        y = drawHeader(canvas, MARGIN_TOP)
                    }
                    canvas.drawRect(MARGIN_X, y, MARGIN_X + CONTENT_WIDTH, y + rowH, borderPaint)
                    for (i in 1 until colW.size) canvas.drawLine(colX[i], y, colX[i], y + rowH, borderPaint)

                    var ly0 = y + 11f
                    col0Lines.forEach { l -> canvas.drawText(l, colX[0] + 3f, ly0, small); ly0 += 10.5f }
                    var ly1 = y + 11f
                    col1Lines.forEach { l -> canvas.drawText(l, colX[1] + 3f, ly1, small); ly1 += 10.5f }

                    val midY = y + 13f
                    canvas.drawText(lineFul.line.unitLabel.take(8), (colX[2] + colX[3]) / 2f, midY, centerS)
                    canvas.drawText(WarehouseEngine.formatQty(lineFul.orderedQty), colX[4] - 4f, midY, rightS)
                    canvas.drawText(WarehouseEngine.formatQty(lineFul.issuedQty), colX[5] - 4f, midY, rightS)
                    canvas.drawText(WarehouseEngine.formatQty(lineFul.remainingQty), colX[6] - 4f, midY, rightB)
                    canvas.drawText(formatVndNumber(lineFul.remainingValue), colX[7] - 4f, midY, rightS)
                    y += rowH
                }
            }
        }

        pdf.finishPage(page)
        return pdf
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        text.split("\n").forEach { paragraph ->
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                result.add("")
                return@forEach
            }
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                    }
                    // Break very long tokens gracefully
                    if (paint.measureText(word) <= maxWidth) {
                        current = StringBuilder(word)
                    } else {
                        var chunk = StringBuilder()
                        for (ch in word) {
                            if (paint.measureText(chunk.toString() + ch) > maxWidth && chunk.isNotEmpty()) {
                                result.add(chunk.toString())
                                chunk = StringBuilder()
                            }
                            chunk.append(ch)
                        }
                        current = chunk
                    }
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        return result.ifEmpty { listOf("") }
    }

    private class PdfBytesPrintAdapter(
        private val documentName: String,
        private val buildPdf: () -> PdfDocument
    ) : PrintDocumentAdapter() {
        private var cachedPdf: PdfDocument? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            try {
                cachedPdf?.close()
                val pdf = buildPdf()
                cachedPdf = pdf
                val info = PrintDocumentInfo.Builder(documentName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pdf.pages.size.coerceAtLeast(1))
                    .build()
                callback.onLayoutFinished(info, true)
            } catch (e: Exception) {
                callback.onLayoutFailed(e.localizedMessage ?: "Không thể khởi tạo bản in PDF.")
            }
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                return
            }
            val pdf = cachedPdf
            if (pdf == null) {
                callback.onWriteFailed("Chưa có dữ liệu PDF để in.")
                return
            }
            try {
                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdf.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.localizedMessage ?: "Lỗi ghi dữ liệu bản in PDF.")
            }
        }

        override fun onFinish() {
            cachedPdf?.close()
            cachedPdf = null
        }
    }
}
