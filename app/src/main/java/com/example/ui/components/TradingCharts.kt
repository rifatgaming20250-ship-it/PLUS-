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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.analysis.TechnicalAnalyzer
import com.example.data.model.LiveMarketSignal
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MonoStyle
import com.example.ui.theme.PulseTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun SparklineChart(
    prices: List<Double>,
    isBullish: Boolean,
    modifier: Modifier = Modifier,
) {
    val lineColor = if (isBullish) PulseTheme.colors.bull else PulseTheme.colors.bear
    Canvas(modifier = modifier) {
        if (prices.size < 2) return@Canvas
        val minVal = prices.minOrNull() ?: return@Canvas
        val maxVal = prices.maxOrNull() ?: return@Canvas
        val range = (maxVal - minVal).coerceAtLeast(1e-9)
        val w = size.width
        val h = size.height
        val step = w / (prices.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        prices.forEachIndexed { idx, value ->
            val x = idx * step
            val y = h - (((value - minVal) / range).toFloat() * (h - 4f)) - 2f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun ProCandlestickChart(
    signal: LiveMarketSignal,
    showEma: Boolean,
    showBollinger: Boolean,
    showSignalLevels: Boolean,
    showPivots: Boolean,
    modifier: Modifier = Modifier,
) {
    val visibleCount = min(56, signal.candles.size)
    val startIdx = (signal.candles.size - visibleCount).coerceAtLeast(0)
    val candles = remember(signal.candles, startIdx) { signal.candles.subList(startIdx, signal.candles.size) }
    val ema9 = remember(signal.indicators.ema9, startIdx) { signal.indicators.ema9.subList(startIdx, signal.indicators.ema9.size) }
    val ema21 = remember(signal.indicators.ema21, startIdx) { signal.indicators.ema21.subList(startIdx, signal.indicators.ema21.size) }
    val ema50 = remember(signal.indicators.ema50, startIdx) { signal.indicators.ema50.subList(startIdx, signal.indicators.ema50.size) }
    val bbUpper = remember(signal.indicators.bbUpper, startIdx) { signal.indicators.bbUpper.subList(startIdx, signal.indicators.bbUpper.size) }
    val bbLower = remember(signal.indicators.bbLower, startIdx) { signal.indicators.bbLower.subList(startIdx, signal.indicators.bbLower.size) }

    var inspectedIndex by remember(signal.pair.symbol, signal.timeframe) { mutableStateOf<Int?>(null) }

    val bull = PulseTheme.colors.bull
    val bear = PulseTheme.colors.bear
    val accent = PulseTheme.colors.accent
    val neutral = PulseTheme.colors.neutral
    val gridColor = PulseTheme.colors.border.copy(alpha = 0.55f)
    val labelColor = PulseTheme.colors.textMuted
    val textMeasurer = rememberTextMeasurer()

    val ema9Color = Color(0xFF00E5FF)
    val ema21Color = Color(0xFFFFB300)
    val ema50Color = Color(0xFFB388FF)

    Column(modifier = modifier) {
        // Crosshair readout bar
        val activeCandle = inspectedIndex?.let { candles.getOrNull(it) } ?: candles.lastOrNull()
        if (activeCandle != null) {
            val d = signal.pair.decimals
            val timeFmt = remember(signal.timeframe) {
                SimpleDateFormat(
                    if (signal.timeframe.code == "1d") "MMM dd" else "MMM dd HH:mm",
                    Locale.US
                )
            }
            val isGreen = activeCandle.close >= activeCandle.open
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (inspectedIndex != null) timeFmt.format(Date(activeCandle.openTimeMillis)) else "LIVE OHLC",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
                Text(
                    text = "O ${TechnicalAnalyzer.formatPrice(activeCandle.open, d)}  " +
                        "H ${TechnicalAnalyzer.formatPrice(activeCandle.high, d)}  " +
                        "L ${TechnicalAnalyzer.formatPrice(activeCandle.low, d)}  " +
                        "C ${TechnicalAnalyzer.formatPrice(activeCandle.close, d)}",
                    style = MonoStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    color = if (isGreen) bull else bear
                )
            }
        }

        // Main chart canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 10.dp)
                    .pointerInput(candles) {
                        detectTapGestures { offset ->
                            val chartWidth = size.width - 68.dp.toPx()
                            if (chartWidth > 0 && candles.isNotEmpty()) {
                                val idx = ((offset.x / chartWidth) * candles.size).toInt()
                                    .coerceIn(0, candles.lastIndex)
                                inspectedIndex = if (inspectedIndex == idx) null else idx
                            }
                        }
                    }
                    .pointerInput(candles) {
                        detectHorizontalDragGestures(
                            onDragEnd = { },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val chartWidth = size.width - 68.dp.toPx()
                                if (chartWidth > 0 && candles.isNotEmpty()) {
                                    val idx = ((change.position.x / chartWidth) * candles.size).toInt()
                                        .coerceIn(0, candles.lastIndex)
                                    inspectedIndex = idx
                                }
                            }
                        )
                    }
            ) {
                if (candles.isEmpty()) return@Canvas
                val axisWidth = 68.dp.toPx()
                val chartW = (size.width - axisWidth).coerceAtLeast(10f)
                val chartH = size.height

                var minPrice = candles.minOf { it.low }
                var maxPrice = candles.maxOf { it.high }

                if (showBollinger) {
                    bbLower.filterNotNull().minOrNull()?.let { minPrice = min(minPrice, it) }
                    bbUpper.filterNotNull().maxOrNull()?.let { maxPrice = max(maxPrice, it) }
                }
                if (showSignalLevels) {
                    minPrice = min(minPrice, signal.stopLoss)
                    maxPrice = max(maxPrice, signal.stopLoss)
                    minPrice = min(minPrice, signal.takeProfit1)
                    maxPrice = max(maxPrice, signal.takeProfit1)
                }
                if (showPivots) {
                    minPrice = min(minPrice, signal.indicators.support1)
                    maxPrice = max(maxPrice, signal.indicators.resistance1)
                }

                val pad = ((maxPrice - minPrice) * 0.08).coerceAtLeast(maxPrice * 0.0005)
                minPrice -= pad
                maxPrice += pad
                val priceRange = (maxPrice - minPrice).coerceAtLeast(1e-9)

                fun yFor(price: Double): Float =
                    chartH - (((price - minPrice) / priceRange).toFloat() * chartH)

                val stepX = chartW / candles.size
                val candleBodyW = (stepX * 0.62f).coerceIn(2.5f, 16f)

                // Grid lines + right price axis labels
                val gridRows = 4
                for (i in 0..gridRows) {
                    val ratio = i.toFloat() / gridRows
                    val y = ratio * chartH
                    val price = maxPrice - (ratio * priceRange)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(chartW, y),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                    )
                    drawAxisLabel(
                        textMeasurer = textMeasurer,
                        text = TechnicalAnalyzer.formatPrice(price, signal.pair.decimals),
                        x = chartW + 6f,
                        y = (y - 7.dp.toPx()).coerceIn(0f, chartH - 14.dp.toPx()),
                        color = labelColor,
                    )
                }

                // Bollinger Bands shaded fill & outlines
                if (showBollinger) {
                    val upperPath = Path()
                    val lowerPath = Path()
                    val bandPtsUpper = mutableListOf<Offset>()
                    val bandPtsLower = mutableListOf<Offset>()
                    for (i in candles.indices) {
                        val u = bbUpper.getOrNull(i)
                        val l = bbLower.getOrNull(i)
                        if (u != null && l != null) {
                            val x = i * stepX + stepX / 2f
                            bandPtsUpper.add(Offset(x, yFor(u)))
                            bandPtsLower.add(Offset(x, yFor(l)))
                        }
                    }
                    if (bandPtsUpper.size >= 2) {
                        val fillPath = Path()
                        bandPtsUpper.forEachIndexed { idx, pt ->
                            if (idx == 0) {
                                upperPath.moveTo(pt.x, pt.y)
                                fillPath.moveTo(pt.x, pt.y)
                            } else {
                                upperPath.lineTo(pt.x, pt.y)
                                fillPath.lineTo(pt.x, pt.y)
                            }
                        }
                        for (idx in bandPtsLower.lastIndex downTo 0) {
                            val pt = bandPtsLower[idx]
                            fillPath.lineTo(pt.x, pt.y)
                            if (idx == bandPtsLower.lastIndex) lowerPath.moveTo(pt.x, pt.y) else lowerPath.lineTo(pt.x, pt.y)
                        }
                        fillPath.close()
                        drawPath(fillPath, color = accent.copy(alpha = 0.08f))
                        drawPath(upperPath, color = accent.copy(alpha = 0.45f), style = Stroke(1.2.dp.toPx()))
                        drawPath(lowerPath, color = accent.copy(alpha = 0.45f), style = Stroke(1.2.dp.toPx()))
                    }
                }

                // Pivot S/R Levels
                if (showPivots) {
                    drawHorizontalLevel(yFor(signal.indicators.resistance1), chartW, bear.copy(alpha = 0.55f), "R1", textMeasurer)
                    drawHorizontalLevel(yFor(signal.indicators.support1), chartW, bull.copy(alpha = 0.55f), "S1", textMeasurer)
                }

                // Signal Entry / SL / TP1 target lines
                if (showSignalLevels) {
                    drawHorizontalLevel(yFor(signal.entryPrice), chartW, accent, "ENT", textMeasurer)
                    drawHorizontalLevel(yFor(signal.stopLoss), chartW, bear, "SL", textMeasurer)
                    drawHorizontalLevel(yFor(signal.takeProfit1), chartW, bull, "TP1", textMeasurer)
                }

                // Candlesticks
                candles.forEachIndexed { i, c ->
                    val cx = i * stepX + stepX / 2f
                    val isBull = c.close >= c.open
                    val color = if (isBull) bull else bear
                    val yHigh = yFor(c.high)
                    val yLow = yFor(c.low)
                    val yOpen = yFor(c.open)
                    val yClose = yFor(c.close)

                    // Wick
                    drawLine(
                        color = color,
                        start = Offset(cx, yHigh),
                        end = Offset(cx, yLow),
                        strokeWidth = 1.4.dp.toPx()
                    )
                    // Body
                    val top = min(yOpen, yClose)
                    val height = max(abs(yClose - yOpen), 1.8.dp.toPx())
                    drawRect(
                        color = color,
                        topLeft = Offset(cx - candleBodyW / 2f, top),
                        size = Size(candleBodyW, height)
                    )
                }

                // EMA overlays
                if (showEma) {
                    drawLineSeries(ema9, stepX, ::yFor, ema9Color, 1.5.dp.toPx())
                    drawLineSeries(ema21, stepX, ::yFor, ema21Color, 1.5.dp.toPx())
                    drawLineSeries(ema50, stepX, ::yFor, ema50Color, 1.4.dp.toPx())
                }

                // Touch crosshair
                inspectedIndex?.let { idx ->
                    val cx = idx * stepX + stepX / 2f
                    val c = candles[idx]
                    val cy = yFor(c.close)
                    drawLine(
                        color = neutral.copy(alpha = 0.85f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, chartH),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                    )
                    drawLine(
                        color = neutral.copy(alpha = 0.85f),
                        start = Offset(0f, cy),
                        end = Offset(chartW, cy),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                    )
                    drawCircle(color = neutral, radius = 4.dp.toPx(), center = Offset(cx, cy))
                }
            }
        }

        // Indicator Legend
        if (showEma || showBollinger || showSignalLevels) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showEma) {
                    LegendDot(ema9Color, "EMA9")
                    LegendDot(ema21Color, "EMA21")
                    LegendDot(ema50Color, "EMA50")
                }
                if (showBollinger) {
                    LegendDot(accent, "BB(20,2)")
                }
                if (showSignalLevels) {
                    LegendDot(bull, "TP1")
                    LegendDot(bear, "SL")
                }
            }
        }
    }
}

@Composable
fun RsiOscillatorChart(
    signal: LiveMarketSignal,
    modifier: Modifier = Modifier,
) {
    val visibleCount = min(56, signal.candles.size)
    val startIdx = (signal.candles.size - visibleCount).coerceAtLeast(0)
    val series = remember(signal.indicators.rsi14, startIdx) {
        signal.indicators.rsi14.subList(startIdx, signal.indicators.rsi14.size)
    }
    val bull = PulseTheme.colors.bull
    val bear = PulseTheme.colors.bear
    val accent = PulseTheme.colors.accent
    val latestRsi = signal.indicators.latestRsi

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, PulseTheme.colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("RSI (14)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = String.format(Locale.US, "%.1f • %s", latestRsi, when {
                        latestRsi >= 70 -> "OVERBOUGHT"
                        latestRsi <= 30 -> "OVERSOLD"
                        latestRsi >= 50 -> "BULLISH"
                        else -> "BEARISH"
                    }),
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        latestRsi >= 70 -> bear
                        latestRsi <= 30 -> bull
                        else -> accent
                    }
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(top = 6.dp)
            ) {
                val h = size.height
                val w = size.width
                val y70 = h * (1f - 0.7f)
                val y30 = h * (1f - 0.3f)
                val y50 = h * 0.5f

                drawRect(color = bear.copy(alpha = 0.06f), topLeft = Offset.Zero, size = Size(w, y70))
                drawRect(color = bull.copy(alpha = 0.06f), topLeft = Offset(0f, y30), size = Size(w, h - y30))
                drawLine(bear.copy(alpha = 0.45f), Offset(0f, y70), Offset(w, y70), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
                drawLine(bull.copy(alpha = 0.45f), Offset(0f, y30), Offset(w, y30), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
                drawLine(Color.Gray.copy(alpha = 0.25f), Offset(0f, y50), Offset(w, y50), 1f)

                val stepX = w / series.size.coerceAtLeast(1)
                val path = Path()
                var started = false
                series.forEachIndexed { idx, value ->
                    if (value != null) {
                        val x = idx * stepX + stepX / 2f
                        val y = h * (1f - (value.coerceIn(0.0, 100.0) / 100.0).toFloat())
                        if (!started) {
                            path.moveTo(x, y)
                            started = true
                        } else {
                            path.lineTo(x, y)
                        }
                    }
                }
                if (started) {
                    drawPath(path, color = accent, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
    }
}

@Composable
fun MacdOscillatorChart(
    signal: LiveMarketSignal,
    modifier: Modifier = Modifier,
) {
    val visibleCount = min(56, signal.candles.size)
    val startIdx = (signal.candles.size - visibleCount).coerceAtLeast(0)
    val macdLine = remember(signal.indicators.macdLine, startIdx) {
        signal.indicators.macdLine.subList(startIdx, signal.indicators.macdLine.size)
    }
    val macdSig = remember(signal.indicators.macdSignal, startIdx) {
        signal.indicators.macdSignal.subList(startIdx, signal.indicators.macdSignal.size)
    }
    val macdHist = remember(signal.indicators.macdHistogram, startIdx) {
        signal.indicators.macdHistogram.subList(startIdx, signal.indicators.macdHistogram.size)
    }

    val bull = PulseTheme.colors.bull
    val bear = PulseTheme.colors.bear
    val accent = PulseTheme.colors.accent
    val neutral = PulseTheme.colors.neutral

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, PulseTheme.colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("MACD (12,26,9)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "Hist ${TechnicalAnalyzer.formatSmall(signal.indicators.latestMacdHist, signal.pair.decimals)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (signal.indicators.latestMacdHist >= 0) bull else bear
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .padding(top = 6.dp)
            ) {
                val allVals = (macdLine + macdSig + macdHist).filterNotNull()
                if (allVals.isEmpty()) return@Canvas
                val maxAbs = (allVals.maxOfOrNull { abs(it) } ?: 1.0).coerceAtLeast(1e-9)
                val h = size.height
                val w = size.width
                val midY = h / 2f
                val stepX = w / macdHist.size.coerceAtLeast(1)

                fun yFor(v: Double): Float = midY - ((v / maxAbs).toFloat() * (h * 0.44f))

                drawLine(Color.Gray.copy(alpha = 0.3f), Offset(0f, midY), Offset(w, midY), 1f)

                // Histogram bars
                val barW = (stepX * 0.55f).coerceIn(2f, 10f)
                macdHist.forEachIndexed { i, v ->
                    if (v != null) {
                        val cx = i * stepX + stepX / 2f
                        val y = yFor(v)
                        val barColor = if (v >= 0) bull.copy(alpha = 0.65f) else bear.copy(alpha = 0.65f)
                        drawRect(
                            color = barColor,
                            topLeft = Offset(cx - barW / 2f, min(midY, y)),
                            size = Size(barW, max(abs(y - midY), 1.5f))
                        )
                    }
                }

                drawLineSeries(macdLine, stepX, ::yFor, accent, 1.4.dp.toPx())
                drawLineSeries(macdSig, stepX, ::yFor, neutral, 1.3.dp.toPx())
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .height(3.dp)
                .padding(0.dp)
                .background(color, RoundedCornerShape(2.dp))
                .padding(horizontal = 5.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun DrawScope.drawLineSeries(
    values: List<Double?>,
    stepX: Float,
    yFor: (Double) -> Float,
    color: Color,
    strokeWidth: Float,
) {
    val path = Path()
    var started = false
    values.forEachIndexed { i, v ->
        if (v != null && v.isFinite()) {
            val x = i * stepX + stepX / 2f
            val y = yFor(v)
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
    }
    if (started) {
        drawPath(path = path, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawHorizontalLevel(
    y: Float,
    chartW: Float,
    color: Color,
    label: String,
    textMeasurer: TextMeasurer,
) {
    if (y < 0f || y > size.height) return
    drawLine(
        color = color.copy(alpha = 0.8f),
        start = Offset(0f, y),
        end = Offset(chartW, y),
        strokeWidth = 1.1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
    )
    drawAxisLabel(
        textMeasurer = textMeasurer,
        text = label,
        x = 6f,
        y = (y - 14.dp.toPx()).coerceIn(0f, size.height - 14.dp.toPx()),
        color = color,
    )
}

private fun DrawScope.drawAxisLabel(
    textMeasurer: TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    color: Color,
) {
    val layout = textMeasurer.measure(
        text = text,
        style = TextStyle(
            color = color,
            fontSize = 9.sp,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Medium,
        )
    )
    drawText(layout, topLeft = Offset(x, y))
}
