package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MarketType(val label: String) {
    CRYPTO("CRYPTO"),
    FOREX("FOREX");

    companion object {
        fun fromString(raw: String?): MarketType =
            entries.firstOrNull { it.name == raw } ?: CRYPTO
    }
}

enum class Timeframe(val code: String, val label: String, val binanceInterval: String, val yahooInterval: String, val yahooRange: String) {
    M15("15m", "15M", "15m", "15m", "5d"),
    H1("1h", "1H", "1h", "60m", "1mo"),
    H4("4h", "4H", "4h", "60m", "3mo"),
    D1("1d", "1D", "1d", "1d", "6mo");

    companion object {
        fun fromCode(raw: String?): Timeframe =
            entries.firstOrNull { it.code == raw } ?: H1
    }
}

enum class SignalDirection(val displayLabel: String, val isBullish: Boolean, val isBearish: Boolean) {
    STRONG_BUY("STRONG BUY", true, false),
    BUY("BUY", true, false),
    NEUTRAL("NEUTRAL", false, false),
    SELL("SELL", false, true),
    STRONG_SELL("STRONG SELL", false, true);

    companion object {
        fun fromString(raw: String?): SignalDirection =
            entries.firstOrNull { it.name == raw } ?: NEUTRAL
    }
}

enum class SignalStatus(val label: String) {
    ACTIVE("ACTIVE"),
    HIT_TP("HIT TP"),
    HIT_SL("HIT SL"),
    CLOSED("CLOSED");

    companion object {
        fun fromString(raw: String?): SignalStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class AlertCondition(val label: String) {
    PRICE_ABOVE("Price Above"),
    PRICE_BELOW("Price Below"),
    SIGNAL_BUY("Buy Signal"),
    SIGNAL_SELL("Sell Signal");

    companion object {
        fun fromString(raw: String?): AlertCondition =
            entries.firstOrNull { it.name == raw } ?: PRICE_ABOVE
    }
}

data class TradingPair(
    val symbol: String,
    val displayName: String,
    val baseAsset: String,
    val quoteAsset: String,
    val marketType: MarketType,
    val decimals: Int,
    val yahooTicker: String? = null,
    val frankfurterBase: String? = null,
    val frankfurterQuote: String? = null,
)

object MarketCatalog {
    val ALL_PAIRS = listOf(
        // Crypto (Live Binance API)
        TradingPair("BTCUSDT", "BTC/USD", "BTC", "USD", MarketType.CRYPTO, 2),
        TradingPair("ETHUSDT", "ETH/USD", "ETH", "USD", MarketType.CRYPTO, 2),
        TradingPair("SOLUSDT", "SOL/USD", "SOL", "USD", MarketType.CRYPTO, 2),
        TradingPair("BNBUSDT", "BNB/USD", "BNB", "USD", MarketType.CRYPTO, 2),
        TradingPair("XRPUSDT", "XRP/USD", "XRP", "USD", MarketType.CRYPTO, 4),
        TradingPair("ADAUSDT", "ADA/USD", "ADA", "USD", MarketType.CRYPTO, 4),
        // Forex (Live Yahoo Finance FX Chart + Frankfurter ECB Fallback)
        TradingPair("EURUSD", "EUR/USD", "EUR", "USD", MarketType.FOREX, 5, "EURUSD=X", "EUR", "USD"),
        TradingPair("GBPUSD", "GBP/USD", "GBP", "USD", MarketType.FOREX, 5, "GBPUSD=X", "GBP", "USD"),
        TradingPair("USDJPY", "USD/JPY", "USD", "JPY", MarketType.FOREX, 3, "JPY=X", "USD", "JPY"),
        TradingPair("AUDUSD", "AUD/USD", "AUD", "USD", MarketType.FOREX, 5, "AUDUSD=X", "AUD", "USD"),
        TradingPair("USDCHF", "USD/CHF", "USD", "CHF", MarketType.FOREX, 5, "CHF=X", "USD", "CHF"),
        TradingPair("USDCAD", "USD/CAD", "USD", "CAD", MarketType.FOREX, 5, "CAD=X", "USD", "CAD"),
    )

    val DEFAULT_WATCHLIST_SYMBOLS = listOf("BTCUSDT", "ETHUSDT", "EURUSD", "GBPUSD", "USDJPY")

    fun bySymbol(symbol: String): TradingPair =
        ALL_PAIRS.firstOrNull { it.symbol == symbol } ?: ALL_PAIRS.first()
}

data class Candle(
    val openTimeMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
)

data class IndicatorFactor(
    val name: String,
    val reading: String,
    val bias: String, // BULLISH, BEARISH, NEUTRAL
    val weight: Int,
    val scoreContribution: Int,
    val explanation: String,
)

data class IndicatorSnapshot(
    val ema9: List<Double?>,
    val ema21: List<Double?>,
    val ema50: List<Double?>,
    val bbUpper: List<Double?>,
    val bbMiddle: List<Double?>,
    val bbLower: List<Double?>,
    val rsi14: List<Double?>,
    val macdLine: List<Double?>,
    val macdSignal: List<Double?>,
    val macdHistogram: List<Double?>,
    val stochK: List<Double?>,
    val stochD: List<Double?>,
    val latestRsi: Double,
    val latestMacd: Double,
    val latestMacdSignal: Double,
    val latestMacdHist: Double,
    val latestEma9: Double,
    val latestEma21: Double,
    val latestEma50: Double,
    val latestBbUpper: Double,
    val latestBbMiddle: Double,
    val latestBbLower: Double,
    val latestAtr14: Double,
    val latestStochK: Double,
    val latestStochD: Double,
    val support1: Double,
    val support2: Double,
    val resistance1: Double,
    val resistance2: Double,
)

data class LiveMarketSignal(
    val pair: TradingPair,
    val timeframe: Timeframe,
    val currentPrice: Double,
    val change24hPercent: Double,
    val high24h: Double,
    val low24h: Double,
    val volume24h: Double,
    val direction: SignalDirection,
    val confidence: Int,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit1: Double,
    val takeProfit2: Double,
    val riskReward: Double,
    val summary: String,
    val factors: List<IndicatorFactor>,
    val candles: List<Candle>,
    val indicators: IndicatorSnapshot,
    val dataSource: String,
    val fetchedAtMillis: Long,
)

// --- FIRESTORE DATA MODELS (@Keep + @IgnoreExtraProperties + @DocumentId + Defaults) ---

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val symbol: String = "",
    val displayName: String = "",
    val marketType: String = MarketType.CRYPTO.name,
    val notes: String? = null,
    val pinned: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedSignal(
    @DocumentId val id: String = "",
    val symbol: String = "",
    val displayName: String = "",
    val marketType: String = MarketType.CRYPTO.name,
    val direction: String = SignalDirection.NEUTRAL.name,
    val timeframe: String = Timeframe.H1.code,
    val entryPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val takeProfit1: Double = 0.0,
    val takeProfit2: Double = 0.0,
    val confidence: Long = 0L,
    val riskReward: Double = 0.0,
    val status: String = SignalStatus.ACTIVE.name,
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AlertRule(
    @DocumentId val id: String = "",
    val symbol: String = "",
    val displayName: String = "",
    val marketType: String = MarketType.CRYPTO.name,
    val condition: String = AlertCondition.PRICE_ABOVE.name,
    val targetPrice: Double = 0.0,
    val minConfidence: Long = 70L,
    val enabled: Boolean = true,
    val triggered: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val darkMode: Boolean = true,
    val pushNotificationsEnabled: Boolean = true,
    val defaultTimeframe: String = Timeframe.H1.code,
    val minSignalConfidence: Long = 70L,
    val autoRefreshSeconds: Long = 30L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
