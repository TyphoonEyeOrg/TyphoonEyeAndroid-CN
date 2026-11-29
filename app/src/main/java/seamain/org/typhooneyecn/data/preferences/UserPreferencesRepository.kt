package seamain.org.typhooneyecn.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import seamain.org.typhooneyecn.domain.model.UserLocation

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class ThemeMode(val label: String) {
    System("跟随系统"),
    Light("浅色"),
    Dark("深色");

    companion object {
        fun fromStorage(value: String?): ThemeMode = entries.find { it.name == value } ?: System
    }
}

data class UserSettings(
    /** Accepted privacy policy version; 0 = never accepted. */
    val privacyConsentVersion: Int = 0,
    val themeMode: ThemeMode = ThemeMode.System,
    /**
     * Notifications and location default to off: the user turns them on from the app
     * (Home card or Settings), and only then is the system permission requested.
     */
    val liveActivityEnabled: Boolean = false,
    val emergencyAlertsEnabled: Boolean = false,
    val locationAlertsEnabled: Boolean = false,
    /** The user closed the「开启台风提醒」card on Home. */
    val notificationCardDismissed: Boolean = false,
    /** Last successful fix used by the background worker when a fresh one is unavailable. */
    val cachedUserLocation: UserLocation? = null,
    /** When the user last refused a system permission prompt (epoch ms, 0 = never). */
    val locationDeniedAtMs: Long = 0L,
    val notificationDeniedAtMs: Long = 0L
)

class UserPreferencesRepository(private val context: Context) {

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            privacyConsentVersion = prefs[Keys.PRIVACY_CONSENT_VERSION] ?: 0,
            themeMode = ThemeMode.fromStorage(prefs[Keys.THEME_MODE]),
            liveActivityEnabled = prefs[Keys.LIVE_ACTIVITY] ?: false,
            emergencyAlertsEnabled = prefs[Keys.EMERGENCY_ALERTS] ?: false,
            locationAlertsEnabled = prefs[Keys.LOCATION_ALERTS] ?: false,
            notificationCardDismissed = prefs[Keys.NOTIFICATION_CARD_DISMISSED] ?: false,
            cachedUserLocation = prefs.toCachedLocation(),
            locationDeniedAtMs = prefs[Keys.LOCATION_DENIED_AT] ?: 0L,
            notificationDeniedAtMs = prefs[Keys.NOTIFICATION_DENIED_AT] ?: 0L
        )
    }

    suspend fun current(): UserSettings = settings.first()

    suspend fun acceptPrivacy(version: Int) {
        context.dataStore.edit { it[Keys.PRIVACY_CONSENT_VERSION] = version }
    }

    /** Withdraw consent: forget everything stored about the user, keep nothing but defaults. */
    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLiveActivityEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIVE_ACTIVITY] = enabled }
    }

    suspend fun setEmergencyAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.EMERGENCY_ALERTS] = enabled }
    }

    suspend fun setLocationAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOCATION_ALERTS] = enabled
            if (!enabled) {
                // Turning the feature off also drops the stored position.
                prefs.remove(Keys.CACHED_LAT)
                prefs.remove(Keys.CACHED_LNG)
                prefs.remove(Keys.CACHED_LOC_AT)
                prefs.remove(Keys.CACHED_LOC_LABEL)
            }
        }
    }

    suspend fun setNotificationCardDismissed(dismissed: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATION_CARD_DISMISSED] = dismissed }
    }

    suspend fun markLocationDenied(nowMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[Keys.LOCATION_DENIED_AT] = nowMs }
    }

    suspend fun markNotificationDenied(nowMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[Keys.NOTIFICATION_DENIED_AT] = nowMs }
    }

    suspend fun cacheUserLocation(location: UserLocation) {
        if (!location.isValid) return
        context.dataStore.edit { prefs ->
            prefs[Keys.CACHED_LAT] = location.latitude
            prefs[Keys.CACHED_LNG] = location.longitude
            prefs[Keys.CACHED_LOC_AT] = location.updatedAtEpochMs
            // Drop a place name cached by older versions that called Geocoder.
            prefs.remove(Keys.CACHED_LOC_LABEL)
        }
    }

    suspend fun getNotifiedAlertIds(): Set<String> =
        context.dataStore.data.map { it[Keys.NOTIFIED_ALERTS] ?: emptySet() }.first()

    suspend fun setNotifiedAlertIds(ids: Set<String>) {
        context.dataStore.edit { it[Keys.NOTIFIED_ALERTS] = ids }
    }

    private fun Preferences.toCachedLocation(): UserLocation? {
        val lat = this[Keys.CACHED_LAT] ?: return null
        val lng = this[Keys.CACHED_LNG] ?: return null
        return UserLocation(
            latitude = lat,
            longitude = lng,
            updatedAtEpochMs = this[Keys.CACHED_LOC_AT] ?: 0L
        ).takeIf { it.isValid }
    }

    private object Keys {
        val PRIVACY_CONSENT_VERSION = intPreferencesKey("privacy_consent_version")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LIVE_ACTIVITY = booleanPreferencesKey("live_activity_enabled")
        val EMERGENCY_ALERTS = booleanPreferencesKey("emergency_alerts_enabled")
        val LOCATION_ALERTS = booleanPreferencesKey("location_alerts_enabled")
        val NOTIFICATION_CARD_DISMISSED = booleanPreferencesKey("notification_card_dismissed")
        val NOTIFIED_ALERTS = stringSetPreferencesKey("notified_alert_ids")
        val CACHED_LAT = doublePreferencesKey("cached_user_lat")
        val CACHED_LNG = doublePreferencesKey("cached_user_lng")
        val CACHED_LOC_AT = longPreferencesKey("cached_user_loc_at")
        /** Legacy Geocoder place name. Removed on the next location write; never read. */
        val CACHED_LOC_LABEL = stringPreferencesKey("cached_user_loc_label")
        val LOCATION_DENIED_AT = longPreferencesKey("location_denied_at")
        val NOTIFICATION_DENIED_AT = longPreferencesKey("notification_denied_at")
    }
}

/**
 * 工信部《关于进一步提升移动互联网应用服务能力的通知》：用户拒绝权限后，
 * 48 小时内不得再次弹出系统授权窗口。期间改为引导至系统设置。
 */
object PermissionCooldown {
    const val WINDOW_MS: Long = 48L * 60 * 60 * 1000

    fun inCooldown(deniedAtMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        deniedAtMs > 0L && nowMs - deniedAtMs in 0 until WINDOW_MS
}
