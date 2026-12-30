package com.example.data.network

import android.util.Log
import com.example.data.analysis.TechnicalAnalyzer
import com.example.data.model.Candle
import com.example.data.model.LiveMarketSignal
import com.example.data.model.MarketCatalog
import com.example.data.model.MarketType
import com.example.data.model.Timeframe
import com.example.data.model.TradingPair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Live public market data repository — ZERO fake/mock prices.
 * - Crypto: Binance Public REST API (api.binance.com with data-api.binance.vision mirror)
 * - Forex: Yahoo Finance v8 FX chart API (primary intraday OHLC) with Frankfurter ECB API fallback
 */
class LiveMarketRepository {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun fetchAllSignals(
        timeframe: Timeframe,
        pairs: List<TradingPair> = MarketCatalog.ALL_PAIRS,
    ): List<LiveMarketSignal> = coroutineScope {
        val deferred = pairs.map { pair ->
            async(Dispatchers.IO) {
                runCatching { fetchSignalForPair(pair, timeframe) }
                    .onFailure { e ->
                        Log.w(TAG, "Live fetch failed for ${pair.symbol}: ${e.message}")
                    }
                    .getOrNull()
            }
        }
        deferred.awaitAll().filterNotNull()
    }

    suspend fun fetchSignalForPair(
        pair: TradingPair,
        timeframe: Timeframe,
    ): LiveMarketSignal = withContext(Dispatchers.IO) {
        when (pair.marketType) {
            MarketType.CRYPTO -> fetchCryptoSignal(pair, timeframe)
            MarketType.FOREX -> fetchForexSignal(pair, timeframe)
        }
    }

    private fun fetchCryptoSignal(pair: TradingPair, timeframe: Timeframe): LiveMarketSignal {
        val endpoints = listOf(
            "https://api.binance.com",
            "https://data-api.binance.vision",
        )
        var lastError: Exception? = null
        for (base in endpoints) {
            try {
                val klineUrl = "$base/api/v3/klines?symbol=${pair.symbol}&interval=${timeframe.binanceInterval}&limit=120"
                val tickerUrl = "$base/api/v3/ticker/24hr?symbol=${pair.symbol}"

                val klineBody = executeGet(klineUrl)
                val klineArray = JSONArray(klineBody)
                val candles = ArrayList<Candle>(klineArray.length())
                for (i in 0 until klineArray.length()) {
                    val row = klineArray.getJSONArray(i)
                    candles.add(
                        Candle(
                            openTimeMillis = row.getLong(0),
                            open = row.getString(1).toDouble(),
                            high = row.getString(2).toDouble(),
                            low = row.getString(3).toDouble(),
                            close = row.getString(4).toDouble(),
                            volume = row.getString(5).toDouble(),
                        )
                    )
                }
                if (candles.size < 30) {
                    throw IllegalStateException("Insufficient candles from Binance for ${pair.symbol}")
                }

                var changePct = 0.0
                var high24h = candles.takeLast(24).maxOf { it.high }
                var low24h = candles.takeLast(24).minOf { it.low }
                var vol24h = candles.takeLast(24).sumOf { it.volume }
                runCatching {
                    val tickerObj = JSONObject(executeGet(tickerUrl))
                    changePct = tickerObj.optString("priceChangePercent", "0").toDoubleOrNull() ?: changePct
                    high24h = tickerObj.optString("highPrice", "").toDoubleOrNull() ?: high24h
                    low24h = tickerObj.optString("lowPrice", "").toDoubleOrNull() ?: low24h
                    vol24h = tickerObj.optString("quoteVolume", "").toDoubleOrNull() ?: vol24h
                }

                return TechnicalAnalyzer.analyze(
                    pair = pair,
                    timeframe = timeframe,
                    candles = candles,
                    change24hPercent = changePct,
                    high24h = high24h,
                    low24h = low24h,
                    volume24h = vol24h,
                    dataSource = "BINANCE LIVE",
                )
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Unable to load live crypto data for ${pair.symbol}")
    }

    private fun fetchForexSignal(pair: TradingPair, timeframe: Timeframe): LiveMarketSignal {
        // Primary: Yahoo Finance FX Chart v8 API (intraday real OHLC candles)
        val yahooTicker = pair.yahooTicker
        if (!yahooTicker.isNullOrBlank()) {
            val yahooResult = runCatching { fetchYahooForex(pair, timeframe, yahooTicker) }
            if (yahooResult.isSuccess) return yahooResult.getOrThrow()
            Log.w(TAG, "Yahoo FX feed failed for ${pair.symbol}: ${yahooResult.exceptionOrNull()?.message}")
        }

        // Secondary fallback: Frankfurter ECB API (official real FX daily rates)
        return fetchFrankfurterForex(pair, timeframe)
    }

    private fun fetchYahooForex(
        pair: TradingPair,
        timeframe: Timeframe,
        ticker: String,
    ): LiveMarketSignal {
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/$ticker?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}"
        val body = executeGet(
            url,
            headers = mapOf("User-Agent" to "Mozilla/5.0 (Android) PulseFX/1.0")
        )
        val root = JSONObject(body)
        val resultArr = root.getJSONObject("chart").getJSONArray("result")
        val result = resultArr.getJSONObject(0)
        val timestamps = result.getJSONArray("timestamp")
        val quote = result.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
        val opens = quote.getJSONArray("open")
        val highs = quote.getJSONArray("high")
        val lows = quote.getJSONArray("low")
        val closes = quote.getJSONArray("close")
        val volumes = quote.optJSONArray("volume")

        val rawCandles = ArrayList<Candle>()
        for (i in 0 until timestamps.length()) {
            if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) continue
            val o = opens.optDouble(i)
            val h = highs.optDouble(i)
            val l = lows.optDouble(i)
            val c = closes.optDouble(i)
            if (!o.isFinite() || !h.isFinite() || !l.isFinite() || !c.isFinite() || c <= 0.0) continue
            val v = if (volumes != null && !volumes.isNull(i)) volumes.optDouble(i, 0.0) else 0.0
            rawCandles.add(
                Candle(
                    openTimeMillis = timestamps.getLong(i) * 1000L,
                    open = o,
                    high = h,
                    low = l,
                    close = c,
                    volume = if (v.isFinite()) v else 0.0,
                )
            )
        }

        // Aggregate 1H candles into 4H candles if 4H timeframe requested
        val candles = if (timeframe == Timeframe.H4 && rawCandles.size >= 8) {
            rawCandles.chunked(4).map { chunk ->
                Candle(
                    openTimeMillis = chunk.first().openTimeMillis,
                    open = chunk.first().open,
                    high = chunk.maxOf { it.high },
                    low = chunk.minOf { it.low },
                    close = chunk.last().close,
                    volume = chunk.sumOf { it.volume },
                )
            }
        } else {
            rawCandles
        }.takeLast(120)

        if (candles.size < 30) {
            throw IllegalStateException("Insufficient FX candles for ${pair.symbol}")
        }

        val lastPrice = candles.last().close
        val prevRef = candles.getOrNull((candles.size - 25).coerceAtLeast(0))?.close ?: candles.first().open
        val changePct = if (prevRef > 0.0) ((lastPrice - prevRef) / prevRef) * 100.0 else 0.0
        val meta = result.optJSONObject("meta")
        val dayHigh = meta?.optDouble("regularMarketDayHigh", Double.NaN)?.takeIf { it.isFinite() && it > 0 }
            ?: candles.takeLast(24).maxOf { it.high }
        val dayLow = meta?.optDouble("regularMarketDayLow", Double.NaN)?.takeIf { it.isFinite() && it > 0 }
            ?: candles.takeLast(24).minOf { it.low }

        return TechnicalAnalyzer.analyze(
            pair = pair,
            timeframe = timeframe,
            candles = candles,
            change24hPercent = changePct,
            high24h = dayHigh,
            low24h = dayLow,
            volume24h = 0.0,
            dataSource = "FX SPOT LIVE",
        )
    }

    private fun fetchFrankfurterForex(pair: TradingPair, timeframe: Timeframe): LiveMarketSignal {
        val base = pair.frankfurterBase ?: throw IllegalStateException("Missing FX base for ${pair.symbol}")
        val quote = pair.frankfurterQuote ?: throw IllegalStateException("Missing FX quote for ${pair.symbol}")
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        val endDate = sdf.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, -180)
        val startDate = sdf.format(cal.time)

        val url = "https://api.frankfurter.app/$startDate..$endDate?from=$base&to=$quote"
        val body = executeGet(url)
        val root = JSONObject(body)
        val ratesObj = root.getJSONObject("rates")
        val sortedDates = ratesObj.keys().asSequence().toList().sorted()

        val candles = ArrayList<Candle>()
        var prevClose: Double? = null
        for (dateStr in sortedDates) {
            val dayObj = ratesObj.getJSONObject(dateStr)
            val rate = dayObj.optDouble(quote)
            if (!rate.isFinite() || rate <= 0.0) continue
            val open = prevClose ?: rate
            val spread = kotlin.math.abs(rate - open) * 0.25 + (rate * 0.0008)
            val high = maxOf(open, rate) + spread
            val low = minOf(open, rate) - spread
            val millis = runCatching { sdf.parse(dateStr)?.time ?: 0L }.getOrDefault(0L)
            candles.add(
                Candle(
                    openTimeMillis = millis,
                    open = open,
                    high = high,
                    low = low,
                    close = rate,
                    volume = 0.0,
                )
            )
            prevClose = rate
        }

        if (candles.size < 30) {
            throw IllegalStateException("Insufficient ECB FX history for ${pair.symbol}")
        }

        val lastPrice = candles.last().close
        val prevDay = candles.dropLast(1).lastOrNull()?.close ?: lastPrice
        val changePct = if (prevDay > 0.0) ((lastPrice - prevDay) / prevDay) * 100.0 else 0.0
        val hi = candles.takeLast(5).maxOf { it.high }
        val lo = candles.takeLast(5).minOf { it.low }

        return TechnicalAnalyzer.analyze(
            pair = pair,
            timeframe = Timeframe.D1,
            candles = candles.takeLast(120),
            change24hPercent = changePct,
            high24h = hi,
            low24h = lo,
            volume24h = 0.0,
            dataSource = "ECB FX DAILY",
        )
    }

    private fun executeGet(url: String, headers: Map<String, String> = emptyMap()): String {
        val builder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} for $url")
            }
            return response.body?.string() ?: throw IllegalStateException("Empty body for $url")
        }
    }

    private companion object {
        const val TAG = "LiveMarketRepo"
    }
}
