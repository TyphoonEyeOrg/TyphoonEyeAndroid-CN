package seamain.org.typhooneyecn.live

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import seamain.org.typhooneyecn.MainActivity
import seamain.org.typhooneyecn.R
import seamain.org.typhooneyecn.data.preferences.UserPreferencesRepository
import seamain.org.typhooneyecn.domain.model.AlertSeverity
import seamain.org.typhooneyecn.domain.model.AlertSource
import seamain.org.typhooneyecn.domain.model.EmergencyAlert
import kotlin.math.absoluteValue

/**
 * 台风预警通知（官方预警信号 / 强度提醒）。每条预警只提醒一次，之后静默更新。
 * Kept at DEFAULT importance and never CATEGORY_ALARM so it cannot swallow the live notification.
 */
class TyphoonAlertNotifier(
    context: Context,
    private val preferences: UserPreferencesRepository
) {
    private val appContext = context.applicationContext

    init {
        ensureChannel()
    }

    suspend fun publish(alerts: List<EmergencyAlert>, enabled: Boolean) {
        if (!enabled) {
            cancelAllTracked()
            return
        }
        if (!canPostNotifications()) return

        val active = alerts.filter { !it.isCancel }
        val notified = preferences.getNotifiedAlertIds().toMutableSet()

        alerts.filter { it.isCancel }.forEach { alert ->
            cancel(alert.id)
            notified.remove(alert.id)
        }

        active.forEach { alert ->
            val seen = alert.id in notified
            post(alert, quiet = seen)
            notified += alert.id
        }
        if (active.size > 1) postSummary(active.size)

        // Drop intensity reminders that no longer apply.
        val activeIds = active.map { it.id }.toSet()
        notified.filter { it.startsWith("intensity-") && it !in activeIds }.forEach { id ->
            cancel(id)
            notified.remove(id)
        }
        preferences.setNotifiedAlertIds(notified)
    }

    /** Demo mode: always alert once, ignoring de-duplication. */
    fun publishDemo(alerts: List<EmergencyAlert>) {
        if (!canPostNotifications()) return
        alerts.forEach { post(it, quiet = false) }
        if (alerts.size > 1) postSummary(alerts.size)
    }

    fun canPostNotifications(): Boolean {
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    suspend fun cancelAllTracked() {
        preferences.getNotifiedAlertIds().forEach(::cancel)
        NotificationManagerCompat.from(appContext).cancel(SUMMARY_ID)
        preferences.setNotifiedAlertIds(emptySet())
    }

    private fun post(alert: EmergencyAlert, quiet: Boolean) {
        val pending = PendingIntent.getActivity(
            appContext,
            notificationId(alert.id),
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_ALERTS, true)
                alert.relatedTyphoonId?.let { putExtra(TyphoonLiveNotifier.EXTRA_TYPHOON_ID, it) }
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val big = buildString {
            append(alert.body)
            if (alert.instruction.isNotBlank()) append("\n\n防御指南：").append(alert.instruction)
            if (alert.sender.isNotBlank()) append("\n\n发布单位：").append(alert.sender)
        }
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_typhoon)
            .setContentTitle(alert.title)
            .setContentText(alert.body.take(200))
            .setStyle(NotificationCompat.BigTextStyle().bigText(big).setSummaryText(signalLabel(alert)))
            .setPriority(
                if (alert.severity.rank >= AlertSeverity.Severe.rank) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pending)
            .setColor(signalColor(alert))
            .setShowWhen(true)
            .setGroup(GROUP_ALERTS)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        if (quiet) builder.setSilent(true)
        try {
            NotificationManagerCompat.from(appContext).notify(notificationId(alert.id), builder.build())
        } catch (e: SecurityException) {
            Log.e(TAG, "notify alert blocked", e)
        }
    }

    private fun postSummary(count: Int) {
        val summary = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_typhoon)
            .setContentTitle(appContext.getString(R.string.alert_channel_name))
            .setContentText("当前共有 $count 条台风预警")
            .setGroup(GROUP_ALERTS)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .build()
        try {
            NotificationManagerCompat.from(appContext).notify(SUMMARY_ID, summary)
        } catch (e: SecurityException) {
            Log.e(TAG, "notify summary blocked", e)
        }
    }

    private fun cancel(id: String) {
        NotificationManagerCompat.from(appContext).cancel(notificationId(id))
    }

    private fun ensureChannel() {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                appContext.getString(R.string.alert_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = appContext.getString(R.string.alert_channel_desc)
                enableVibration(true)
                enableLights(true)
                lightColor = Color.RED
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
    }

    private fun signalLabel(alert: EmergencyAlert): String {
        if (alert.source == AlertSource.Intensity) return "强度提醒（非官方）"
        val color = when (alert.colorCode.lowercase()) {
            "red" -> "红色"
            "orange" -> "橙色"
            "yellow" -> "黄色"
            "blue" -> "蓝色"
            else -> return alert.severity.label
        }
        return "${alert.eventName.ifBlank { "台风" }}${color}预警"
    }

    private fun signalColor(alert: EmergencyAlert): Int = when (alert.colorCode.lowercase()) {
        "red" -> Color.parseColor("#E5322D")
        "orange" -> Color.parseColor("#FF8A00")
        "yellow" -> Color.parseColor("#F2B705")
        "blue" -> Color.parseColor("#2F7BFF")
        else -> Color.parseColor("#2F7BFF")
    }

    private fun notificationId(alertId: String): Int = BASE_ID + (alertId.hashCode().absoluteValue % 50_000)

    companion object {
        private const val TAG = "TyphoonAlertNotifier"
        const val CHANNEL_ID = "typhoon_alerts"
        const val GROUP_ALERTS = "typhoon_alerts_group"
        const val EXTRA_OPEN_ALERTS = "extra_open_alerts"
        private const val BASE_ID = 2000
        private const val SUMMARY_ID = 1999
    }
}
