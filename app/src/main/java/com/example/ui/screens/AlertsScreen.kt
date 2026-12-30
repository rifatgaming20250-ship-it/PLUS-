package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.analysis.TechnicalAnalyzer
import com.example.data.model.AlertCondition
import com.example.data.model.AlertRule
import com.example.data.model.LiveMarketSignal
import com.example.data.model.MarketCatalog
import com.example.data.model.MarketType
import com.example.data.model.TradingPair
import com.example.notifications.SignalNotificationHelper
import com.example.ui.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MarketTypeChip
import com.example.ui.theme.MonoStyle
import com.example.ui.theme.PulseTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(
    alertRulesState: UiState<List<AlertRule>>,
    liveSignals: List<LiveMarketSignal>,
    preselectedPair: TradingPair?,
    onClearPreselect: () -> Unit,
    onCreateAlert: (TradingPair, AlertCondition, Double, Int) -> Unit,
    onToggleAlert: (AlertRule, Boolean) -> Unit,
    onDeleteAlert: (String) -> Unit,
) {
    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(SignalNotificationHelper.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    var showCreateSheet by remember(preselectedPair) { mutableStateOf(preselectedPair != null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("create_alert_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Create alert rule")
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
                        text = "REAL-TIME TRIGGERS",
                        style = MaterialTheme.typography.labelMedium,
                        color = PulseTheme.colors.accent
                    )
                    Text(
                        text = "Signal Alerts",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Get instant push notifications when price targets or high-confidence setups fire.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PulseTheme.colors.textMuted
                    )
                }
            }

            if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PulseTheme.colors.neutralContainer,
                        border = BorderStroke(1.dp, PulseTheme.colors.neutral.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                                tint = PulseTheme.colors.neutral
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notifications disabled",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Allow notifications so live signal alerts reach your lock screen.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(onClick = {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }

            when (alertRulesState) {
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
                        icon = Icons.Outlined.NotificationsActive,
                        title = "Alerts unavailable",
                        subtitle = alertRulesState.message
                    )
                }
                is UiState.Success -> {
                    val rules = alertRulesState.data
                    if (rules.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.NotificationsActive,
                                title = "No active alert rules",
                                subtitle = "Create price level alerts or signal alerts for Forex and Crypto pairs.",
                                actionLabel = "New Alert Rule",
                                onAction = { showCreateSheet = true }
                            )
                        }
                    } else {
                        items(rules, key = { it.id }) { rule ->
                            AlertRuleCard(
                                rule = rule,
                                livePrice = liveSignals.firstOrNull { it.pair.symbol == rule.symbol }?.currentPrice,
                                onToggle = { onToggleAlert(rule, it) },
                                onDelete = { onDeleteAlert(rule.id) }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showCreateSheet) {
        CreateAlertBottomSheet(
            initialPair = preselectedPair ?: MarketCatalog.ALL_PAIRS.first(),
            liveSignals = liveSignals,
            onDismiss = {
                showCreateSheet = false
                onClearPreselect()
            },
            onCreate = { pair, cond, price, conf ->
                onCreateAlert(pair, cond, price, conf)
                showCreateSheet = false
                onClearPreselect()
                if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        )
    }
}

@Composable
private fun AlertRuleCard(
    rule: AlertRule,
    livePrice: Double?,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val pair = MarketCatalog.bySymbol(rule.symbol)
    val cond = AlertCondition.fromString(rule.condition)
    val isPriceCond = cond == AlertCondition.PRICE_ABOVE || cond == AlertCondition.PRICE_BELOW

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (rule.triggered) PulseTheme.colors.bull.copy(alpha = 0.5f) else PulseTheme.colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alert_rule_${rule.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(rule.displayName, style = MaterialTheme.typography.titleMedium)
                    MarketTypeChip(MarketType.fromString(rule.marketType))
                    if (rule.triggered) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = PulseTheme.colors.bullContainer
                        ) {
                            Text(
                                text = "TRIGGERED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = PulseTheme.colors.bull,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (isPriceCond) {
                        "${cond.label} ${TechnicalAnalyzer.formatPrice(rule.targetPrice, pair.decimals)}"
                    } else {
                        "${cond.label} (≥ ${rule.minConfidence}% confidence)"
                    },
                    style = MonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                    color = PulseTheme.colors.accent
                )
                if (livePrice != null) {
                    Text(
                        text = "Live: ${TechnicalAnalyzer.formatPrice(livePrice, pair.decimals)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseTheme.colors.textMuted
                    )
                }
            }
            Switch(checked = rule.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete alert",
                    tint = PulseTheme.colors.bear,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateAlertBottomSheet(
    initialPair: TradingPair,
    liveSignals: List<LiveMarketSignal>,
    onDismiss: () -> Unit,
    onCreate: (TradingPair, AlertCondition, Double, Int) -> Unit,
) {
    var selectedPair by remember { mutableStateOf(initialPair) }
    var selectedCondition by remember { mutableStateOf(AlertCondition.PRICE_ABOVE) }
    val livePrice = liveSignals.firstOrNull { it.pair.symbol == selectedPair.symbol }?.currentPrice ?: 0.0
    var targetPriceText by remember(selectedPair) {
        mutableStateOf(
            if (livePrice > 0) TechnicalAnalyzer.formatPrice(livePrice * 1.005, selectedPair.decimals)
            else ""
        )
    }
    var minConf by remember { mutableFloatStateOf(75f) }
    val isPriceCond = selectedCondition == AlertCondition.PRICE_ABOVE || selectedCondition == AlertCondition.PRICE_BELOW

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Create Live Alert", style = MaterialTheme.typography.titleLarge)

            Text("Trading Pair", style = MaterialTheme.typography.labelMedium, color = PulseTheme.colors.textMuted)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MarketCatalog.ALL_PAIRS.forEach { pair ->
                    FilterChip(
                        selected = pair.symbol == selectedPair.symbol,
                        onClick = { selectedPair = pair },
                        label = { Text(pair.displayName, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Text("Condition", style = MaterialTheme.typography.labelMedium, color = PulseTheme.colors.textMuted)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AlertCondition.entries.forEach { cond ->
                    FilterChip(
                        selected = cond == selectedCondition,
                        onClick = { selectedCondition = cond },
                        label = { Text(cond.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            if (isPriceCond) {
                OutlinedTextField(
                    value = targetPriceText,
                    onValueChange = { targetPriceText = it },
                    label = { Text("Target Price (${selectedPair.quoteAsset})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Column {
                    Text(
                        text = "Minimum Signal Confidence: ${minConf.toInt()}%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = minConf,
                        onValueChange = { minConf = it },
                        valueRange = 50f..95f
                    )
                }
            }

            Button(
                onClick = {
                    val priceVal = if (isPriceCond) targetPriceText.toDoubleOrNull() ?: 0.0 else 0.0
                    onCreate(selectedPair, selectedCondition, priceVal, minConf.toInt())
                },
                enabled = !isPriceCond || (targetPriceText.toDoubleOrNull()?.let { it > 0.0 } == true),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_create_alert_button")
            ) {
                Text("Activate Alert Rule")
            }
        }
    }
}
