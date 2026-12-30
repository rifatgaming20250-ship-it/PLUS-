package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.analysis.TechnicalAnalyzer
import com.example.data.model.LiveMarketSignal
import com.example.data.model.MarketCatalog
import com.example.data.model.MarketType
import com.example.data.model.TradingPair
import com.example.data.model.WatchlistItem
import com.example.ui.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MarketTypeChip
import com.example.ui.components.SignalDirectionBadge
import com.example.ui.components.SparklineChart
import com.example.ui.theme.MonoStyle
import com.example.ui.theme.PulseTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistScreen(
    watchlistState: UiState<List<WatchlistItem>>,
    liveSignals: List<LiveMarketSignal>,
    onOpenChart: (String) -> Unit,
    onTogglePair: (TradingPair) -> Unit,
    onUpdateNotes: (String, Boolean, String?) -> Unit,
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<WatchlistItem?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_watchlist_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add pair to watchlist")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "CLOUD SYNCED",
                        style = MaterialTheme.typography.labelMedium,
                        color = PulseTheme.colors.accent
                    )
                    Text(
                        text = "Watchlist",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Pinned Forex and Crypto pairs synced privately across your devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PulseTheme.colors.textMuted
                    )
                }
            }

            when (watchlistState) {
                is UiState.Loading -> item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = PulseTheme.colors.accent)
                    }
                }
                is UiState.Error -> item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.StarOutline,
                        title = "Watchlist unavailable",
                        subtitle = watchlistState.message
                    )
                }
                is UiState.Success -> {
                    val items = watchlistState.data
                    if (items.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.StarOutline,
                                title = "Your watchlist is empty",
                                subtitle = "Pin Forex majors and top Crypto pairs to track live signals and price moves.",
                                actionLabel = "Add Trading Pair",
                                onAction = { showAddSheet = true }
                            )
                        }
                    } else {
                        items(items, key = { it.symbol }) { item ->
                            val live = liveSignals.firstOrNull { it.pair.symbol == item.symbol }
                            val pair = MarketCatalog.bySymbol(item.symbol)
                            WatchlistCard(
                                item = item,
                                pair = pair,
                                live = live,
                                onClick = { onOpenChart(item.symbol) },
                                onEditNote = { editingItem = item },
                                onTogglePin = { onUpdateNotes(item.symbol, !item.pinned, item.notes) },
                                onRemove = { onTogglePair(pair) }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showAddSheet) {
        val currentSymbols = (watchlistState as? UiState.Success)?.data?.map { it.symbol }?.toSet().orEmpty()
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Manage Watchlist Pairs",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                MarketCatalog.ALL_PAIRS.forEach { pair ->
                    val added = currentSymbols.contains(pair.symbol)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (added) PulseTheme.colors.accentContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTogglePair(pair) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(pair.displayName, style = MaterialTheme.typography.titleMedium)
                                MarketTypeChip(pair.marketType)
                            }
                            Text(
                                text = if (added) "REMOVE" else "ADD",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (added) PulseTheme.colors.bear else PulseTheme.colors.bull
                            )
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { item ->
        var noteText by remember(item.symbol) { mutableStateOf(item.notes.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("Note for ${item.displayName}") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(240) },
                    label = { Text("Key levels or trade thesis") },
                    singleLine = false,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateNotes(item.symbol, item.pinned, noteText)
                    editingItem = null
                }) {
                    Text("Save Note")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun WatchlistCard(
    item: WatchlistItem,
    pair: TradingPair,
    live: LiveMarketSignal?,
    onClick: () -> Unit,
    onEditNote: () -> Unit,
    onTogglePin: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, PulseTheme.colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("watchlist_item_${item.symbol}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Text(item.displayName, style = MaterialTheme.typography.titleLarge)
                        MarketTypeChip(MarketType.fromString(item.marketType))
                    }
                    if (live != null) {
                        SignalDirectionBadge(live.direction)
                    } else {
                        Text("Loading live feed...", style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
                    }
                }

                if (live != null) {
                    SparklineChart(
                        prices = live.candles.takeLast(24).map { it.close },
                        isBullish = live.change24hPercent >= 0,
                        modifier = Modifier
                            .width(56.dp)
                            .height(30.dp)
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = TechnicalAnalyzer.formatPrice(live.currentPrice, pair.decimals),
                            style = MonoStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = TechnicalAnalyzer.formatPercent(live.change24hPercent),
                            style = MonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = if (live.change24hPercent >= 0) PulseTheme.colors.bull else PulseTheme.colors.bear
                        )
                    }
                }
            }

            if (!item.notes.isNullOrBlank()) {
                Text(
                    text = item.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = if (item.pinned) "Unpin pair" else "Pin pair",
                        tint = if (item.pinned) PulseTheme.colors.accent else PulseTheme.colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onEditNote) {
                    Icon(
                        imageVector = Icons.Outlined.EditNote,
                        contentDescription = "Edit watchlist note",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove from watchlist",
                        tint = PulseTheme.colors.bear,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
