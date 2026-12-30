package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AlertCondition
import com.example.data.model.AlertRule
import com.example.data.model.LiveMarketSignal
import com.example.data.model.MarketCatalog
import com.example.data.model.SavedSignal
import com.example.data.model.SignalStatus
import com.example.data.model.Timeframe
import com.example.data.model.TradingPair
import com.example.data.model.UserPreferences
import com.example.data.model.WatchlistItem
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TradingUserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUid != null && uid != expectedUid) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user operation.")
        }
        return uid
    }

    // --- WATCHLIST ---

    fun observeWatchlist(userId: String): Flow<List<WatchlistItem>> = flow {
        val path = "users/$userId/watchlist"
        emitAll(
            db.collection("users").document(userId).collection("watchlist")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchlistItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<WatchlistItem> { it.pinned }.thenBy { it.symbol })
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addToWatchlist(
        userId: String,
        pair: TradingPair,
        notes: String? = null,
        pinned: Boolean = true,
    ): Result<Unit> {
        val path = "users/$userId/watchlist/${pair.symbol}"
        return try {
            requireUserId(userId)
            val cleanNotes = notes?.trim()?.take(240)?.takeIf { it.isNotEmpty() }
            val payload = linkedMapOf<String, Any?>(
                "symbol" to pair.symbol,
                "displayName" to pair.displayName,
                "marketType" to pair.marketType.name,
                "notes" to cleanNotes,
                "pinned" to pinned,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value!! }
            db.collection("users").document(userId)
                .collection("watchlist").document(pair.symbol)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWatchlistItem(
        userId: String,
        symbol: String,
        pinned: Boolean,
        notes: String?,
    ): Result<Unit> {
        val path = "users/$userId/watchlist/$symbol"
        return try {
            requireUserId(userId)
            val cleanNotes = notes?.trim()?.take(240).orEmpty()
            db.collection("users").document(userId)
                .collection("watchlist").document(symbol)
                .update(
                    mapOf(
                        "pinned" to pinned,
                        "notes" to cleanNotes,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFromWatchlist(userId: String, symbol: String): Result<Unit> {
        val path = "users/$userId/watchlist/$symbol"
        return try {
            requireUserId(userId)
            db.collection("users").document(userId)
                .collection("watchlist").document(symbol)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun seedDefaultWatchlistIfEmpty(userId: String): Result<Unit> {
        val path = "users/$userId/watchlist"
        return try {
            requireUserId(userId)
            val snap = db.collection("users").document(userId).collection("watchlist").limit(1).get().await()
            if (snap.isEmpty) {
                val batch = db.batch()
                MarketCatalog.DEFAULT_WATCHLIST_SYMBOLS.forEach { sym ->
                    val pair = MarketCatalog.bySymbol(sym)
                    val docRef = db.collection("users").document(userId).collection("watchlist").document(sym)
                    batch.set(
                        docRef,
                        mapOf(
                            "symbol" to pair.symbol,
                            "displayName" to pair.displayName,
                            "marketType" to pair.marketType.name,
                            "pinned" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- SAVED SIGNALS ---

    fun observeSavedSignals(userId: String): Flow<List<SavedSignal>> = flow {
        val path = "users/$userId/saved_signals"
        emitAll(
            db.collection("users").document(userId).collection("saved_signals")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedSignal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveSignal(userId: String, signal: LiveMarketSignal): Result<Unit> {
        val docRef = db.collection("users").document(userId).collection("saved_signals").document()
        return try {
            requireUserId(userId)
            val safeEntry = signal.entryPrice.coerceAtLeast(0.00001)
            val safeSl = signal.stopLoss.coerceAtLeast(0.00001)
            val safeTp1 = signal.takeProfit1.coerceAtLeast(0.00001)
            val safeTp2 = signal.takeProfit2.coerceAtLeast(0.00001)
            val payload = mapOf(
                "symbol" to signal.pair.symbol,
                "displayName" to signal.pair.displayName,
                "marketType" to signal.pair.marketType.name,
                "direction" to signal.direction.name,
                "timeframe" to signal.timeframe.code,
                "entryPrice" to safeEntry,
                "stopLoss" to safeSl,
                "takeProfit1" to safeTp1,
                "takeProfit2" to safeTp2,
                "confidence" to signal.confidence.coerceIn(0, 100),
                "riskReward" to signal.riskReward.coerceIn(0.0, 100.0),
                "status" to SignalStatus.ACTIVE.name,
                "summary" to signal.summary.take(400),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateSignalStatus(
        userId: String,
        signalId: String,
        newStatus: SignalStatus,
    ): Result<Unit> {
        val path = "users/$userId/saved_signals/$signalId"
        return try {
            requireUserId(userId)
            require(signalId.isNotBlank())
            db.collection("users").document(userId)
                .collection("saved_signals").document(signalId)
                .update(
                    mapOf(
                        "status" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedSignal(userId: String, signalId: String): Result<Unit> {
        val path = "users/$userId/saved_signals/$signalId"
        return try {
            requireUserId(userId)
            db.collection("users").document(userId)
                .collection("saved_signals").document(signalId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- ALERT RULES ---

    fun observeAlertRules(userId: String): Flow<List<AlertRule>> = flow {
        val path = "users/$userId/alert_rules"
        emitAll(
            db.collection("users").document(userId).collection("alert_rules")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AlertRule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createAlertRule(
        userId: String,
        pair: TradingPair,
        condition: AlertCondition,
        targetPrice: Double,
        minConfidence: Int,
    ): Result<Unit> {
        val docRef = db.collection("users").document(userId).collection("alert_rules").document()
        return try {
            requireUserId(userId)
            val payload = mapOf(
                "symbol" to pair.symbol,
                "displayName" to pair.displayName,
                "marketType" to pair.marketType.name,
                "condition" to condition.name,
                "targetPrice" to targetPrice.coerceAtLeast(0.0),
                "minConfidence" to minConfidence.coerceIn(0, 100),
                "enabled" to true,
                "triggered" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateAlertRule(
        userId: String,
        ruleId: String,
        enabled: Boolean,
        triggered: Boolean,
    ): Result<Unit> {
        val path = "users/$userId/alert_rules/$ruleId"
        return try {
            requireUserId(userId)
            db.collection("users").document(userId)
                .collection("alert_rules").document(ruleId)
                .update(
                    mapOf(
                        "enabled" to enabled,
                        "triggered" to triggered,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAlertRule(userId: String, ruleId: String): Result<Unit> {
        val path = "users/$userId/alert_rules/$ruleId"
        return try {
            requireUserId(userId)
            db.collection("users").document(userId)
                .collection("alert_rules").document(ruleId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- PREFERENCES ---

    fun observePreferences(userId: String): Flow<UserPreferences?> = flow {
        val path = "users/$userId/preferences/settings"
        emitAll(
            db.collection("users").document(userId)
                .collection("preferences").document("settings")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun savePreferences(
        userId: String,
        darkMode: Boolean,
        pushNotificationsEnabled: Boolean,
        defaultTimeframe: Timeframe,
        minSignalConfidence: Int,
        autoRefreshSeconds: Int,
    ): Result<Unit> {
        val docRef = db.collection("users").document(userId)
            .collection("preferences").document("settings")
        return try {
            requireUserId(userId)
            val existing = docRef.get().await()
            val clampedConf = minSignalConfidence.coerceIn(30, 95)
            val clampedRefresh = autoRefreshSeconds.coerceIn(0, 300)
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "darkMode" to darkMode,
                        "pushNotificationsEnabled" to pushNotificationsEnabled,
                        "defaultTimeframe" to defaultTimeframe.code,
                        "minSignalConfidence" to clampedConf,
                        "autoRefreshSeconds" to clampedRefresh,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "darkMode" to darkMode,
                        "pushNotificationsEnabled" to pushNotificationsEnabled,
                        "defaultTimeframe" to defaultTimeframe.code,
                        "minSignalConfidence" to clampedConf,
                        "autoRefreshSeconds" to clampedRefresh,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
