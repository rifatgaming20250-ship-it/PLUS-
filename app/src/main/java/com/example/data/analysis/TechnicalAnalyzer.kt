package com.example.data.analysis

import com.example.data.model.Candle
import com.example.data.model.IndicatorFactor
import com.example.data.model.IndicatorSnapshot
import com.example.data.model.LiveMarketSignal
import com.example.data.model.SignalDirection
import com.example.data.model.Timeframe
import com.example.data.model.TradingPair
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Real quantitative technical analysis engine computing EMA, Bollinger Bands,
 * RSI (Wilder's), MACD (12,26,9), ATR (14), Stochastic (14,3), and Classic Pivot S/R
 * strictly from live OHLCV candlestick data.
 */
object TechnicalAnalyzer {

    fun analyze(
        pair: TradingPair,
        timeframe: Timeframe,
        candles: List<Candle>,
        change24hPercent: Double,
        high24h: Double,
        low24h: Double,
        volume24h: Double,
        dataSource: String,
    ): LiveMarketSignal {
        val closes = candles.map { it.close }
        val highs = candles.map { it.high }
        val lows = candles.map { it.low }
        val currentPrice = closes.lastOrNull() ?: 0.0

        val ema9 = computeEma(closes, 9)
        val ema21 = computeEma(closes, 21)
        val ema50 = computeEma(closes, 50)
        val (bbUpper, bbMid, bbLower) = computeBollingerBands(closes, 20, 2.0)
        val rsi14 = computeRsi(closes, 14)
        val (macdLine, macdSignal, macdHist) = computeMacd(closes, 12, 26, 9)
        val atrSeries = computeAtr(candles, 14)
        val (stochK, stochD) = computeStochastic(highs, lows, closes, 14, 3)

        val latestEma9 = ema9.lastNotNull() ?: currentPrice
        val latestEma21 = ema21.lastNotNull() ?: currentPrice
        val latestEma50 = ema50.lastNotNull() ?: currentPrice
        val latestBbUpper = bbUpper.lastNotNull() ?: (currentPrice * 1.01)
        val latestBbMid = bbMid.lastNotNull() ?: currentPrice
        val latestBbLower = bbLower.lastNotNull() ?: (currentPrice * 0.99)
        val latestRsi = rsi14.lastNotNull() ?: 50.0
        val latestMacd = macdLine.lastNotNull() ?: 0.0
        val latestMacdSig = macdSignal.lastNotNull() ?: 0.0
        val latestMacdHist = macdHist.lastNotNull() ?: 0.0
        val prevMacdHist = macdHist.dropLast(1).lastNotNull() ?: latestMacdHist
        val latestAtr = (atrSeries.lastNotNull() ?: (currentPrice * 0.008)).coerceAtLeast(currentPrice * 0.001)
        val latestStochK = stochK.lastNotNull() ?: 50.0
        val latestStochD = stochD.lastNotNull() ?: 50.0

        // Classic Pivot Support & Resistance from previous candle block
        val refWindow = if (candles.size >= 24) candles.dropLast(1).takeLast(24) else candles
        val pivotHigh = refWindow.maxOfOrNull { it.high } ?: currentPrice
        val pivotLow = refWindow.minOfOrNull { it.low } ?: currentPrice
        val pivotClose = refWindow.lastOrNull()?.close ?: currentPrice
        val pivot = (pivotHigh + pivotLow + pivotClose) / 3.0
        val r1 = (2.0 * pivot) - pivotLow
        val s1 = (2.0 * pivot) - pivotHigh
        val r2 = pivot + (pivotHigh - pivotLow)
        val s2 = pivot - (pivotHigh - pivotLow)

        val indicators = IndicatorSnapshot(
            ema9 = ema9,
            ema21 = ema21,
            ema50 = ema50,
            bbUpper = bbUpper,
            bbMiddle = bbMid,
            bbLower = bbLower,
            rsi14 = rsi14,
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHistogram = macdHist,
            stochK = stochK,
            stochD = stochD,
            latestRsi = latestRsi,
            latestMacd = latestMacd,
            latestMacdSignal = latestMacdSig,
            latestMacdHist = latestMacdHist,
            latestEma9 = latestEma9,
            latestEma21 = latestEma21,
            latestEma50 = latestEma50,
            latestBbUpper = latestBbUpper,
            latestBbMiddle = latestBbMid,
            latestBbLower = latestBbLower,
            latestAtr14 = latestAtr,
            latestStochK = latestStochK,
            latestStochD = latestStochD,
            support1 = s1,
            support2 = s2,
            resistance1 = r1,
            resistance2 = r2,
        )

        // --- 7-Factor Quantitative Confluence Scoring (-100 to +100) ---
        val factors = mutableListOf<IndicatorFactor>()
        var totalScore = 0
        val maxAbsScore = 100

        // 1. EMA Trend Alignment (weight 25)
        val emaScore = when {
            latestEma9 > latestEma21 && latestEma21 > latestEma50 && currentPrice > latestEma9 -> 25
            latestEma9 > latestEma21 && currentPrice > latestEma21 -> 15
            latestEma9 < latestEma21 && latestEma21 < latestEma50 && currentPrice < latestEma9 -> -25
            latestEma9 < latestEma21 && currentPrice < latestEma21 -> -15
            else -> 0
        }
        totalScore += emaScore
        factors.add(
            IndicatorFactor(
                name = "EMA Ribbon (9/21/50)",
                reading = "${formatPrice(latestEma9, pair.decimals)} / ${formatPrice(latestEma21, pair.decimals)}",
                bias = biasLabel(emaScore),
                weight = 25,
                scoreContribution = emaScore,
                explanation = when {
                    emaScore == 25 -> "Full bullish stack above EMA 50"
                    emaScore == 15 -> "Short-term golden alignment"
                    emaScore == -25 -> "Full bearish stack below EMA 50"
                    emaScore == -15 -> "Short-term bearish alignment"
                    else -> "Mixed moving average structure"
                }
            )
        )

        // 2. RSI (14) Momentum & Extremes (weight 20)
        val rsiScore = when {
            latestRsi < 30.0 -> 20
            latestRsi in 30.0..42.0 -> 8
            latestRsi in 52.0..68.0 -> 10
            latestRsi > 70.0 -> -20
            latestRsi in 58.0..70.0 && emaScore < 0 -> -10
            latestRsi in 42.0..48.0 -> -6
            else -> 0
        }
        totalScore += rsiScore
        factors.add(
            IndicatorFactor(
                name = "RSI (14)",
                reading = String.format(Locale.US, "%.1f", latestRsi),
                bias = biasLabel(rsiScore),
                weight = 20,
                scoreContribution = rsiScore,
                explanation = when {
                    latestRsi < 30 -> "Oversold exhaustion — rebound zone"
                    latestRsi > 70 -> "Overbought extreme — pullback risk"
                    latestRsi > 52 -> "Bullish momentum control"
                    latestRsi < 48 -> "Bearish pressure below midline"
                    else -> "Balanced momentum near 50"
                }
            )
        )

        // 3. MACD (12, 26, 9) Momentum Crossover (weight 20)
        val macdScore = when {
            latestMacd > latestMacdSig && latestMacdHist > prevMacdHist -> 20
            latestMacd > latestMacdSig -> 10
            latestMacd < latestMacdSig && latestMacdHist < prevMacdHist -> -20
            latestMacd < latestMacdSig -> -10
            else -> 0
        }
        totalScore += macdScore
        factors.add(
            IndicatorFactor(
                name = "MACD (12,26,9)",
                reading = formatSmall(latestMacdHist, pair.decimals),
                bias = biasLabel(macdScore),
                weight = 20,
                scoreContribution = macdScore,
                explanation = when {
                    macdScore == 20 -> "Bullish histogram expanding"
                    macdScore == 10 -> "MACD above signal line"
                    macdScore == -20 -> "Bearish histogram expanding"
                    macdScore == -10 -> "MACD below signal line"
                    else -> "Flat momentum convergence"
                }
            )
        )

        // 4. Bollinger Bands Position (20, 2.0) (weight 15)
        val bbRange = (latestBbUpper - latestBbLower).coerceAtLeast(1e-9)
        val percentB = ((currentPrice - latestBbLower) / bbRange).coerceIn(0.0, 1.0)
        val bbScore = when {
            percentB <= 0.12 -> 15
            percentB >= 0.88 -> -15
            currentPrice > latestBbMid && emaScore >= 0 -> 7
            currentPrice < latestBbMid && emaScore <= 0 -> -7
            else -> 0
        }
        totalScore += bbScore
        factors.add(
            IndicatorFactor(
                name = "Bollinger Bands (20,2)",
                reading = String.format(Locale.US, "%%B %.0f%%", percentB * 100.0),
                bias = biasLabel(bbScore),
                weight = 15,
                scoreContribution = bbScore,
                explanation = when {
                    percentB <= 0.12 -> "Testing lower band support"
                    percentB >= 0.88 -> "Extended near upper band resistance"
                    currentPrice > latestBbMid -> "Trading in upper volatility half"
                    else -> "Trading in lower volatility half"
                }
            )
        )

        // 5. Stochastic Oscillator (14, 3) (weight 10)
        val stochScore = when {
            latestStochK < 22.0 && latestStochK >= latestStochD -> 10
            latestStochK < 25.0 -> 6
            latestStochK > 78.0 && latestStochK <= latestStochD -> -10
            latestStochK > 75.0 -> -6
            else -> 0
        }
        totalScore += stochScore
        factors.add(
            IndicatorFactor(
                name = "Stochastic (14,3)",
                reading = String.format(Locale.US, "K %.0f / D %.0f", latestStochK, latestStochD),
                bias = biasLabel(stochScore),
                weight = 10,
                scoreContribution = stochScore,
                explanation = when {
                    stochScore > 0 -> "Bullish turn from oversold zone"
                    stochScore < 0 -> "Bearish roll from overbought zone"
                    else -> "Mid-range oscillator drift"
                }
            )
        )

        // 6. Price Action vs Pivot Structure (weight 10)
        val lastCandle = candles.lastOrNull()
        val prevCandle = candles.dropLast(1).lastOrNull()
        val bodyBull = lastCandle != null && lastCandle.close >= lastCandle.open
        val higherLow = lastCandle != null && prevCandle != null && lastCandle.low > prevCandle.low
        val lowerHigh = lastCandle != null && prevCandle != null && lastCandle.high < prevCandle.high
        val paScore = when {
            currentPrice >= pivot && bodyBull && higherLow -> 10
            currentPrice >= pivot && bodyBull -> 5
            currentPrice < pivot && !bodyBull && lowerHigh -> -10
            currentPrice < pivot && !bodyBull -> -5
            else -> 0
        }
        totalScore += paScore
        factors.add(
            IndicatorFactor(
                name = "Price Action & Pivot",
                reading = "P ${formatPrice(pivot, pair.decimals)}",
                bias = biasLabel(paScore),
                weight = 10,
                scoreContribution = paScore,
                explanation = when {
                    paScore == 10 -> "Higher low bullish close above pivot"
                    paScore == -10 -> "Lower high bearish rejection below pivot"
                    currentPrice >= pivot -> "Holding above session pivot"
                    else -> "Pressured below session pivot"
                }
            )
        )

        val clampedScore = totalScore.coerceIn(-maxAbsScore, maxAbsScore)
        val direction = when {
            clampedScore >= 42 -> SignalDirection.STRONG_BUY
            clampedScore >= 16 -> SignalDirection.BUY
            clampedScore <= -42 -> SignalDirection.STRONG_SELL
            clampedScore <= -16 -> SignalDirection.SELL
            else -> SignalDirection.NEUTRAL
        }

        val rawConfidence = (48 + (abs(clampedScore) * 0.48)).roundToInt()
        val confidence = rawConfidence.coerceIn(50, 95)

        // ATR-calibrated Risk Management Levels (1.5x ATR Stop Loss, 1.5R TP1, 2.5R TP2)
        val slDistance = latestAtr * 1.5
        val isShort = direction.isBearish
        val stopLoss = if (isShort) currentPrice + slDistance else max(currentPrice - slDistance, currentPrice * 0.01)
        val tp1 = if (isShort) max(currentPrice - slDistance * 1.5, currentPrice * 0.01) else currentPrice + slDistance * 1.5
        val tp2 = if (isShort) max(currentPrice - slDistance * 2.5, currentPrice * 0.01) else currentPrice + slDistance * 2.5
        val riskReward = if (slDistance > 0.0) ((abs(tp2 - currentPrice) / slDistance) * 10.0).roundToInt() / 10.0 else 2.5

        val bullishCount = factors.count { it.bias == "BULLISH" }
        val bearishCount = factors.count { it.bias == "BEARISH" }
        val summary = when (direction) {
            SignalDirection.STRONG_BUY ->
                "$bullishCount/6 indicators bullish on ${timeframe.label}. Trend ribbon aligned with RSI ${String.format(Locale.US, "%.1f", latestRsi)} and expanding upside momentum."
            SignalDirection.BUY ->
                "$bullishCount/6 indicators lean bullish. Price holding structure above key support ${formatPrice(s1, pair.decimals)} with favorable R:R."
            SignalDirection.STRONG_SELL ->
                "$bearishCount/6 indicators bearish on ${timeframe.label}. Downside momentum confirmed with RSI ${String.format(Locale.US, "%.1f", latestRsi)} and negative MACD pressure."
            SignalDirection.SELL ->
                "$bearishCount/6 indicators lean bearish below resistance ${formatPrice(r1, pair.decimals)}. Monitor for continuation setups."
            SignalDirection.NEUTRAL ->
                "Conflicting indicator signals ($bullishCount bull / $bearishCount bear). Wait for breakout beyond ${formatPrice(r1, pair.decimals)} or ${formatPrice(s1, pair.decimals)}."
        }

        return LiveMarketSignal(
            pair = pair,
            timeframe = timeframe,
            currentPrice = currentPrice,
            change24hPercent = change24hPercent,
            high24h = high24h,
            low24h = low24h,
            volume24h = volume24h,
            direction = direction,
            confidence = confidence,
            entryPrice = currentPrice,
            stopLoss = stopLoss,
            takeProfit1 = tp1,
            takeProfit2 = tp2,
            riskReward = riskReward,
            summary = summary,
            factors = factors,
            candles = candles,
            indicators = indicators,
            dataSource = dataSource,
            fetchedAtMillis = System.currentTimeMillis(),
        )
    }

    private fun biasLabel(score: Int): String = when {
        score > 0 -> "BULLISH"
        score < 0 -> "BEARISH"
        else -> "NEUTRAL"
    }

    fun computeEma(values: List<Double>, period: Int): List<Double?> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val result = MutableList<Double?>(values.size) { null }
        if (values.size < period) return result
        val k = 2.0 / (period + 1.0)
        var ema = values.take(period).average()
        result[period - 1] = ema
        for (i in period until values.size) {
            ema = (values[i] - ema) * k + ema
            result[i] = ema
        }
        return result
    }

    fun computeBollingerBands(
        values: List<Double>,
        period: Int = 20,
        multiplier: Double = 2.0
    ): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val upper = MutableList<Double?>(values.size) { null }
        val mid = MutableList<Double?>(values.size) { null }
        val lower = MutableList<Double?>(values.size) { null }
        if (values.size < period) return Triple(upper, mid, lower)

        for (i in (period - 1) until values.size) {
            val window = values.subList(i - period + 1, i + 1)
            val mean = window.average()
            val variance = window.sumOf { (it - mean) * (it - mean) } / period
            val stdDev = sqrt(variance)
            mid[i] = mean
            upper[i] = mean + multiplier * stdDev
            lower[i] = mean - multiplier * stdDev
        }
        return Triple(upper, mid, lower)
    }

    fun computeRsi(values: List<Double>, period: Int = 14): List<Double?> {
        val result = MutableList<Double?>(values.size) { null }
        if (values.size <= period) return result

        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val delta = values[i] - values[i - 1]
            if (delta > 0) avgGain += delta else avgLoss += -delta
        }
        avgGain /= period
        avgLoss /= period
        result[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))

        for (i in (period + 1) until values.size) {
            val delta = values[i] - values[i - 1]
            val gain = if (delta > 0) delta else 0.0
            val loss = if (delta < 0) -delta else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            result[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return result
    }

    fun computeMacd(
        values: List<Double>,
        fast: Int = 12,
        slow: Int = 26,
        signalPeriod: Int = 9
    ): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val emaFast = computeEma(values, fast)
        val emaSlow = computeEma(values, slow)
        val macdLine = MutableList<Double?>(values.size) { null }
        val nonNullMacd = mutableListOf<Double>()
        val nonNullIndices = mutableListOf<Int>()

        for (i in values.indices) {
            val f = emaFast[i]
            val s = emaSlow[i]
            if (f != null && s != null) {
                val m = f - s
                macdLine[i] = m
                nonNullMacd.add(m)
                nonNullIndices.add(i)
            }
        }

        val signalSeries = computeEma(nonNullMacd, signalPeriod)
        val signalLine = MutableList<Double?>(values.size) { null }
        val hist = MutableList<Double?>(values.size) { null }
        for (idx in nonNullIndices.indices) {
            val origIdx = nonNullIndices[idx]
            val sig = signalSeries[idx]
            if (sig != null) {
                signalLine[origIdx] = sig
                hist[origIdx] = (macdLine[origIdx] ?: 0.0) - sig
            }
        }
        return Triple(macdLine, signalLine, hist)
    }

    fun computeAtr(candles: List<Candle>, period: Int = 14): List<Double?> {
        val result = MutableList<Double?>(candles.size) { null }
        if (candles.size <= period) return result
        val tr = DoubleArray(candles.size)
        tr[0] = candles[0].high - candles[0].low
        for (i in 1 until candles.size) {
            val prevClose = candles[i - 1].close
            val hl = candles[i].high - candles[i].low
            val hc = abs(candles[i].high - prevClose)
            val lc = abs(candles[i].low - prevClose)
            tr[i] = max(hl, max(hc, lc))
        }
        var atr = tr.sliceArray(1..period).average()
        result[period] = atr
        for (i in (period + 1) until candles.size) {
            atr = ((atr * (period - 1)) + tr[i]) / period
            result[i] = atr
        }
        return result
    }

    fun computeStochastic(
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>,
        kPeriod: Int = 14,
        dPeriod: Int = 3
    ): Pair<List<Double?>, List<Double?>> {
        val kList = MutableList<Double?>(closes.size) { null }
        if (closes.size < kPeriod) return kList to MutableList(closes.size) { null }

        for (i in (kPeriod - 1) until closes.size) {
            val hh = highs.subList(i - kPeriod + 1, i + 1).maxOrNull() ?: closes[i]
            val ll = lows.subList(i - kPeriod + 1, i + 1).minOrNull() ?: closes[i]
            val denom = hh - ll
            kList[i] = if (denom > 0.0) ((closes[i] - ll) / denom) * 100.0 else 50.0
        }

        val dList = MutableList<Double?>(closes.size) { null }
        for (i in closes.indices) {
            if (i >= kPeriod + dPeriod - 2) {
                val slice = kList.subList(i - dPeriod + 1, i + 1).filterNotNull()
                if (slice.size == dPeriod) {
                    dList[i] = slice.average()
                }
            }
        }
        return kList to dList
    }

    private fun List<Double?>.lastNotNull(): Double? {
        for (i in lastIndex downTo 0) {
            val v = this[i]
            if (v != null && v.isFinite()) return v
        }
        return null
    }

    fun formatPrice(value: Double, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value)

    fun formatSmall(value: Double, priceDecimals: Int): String {
        val d = min(6, max(2, priceDecimals + 1))
        val prefix = if (value > 0) "+" else ""
        return prefix + String.format(Locale.US, "%.${d}f", value)
    }

    fun formatPercent(value: Double): String {
        val prefix = if (value > 0) "+" else ""
        return prefix + String.format(Locale.US, "%.2f%%", value)
    }
}
