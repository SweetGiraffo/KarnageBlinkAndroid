package `in`.karnage.blink.hid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import `in`.karnage.blink.MainActivity
import `in`.karnage.blink.R

/**
 * Lightweight Foreground Service keeping the ongoing battery/mode status notification
 * alive and posting single-ID heads-up notifications on DPI changes (0xC2) and
 * connect/disconnect events even when the app is minimized or in a game.
 */
class T331NotificationService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Karnage Blink"
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: "Monitoring mouse..."
        val notification = buildStatusNotification(this, title, text)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(ID_STATUS, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(ID_STATUS, notification)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_STATUS = "karnage_status"
        const val CHANNEL_EVENTS = "karnage_dpi_events"
        const val ID_STATUS = 1001
        const val ID_DPI = 1002
        const val ID_CONN = 1003

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_TEXT = "extra_text"

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val statusCh = NotificationChannel(
                CHANNEL_STATUS,
                "Mouse Status",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing connection mode and battery percentage"
                setShowBadge(false)
            }
            val eventCh = NotificationChannel(
                CHANNEL_EVENTS,
                "DPI & Connection Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Heads-up alerts when DPI stage changes or mouse connects/disconnects"
                enableVibration(false)
                setSound(null, null)
                setShowBadge(false)
            }
            nm.createNotificationChannel(statusCh)
            nm.createNotificationChannel(eventCh)
        }

        private fun openAppPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildStatusNotification(context: Context, title: String, text: String): Notification {
            return NotificationCompat.Builder(context, CHANNEL_STATUS)
                .setSmallIcon(R.drawable.ic_stat_mouse)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setContentIntent(openAppPendingIntent(context))
                .build()
        }

        fun updateStatus(context: Context, modeLabel: String, batteryPercent: Int, isCharging: Boolean) {
            ensureChannels(context)
            val batPart = when {
                batteryPercent >= 0 && isCharging -> " • $batteryPercent% (Charging)"
                batteryPercent >= 0 -> " • $batteryPercent%"
                else -> ""
            }
            val intent = Intent(context, T331NotificationService::class.java).apply {
                putExtra(EXTRA_TITLE, "Karnage Blink")
                putExtra(EXTRA_TEXT, "$modeLabel$batPart")
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // Gracefully ignore background start restrictions
            }
        }

        fun postDpiNotification(context: Context, dpiValue: Int, stageNumber: Int, stageCount: Int, colorHex: Long) {
            ensureChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val n = NotificationCompat.Builder(context, CHANNEL_EVENTS)
                .setSmallIcon(R.drawable.ic_stat_mouse)
                .setContentTitle("$dpiValue DPI")
                .setContentText("Stage $stageNumber of $stageCount")
                .setColor(colorHex.toInt())
                .setTimeoutAfter(2200)
                .setAutoCancel(true)
                .setOnlyAlertOnce(false)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openAppPendingIntent(context))
                .build()
            nm.notify(ID_DPI, n)
        }

        fun postConnectionNotification(context: Context, connected: Boolean, modeLabel: String, batteryPercent: Int) {
            ensureChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val title = if (connected) "Mouse Connected" else "Mouse Disconnected"
            val text = if (connected) {
                if (batteryPercent >= 0) "$modeLabel • $batteryPercent%" else modeLabel
            } else {
                "Waiting for USB / 2.4GHz receiver..."
            }
            val n = NotificationCompat.Builder(context, CHANNEL_EVENTS)
                .setSmallIcon(R.drawable.ic_stat_mouse)
                .setContentTitle(title)
                .setContentText(text)
                .setColor(if (connected) 0xFF34C759.toInt() else 0xFFE5252A.toInt())
                .setTimeoutAfter(3000)
                .setAutoCancel(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openAppPendingIntent(context))
                .build()
            nm.notify(ID_CONN, n)
        }
    }
}
