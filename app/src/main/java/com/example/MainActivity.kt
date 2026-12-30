package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.firebase.TradingUserRepository
import com.example.data.model.TradingPair
import com.example.data.network.LiveMarketRepository
import com.example.notifications.SignalNotificationHelper
import com.example.ui.AppTab
import com.example.ui.TradingViewModel
import com.example.ui.UiState
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChartsScreen
import com.example.ui.screens.SignalsScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.PulseFXTheme
import com.example.ui.theme.PulseTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppContent()
        }
        lifecycleScope.launch(Dispatchers.IO) {
            SignalNotificationHelper.ensureChannel(applicationContext)
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        PulseFXTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )
        }
    } else {
        key(user.uid) {
            AuthenticatedTerminal(user = user)
        }
    }
}

@Composable
private fun AuthenticatedTerminal(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: TradingViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                TradingViewModel(
                    userRepository = TradingUserRepository(db),
                    marketRepository = LiveMarketRepository(),
                    currentUserId = user.uid,
                    appContext = app,
                )
            }
        }
    )

    val dashboard by viewModel.dashboardState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val savedSignalsState by viewModel.savedSignalsState.collectAsStateWithLifecycle()
    val alertRulesState by viewModel.alertRulesState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferencesState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var alertPreselectPair by remember { mutableStateOf<TradingPair?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.toastMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back press on secondary tabs returns to Signals home dashboard
    BackHandler(enabled = dashboard.activeTab != AppTab.SIGNALS) {
        viewModel.selectTab(AppTab.SIGNALS)
    }

    val inWatchlist = (watchlistState as? UiState.Success)?.data
        ?.any { it.symbol == dashboard.selectedPairSymbol } == true

    PulseFXTheme(darkTheme = preferences.darkMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = dashboard.activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = PulseTheme.colors.accent,
                                        selectedTextColor = PulseTheme.colors.accent,
                                        indicatorColor = PulseTheme.colors.accentContainer,
                                        unselectedIconColor = PulseTheme.colors.textMuted,
                                        unselectedTextColor = PulseTheme.colors.textMuted,
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = dashboard.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    when (dashboard.activeTab) {
                        AppTab.SIGNALS -> SignalsScreen(
                            state = dashboard,
                            autoRefreshSeconds = preferences.autoRefreshSeconds.toInt(),
                            onRefresh = { viewModel.refreshLiveMarkets(notifyChanges = true) },
                            onSelectTimeframe = viewModel::setTimeframe,
                            onSelectMarketFilter = viewModel::setMarketFilter,
                            onSelectDirectionFilter = viewModel::setDirectionFilter,
                            onOpenChart = viewModel::selectPairAndOpenChart,
                            onBookmarkSignal = viewModel::saveSignalToJournal,
                        )
                        AppTab.CHARTS -> ChartsScreen(
                            state = dashboard,
                            inWatchlist = inWatchlist,
                            onSelectPair = viewModel::selectPairForChart,
                            onSelectTimeframe = viewModel::setTimeframe,
                            onRefresh = { viewModel.refreshLiveMarkets(notifyChanges = false) },
                            onToggleEma = viewModel::toggleEmaOverlay,
                            onToggleBollinger = viewModel::toggleBollingerOverlay,
                            onToggleSignalLevels = viewModel::toggleSignalLevels,
                            onTogglePivots = viewModel::togglePivotLevels,
                            onToggleRsi = viewModel::toggleRsiPane,
                            onToggleMacd = viewModel::toggleMacdPane,
                            onToggleWatchlist = { viewModel.toggleWatchlistPair(it) },
                            onSaveSignal = viewModel::saveSignalToJournal,
                            onQuickAlert = { pair ->
                                alertPreselectPair = pair
                                viewModel.selectTab(AppTab.ALERTS)
                            }
                        )
                        AppTab.WATCHLIST -> WatchlistScreen(
                            watchlistState = watchlistState,
                            liveSignals = dashboard.signals,
                            onOpenChart = viewModel::selectPairAndOpenChart,
                            onTogglePair = { viewModel.toggleWatchlistPair(it) },
                            onUpdateNotes = viewModel::updateWatchlistNotes,
                        )
                        AppTab.ALERTS -> AlertsScreen(
                            alertRulesState = alertRulesState,
                            liveSignals = dashboard.signals,
                            preselectedPair = alertPreselectPair,
                            onClearPreselect = { alertPreselectPair = null },
                            onCreateAlert = viewModel::createAlertRule,
                            onToggleAlert = viewModel::toggleAlertRule,
                            onDeleteAlert = viewModel::deleteAlertRule,
                        )
                        AppTab.ACCOUNT -> AccountScreen(
                            user = user,
                            preferences = preferences,
                            savedSignalsState = savedSignalsState,
                            onToggleDarkMode = { viewModel.updatePreferences(darkMode = it) },
                            onTogglePush = { viewModel.updatePreferences(pushNotificationsEnabled = it) },
                            onChangeDefaultTimeframe = { tf ->
                                viewModel.updatePreferences(defaultTimeframe = tf)
                                viewModel.setTimeframe(tf)
                            },
                            onChangeMinConfidence = { viewModel.updatePreferences(minSignalConfidence = it) },
                            onChangeRefreshInterval = { viewModel.updatePreferences(autoRefreshSeconds = it) },
                            onSendTestAlert = viewModel::sendTestNotification,
                            onUpdateSignalStatus = viewModel::updateSavedSignalStatus,
                            onDeleteSignal = viewModel::deleteSavedSignal,
                            onSignOut = {
                                signOutUser(credentialManager, scope)
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean): ImageVector = when (tab) {
    AppTab.SIGNALS -> if (selected) Icons.Filled.Bolt else Icons.Outlined.Bolt
    AppTab.CHARTS -> if (selected) Icons.Filled.CandlestickChart else Icons.Outlined.CandlestickChart
    AppTab.WATCHLIST -> if (selected) Icons.Filled.Star else Icons.Outlined.StarBorder
    AppTab.ALERTS -> if (selected) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsActive
    AppTab.ACCOUNT -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
}
