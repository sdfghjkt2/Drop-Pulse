package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.unit.dp
import com.example.data.model.PricePoint
import com.example.ui.theme.LocalDropPulseColors
import com.example.ui.theme.MonoMetricTextStyle
import kotlin.math.roundToInt

enum class ChartTimeRange(val label: String, val durationMs: Long?) {
    H24("24H", 24L * 60 * 60 * 1000),
    D7("7D", 7L * 24 * 60 * 60 * 1000),
    D30("30D", 30L * 24 * 60 * 60 * 1000),
    ALL("ALL", null)
}

@Composable
fun PriceHistoryChart(
    history: List<PricePoint>,
    targetPrice: Int,
    currentPrice: Int,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalDropPulseColors.current
    var selectedRange by remember { mutableStateOf(ChartTimeRange.ALL) }
    var scrubbedIndex by remember(history, selectedRange) { mutableStateOf<Int?>(null) }

    val filteredPoints = remember(history, selectedRange, currentPrice) {
        val sorted = history.sortedBy { it.timestamp }
        val base = if (selectedRange.durationMs == null || sorted.isEmpty()) {
            sorted
        } else {
            val cutoff = System.currentTimeMillis() - selectedRange.durationMs!!
            val subset = sorted.filter { it.timestamp >= cutoff }
            if (subset.isEmpty()) sorted.takeLast(1) else subset
        }
        if (base.isEmpty() && currentPrice > 0) {
            listOf(PricePoint(System.currentTimeMillis(), currentPrice, "initial"))
        } else {
            base
        }
    }

    val activePoint = scrubbedIndex?.let { filteredPoints.getOrNull(it) } ?: filteredPoints.lastOrNull()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extendedColors.border)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Price History",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (activePoint != null) {
                        Text(
                            text = "${formatInr(activePoint.price)} • ${formatChartTimestamp(activePoint.timestamp)} • ${formatSourceLabel(activePoint.source)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChartTimeRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        label = {
                            Text(
                                text = range.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("chart_range_${range.label.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredPoints.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Waiting for price history observations…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val allValues = buildList {
                    filteredPoints.forEach { if (it.price > 0) add(it.price) }
                    if (targetPrice > 0) add(targetPrice)
                }
                val rawMin = allValues.minOrNull() ?: 0
                val rawMax = allValues.maxOrNull() ?: 100
                val pad = ((rawMax - rawMin) * 0.14f).coerceAtLeast(rawMax * 0.04f).coerceAtLeast(10f)
                val minVal = (rawMin - pad).coerceAtLeast(0f)
                val maxVal = rawMax + pad
                val midVal = (minVal + maxVal) / 2f
                val span = (maxVal - minVal).coerceAtLeast(1f)

                val lineColor = MaterialTheme.colorScheme.primary
                val cobaltColor = MaterialTheme.colorScheme.secondary
                val gridColor = extendedColors.border
                val surfaceColor = MaterialTheme.colorScheme.surface

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Y-axis tabular labels
                    Column(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .height(196.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = formatInr(maxVal.roundToInt()),
                            style = MonoMetricTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatInr(midVal.roundToInt()),
                            style = MonoMetricTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatInr(minVal.roundToInt()),
                            style = MonoMetricTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(204.dp)
                            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("price_history_canvas")
                                .pointerInput(filteredPoints) {
                                    detectTapGestures { offset ->
                                        if (filteredPoints.size == 1) {
                                            scrubbedIndex = 0
                                        } else {
                                            val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            scrubbedIndex = (ratio * (filteredPoints.size - 1)).roundToInt()
                                        }
                                    }
                                }
                                .pointerInput(filteredPoints) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = { scrubbedIndex = null },
                                        onDragCancel = { scrubbedIndex = null }
                                    ) { change, _ ->
                                        change.consume()
                                        if (filteredPoints.size == 1) {
                                            scrubbedIndex = 0
                                        } else {
                                            val ratio = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            scrubbedIndex = (ratio * (filteredPoints.size - 1)).roundToInt()
                                        }
                                    }
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            if (w <= 0f || h <= 0f) return@Canvas

                            fun xFor(idx: Int): Float =
                                if (filteredPoints.size <= 1) w / 2f
                                else (idx.toFloat() / (filteredPoints.size - 1).toFloat()) * w

                            fun yFor(price: Int): Float =
                                ((maxVal - price.toFloat()) / span).coerceIn(0f, 1f) * h

                            // Horizontal grid lines
                            listOf(0f, h / 2f, h).forEach { y ->
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(w, y),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            // Target threshold dashed line
                            if (targetPrice > 0) {
                                val targetY = yFor(targetPrice)
                                drawLine(
                                    color = lineColor,
                                    start = Offset(0f, targetY),
                                    end = Offset(w, targetY),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                )
                            }

                            val offsets = filteredPoints.mapIndexed { idx, pt ->
                                Offset(xFor(idx), yFor(pt.price))
                            }

                            if (offsets.size > 1) {
                                val linePath = Path().apply {
                                    moveTo(offsets.first().x, offsets.first().y)
                                    for (i in 1 until offsets.size) {
                                        val prev = offsets[i - 1]
                                        val curr = offsets[i]
                                        val midX = (prev.x + curr.x) / 2f
                                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                    }
                                }

                                val fillPath = Path().apply {
                                    addPath(linePath)
                                    lineTo(offsets.last().x, h)
                                    lineTo(offsets.first().x, h)
                                    close()
                                }

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            lineColor.copy(alpha = 0.24f),
                                            lineColor.copy(alpha = 0.01f)
                                        )
                                    )
                                )

                                drawPath(
                                    path = linePath,
                                    color = lineColor,
                                    style = Stroke(
                                        width = 2.6.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }

                            // Draw points (capped when very dense)
                            val showAllDots = offsets.size <= 24
                            offsets.forEachIndexed { idx, pt ->
                                val isSelected = scrubbedIndex == idx
                                if (showAllDots || isSelected || idx == offsets.lastIndex) {
                                    if (isSelected) {
                                        drawLine(
                                            color = cobaltColor.copy(alpha = 0.45f),
                                            start = Offset(pt.x, 0f),
                                            end = Offset(pt.x, h),
                                            strokeWidth = 1.2.dp.toPx()
                                        )
                                        drawCircle(
                                            color = cobaltColor.copy(alpha = 0.2f),
                                            radius = 10.dp.toPx(),
                                            center = pt
                                        )
                                    }
                                    drawCircle(
                                        color = surfaceColor,
                                        radius = if (isSelected) 5.5.dp.toPx() else 3.8.dp.toPx(),
                                        center = pt
                                    )
                                    drawCircle(
                                        color = if (isSelected) cobaltColor else lineColor,
                                        radius = if (isSelected) 5.5.dp.toPx() else 3.8.dp.toPx(),
                                        center = pt,
                                        style = Stroke(width = 2.dp.toPx())
                                    )
                                }
                            }
                        }

                        // Floating target badge
                        if (targetPrice > 0) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd),
                                shape = RoundedCornerShape(999.dp),
                                color = extendedColors.successContainer
                            ) {
                                Text(
                                    text = "Target ${formatInr(targetPrice)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = extendedColors.successOnContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tip: Drag across the graph to inspect exact recorded timestamps and prices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
