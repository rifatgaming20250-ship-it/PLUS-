package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.analysis.TechnicalAnalyzer
import com.example.data.model.LiveMarketSignal
import com.example.data.model.MarketType
import com.example.data.model.Timeframe
import com.example.ui.DashboardState
import com.example.ui.DirectionFilter
import com.example.ui.MarketFilter
import com.example.ui.components.ConfidenceMeter
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MarketTypeChip
import com.example.ui.components.PriceLevelCell
import com.example.ui.components.SignalDirectionBadge
import com.example.ui.components.SparklineChart
import com.example.ui.theme.MonoStyle
import com.example.ui.theme.PulseTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SignalsScreen(
    state: DashboardState,
    autoRefreshSeconds: Int,
    onRefresh: () -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onSelectMarketFilter: (MarketFilter) -> Unit,
    onSelectDirectionFilter: (DirectionFilter) -> Unit,
    onOpenChart: (String) -> Unit,
    onBookmarkSignal: (LiveMarketSignal) -> Unit,
) {
    val filteredSignals = remember(state.signals, state.marketFilter, state.directionFilter) {
        state.signals.filter { sig ->
            val marketOk = when (state.marketFilter) {
                MarketFilter.ALL -> true
                MarketFilter.FOREX -> sig.pair.marketType == MarketType.FOREX
                MarketFilter.CRYPTO -> sig.pair.marketType == MarketType.CRYPTO
            }
            val dirOk = when (state.directionFilter) {
                DirectionFilter.ALL -> true
                DirectionFilter.BUY -> sig.direction.isBullish
                DirectionFilter.SELL -> sig.direction.isBearish
            }
            marketOk && dirOk
        }
    }

    val bullishCount = remember(state.signals) { state.signals.count { it.direction.isBullish } }
    val bearishCount = remember(state.signals) { state.signals.count { it.direction.isBearish } }
    val avgConfidence = remember(state.signals) {
        if (state.signals.isEmpty()) 0 else state.signals.map { it.confidence }.average().toInt()
    }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.marketError == null) PulseTheme.colors.bull
                                    else PulseTheme.colors.bear
                                )
                        )
                        Text(
                            text = "LIVE SIGNALS",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.marketError == null) PulseTheme.colors.bull else PulseTheme.colors.bear
                        )
                        if (autoRefreshSeconds > 0 && state.marketError == null) {
                            Text(
                                text = "• ${state.secondsToNextRefresh}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = PulseTheme.colors.textMuted
                            )
                        }
                    }
                    Text(
                        text = "PulseFX Terminal",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    state.lastUpdatedMillis?.let { ts ->
                        Text(
                            text = "Updated ${timeFormatter.format(Date(ts))} • ${state.signals.size} live pairs",
                            style = MaterialTheme.typography.bodySmall,
                            color = PulseTheme.colors.textMuted
                        )
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_signals_button")
                ) {
                    if (state.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = PulseTheme.colors.accent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh live market signals",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        // KPI Confluence Summary Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KpiCard(
                    label = "BULLISH",
                    value = "$bullishCount",
                    color = PulseTheme.colors.bull,
                    icon = Icons.Rounded.TrendingUp,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "BEARISH",
                    value = "$bearishCount",
                    color = PulseTheme.colors.bear,
                    icon = Icons.Rounded.TrendingDown,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "AVG CONF",
                    value = "$avgConfidence%",
                    color = PulseTheme.colors.accent,
                    icon = Icons.Rounded.Bolt,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Timeframe Selector Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Timeframe.entries.forEach { tf ->
                    val selected = state.selectedTimeframe == tf
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTimeframe(tf) },
                        label = {
                            Text(
                                text = tf.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PulseTheme.colors.accentContainer,
                            selectedLabelColor = PulseTheme.colors.accent,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = PulseTheme.colors.border,
                            selectedBorderColor = PulseTheme.colors.accent
                        ),
                        modifier = Modifier.testTag("tf_chip_${tf.code}")
                    )
                }
            }
        }

        // Market & Direction Filter Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.FilterList,
                    contentDescription = null,
                    tint = PulseTheme.colors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
                MarketFilter.entries.forEach { filter ->
                    val selected = state.marketFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMarketFilter(filter) },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier.testTag("market_filter_${filter.name.lowercase()}")
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                DirectionFilter.entries.forEach { dir ->
                    if (dir != DirectionFilter.ALL) {
                        val selected = state.directionFilter == dir
                        val activeColor = if (dir == DirectionFilter.BUY) PulseTheme.colors.bull else PulseTheme.colors.bear
                        val activeBg = if (dir == DirectionFilter.BUY) PulseTheme.colors.bullContainer else PulseTheme.colors.bearContainer
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectDirectionFilter(if (selected) DirectionFilter.ALL else dir)
                            },
                            label = { Text(dir.label, style = MaterialTheme.typography.labelLarge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = activeBg,
                                selectedLabelColor = activeColor
                            ),
                            modifier = Modifier.testTag("dir_filter_${dir.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Error Banner (honest live feed failure notice)
        item {
            AnimatedVisibility(visible = state.marketError != null && state.signals.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.CloudOff,
                    title = "Live Market Feed Unavailable",
                    subtitle = state.marketError ?: "Could not connect to live market APIs.",
                    actionLabel = "Retry Live Scan",
                    onAction = onRefresh
                )
            }
        }

        // Loading Skeleton state
        if (state.isRefreshing && state.signals.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = PulseTheme.colors.accent)
                    Text(
                        text = "Scanning live Binance & Forex feeds...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Signal Cards
        items(filteredSignals, key = { it.pair.symbol }) { signal ->
            SignalCard(
                signal = signal,
                onClick = { onOpenChart(signal.pair.symbol) },
                onBookmark = { onBookmarkSignal(signal) }
            )
        }

        if (!state.isRefreshing && state.signals.isNotEmpty() && filteredSignals.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.FilterList,
                    title = "No matching setups right now",
                    subtitle = "Try clearing the market or directional filter to view all live analyzed pairs.",
                    actionLabel = "Show All Signals",
                    onAction = {
                        onSelectMarketFilter(MarketFilter.ALL)
                        onSelectDirectionFilter(DirectionFilter.ALL)
                    }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, PulseTheme.colors.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = PulseTheme.colors.textMuted
                )
            }
            Text(
                text = value,
                style = MonoStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}

@Composable
private fun SignalCard(
    signal: LiveMarketSignal,
    onClick: () -> Unit,
    onBookmark: () -> Unit,
) {
    val d = signal.pair.decimals
    val changeColor = if (signal.change24hPercent >= 0) PulseTheme.colors.bull else PulseTheme.colors.bear
    val accentBorder = when {
        signal.direction.isBullish -> PulseTheme.colors.bull.copy(alpha = 0.28f)
        signal.direction.isBearish -> PulseTheme.colors.bear.copy(alpha = 0.28f)
        else -> PulseTheme.colors.border
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accentBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("signal_card_${signal.pair.symbol}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Pair info + sparkline + live price
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = signal.pair.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        MarketTypeChip(signal.pair.marketType)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SignalDirectionBadge(signal.direction)
                        Text(
                            text = "${signal.timeframe.label} • ${signal.dataSource}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseTheme.colors.textMuted
                        )
                    }
                }

                SparklineChart(
                    prices = signal.candles.takeLast(28).map { it.close },
                    isBullish = signal.change24hPercent >= 0,
                    modifier = Modifier
                        .width(64.dp)
                        .height(34.dp)
                )

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = TechnicalAnalyzer.formatPrice(signal.currentPrice, d),
                        style = MonoStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = TechnicalAnalyzer.formatPercent(signal.change24hPercent),
                        style = MonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = changeColor
                    )
                }
            }

            // Entry / SL / TP1 / TP2 Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PriceLevelCell(
                    label = "ENTRY",
                    value = TechnicalAnalyzer.formatPrice(signal.entryPrice, d),
                    accentColor = PulseTheme.colors.accent,
                    modifier = Modifier.weight(1f)
                )
                PriceLevelCell(
                    label = "STOP LOSS",
                    value = TechnicalAnalyzer.formatPrice(signal.stopLoss, d),
                    accentColor = PulseTheme.colors.bear,
                    modifier = Modifier.weight(1f)
                )
                PriceLevelCell(
                    label = "TP 1",
                    value = TechnicalAnalyzer.formatPrice(signal.takeProfit1, d),
                    accentColor = PulseTheme.colors.bull,
                    modifier = Modifier.weight(1f)
                )
                PriceLevelCell(
                    label = "R:R",
                    value = "1:${String.format(Locale.US, "%.1f", signal.riskReward)}",
                    accentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.78f)
                )
            }

            // Summary text
            Text(
                text = signal.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )

            // Confidence Meter + Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ConfidenceMeter(
                    confidence = signal.confidence,
                    direction = signal.direction,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "RSI ${String.format(Locale.US, "%.0f", signal.indicators.latestRsi)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PulseTheme.colors.textMuted
                )
                IconButton(
                    onClick = onBookmark,
                    modifier = Modifier.testTag("bookmark_signal_${signal.pair.symbol}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkBorder,
                        contentDescription = "Save signal to journal",
                        tint = PulseTheme.colors.accent
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open full chart analysis",
                    tint = PulseTheme.colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
