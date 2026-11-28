package seamain.org.typhooneyecn.live

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import seamain.org.typhooneyecn.MainActivity
import seamain.org.typhooneyecn.R
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.ui.util.currentIntensity
import seamain.org.typhooneyecn.ui.util.displayName
import seamain.org.typhooneyecn.ui.util.formatCoordinate
import seamain.org.typhooneyecn.ui.util.formatObservationTime
import seamain.org.typhooneyecn.ui.util.intensityColor
import seamain.org.typhooneyecn.ui.util.latestPoint
import seamain.org.typhooneyecn.ui.util.localizeDirection
import seamain.org.typhooneyecn.ui.util.windForceLabel

/**
 * 常驻「台风实时状态」通知。
 *
 * Android 16 起以 Live Update（promoted ongoing）形式请求提升，HyperOS 3 会将其显示在
 * 状态栏胶囊 / 锁屏；旧系统上则是一条普通的静默常驻通知。
 */
class TyphoonLiveNotifier(context: Context) {

    private val appContext = context.applicationContext

    init {
        ensureChannel()
    }

    fun update(activeTyphoons: List<Typhoon>, enabled: Boolean) {
        if (!enabled || activeTyphoons.isEmpty()) {
            cancel()
            return
        }
        if (!canPostNotifications()) {
            Log.w(TAG, "Cannot post: notifications disabled or permission missing")
            return
        }

        val primary = activeTyphoons.maxByOrNull { it.currentIntensity().rank } ?: return
        val level = primary.currentIntensity()
        val last = primary.latestPoint()
        val name = primary.displayName()

        val wind = last?.takeIf { it.speed > 0 }?.let { "${windForceLabel(it.speed)} · ${it.speed}米/秒" }
        val pressure = last?.takeIf { it.pressure > 0 }?.let { "${it.pressure}百帕" }
        val move = last?.let { p ->
            val dir = localizeDirection(p.moveDirection)
            val speed = p.moveSpeed.trim().takeIf { it.isNotBlank() && it != "0" }
            listOfNotNull(dir.takeIf { it.isNotBlank() }?.let { "向${it}" }, speed?.let { "${it}公里/时" })
                .joinToString(" ").ifBlank { null }
        }
        val position = when {
            primary.positionDesc.isNotBlank() -> primary.positionDesc
            last != null && (last.lat != 0.0 || last.lng != 0.0) -> formatCoordinate(last.lat, last.lng)
            else -> null
        }
        val observed = last?.time?.takeIf { it.isNotBlank() }?.let(::formatObservationTime)

        val title = "${level.label} · $name"
        val collapsed = listOfNotNull(wind, pressure, move).joinToString("  ").ifBlank { "持续关注中" }
        val expanded = buildString {
            wind?.let { appendLine("中心风力：$it") }
            pressure?.let { appendLine("中心气压：$it") }
            move?.let { appendLine("移动：$it") }
            position?.let { appendLine("位置：$it") }
            observed?.let { appendLine("观测：$it") }
            if (activeTyphoons.size > 1) append("另有 ${activeTyphoons.size - 1} 个活跃热带气旋")
        }.trimEnd()
        val chip = last?.takeIf { it.speed > 0 }?.let { windForceLabel(it.speed) } ?: level.label

        val contentIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_OPEN,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TYPHOON_ID, primary.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val progress = (level.rank.coerceIn(1, 6) * 100) / 6
        val style = NotificationCompat.ProgressStyle()
            .setProgress(progress)
            .setStyledByProgress(true)
            .setProgressTrackerIcon(IconCompat.createWithResource(appContext, R.drawable.ic_stat_typhoon))

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_typhoon)
            .setContentTitle(title)
            .setContentText(collapsed)
            .setSubText(if (activeTyphoons.size > 1) "${activeTyphoons.size} 个活跃台风" else "台风实时状态")
            .setStyle(if (Build.VERSION.SDK_INT >= 36) style else NotificationCompat.BigTextStyle().bigText(expanded))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .setColor(intensityColor(level).toArgb())
            .setShowWhen(true)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(chip)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.e(TAG, "notify() blocked", e)
        }
    }

    fun cancel() {
        NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
    }

    fun canPostNotifications(): Boolean {
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel() {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                appContext.getString(R.string.live_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = appContext.getString(R.string.live_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(false)
                setSound(null, null)
                setShowBadge(false)
            }
        )
    }

    companion object {
        private const val TAG = "TyphoonLiveNotifier"
        const val CHANNEL_ID = "typhoon_live"
        const val NOTIFICATION_ID = 1001
        const val EXTRA_TYPHOON_ID = "extra_typhoon_id"
        private const val REQUEST_OPEN = 2001
    }
}
