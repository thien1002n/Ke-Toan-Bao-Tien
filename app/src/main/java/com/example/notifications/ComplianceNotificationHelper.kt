package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ContractCategory
import com.example.domain.ComplianceDeadline
import com.example.domain.ComplianceDeadlineEngine
import com.example.domain.ContractExpiryAlert
import com.example.domain.DebtDirection
import com.example.domain.DebtOverdueAlert
import com.example.domain.DebtOverdueEngine
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object ComplianceNotificationHelper {

    const val CHANNEL_TAX_ID = "channel_tax_deadlines"
    const val CHANNEL_BHXH_ID = "channel_bhxh_deadlines"
    const val CHANNEL_LABOR_REPORT_ID = "channel_labor_report_deadlines"
    const val CHANNEL_DEBT_OVERDUE_ID = "channel_debt_overdue"
    const val CHANNEL_CONTRACT_EXPIRY_ID = "channel_contract_expiry"
    const val EXTRA_OPEN_DEADLINES = "extra_open_deadlines"
    const val EXTRA_OPEN_DEBT_ALERTS = "extra_open_debt_alerts"
    const val EXTRA_OPEN_CONTRACTS = "extra_open_contracts"

    private val vndFormatter: DecimalFormat
        get() {
            val symbols = DecimalFormatSymbols(Locale("vi", "VN")).apply {
                groupingSeparator = '.'
                decimalSeparator = ','
            }
            return DecimalFormat("#,##0", symbols)
        }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val taxChannel = NotificationChannel(
            CHANNEL_TAX_ID,
            "Nhắc hạn kê khai & nộp thuế",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Thông báo đẩy nhắc kỳ hạn kê khai thuế GTGT, TNCN, tạm nộp TNDN, lệ phí môn bài và BCTC Thông tư 99."
            enableVibration(true)
            setShowBadge(true)
        }

        val bhxhChannel = NotificationChannel(
            CHANNEL_BHXH_ID,
            "Nhắc hạn đóng BHXH, BHYT, BHTN",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Thông báo đẩy nhắc kỳ hạn trích nộp BHXH, BHYT, BHTN và Kinh phí công đoàn hàng tháng."
            enableVibration(true)
            setShowBadge(true)
        }

        val laborChannel = NotificationChannel(
            CHANNEL_LABOR_REPORT_ID,
            "Nhắc hạn Báo cáo tình hình sử dụng lao động",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Thông báo đẩy nhắc nộp Báo cáo tình hình sử dụng lao động định kỳ ngày 05/06 và 05/12 hàng năm (Mẫu 01/PLI)."
            enableVibration(true)
            setShowBadge(true)
        }

        val debtChannel = NotificationChannel(
            CHANNEL_DEBT_OVERDUE_ID,
            "Cảnh báo công nợ quá hạn (TK 131 & 331)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Thông báo cảnh báo khi công nợ phải thu khách hàng (TK 131) hoặc phải trả nhà cung cấp (TK 331) quá hạn hoặc sắp đến hạn thanh toán."
            enableVibration(true)
            setShowBadge(true)
        }

        val contractChannel = NotificationChannel(
            CHANNEL_CONTRACT_EXPIRY_ID,
            "Nhắc hạn hợp đồng mua bán & lao động",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Thông báo nhắc hẹn khi hợp đồng mua bán hoặc hợp đồng lao động có thời hạn sắp hết hạn để kịp gia hạn, ký mới hoặc thanh lý."
            enableVibration(true)
            setShowBadge(true)
        }

        manager.createNotificationChannel(taxChannel)
        manager.createNotificationChannel(bhxhChannel)
        manager.createNotificationChannel(laborChannel)
        manager.createNotificationChannel(debtChannel)
        manager.createNotificationChannel(contractChannel)
    }

    fun postDeadlineNotification(
        context: Context,
        deadline: ComplianceDeadline,
        isTestPreview: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureNotificationChannels(context)

        val channelId = when {
            deadline.category.isSocialInsurance -> CHANNEL_BHXH_ID
            deadline.category.isLaborReport -> CHANNEL_LABOR_REPORT_ID
            else -> CHANNEL_TAX_ID
        }
        val countdown = ComplianceDeadlineEngine.formatCountdownLabel(deadline)
        val prefix = if (isTestPreview) "[Thử nghiệm] " else ""
        val contentTitle = "$prefix$countdown: ${deadline.title}"
        val shortBody = "Hạn chót: ${deadline.dueDate.toDisplayVi()} • ${deadline.legalBasis}"
        val expandedBody = buildString {
            append("Hạn chót: ${deadline.dueDate.toDisplayVi()} ($countdown)\n")
            append(deadline.description)
            if (deadline.category.isLaborReport) {
                append("\nHồ sơ: ${deadline.suggestedAccounts}")
            } else {
                append("\nHạch toán TT99: ${deadline.suggestedAccounts}")
            }
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_DEADLINES, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            deadline.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_compliance)
            .setContentTitle(contentTitle)
            .setContentText(shortBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationId = if (isTestPreview) {
            900_001
        } else {
            (deadline.id.hashCode() and 0x7FFFFFFF).coerceAtLeast(1000)
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    fun postDebtOverdueNotification(
        context: Context,
        alert: DebtOverdueAlert,
        isTestPreview: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureNotificationChannels(context)

        val countdown = DebtOverdueEngine.formatSeverityCountdown(alert)
        val prefix = if (isTestPreview) "[Thử nghiệm] " else ""
        val dirTag = alert.direction.shortLabelVi
        val contentTitle = "$prefix$countdown ($dirTag): ${alert.partnerName}"
        val urgentVnd = "${vndFormatter.format(alert.urgentAmount)} đ"
        val totalVnd = "${vndFormatter.format(alert.totalOpenBalance)} đ"
        val shortBody = "Số tiền cần xử lý: $urgentVnd • Hạn ${alert.earliestDueDate.toDisplayVi()}"
        val actionHint = if (alert.direction == DebtDirection.RECEIVABLE_131) {
            "Chạm để xem sổ chi tiết TK 131 và lập phiếu thu nợ khách hàng."
        } else {
            "Chạm để xem sổ chi tiết TK 331 và lập chứng từ trả nợ nhà cung cấp."
        }
        val expandedBody = buildString {
            append("${alert.direction.labelVi} — ${alert.partnerCode} ${alert.partnerName}\n")
            append("Trạng thái: $countdown (Hạn sớm nhất: ${alert.earliestDueDate.toDisplayVi()})\n")
            append("Số tiền quá hạn/đến hạn: $urgentVnd • Tổng dư nợ mở: $totalVnd")
            if (alert.partnerPhone.isNotBlank()) {
                append("\nLiên hệ ĐT: ${alert.partnerPhone}")
            }
            append("\n$actionHint")
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_DEBT_ALERTS, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            alert.id.hashCode() xor 0x5A5A,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_DEBT_OVERDUE_ID)
            .setSmallIcon(R.drawable.ic_stat_compliance)
            .setContentTitle(contentTitle)
            .setContentText(shortBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationId = if (isTestPreview) {
            900_002
        } else {
            ((alert.id.hashCode() and 0x3FFFFFFF) + 200_000)
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    fun postContractExpiryNotification(
        context: Context,
        alert: ContractExpiryAlert,
        isTestPreview: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureNotificationChannels(context)

        val urgency = alert.urgencyLabelVi()
        val prefix = if (isTestPreview) "[Thử nghiệm] " else ""
        val contentTitle = "$prefix$urgency: ${alert.contractNo} (${alert.categoryBadgeVi})"
        val valueSuffix = if (alert.contractValue > 0L) {
            val label = if (alert.category == ContractCategory.LABOR) "Lương HĐ" else "Giá trị"
            " • $label: ${vndFormatter.format(alert.contractValue)} đ"
        } else {
            ""
        }
        val shortBody = "${alert.partyName} • Hết hạn ${alert.endDate.toDisplayVi()}$valueSuffix"
        val actionHint = if (alert.category == ContractCategory.LABOR) {
            "Chạm để xem danh mục Hợp đồng — lưu ý thông báo gia hạn hoặc chuyển sang hợp đồng vô thời hạn đúng luật (Điều 45 BLLĐ 2019)."
        } else {
            "Chạm để xem danh mục Hợp đồng mua bán — rà soát nghiệm thu, thanh lý hoặc ký phụ lục gia hạn."
        }
        val expandedBody = buildString {
            append("${alert.categoryBadgeVi} • Số HĐ: ${alert.contractNo}\n")
            append("Nội dung: ${alert.title}\n")
            append("Đối tác / Nhân sự: ${alert.partyName}")
            if (alert.partyPhone.isNotBlank()) append(" (ĐT: ${alert.partyPhone})")
            append("\nHiệu lực: ${alert.startDate.toDisplayVi()} → ${alert.endDate.toDisplayVi()} ($urgency)")
            if (valueSuffix.isNotBlank()) append("\n${valueSuffix.removePrefix(" • ")}")
            append("\n$actionHint")
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_CONTRACTS, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            alert.notificationKey.hashCode() xor 0x3C3C,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_CONTRACT_EXPIRY_ID)
            .setSmallIcon(R.drawable.ic_stat_compliance)
            .setContentTitle(contentTitle)
            .setContentText(shortBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationId = if (isTestPreview) {
            900_003
        } else {
            ((alert.notificationKey.hashCode() and 0x3FFFFFFF) + 400_000)
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }
}
