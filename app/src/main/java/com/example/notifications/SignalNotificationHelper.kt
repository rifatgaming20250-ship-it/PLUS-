package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.analysis.TechnicalAnalyzer
import com.example.data.model.AlertRule
import com.example.data.model.LiveMarketSignal

object SignalNotificationHelper {
    const val CHANNEL_ID = "pulsefx_live_signals"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                enableVibration(true)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postSignalNotification(context: Context, signal: LiveMarketSignal) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val d = signal.pair.decimals
        val title = "${signal.direction.displayLabel} • ${signal.pair.displayName} (${signal.timeframe.label})"
        val body = "Entry ${TechnicalAnalyzer.formatPrice(signal.entryPrice, d)}  |  " +
            "SL ${TechnicalAnalyzer.formatPrice(signal.stopLoss, d)}  |  " +
            "TP ${TechnicalAnalyzer.formatPrice(signal.takeProfit1, d)}  (${signal.confidence}% conf)"

        showNotification(context, signal.pair.symbol.hashCode(), title, body, signal.summary)
    }

    fun postAlertRuleNotification(context: Context, rule: AlertRule, livePrice: Double, decimals: Int) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val title = "Alert Triggered • ${rule.displayName}"
        val body = "${rule.condition.replace('_', ' ')} at ${TechnicalAnalyzer.formatPrice(livePrice, decimals)}"
        showNotification(context, rule.id.hashCode(), title, body, body)
    }

    fun postTestNotification(context: Context) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        showNotification(
            context,
            9001,
            "PulseFX Alerts Active",
            "Live Forex & Crypto signal notifications are enabled and ready.",
            "You'll receive instant high-confidence BUY/SELL setups and custom price triggers right here."
        )
    }

    private fun showNotification(
        context: Context,
        id: Int,
        title: String,
        contentText: String,
        bigText: String,
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$contentText\n$bigText"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
