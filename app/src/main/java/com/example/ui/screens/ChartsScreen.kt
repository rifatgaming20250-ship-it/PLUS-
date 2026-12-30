package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.analysis.TechnicalAnalyzer
import com.example.data.model.IndicatorFactor
import com.example.data.model.LiveMarketSignal
import com.example.data.model.MarketCatalog
import com.example.data.model.Timeframe
import com.example.data.model.TradingPair
import com.example.ui.DashboardState
import com.example.ui.components.ConfidenceMeter
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MacdOscillatorChart
import com.example.ui.components.MarketTypeChip
import com.example.ui.components.PriceLevelCell
import com.example.ui.components.ProCandlestickChart
import com.example.ui.components.RsiOscillatorChart
import com.example.ui.components.SignalDirectionBadge
import com.example.ui.theme.MonoStyle
import com.example.ui.theme.PulseTheme
import java.util.Locale

@Composable
fun ChartsScreen(
    state: DashboardState,
    inWatchlist: Boolean,
    onSelectPair: (String) -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onRefresh: () -> Unit,
    onToggleEma: () -> Unit,
    onToggleBollinger: () -> Unit,
    onToggleSignalLevels: () -> Unit,
    onTogglePivots: () -> Unit,
    onToggleRsi: () -> Unit,
    onToggleMacd: () -> Unit,
    onToggleWatchlist: (TradingPair) -> Unit,
    onSaveSignal: (LiveMarketSignal) -> Unit,
    onQuickAlert: (TradingPair) -> Unit,
) {
    val signal = state.selectedDetailSignal
        ?: state.signals.firstOrNull { it.pair.symbol == state.selectedPairSymbol }
        ?: state.signals.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pair selector strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MarketCatalog.ALL_PAIRS.forEach { pair ->
                    val selected = pair.symbol == state.selectedPairSymbol
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPair(pair.symbol) },
                        label = { Text(pair.displayName, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PulseTheme.colors.accentContainer,
                            selectedLabelColor = PulseTheme.colors.accent
                        ),
                        modifier = Modifier.testTag("chart_pair_${pair.symbol}")
                    )
                }
            }
        }

        if (signal == null) {
            item {
                if (state.isRefreshing) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = PulseTheme.colors.accent)
                        Text("Loading live chart candles...", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    EmptyStatePanel(
                        icon = Icons.Outlined.CandlestickChart,
                        title = "No live chart data",
                        subtitle = state.marketError ?: "Tap refresh to load real OHLCV market candles.",
                        actionLabel = "Load Live Data",
                        onAction = onRefresh
                    )
                }
            }
            return@LazyColumn
        }

        val d = signal.pair.decimals

        // Live Quote Header
        item {
            val changeColor = if (signal.change24hPercent >= 0) PulseTheme.colors.bull else PulseTheme.colors.bear
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, PulseTheme.colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = signal.pair.displayName,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                MarketTypeChip(signal.pair.marketType)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SignalDirectionBadge(signal.direction)
                                Text(
                                    text = signal.dataSource,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PulseTheme.colors.textMuted
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = TechnicalAnalyzer.formatPrice(signal.currentPrice, d),
                                style = MonoStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${TechnicalAnalyzer.formatPercent(signal.change24hPercent)} (24h)",
                                style = MonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = changeColor
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PriceLevelCell("24H HIGH", TechnicalAnalyzer.formatPrice(signal.high24h, d), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        PriceLevelCell("24H LOW", TechnicalAnalyzer.formatPrice(signal.low24h, d), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        PriceLevelCell("ATR (14)", TechnicalAnalyzer.formatPrice(signal.indicators.latestAtr14, d), PulseTheme.colors.accent, Modifier.weight(1f))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Timeframe.entries.forEach { tf ->
                                val selected = state.selectedTimeframe == tf
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectTimeframe(tf) },
                                    label = { Text(tf.label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("chart_tf_${tf.code}")
                                )
                            }
                        }

                        Row {
                            IconButton(
                                onClick = { onToggleWatchlist(signal.pair) },
                                modifier = Modifier.testTag("chart_watchlist_toggle")
                            ) {
                                Icon(
                                    imageVector = if (inWatchlist) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                                    contentDescription = if (inWatchlist) "Remove from watchlist" else "Add to watchlist",
                                    tint = if (inWatchlist) PulseTheme.colors.neutral else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier.testTag("chart_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Refresh live chart",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Chart + Indicator Overlay Toggles
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, PulseTheme.colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OverlayToggleChip("EMA", state.showEmaOverlay, onToggleEma)
                        OverlayToggleChip("BB", state.showBollingerOverlay, onToggleBollinger)
                        OverlayToggleChip("SL/TP", state.showSignalLevels, onToggleSignalLevels)
                        OverlayToggleChip("Pivots", state.showPivotLevels, onTogglePivots)
                        OverlayToggleChip("RSI", state.showRsiPane, onToggleRsi)
                        OverlayToggleChip("MACD", state.showMacdPane, onToggleMacd)
                    }

                    ProCandlestickChart(
                        signal = signal,
                        showEma = state.showEmaOverlay,
                        showBollinger = state.showBollingerOverlay,
                        showSignalLevels = state.showSignalLevels,
                        showPivots = state.showPivotLevels,
                    )

                    Text(
                        text = "Tap or drag horizontally on the chart to inspect exact OHLC candle values.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PulseTheme.colors.textMuted
                    )

                    if (state.showRsiPane) {
                        RsiOscillatorChart(signal = signal)
                    }
                    if (state.showMacdPane) {
                        MacdOscillatorChart(signal = signal)
                    }
                }
            }
        }

        // Actionable Trade Setup Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, PulseTheme.colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Trade Plan & Key Levels",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PriceLevelCell("ENTRY", TechnicalAnalyzer.formatPrice(signal.entryPrice, d), PulseTheme.colors.accent, Modifier.weight(1f))
                        PriceLevelCell("STOP LOSS", TechnicalAnalyzer.formatPrice(signal.stopLoss, d), PulseTheme.colors.bear, Modifier.weight(1f))
                        PriceLevelCell("TP 1 (1.5R)", TechnicalAnalyzer.formatPrice(signal.takeProfit1, d), PulseTheme.colors.bull, Modifier.weight(1f))
                        PriceLevelCell("TP 2 (2.5R)", TechnicalAnalyzer.formatPrice(signal.takeProfit2, d), PulseTheme.colors.bull, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PriceLevelCell("S1", TechnicalAnalyzer.formatPrice(signal.indicators.support1, d), PulseTheme.colors.bull, Modifier.weight(1f))
                        PriceLevelCell("S2", TechnicalAnalyzer.formatPrice(signal.indicators.support2, d), PulseTheme.colors.bull, Modifier.weight(1f))
                        PriceLevelCell("R1", TechnicalAnalyzer.formatPrice(signal.indicators.resistance1, d), PulseTheme.colors.bear, Modifier.weight(1f))
                        PriceLevelCell("R2", TechnicalAnalyzer.formatPrice(signal.indicators.resistance2, d), PulseTheme.colors.bear, Modifier.weight(1f))
                    }
                    ConfidenceMeter(confidence = signal.confidence, direction = signal.direction)
                    Text(
                        text = signal.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSaveSignal(signal) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chart_save_signal_button")
                        ) {
                            Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Signal")
                        }
                        OutlinedButton(
                            onClick = { onQuickAlert(signal.pair) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chart_create_alert_button")
                        ) {
                            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Set Alert")
                        }
                    }
                }
            }
        }

        // Indicator Confluence Breakdown Header
        item {
            Text(
                text = "Quantitative Indicator Matrix",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(signal.factors, key = { it.name }) { factor ->
            IndicatorFactorRow(factor)
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun OverlayToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = PulseTheme.colors.accentContainer,
            selectedLabelColor = PulseTheme.colors.accent,
        )
    )
}

@Composable
private fun IndicatorFactorRow(factor: IndicatorFactor) {
    val color = when (factor.bias) {
        "BULLISH" -> PulseTheme.colors.bull
        "BEARISH" -> PulseTheme.colors.bear
        else -> PulseTheme.colors.neutral
    }
    val bg = when (factor.bias) {
        "BULLISH" -> PulseTheme.colors.bullContainer
        "BEARISH" -> PulseTheme.colors.bearContainer
        else -> PulseTheme.colors.neutralContainer
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, PulseTheme.colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = factor.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = factor.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = factor.reading,
                    style = MonoStyle.copy(fontSize = 11.sp),
                    color = PulseTheme.colors.textMuted
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .background(bg, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = factor.bias,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = color
                )
            }
        }
    }
}
