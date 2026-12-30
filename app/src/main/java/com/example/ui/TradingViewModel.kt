package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.TradingUserRepository
import com.example.data.model.AlertCondition
import com.example.data.model.AlertRule
import com.example.data.model.LiveMarketSignal
import com.example.data.model.MarketCatalog
import com.example.data.model.MarketType
import com.example.data.model.SavedSignal
import com.example.data.model.SignalDirection
import com.example.data.model.SignalStatus
import com.example.data.model.Timeframe
import com.example.data.model.TradingPair
import com.example.data.model.UserPreferences
import com.example.data.model.WatchlistItem
import com.example.data.network.LiveMarketRepository
import com.example.notifications.SignalNotificationHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MarketFilter(val label: String) {
    ALL("All"),
    FOREX("Forex"),
    CRYPTO("Crypto"),
}

enum class DirectionFilter(val label: String) {
    ALL("All"),
    BUY("Bullish"),
    SELL("Bearish"),
}

enum class AppTab(val label: String) {
    SIGNALS("Signals"),
    CHARTS("Charts"),
    WATCHLIST("Watchlist"),
    ALERTS("Alerts"),
    ACCOUNT("Account"),
}

data class DashboardState(
    val activeTab: AppTab = AppTab.SIGNALS,
    val selectedTimeframe: Timeframe = Timeframe.H1,
    val selectedPairSymbol: String = "BTCUSDT",
    val marketFilter: MarketFilter = MarketFilter.ALL,
    val directionFilter: DirectionFilter = DirectionFilter.ALL,
    val isRefreshing: Boolean = false,
    val lastUpdatedMillis: Long? = null,
    val marketError: String? = null,
    val signals: List<LiveMarketSignal> = emptyList(),
    val selectedDetailSignal: LiveMarketSignal? = null,
    val showEmaOverlay: Boolean = true,
    val showBollingerOverlay: Boolean = true,
    val showSignalLevels: Boolean = true,
    val showPivotLevels: Boolean = false,
    val showRsiPane: Boolean = true,
    val showMacdPane: Boolean = true,
    val secondsToNextRefresh: Int = 30,
)

class TradingViewModel(
    private val userRepository: TradingUserRepository,
    private val marketRepository: LiveMarketRepository,
    private val currentUserId: String,
    private val appContext: Context,
) : ViewModel() {

    private val _dashboardState = MutableStateFlow(DashboardState())
    val dashboardState: StateFlow<DashboardState> = _dashboardState.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages = _toastMessages.asSharedFlow()

    // Track already-notified signal keys in session so we don't spam the user on refresh
    private val notifiedSignalKeys = mutableSetOf<String>()
    private var autoRefreshJob: Job? = null
    private var hasSeededWatchlist = false
    private var initialPrefApplied = false

    val watchlistState: StateFlow<UiState<List<WatchlistItem>>> =
        userRepository.observeWatchlist(currentUserId)
            .map<List<WatchlistItem>, UiState<List<WatchlistItem>>> { items ->
                if (items.isEmpty() && !hasSeededWatchlist) {
                    hasSeededWatchlist = true
                    viewModelScope.launch {
                        userRepository.seedDefaultWatchlistIfEmpty(currentUserId)
                    }
                }
                UiState.Success(items)
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                Log.w(TAG, "Watchlist stream error", fsErr ?: error)
                emit(UiState.Error((fsErr ?: error).message ?: "Unable to sync watchlist"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val savedSignalsState: StateFlow<UiState<List<SavedSignal>>> =
        userRepository.observeSavedSignals(currentUserId)
            .map<List<SavedSignal>, UiState<List<SavedSignal>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                Log.w(TAG, "Saved signals stream error", fsErr ?: error)
                emit(UiState.Error((fsErr ?: error).message ?: "Unable to sync saved signals"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val alertRulesState: StateFlow<UiState<List<AlertRule>>> =
        userRepository.observeAlertRules(currentUserId)
            .map<List<AlertRule>, UiState<List<AlertRule>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                Log.w(TAG, "Alert rules stream error", fsErr ?: error)
                emit(UiState.Error((fsErr ?: error).message ?: "Unable to sync alert rules"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val preferencesState: StateFlow<UserPreferences> =
        userRepository.observePreferences(currentUserId)
            .map { prefs ->
                val resolved = prefs ?: UserPreferences()
                if (!initialPrefApplied && prefs != null) {
                    initialPrefApplied = true
                    val prefTf = Timeframe.fromCode(prefs.defaultTimeframe)
                    _dashboardState.update {
                        it.copy(
                            selectedTimeframe = prefTf,
                            secondsToNextRefresh = prefs.autoRefreshSeconds.toInt()
                        )
                    }
                    restartAutoRefreshLoop(prefs.autoRefreshSeconds.toInt())
                }
                resolved
            }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                Log.w(TAG, "Preferences stream error", fsErr ?: error)
                emit(UserPreferences())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UserPreferences()
            )

    init {
        SignalNotificationHelper.ensureChannel(appContext)
        refreshLiveMarkets(notifyChanges = false)
        restartAutoRefreshLoop(30)
    }

    fun selectTab(tab: AppTab) {
        _dashboardState.update { it.copy(activeTab = tab) }
    }

    fun setMarketFilter(filter: MarketFilter) {
        _dashboardState.update { it.copy(marketFilter = filter) }
    }

    fun setDirectionFilter(filter: DirectionFilter) {
        _dashboardState.update { it.copy(directionFilter = filter) }
    }

    fun selectPairAndOpenChart(symbol: String) {
        val current = _dashboardState.value
        val existingSignal = current.signals.firstOrNull { it.pair.symbol == symbol }
        _dashboardState.update {
            it.copy(
                selectedPairSymbol = symbol,
                selectedDetailSignal = existingSignal,
                activeTab = AppTab.CHARTS
            )
        }
        if (existingSignal == null) {
            fetchSinglePair(symbol)
        }
    }

    fun selectPairForChart(symbol: String) {
        val existing = _dashboardState.value.signals.firstOrNull { it.pair.symbol == symbol }
        _dashboardState.update {
            it.copy(
                selectedPairSymbol = symbol,
                selectedDetailSignal = existing
            )
        }
        if (existing == null) {
            fetchSinglePair(symbol)
        }
    }

    fun setTimeframe(timeframe: Timeframe) {
        if (_dashboardState.value.selectedTimeframe == timeframe) return
        _dashboardState.update { it.copy(selectedTimeframe = timeframe) }
        refreshLiveMarkets(notifyChanges = false)
    }

    fun toggleEmaOverlay() = _dashboardState.update { it.copy(showEmaOverlay = !it.showEmaOverlay) }
    fun toggleBollingerOverlay() = _dashboardState.update { it.copy(showBollingerOverlay = !it.showBollingerOverlay) }
    fun toggleSignalLevels() = _dashboardState.update { it.copy(showSignalLevels = !it.showSignalLevels) }
    fun togglePivotLevels() = _dashboardState.update { it.copy(showPivotLevels = !it.showPivotLevels) }
    fun toggleRsiPane() = _dashboardState.update { it.copy(showRsiPane = !it.showRsiPane) }
    fun toggleMacdPane() = _dashboardState.update { it.copy(showMacdPane = !it.showMacdPane) }

    fun refreshLiveMarkets(notifyChanges: Boolean = true) {
        viewModelScope.launch {
            val tf = _dashboardState.value.selectedTimeframe
            _dashboardState.update { it.copy(isRefreshing = true, marketError = null) }
            try {
                val results = marketRepository.fetchAllSignals(tf)
                if (results.isEmpty()) {
                    _dashboardState.update {
                        it.copy(
                            isRefreshing = false,
                            marketError = "Live market feeds are unreachable right now. Check your internet connection and tap Refresh."
                        )
                    }
                    return@launch
                }

                // Sort strongest signals first
                val sorted = results.sortedWith(
                    compareByDescending<LiveMarketSignal> { it.confidence }
                        .thenBy { it.pair.symbol }
                )

                val selectedSym = _dashboardState.value.selectedPairSymbol
                val detail = sorted.firstOrNull { it.pair.symbol == selectedSym } ?: sorted.first()
                _dashboardState.update {
                    it.copy(
                        isRefreshing = false,
                        signals = sorted,
                        selectedPairSymbol = detail.pair.symbol,
                        selectedDetailSignal = detail,
                        lastUpdatedMillis = System.currentTimeMillis(),
                        marketError = null,
                        secondsToNextRefresh = preferencesState.value.autoRefreshSeconds.toInt(),
                    )
                }

                if (notifyChanges) {
                    evaluateSignalAndAlertNotifications(sorted)
                } else {
                    // Seed notified keys so initial load doesn't burst notifications
                    sorted.forEach {
                        notifiedSignalKeys.add("${it.pair.symbol}_${it.timeframe.code}_${it.direction.name}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Refresh failed", e)
                _dashboardState.update {
                    it.copy(
                        isRefreshing = false,
                        marketError = e.localizedMessage ?: "Failed to fetch live market data"
                    )
                }
            }
        }
    }

    private fun fetchSinglePair(symbol: String) {
        viewModelScope.launch {
            val pair = MarketCatalog.bySymbol(symbol)
            val tf = _dashboardState.value.selectedTimeframe
            _dashboardState.update { it.copy(isRefreshing = true) }
            runCatching { marketRepository.fetchSignalForPair(pair, tf) }
                .onSuccess { sig ->
                    _dashboardState.update { state ->
                        val updatedList = state.signals
                            .filterNot { it.pair.symbol == sig.pair.symbol } + sig
                        state.copy(
                            isRefreshing = false,
                            signals = updatedList,
                            selectedDetailSignal = sig,
                            lastUpdatedMillis = System.currentTimeMillis(),
                        )
                    }
                }
                .onFailure { e ->
                    _dashboardState.update {
                        it.copy(isRefreshing = false, marketError = e.localizedMessage)
                    }
                }
        }
    }

    private suspend fun evaluateSignalAndAlertNotifications(signals: List<LiveMarketSignal>) {
        val prefs = preferencesState.value
        if (!prefs.pushNotificationsEnabled) return

        // 1. Check new high-confidence signals
        val minConf = prefs.minSignalConfidence.toInt()
        for (sig in signals) {
            if (sig.direction != SignalDirection.NEUTRAL && sig.confidence >= minConf) {
                val key = "${sig.pair.symbol}_${sig.timeframe.code}_${sig.direction.name}"
                if (notifiedSignalKeys.add(key)) {
                    SignalNotificationHelper.postSignalNotification(appContext, sig)
                }
            }
        }

        // 2. Check active custom alert rules
        val activeRules = (alertRulesState.value as? UiState.Success)?.data.orEmpty()
        for (rule in activeRules) {
            if (!rule.enabled || rule.triggered) continue
            val sig = signals.firstOrNull { it.pair.symbol == rule.symbol } ?: continue
            val cond = AlertCondition.fromString(rule.condition)
            val hit = when (cond) {
                AlertCondition.PRICE_ABOVE -> rule.targetPrice > 0 && sig.currentPrice >= rule.targetPrice
                AlertCondition.PRICE_BELOW -> rule.targetPrice > 0 && sig.currentPrice <= rule.targetPrice
                AlertCondition.SIGNAL_BUY -> sig.direction.isBullish && sig.confidence >= rule.minConfidence
                AlertCondition.SIGNAL_SELL -> sig.direction.isBearish && sig.confidence >= rule.minConfidence
            }
            if (hit) {
                SignalNotificationHelper.postAlertRuleNotification(appContext, rule, sig.currentPrice, sig.pair.decimals)
                userRepository.updateAlertRule(currentUserId, rule.id, enabled = false, triggered = true)
            }
        }
    }

    private fun restartAutoRefreshLoop(intervalSeconds: Int) {
        autoRefreshJob?.cancel()
        if (intervalSeconds <= 0) return
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                var remaining = intervalSeconds
                while (remaining > 0 && isActive) {
                    _dashboardState.update { it.copy(secondsToNextRefresh = remaining) }
                    delay(1000L)
                    remaining--
                }
                if (isActive) {
                    refreshLiveMarkets(notifyChanges = true)
                }
            }
        }
    }

    // --- USER MUTATIONS (ALL RETURN Result<T> SAFELY) ---

    fun toggleWatchlistPair(pair: TradingPair, notes: String? = null) {
        viewModelScope.launch {
            val current = (watchlistState.value as? UiState.Success)?.data.orEmpty()
            val existing = current.firstOrNull { it.symbol == pair.symbol }
            val result = if (existing != null) {
                userRepository.removeFromWatchlist(currentUserId, pair.symbol)
            } else {
                userRepository.addToWatchlist(currentUserId, pair, notes)
            }
            result.onSuccess {
                _toastMessages.tryEmit(
                    if (existing != null) "Removed ${pair.displayName} from watchlist"
                    else "Added ${pair.displayName} to watchlist"
                )
            }.onFailure {
                _toastMessages.tryEmit("Failed to update watchlist: ${it.localizedMessage}")
            }
        }
    }

    fun updateWatchlistNotes(symbol: String, pinned: Boolean, notes: String?) {
        viewModelScope.launch {
            userRepository.updateWatchlistItem(currentUserId, symbol, pinned, notes)
                .onSuccess { _toastMessages.tryEmit("Watchlist note saved") }
                .onFailure { _toastMessages.tryEmit("Unable to save note") }
        }
    }

    fun saveSignalToJournal(signal: LiveMarketSignal) {
        viewModelScope.launch {
            userRepository.saveSignal(currentUserId, signal)
                .onSuccess {
                    _toastMessages.tryEmit("Saved ${signal.pair.displayName} ${signal.direction.displayLabel} signal")
                }
                .onFailure {
                    _toastMessages.tryEmit("Could not save signal: ${it.localizedMessage}")
                }
        }
    }

    fun updateSavedSignalStatus(signalId: String, status: SignalStatus) {
        viewModelScope.launch {
            userRepository.updateSignalStatus(currentUserId, signalId, status)
                .onSuccess { _toastMessages.tryEmit("Signal marked ${status.label}") }
                .onFailure { _toastMessages.tryEmit("Unable to update signal status") }
        }
    }

    fun deleteSavedSignal(signalId: String) {
        viewModelScope.launch {
            userRepository.deleteSavedSignal(currentUserId, signalId)
                .onSuccess { _toastMessages.tryEmit("Signal deleted from journal") }
                .onFailure { _toastMessages.tryEmit("Unable to delete signal") }
        }
    }

    fun createAlertRule(
        pair: TradingPair,
        condition: AlertCondition,
        targetPrice: Double,
        minConfidence: Int,
    ) {
        viewModelScope.launch {
            userRepository.createAlertRule(currentUserId, pair, condition, targetPrice, minConfidence)
                .onSuccess { _toastMessages.tryEmit("Alert created for ${pair.displayName}") }
                .onFailure { _toastMessages.tryEmit("Could not create alert: ${it.localizedMessage}") }
        }
    }

    fun toggleAlertRule(rule: AlertRule, enabled: Boolean) {
        viewModelScope.launch {
            userRepository.updateAlertRule(
                currentUserId,
                rule.id,
                enabled = enabled,
                triggered = if (enabled) false else rule.triggered
            ).onFailure {
                _toastMessages.tryEmit("Could not update alert")
            }
        }
    }

    fun deleteAlertRule(ruleId: String) {
        viewModelScope.launch {
            userRepository.deleteAlertRule(currentUserId, ruleId)
                .onSuccess { _toastMessages.tryEmit("Alert removed") }
                .onFailure { _toastMessages.tryEmit("Could not delete alert") }
        }
    }

    fun updatePreferences(
        darkMode: Boolean = preferencesState.value.darkMode,
        pushNotificationsEnabled: Boolean = preferencesState.value.pushNotificationsEnabled,
        defaultTimeframe: Timeframe = Timeframe.fromCode(preferencesState.value.defaultTimeframe),
        minSignalConfidence: Int = preferencesState.value.minSignalConfidence.toInt(),
        autoRefreshSeconds: Int = preferencesState.value.autoRefreshSeconds.toInt(),
    ) {
        viewModelScope.launch {
            val prevRefresh = preferencesState.value.autoRefreshSeconds.toInt()
            userRepository.savePreferences(
                userId = currentUserId,
                darkMode = darkMode,
                pushNotificationsEnabled = pushNotificationsEnabled,
                defaultTimeframe = defaultTimeframe,
                minSignalConfidence = minSignalConfidence,
                autoRefreshSeconds = autoRefreshSeconds,
            ).onSuccess {
                if (prevRefresh != autoRefreshSeconds) {
                    restartAutoRefreshLoop(autoRefreshSeconds)
                }
            }.onFailure {
                _toastMessages.tryEmit("Failed to sync preferences")
            }
        }
    }

    fun sendTestNotification() {
        SignalNotificationHelper.postTestNotification(appContext)
        _toastMessages.tryEmit("Test signal alert sent")
    }

    override fun onCleared() {
        super.onCleared()
        autoRefreshJob?.cancel()
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val TAG = "TradingViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
