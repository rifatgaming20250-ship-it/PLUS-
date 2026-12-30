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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.analysis.TechnicalAnalyzer
import com.example.data.model.MarketCatalog
import com.example.data.model.SavedSignal
import com.example.data.model.SignalDirection
import com.example.data.model.SignalStatus
import com.example.data.model.Timeframe
import com.example.data.model.UserPreferences
import com.example.ui.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SignalDirectionBadge
import com.example.ui.theme.MonoStyle
import com.example.ui.theme.PulseTheme
import com.google.firebase.auth.FirebaseUser

@Composable
fun AccountScreen(
    user: FirebaseUser?,
    preferences: UserPreferences,
    savedSignalsState: UiState<List<SavedSignal>>,
    onToggleDarkMode: (Boolean) -> Unit,
    onTogglePush: (Boolean) -> Unit,
    onChangeDefaultTimeframe: (Timeframe) -> Unit,
    onChangeMinConfidence: (Int) -> Unit,
    onChangeRefreshInterval: (Int) -> Unit,
    onSendTestAlert: () -> Unit,
    onUpdateSignalStatus: (String, SignalStatus) -> Unit,
    onDeleteSignal: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "TRADER PROFILE",
                    style = MaterialTheme.typography.labelMedium,
                    color = PulseTheme.colors.accent
                )
                Text(
                    text = "Account & Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Google Profile Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, PulseTheme.colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (user?.photoUrl != null) {
                        AsyncImage(
                            model = user.photoUrl,
                            contentDescription = "Google account photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(PulseTheme.colors.accentContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = null,
                                tint = PulseTheme.colors.accent
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user?.displayName ?: "Authenticated Trader",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = user?.email ?: "Secured via Google Sign-In",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }
        }

        // Terminal Preferences Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, PulseTheme.colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Terminal Preferences", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.DarkMode, contentDescription = null, tint = PulseTheme.colors.accent)
                            Column {
                                Text("Dark Mode", style = MaterialTheme.typography.titleSmall)
                                Text("Institutional obsidian trading theme", style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
                            }
                        }
                        Switch(
                            checked = preferences.darkMode,
                            onCheckedChange = onToggleDarkMode,
                            modifier = Modifier.testTag("dark_mode_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = PulseTheme.colors.bull)
                            Column {
                                Text("Live Push Alerts", style = MaterialTheme.typography.titleSmall)
                                Text("Notify on strong new signals", style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
                            }
                        }
                        Switch(
                            checked = preferences.pushNotificationsEnabled,
                            onCheckedChange = onTogglePush,
                            modifier = Modifier.testTag("push_alerts_switch")
                        )
                    }

                    OutlinedButton(
                        onClick = onSendTestAlert,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_notification_button")
                    ) {
                        Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send Test Signal Notification")
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Min Alert Confidence: ${preferences.minSignalConfidence}%",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Slider(
                            value = preferences.minSignalConfidence.toFloat(),
                            onValueChange = { onChangeMinConfidence(it.toInt()) },
                            valueRange = 50f..95f
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Default Timeframe", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Timeframe.entries.forEach { tf ->
                                FilterChip(
                                    selected = preferences.defaultTimeframe == tf.code,
                                    onClick = { onChangeDefaultTimeframe(tf) },
                                    label = { Text(tf.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Auto-Refresh Interval", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(15 to "15s", 30 to "30s", 60 to "60s", 0 to "Manual").forEach { (secs, label) ->
                                FilterChip(
                                    selected = preferences.autoRefreshSeconds.toInt() == secs,
                                    onClick = { onChangeRefreshInterval(secs) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Saved Signals Journal Section
        item {
            Text(
                text = "Saved Signals Journal",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        when (savedSignalsState) {
            is UiState.Loading -> item {
                Text("Loading saved signals...", style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
            }
            is UiState.Error -> item {
                EmptyStatePanel(
                    icon = Icons.Outlined.BookmarkBorder,
                    title = "Journal unavailable",
                    subtitle = savedSignalsState.message
                )
            }
            is UiState.Success -> {
                val list = savedSignalsState.data
                if (list.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.BookmarkBorder,
                            title = "No saved signals yet",
                            subtitle = "Bookmark setups from the Signals feed or Charts tab to track outcomes."
                        )
                    }
                } else {
                    items(list, key = { it.id }) { saved ->
                        SavedSignalCard(
                            saved = saved,
                            onUpdateStatus = { onUpdateSignalStatus(saved.id, it) },
                            onDelete = { onDeleteSignal(saved.id) }
                        )
                    }
                }
            }
        }

        // Risk Disclaimer
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = PulseTheme.colors.neutral,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.risk_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun SavedSignalCard(
    saved: SavedSignal,
    onUpdateStatus: (SignalStatus) -> Unit,
    onDelete: () -> Unit,
) {
    val pair = MarketCatalog.bySymbol(saved.symbol)
    val status = SignalStatus.fromString(saved.status)
    val isClosed = status == SignalStatus.CLOSED

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, PulseTheme.colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(saved.displayName, style = MaterialTheme.typography.titleMedium)
                    SignalDirectionBadge(SignalDirection.fromString(saved.direction))
                }
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = when (status) {
                        SignalStatus.HIT_TP -> PulseTheme.colors.bull
                        SignalStatus.HIT_SL -> PulseTheme.colors.bear
                        SignalStatus.ACTIVE -> PulseTheme.colors.accent
                        SignalStatus.CLOSED -> PulseTheme.colors.textMuted
                    }
                )
            }

            Text(
                text = "Entry ${TechnicalAnalyzer.formatPrice(saved.entryPrice, pair.decimals)}  •  " +
                    "SL ${TechnicalAnalyzer.formatPrice(saved.stopLoss, pair.decimals)}  •  " +
                    "TP ${TechnicalAnalyzer.formatPrice(saved.takeProfit1, pair.decimals)}  •  " +
                    "${saved.confidence}% conf",
                style = MonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isClosed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { onUpdateStatus(SignalStatus.HIT_TP) }) {
                            Text("TP Hit", color = PulseTheme.colors.bull)
                        }
                        TextButton(onClick = { onUpdateStatus(SignalStatus.HIT_SL) }) {
                            Text("SL Hit", color = PulseTheme.colors.bear)
                        }
                        TextButton(onClick = { onUpdateStatus(SignalStatus.CLOSED) }) {
                            Text("Close")
                        }
                    }
                } else {
                    Text("Finalized", style = MaterialTheme.typography.labelSmall, color = PulseTheme.colors.textMuted)
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete saved signal",
                        tint = PulseTheme.colors.bear,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
