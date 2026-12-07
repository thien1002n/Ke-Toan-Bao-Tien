package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel
import java.util.Locale
import kotlin.math.abs

data class DashboardExecutiveMetrics(
    val totalAssets: Long,
    val totalAssetsOpening: Long,
    val assetsDeltaFromOpening: Long,
    val assetsChangePercent: Double?,
    val totalLiabilities: Long,
    val totalEquity: Long,
    val debtToAssetsPercent: Double?,
    val equityToAssetsPercent: Double?,
    val netRevenue: Long,
    val netProfitAfterTax: Long,
    val netProfitMarginPercent: Double?,
    val cashAndEquivalentsClosing: Long,
    val isBalanceSheetBalanced: Boolean,
    val isCashFlowMatched: Boolean
)

object DashboardExecutiveCalculator {
    fun compute(data: AccountingDashboardModel): DashboardExecutiveMetrics {
        val bs = data.reports.balanceSheet
        val pl = data.reports.incomeStatement
        val cf = data.reports.cashFlowStatement

        val assetsDelta = bs.totalAssets - bs.totalAssetsOpening
        val assetsChangePct = if (bs.totalAssetsOpening > 0L) {
            (assetsDelta.toDouble() / bs.totalAssetsOpening.toDouble()) * 100.0
        } else {
            null
        }
        val debtRatioPct = if (bs.totalAssets > 0L) {
            (bs.totalLiabilities.toDouble() / bs.totalAssets.toDouble()) * 100.0
        } else {
            null
        }
        val equityRatioPct = if (bs.totalAssets > 0L) {
            (bs.totalEquity.toDouble() / bs.totalAssets.toDouble()) * 100.0
        } else {
            null
        }
        val netMarginPct = if (pl.netRevenue > 0L) {
            (pl.netProfitAfterTax.toDouble() / pl.netRevenue.toDouble()) * 100.0
        } else {
            null
        }

        return DashboardExecutiveMetrics(
            totalAssets = bs.totalAssets,
            totalAssetsOpening = bs.totalAssetsOpening,
            assetsDeltaFromOpening = assetsDelta,
            assetsChangePercent = assetsChangePct,
            totalLiabilities = bs.totalLiabilities,
            totalEquity = bs.totalEquity,
            debtToAssetsPercent = debtRatioPct,
            equityToAssetsPercent = equityRatioPct,
            netRevenue = pl.netRevenue,
            netProfitAfterTax = pl.netProfitAfterTax,
            netProfitMarginPercent = netMarginPct,
            cashAndEquivalentsClosing = bs.cashAndEquivalentsClosing,
            isBalanceSheetBalanced = bs.isBalanced,
            isCashFlowMatched = cf.matchesBalanceSheetCash
        )
    }

    fun formatPercentVi(value: Double, includeSign: Boolean = false): String {
        val sign = when {
            includeSign && value > 0.0 -> "+"
            else -> ""
        }
        return "$sign${String.format(Locale.US, "%.1f", value).replace('.', ',')}%"
    }
}

@Composable
fun DashboardExecutiveOverviewSection(
    data: AccountingDashboardModel,
    onOpenBalanceSheet: () -> Unit,
    onOpenIncomeStatement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = LocalFinancialColors.current
    val periodLabel = data.selectedPeriod.displayLabel(data.profile.fiscalYear)
    val metrics = remember(data.reports) { DashboardExecutiveCalculator.compute(data) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Primary Sovereign Emerald Hero Card — Total Assets + Capital Structure (Nợ vs VCSH)
        Surface(
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onOpenBalanceSheet)
                .testTag("dashboard_kpi_total_assets")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF0A3327),
                                Color(0xFF145240),
                                Color(0xFF08261E)
                            )
                        )
                    )
                    .drawBehind {
                        drawCircle(
                            color = Color(0xFFE7BD67).copy(alpha = 0.08f),
                            radius = size.minDimension * 0.62f,
                            center = Offset(size.width * 0.92f, size.height * 0.14f)
                        )
                        drawCircle(
                            color = Color(0xFF86EFAC).copy(alpha = 0.05f),
                            radius = size.minDimension * 0.45f,
                            center = Offset(size.width * 0.08f, size.height * 0.92f)
                        )
                    }
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Header row: Label + Active Period Chip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccountBalance,
                                contentDescription = "Tổng tài sản",
                                tint = Color(0xFFE7BD67),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "TỔNG TÀI SẢN (B01-DN • MÃ 270)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFC5E6D8)
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = periodLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFE7BD67),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Primary Total Assets Value + Opening Delta
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = Formatters.formatAccountingVnd(metrics.totalAssets, showCurrency = true),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = LedgerNumberStyle.fontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val deltaSummary = buildString {
                            append("Đầu năm: ${Formatters.formatCompactVnd(metrics.totalAssetsOpening)}")
                            val pct = metrics.assetsChangePercent
                            if (pct != null) {
                                append("  •  Biến động: ${DashboardExecutiveCalculator.formatPercentVi(pct, includeSign = true)}")
                            } else if (metrics.assetsDeltaFromOpening != 0L) {
                                val sign = if (metrics.assetsDeltaFromOpening > 0) "+" else ""
                                append("  •  ${sign}${Formatters.formatCompactVnd(metrics.assetsDeltaFromOpening)}")
                            }
                        }
                        Text(
                            text = deltaSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB7DDD0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Capital Structure Visual Bar (Nợ phải trả vs Vốn chủ sở hữu)
                    val liabilitiesRatio = if (metrics.totalAssets > 0L) {
                        (metrics.totalLiabilities.toFloat() / metrics.totalAssets.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val equityRatio = if (metrics.totalAssets > 0L) {
                        (1f - liabilitiesRatio).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val debtPctLabel = metrics.debtToAssetsPercent
                                ?.let { DashboardExecutiveCalculator.formatPercentVi(it) } ?: "0,0%"
                            val equityPctLabel = metrics.equityToAssetsPercent
                                ?.let { DashboardExecutiveCalculator.formatPercentVi(it) } ?: "0,0%"
                            Text(
                                text = "Nợ phải trả: $debtPctLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFCD34D)
                            )
                            Text(
                                text = "Vốn chủ sở hữu: $equityPctLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF86EFAC)
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                        ) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.16f),
                                topLeft = Offset.Zero,
                                size = Size(size.width, size.height),
                                cornerRadius = CornerRadius(10f, 10f)
                            )
                            if (metrics.totalAssets > 0L) {
                                val debtW = size.width * liabilitiesRatio
                                if (debtW > 0f) {
                                    drawRoundRect(
                                        color = Color(0xFFF59E0B),
                                        topLeft = Offset.Zero,
                                        size = Size(debtW, size.height),
                                        cornerRadius = CornerRadius(10f, 10f)
                                    )
                                }
                                val equityW = size.width * equityRatio
                                if (equityW > 0f) {
                                    drawRoundRect(
                                        color = Color(0xFF4ADE80),
                                        topLeft = Offset(debtW, 0f),
                                        size = Size(equityW, size.height),
                                        cornerRadius = CornerRadius(10f, 10f)
                                    )
                                }
                            }
                        }
                    }

                    // Compliance & Reconciliation Status Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExecutiveStatusPill(
                            ok = metrics.isBalanceSheetBalanced,
                            text = if (metrics.isBalanceSheetBalanced) "B01 Cân đối ✓" else "Lệch B01",
                            modifier = Modifier.weight(1f)
                        )
                        ExecutiveStatusPill(
                            ok = metrics.isCashFlowMatched,
                            text = if (metrics.isCashFlowMatched) "B03 Khớp tiền ✓" else "Lệch B03",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

                    // Supporting Executive Metrics Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HeroSupportingMetric(
                            label = "Vốn chủ SH (400)",
                            value = Formatters.formatCompactVnd(metrics.totalEquity),
                            valueColor = Color(0xFF86EFAC),
                            modifier = Modifier.weight(1f)
                        )
                        HeroSupportingMetric(
                            label = "Doanh thu thuần",
                            value = Formatters.formatCompactVnd(metrics.netRevenue),
                            valueColor = Color(0xFFE7BD67),
                            modifier = Modifier.weight(1f)
                        )
                        HeroSupportingMetric(
                            label = "Tiền & TĐT (110)",
                            value = Formatters.formatCompactVnd(metrics.cashAndEquivalentsClosing),
                            valueColor = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Twin High-Clarity KPI Cards — Tổng Nợ phải trả (Mã 300) & Lợi nhuận thuần trong kỳ (B02 Mã 60)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card A: Tổng Nợ phải trả (Total Liabilities - B01-DN Mã 300)
            val liabilityAccent = Color(0xFFB45309)
            Surface(
                onClick = onOpenBalanceSheet,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                border = BorderStroke(1.dp, liabilityAccent.copy(alpha = 0.30f)),
                modifier = Modifier
                    .weight(1f)
                    .testTag("dashboard_kpi_total_liabilities")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = liabilityAccent.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalanceWallet,
                                    contentDescription = "Tổng nợ phải trả",
                                    tint = liabilityAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "MÃ 300",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = liabilityAccent
                            )
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Tổng nợ phải trả",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = Formatters.formatAccountingVnd(metrics.totalLiabilities, showCurrency = true),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = LedgerNumberStyle.fontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = liabilityAccent.copy(alpha = 0.09f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val debtPctText = metrics.debtToAssetsPercent?.let {
                            "Nợ/Tài sản: ${DashboardExecutiveCalculator.formatPercentVi(it)}"
                        } ?: "Nợ/Tài sản: 0,0%"
                        Text(
                            text = debtPctText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = liabilityAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Card B: Lợi nhuận thuần trong kỳ hiện tại (Net Profit After Tax - B02-DN Mã 60)
            val isProfit = metrics.netProfitAfterTax >= 0L
            val profitAccent = if (isProfit) finColors.debit else finColors.credit
            Surface(
                onClick = onOpenIncomeStatement,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                border = BorderStroke(1.dp, profitAccent.copy(alpha = 0.32f)),
                modifier = Modifier
                    .weight(1f)
                    .testTag("dashboard_kpi_net_profit")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = profitAccent.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isProfit) {
                                        Icons.AutoMirrored.Filled.TrendingUp
                                    } else {
                                        Icons.AutoMirrored.Filled.TrendingDown
                                    },
                                    contentDescription = "Lợi nhuận thuần trong kỳ",
                                    tint = profitAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "B02 • MÃ 60",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = profitAccent
                            )
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Lợi nhuận thuần kỳ này",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = Formatters.formatAccountingVnd(metrics.netProfitAfterTax, showCurrency = true),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = LedgerNumberStyle.fontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = profitAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = profitAccent.copy(alpha = 0.09f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val marginLabel = when {
                            metrics.netProfitMarginPercent != null ->
                                "Biên LN ròng: ${DashboardExecutiveCalculator.formatPercentVi(metrics.netProfitMarginPercent)}"
                            abs(metrics.netProfitAfterTax) > 0L ->
                                if (isProfit) "Lãi ròng kỳ hiện tại" else "Lỗ ròng kỳ hiện tại"
                            else -> "Kỳ $periodLabel"
                        }
                        Text(
                            text = marginLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = profitAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExecutiveStatusPill(
    ok: Boolean,
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (ok) Color(0xFF1F6E52) else Color(0xFF991B1B),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HeroSupportingMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFC5E6D8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = LedgerNumberStyle.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
