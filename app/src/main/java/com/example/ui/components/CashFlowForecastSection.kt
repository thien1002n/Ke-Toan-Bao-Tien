package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CalendarDate
import com.example.domain.CashFlowForecastEngine
import com.example.domain.CashFlowForecastReport
import com.example.domain.ForecastLineItem
import com.example.domain.ForecastScenario
import com.example.domain.MonthlyCashFlowPoint
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel
import kotlin.math.abs
import kotlin.math.max

/**
 * Full 6-month Cash Flow Forecast view embedded inside ReportsScreen ("Dự báo 6T" tab).
 * Combines interactive scenario switches, dual-series bar + closing-balance trend line Canvas chart,
 * liquidity risk alerts, and per-month AR/AP itemized drilldown.
 */
@Composable
fun CashFlowForecastTab(
    data: AccountingDashboardModel,
    onOpenPartnerDebt: () -> Unit = {}
) {
    val finColors = LocalFinancialColors.current
    var scenario by remember { mutableStateOf(ForecastScenario.CONTRACTED_ONLY) }
    var includePayroll by remember { mutableStateOf(false) }
    var selectedMonthIndex by remember { mutableIntStateOf(0) }

    val todayDate = remember { CalendarDate.today() }
    val estimatedMonthlyPayroll: Long = remember(data.monthlyPayroll) {
        val p = data.monthlyPayroll
        p.totalNetSalary + p.totalEmployeeInsurance + p.totalEmployerInsurance +
            p.totalEmployerUnionFee + p.totalPersonalIncomeTax
    }
    val hasPayrollOption = estimatedMonthlyPayroll > 0L

    val forecast = remember(
        data.partners,
        data.vouchers,
        data.profile.fiscalYear,
        data.reports.balanceSheet.cashAndEquivalentsClosing,
        todayDate,
        scenario,
        includePayroll,
        estimatedMonthlyPayroll
    ) {
        CashFlowForecastEngine.computeSixMonthForecast(
            partners = data.partners,
            vouchers = data.vouchers,
            fiscalYear = data.profile.fiscalYear,
            openingCashBalance = data.reports.balanceSheet.cashAndEquivalentsClosing,
            baseDate = todayDate,
            scenario = scenario,
            includePayroll = includePayroll && hasPayrollOption,
            estimatedMonthlyPayrollOutflow = estimatedMonthlyPayroll
        )
    }

    val activeMonth = forecast.months.getOrNull(selectedMonthIndex) ?: forecast.months.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("cashflow_forecast_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Sovereign Emerald Forecast Hero Card
        item {
            ForecastHeroSummaryCard(forecast = forecast)
        }

        // 2. Liquidity Risk Alert Banner (only if any projected month drops below 0)
        if (forecast.hasCashDeficitRisk) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forecast_deficit_warning_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "Cảnh báo thiếu hụt dòng tiền",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cảnh báo nguy cơ thiếu hụt tiền mặt (${forecast.deficitMonthsCount} tháng)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Tồn quỹ chạm đáy ${Formatters.formatAccountingVnd(forecast.lowestCashBalance, true)} vào ${forecast.lowestCashMonthLabel}. Nên đôn đốc thu công nợ TK 131 hoặc giãn lịch thanh toán NCC (TK 331).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.92f)
                            )
                        }
                    }
                }
            }
        }

        // 3. Scenario Selector & Optional Payroll Overlay
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Kịch bản dự báo 6 tháng tới",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ForecastScenario.entries.forEach { sc ->
                        FilterChip(
                            selected = scenario == sc,
                            onClick = { scenario = sc },
                            label = { Text(sc.shortLabelVi, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("forecast_scenario_${sc.name.lowercase()}")
                        )
                    }
                    if (hasPayrollOption) {
                        FilterChip(
                            selected = includePayroll,
                            onClick = { includePayroll = !includePayroll },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Badge,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "Gồm lương & BHXH (${Formatters.formatCompactVnd(estimatedMonthlyPayroll)}/th)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.testTag("forecast_toggle_payroll")
                        )
                    }
                }
                Text(
                    text = scenario.descriptionVi,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 4. Interactive 6-Month Cash Flow Trend Chart Card
        item {
            CashFlowSixMonthChartCard(
                forecast = forecast,
                selectedMonthIndex = selectedMonthIndex,
                onSelectMonth = { selectedMonthIndex = it }
            )
        }

        // 5. Selected Month Detailed Breakdown Card
        if (activeMonth != null) {
            item {
                SelectedMonthBreakdownCard(
                    month = activeMonth,
                    onOpenPartnerDebt = onOpenPartnerDebt
                )
            }
        }

        // 6. 6-Month Timeline Summary Table
        item {
            SixMonthSummaryTableCard(
                months = forecast.months,
                selectedMonthIndex = selectedMonthIndex,
                onSelectMonth = { selectedMonthIndex = it }
            )
        }

        // 7. Beyond-Horizon Note (if any long-term AR/AP falls past 6 months)
        if (forecast.beyondHorizonReceivable > 0L || forecast.beyondHorizonPayable > 0L) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, finColors.subtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = buildString {
                                append("Công nợ đáo hạn sau 6 tháng: ")
                                if (forecast.beyondHorizonReceivable > 0L) {
                                    append("Phải thu ${Formatters.formatCompactVnd(forecast.beyondHorizonReceivable)}")
                                }
                                if (forecast.beyondHorizonReceivable > 0L && forecast.beyondHorizonPayable > 0L) {
                                    append(" • ")
                                }
                                if (forecast.beyondHorizonPayable > 0L) {
                                    append("Phải trả ${Formatters.formatCompactVnd(forecast.beyondHorizonPayable)}")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ForecastHeroSummaryCard(forecast: CashFlowForecastReport) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("forecast_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF0D3B2E),
                            Color(0xFF155644),
                            Color(0xFF0A2E24)
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DỰ BÁO TỒN QUỸ SAU 6 THÁNG",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFC5E6D8),
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = Formatters.formatAccountingVnd(forecast.projectedClosingCash, showCurrency = true),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = LedgerNumberStyle.fontFamily,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (forecast.projectedClosingCash >= 0L) Color.White else Color(0xFFFCA5A5),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Tiền đầu kỳ hiện tại (Mã 110): ${Formatters.formatCompactVnd(forecast.openingCashBalance)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (forecast.hasCashDeficitRisk) {
                            Color(0xFF991B1B)
                        } else {
                            Color(0xFF1F6E52)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (forecast.hasCashDeficitRisk) Icons.Filled.TrendingDown else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (forecast.hasCashDeficitRisk) "Thiếu hụt" else "An toàn",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ForecastHeroMiniMetric(
                        label = "Dự thu 6T (131)",
                        value = Formatters.formatCompactVnd(forecast.total6MonthInflow),
                        valueColor = Color(0xFF86EFAC),
                        modifier = Modifier.weight(1f)
                    )
                    ForecastHeroMiniMetric(
                        label = "Dự chi 6T (331)",
                        value = Formatters.formatCompactVnd(forecast.total6MonthOutflow),
                        valueColor = Color(0xFFFCA5A5),
                        modifier = Modifier.weight(1f)
                    )
                    ForecastHeroMiniMetric(
                        label = "Ròng 6 tháng",
                        value = (if (forecast.net6MonthCashFlow >= 0L) "+" else "") +
                            Formatters.formatCompactVnd(forecast.net6MonthCashFlow),
                        valueColor = if (forecast.net6MonthCashFlow >= 0L) Color(0xFFE7BD67) else Color(0xFFFCA5A5),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ForecastHeroMiniMetric(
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

@Composable
private fun CashFlowSixMonthChartCard(
    forecast: CashFlowForecastReport,
    selectedMonthIndex: Int,
    onSelectMonth: (Int) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val inflowColor = finColors.debit
    val outflowColor = finColors.credit
    val balanceLineColor = Color(0xFFD99B26)
    val deficitColor = MaterialTheme.colorScheme.error
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val selectedBgColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
    val surfaceColor = MaterialTheme.colorScheme.surface

    val months = forecast.months
    val maxBarValue = max(
        1L,
        months.maxOfOrNull { max(it.totalInflow, it.totalOutflow) } ?: 1L
    )
    val minBalance = months.minOfOrNull { it.closingCashBalance } ?: 0L
    val maxBalance = months.maxOfOrNull { it.closingCashBalance } ?: 0L
    val chartTopValue = max(maxBarValue, max(maxBalance, 1L)).toFloat()
    val chartBottomValue = minOf(0L, minBalance).toFloat()
    val valueRange = (chartTopValue - chartBottomValue).coerceAtLeast(1f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, finColors.subtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("forecast_6m_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Biểu đồ xu hướng Thu – Chi & Tồn quỹ (6 tháng)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Chạm vào cột tháng bất kỳ để xem chi tiết từng đối tác đến hạn",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Legend Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartLegendItem(color = inflowColor, label = "Dự thu (TK 131)", isLine = false)
                ChartLegendItem(color = outflowColor, label = "Dự chi (TK 331)", isLine = false)
                ChartLegendItem(color = balanceLineColor, label = "Tồn quỹ dự kiến", isLine = true)
            }

            if (months.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Chưa có dữ liệu công nợ để vẽ biểu đồ dự báo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                // Y-axis max / zero / min reference strip + interactive Canvas
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Đỉnh: ${Formatters.formatCompactVnd(chartTopValue.toLong())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (chartBottomValue < 0f) {
                        Text(
                            text = "Đáy âm: ${Formatters.formatCompactVnd(chartBottomValue.toLong())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = deficitColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            text = "Mốc 0 đ ở đáy",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .pointerInput(months.size) {
                            detectTapGestures { offset ->
                                if (months.isNotEmpty() && size.width > 0) {
                                    val idx = ((offset.x / size.width) * months.size)
                                        .toInt()
                                        .coerceIn(0, months.lastIndex)
                                    onSelectMonth(idx)
                                }
                            }
                        }
                        .testTag("forecast_6m_canvas")
                ) {
                    val topPad = 14.dp.toPx()
                    val bottomPad = 12.dp.toPx()
                    val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(10f)
                    val colWidth = size.width / months.size

                    fun yForValue(v: Float): Float {
                        val normalized = (chartTopValue - v) / valueRange
                        return topPad + normalized * plotHeight
                    }

                    val zeroY = yForValue(0f)

                    // Horizontal dashed guide lines (top, mid, zero, bottom)
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    val gridLevels = listOf(
                        chartTopValue,
                        chartTopValue * 0.5f,
                        0f
                    ).distinct()
                    gridLevels.forEach { lvl ->
                        val gy = yForValue(lvl)
                        drawLine(
                            color = if (lvl == 0f) gridColor.copy(alpha = 0.95f) else gridColor,
                            start = Offset(0f, gy),
                            end = Offset(size.width, gy),
                            strokeWidth = if (lvl == 0f) 1.5.dp.toPx() else 1.dp.toPx(),
                            pathEffect = if (lvl == 0f) null else dashEffect
                        )
                    }

                    // Highlight selected month column
                    if (selectedMonthIndex in months.indices) {
                        drawRoundRect(
                            color = selectedBgColor,
                            topLeft = Offset(selectedMonthIndex * colWidth + 2.dp.toPx(), 0f),
                            size = Size((colWidth - 4.dp.toPx()).coerceAtLeast(1f), size.height),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                    }

                    // Draw paired bars (Inflow vs Outflow) per month
                    val barGap = 3.dp.toPx()
                    val barWidth = ((colWidth * 0.34f).coerceIn(8.dp.toPx(), 20.dp.toPx()))

                    val balancePoints = mutableListOf<Pair<Offset, Boolean>>()

                    months.forEachIndexed { idx, point ->
                        val centerX = idx * colWidth + colWidth / 2f

                        // Inflow bar (left)
                        val inflowH = ((zeroY - yForValue(point.totalInflow.toFloat())).coerceAtLeast(0f))
                        if (point.totalInflow > 0L) {
                            val actualH = inflowH.coerceAtLeast(3.dp.toPx())
                            drawRoundRect(
                                color = inflowColor.copy(alpha = if (idx == selectedMonthIndex) 1f else 0.78f),
                                topLeft = Offset(centerX - barGap / 2f - barWidth, zeroY - actualH),
                                size = Size(barWidth, actualH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        }

                        // Outflow bar (right)
                        val outflowH = ((zeroY - yForValue(point.totalOutflow.toFloat())).coerceAtLeast(0f))
                        if (point.totalOutflow > 0L) {
                            val actualH = outflowH.coerceAtLeast(3.dp.toPx())
                            drawRoundRect(
                                color = outflowColor.copy(alpha = if (idx == selectedMonthIndex) 1f else 0.78f),
                                topLeft = Offset(centerX + barGap / 2f, zeroY - actualH),
                                size = Size(barWidth, actualH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        }

                        val balY = yForValue(point.closingCashBalance.toFloat())
                        balancePoints += Offset(centerX, balY) to point.isDeficit
                    }

                    // Draw closing cash trend line & subtle area glow
                    if (balancePoints.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(balancePoints.first().first.x, balancePoints.first().first.y)
                            for (i in 1 until balancePoints.size) {
                                lineTo(balancePoints[i].first.x, balancePoints[i].first.y)
                            }
                        }
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(balancePoints.last().first.x, zeroY)
                            lineTo(balancePoints.first().first.x, zeroY)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    balanceLineColor.copy(alpha = 0.22f),
                                    balanceLineColor.copy(alpha = 0.02f)
                                ),
                                startY = topPad,
                                endY = zeroY.coerceAtLeast(topPad + 1f)
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = balanceLineColor,
                            style = Stroke(
                                width = 2.6.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    // Draw trend nodes
                    balancePoints.forEachIndexed { idx, (pt, isDeficit) ->
                        val isSelected = idx == selectedMonthIndex
                        val outerRadius = if (isSelected) 6.dp.toPx() else 4.2.dp.toPx()
                        val nodeColor = if (isDeficit) deficitColor else balanceLineColor
                        drawCircle(color = surfaceColor, radius = outerRadius + 1.5.dp.toPx(), center = pt)
                        drawCircle(color = nodeColor, radius = outerRadius, center = pt)
                        if (isSelected) {
                            drawCircle(color = surfaceColor, radius = 2.2.dp.toPx(), center = pt)
                        }
                    }
                }

                // Tappable Month Labels Row directly under the 6 columns
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    months.forEachIndexed { idx, point ->
                        val isSelected = idx == selectedMonthIndex
                        Surface(
                            onClick = { onSelectMonth(idx) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("forecast_month_col_$idx")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = point.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        point.isDeficit -> deficitColor
                                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1
                                )
                                Text(
                                    text = Formatters.formatCompactVnd(point.closingCashBalance),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = LedgerNumberStyle.fontFamily,
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.86f
                                    ),
                                    color = if (point.isDeficit) deficitColor else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String, isLine: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (isLine) {
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SelectedMonthBreakdownCard(
    month: MonthlyCashFlowPoint,
    onOpenPartnerDebt: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (month.isDeficit) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("forecast_selected_month_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chi tiết dòng tiền ${month.fullLabel}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Đầu tháng: ${Formatters.formatCompactVnd(month.openingCashBalance)} → Cuối tháng: ${Formatters.formatCompactVnd(month.closingCashBalance)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (month.isDeficit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (month.netCashFlow >= 0L) {
                        finColors.debit.copy(alpha = 0.12f)
                    } else {
                        finColors.credit.copy(alpha = 0.12f)
                    }
                ) {
                    Text(
                        text = (if (month.netCashFlow >= 0L) "+" else "") +
                            Formatters.formatCompactVnd(month.netCashFlow),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = LedgerNumberStyle.fontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (month.netCashFlow >= 0L) finColors.debit else finColors.credit,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Inflow vs Outflow Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = finColors.debit.copy(alpha = 0.08f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowDownward,
                                contentDescription = null,
                                tint = finColors.debit,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("Tổng dự thu", style = MaterialTheme.typography.labelSmall, color = finColors.debit)
                        }
                        Text(
                            text = Formatters.formatAccountingVnd(month.totalInflow, true),
                            style = LedgerNumberStyle.copy(fontWeight = FontWeight.Bold),
                            color = finColors.debit,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (month.overdueReceivableRecovery > 0L) {
                            Text(
                                text = "Gồm quá hạn: ${Formatters.formatCompactVnd(month.overdueReceivableRecovery)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = finColors.credit.copy(alpha = 0.08f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                tint = finColors.credit,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("Tổng dự chi", style = MaterialTheme.typography.labelSmall, color = finColors.credit)
                        }
                        Text(
                            text = Formatters.formatAccountingVnd(month.totalOutflow, true),
                            style = LedgerNumberStyle.copy(fontWeight = FontWeight.Bold),
                            color = finColors.credit,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (month.overduePayableSettlement > 0L) {
                            Text(
                                text = "Gồm quá hạn: ${Formatters.formatCompactVnd(month.overduePayableSettlement)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (month.items.isEmpty()) {
                Text(
                    text = "Không có khoản công nợ phải thu hoặc phải trả đáo hạn trong ${month.fullLabel}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                HorizontalDivider(color = finColors.subtleBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Danh sách khoản thu / chi (${month.items.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Mở sổ công nợ →",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onOpenPartnerDebt() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                month.items.take(8).forEach { item ->
                    ForecastItemRow(item = item)
                }
                if (month.items.size > 8) {
                    Text(
                        text = "+ còn ${month.items.size - 8} khoản công nợ khác trong tháng này...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ForecastItemRow(item: ForecastLineItem) {
    val finColors = LocalFinancialColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = item.partnerName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.isOverdueCarried) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = "Quá hạn",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = "${item.source.labelVi} • ${item.referenceNo} • Hạn ${item.dueDateDisplay}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = (if (item.isInflow) "+" else "-") + Formatters.formatCompactVnd(item.amount),
            style = LedgerNumberStyle.copy(fontWeight = FontWeight.Bold),
            color = if (item.isInflow) finColors.debit else finColors.credit
        )
    }
}

@Composable
private fun SixMonthSummaryTableCard(
    months: List<MonthlyCashFlowPoint>,
    selectedMonthIndex: Int,
    onSelectMonth: (Int) -> Unit
) {
    val finColors = LocalFinancialColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, finColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Bảng tổng hợp xu hướng thu chi 6 tháng",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tháng", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.95f))
                Text("Dự thu", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                Text("Dự chi", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                Text("Tồn quỹ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1.1f))
            }

            months.forEachIndexed { idx, point ->
                val isSelected = idx == selectedMonthIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else Color.Transparent
                        )
                        .clickable { onSelectMonth(idx) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = point.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (point.isDeficit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(0.95f)
                    )
                    Text(
                        text = Formatters.formatCompactVnd(point.totalInflow),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = LedgerNumberStyle.fontFamily),
                        color = finColors.debit,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = Formatters.formatCompactVnd(point.totalOutflow),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = LedgerNumberStyle.fontFamily),
                        color = finColors.credit,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = Formatters.formatCompactVnd(point.closingCashBalance),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = LedgerNumberStyle.fontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (point.isDeficit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(1.1f)
                    )
                }
                if (idx < months.lastIndex) {
                    HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.5f))
                }
            }
        }
    }
}

/**
 * Compact 6-Month Cash Flow Forecast preview card for DashboardScreen with mini grouped bars
 * and closing cash trend sparkline. Tapping navigates straight to the full "Dự báo 6T" report tab.
 */
@Composable
fun DashboardCashFlowForecastCard(
    forecast: CashFlowForecastReport,
    onOpenForecastDetail: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val inflowColor = finColors.debit
    val outflowColor = finColors.credit
    val lineColor = Color(0xFFD99B26)
    val deficitColor = MaterialTheme.colorScheme.error
    val months = forecast.months

    Surface(
        onClick = onOpenForecastDetail,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (forecast.hasCashDeficitRisk) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
            else finColors.subtleBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_cashflow_forecast_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ShowChart,
                            contentDescription = "Dự báo dòng tiền 6 tháng",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Dự báo dòng tiền 6 tháng tới",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Từ công nợ Phải thu 131 & Phải trả 331 hiện tại",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "Biểu đồ →",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Mini 6-month trend Canvas
            if (months.isNotEmpty()) {
                val maxBar = max(1L, months.maxOf { max(it.totalInflow, it.totalOutflow) })
                val maxBal = months.maxOf { it.closingCashBalance }
                val minBal = months.minOf { it.closingCashBalance }
                val topV = max(maxBar, max(maxBal, 1L)).toFloat()
                val botV = minOf(0L, minBal).toFloat()
                val range = (topV - botV).coerceAtLeast(1f)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                ) {
                    val padY = 8.dp.toPx()
                    val plotH = (size.height - padY * 2).coerceAtLeast(8f)
                    val colW = size.width / months.size
                    fun yOf(v: Float): Float = padY + ((topV - v) / range) * plotH
                    val zeroY = yOf(0f)

                    drawLine(
                        color = Color.Gray.copy(alpha = 0.28f),
                        start = Offset(0f, zeroY),
                        end = Offset(size.width, zeroY),
                        strokeWidth = 1.dp.toPx()
                    )

                    val barW = (colW * 0.28f).coerceIn(6.dp.toPx(), 14.dp.toPx())
                    val gap = 2.dp.toPx()
                    val pts = mutableListOf<Offset>()

                    months.forEachIndexed { idx, p ->
                        val cx = idx * colW + colW / 2f
                        if (p.totalInflow > 0L) {
                            val h = (zeroY - yOf(p.totalInflow.toFloat())).coerceAtLeast(2.dp.toPx())
                            drawRoundRect(
                                color = inflowColor.copy(alpha = 0.85f),
                                topLeft = Offset(cx - gap / 2f - barW, zeroY - h),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                        if (p.totalOutflow > 0L) {
                            val h = (zeroY - yOf(p.totalOutflow.toFloat())).coerceAtLeast(2.dp.toPx())
                            drawRoundRect(
                                color = outflowColor.copy(alpha = 0.85f),
                                topLeft = Offset(cx + gap / 2f, zeroY - h),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                        pts += Offset(cx, yOf(p.closingCashBalance.toFloat()))
                    }

                    if (pts.size >= 2) {
                        val path = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                        }
                        drawPath(
                            path = path,
                            color = if (forecast.hasCashDeficitRisk) deficitColor else lineColor,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        pts.forEachIndexed { i, pt ->
                            val neg = months[i].isDeficit
                            drawCircle(
                                color = if (neg) deficitColor else lineColor,
                                radius = 3.dp.toPx(),
                                center = pt
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    months.forEach { p ->
                        Text(
                            text = p.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (p.isDeficit) deficitColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.7f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dự thu 6T", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = Formatters.formatCompactVnd(forecast.total6MonthInflow),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = LedgerNumberStyle.fontFamily, fontWeight = FontWeight.Bold),
                        color = inflowColor
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Dự chi 6T", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = Formatters.formatCompactVnd(forecast.total6MonthOutflow),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = LedgerNumberStyle.fontFamily, fontWeight = FontWeight.Bold),
                        color = outflowColor
                    )
                }
                Column(modifier = Modifier.weight(1.1f), horizontalAlignment = Alignment.End) {
                    Text("Tồn quỹ cuối T6", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (forecast.net6MonthCashFlow >= 0L) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                            contentDescription = null,
                            tint = if (forecast.projectedClosingCash < 0L) deficitColor else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = Formatters.formatCompactVnd(forecast.projectedClosingCash),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = LedgerNumberStyle.fontFamily, fontWeight = FontWeight.Bold),
                            color = if (forecast.projectedClosingCash < 0L) deficitColor else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (forecast.hasCashDeficitRisk) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Cảnh báo: Nguy cơ âm tiền mặt vào ${forecast.lowestCashMonthLabel} (${Formatters.formatCompactVnd(abs(forecast.lowestCashBalance))} thiếu hụt).",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
