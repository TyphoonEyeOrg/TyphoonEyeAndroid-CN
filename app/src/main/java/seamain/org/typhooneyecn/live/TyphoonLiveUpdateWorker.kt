package seamain.org.typhooneyecn.live

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import seamain.org.typhooneyecn.BuildConfig
import seamain.org.typhooneyecn.TyphoonEyeApp
import seamain.org.typhooneyecn.domain.model.RelayLimitedException
import seamain.org.typhooneyecn.ui.util.isActive
import java.util.concurrent.TimeUnit

/**
 * Hourly refresh of active typhoons, the live notification and warning notifications.
 * Does nothing unless the user has accepted the privacy policy and turned a notification on.
 */
class TyphoonLiveUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as TyphoonEyeApp).container
        return try {
            val settings = container.preferences.current()
            if (settings.privacyConsentVersion < BuildConfig.PRIVACY_POLICY_VERSION) {
                cancel(applicationContext)
                return Result.success()
            }
            if (!settings.liveActivityEnabled && !settings.emergencyAlertsEnabled) {
                container.liveNotifier.cancel()
                container.alertNotifier.publish(emptyList(), enabled = false)
                cancel(applicationContext)
                return Result.success()
            }

            val result = container.typhoonRepository.getActiveTyphoons()
            result.onSuccess { feed ->
                val active = feed.typhoons.filter { it.isActive }
                if (settings.emergencyAlertsEnabled) {
                    val userLocation = if (settings.locationAlertsEnabled) {
                        val fresh = container.locationProvider.getLocation(timeoutMs = 8_000L)
                        fresh?.also { container.preferences.cacheUserLocation(it) } ?: settings.cachedUserLocation
                    } else {
                        null
                    }
                    container.warningRepository.fetchTyphoonAlerts(active, userLocation)
                        .onSuccess { container.alertNotifier.publish(it, enabled = true) }
                        .onFailure { Log.w(TAG, "Alert refresh failed: ${it.message}") }
                } else {
                    container.alertNotifier.publish(emptyList(), enabled = false)
                }
                container.liveNotifier.update(active, settings.liveActivityEnabled)
            }.onFailure { Log.w(TAG, "Background refresh failed: ${it.message}") }

            val retryUntil = result.getOrNull()?.retryAfterUntilEpochMs
                ?: (result.exceptionOrNull() as? RelayLimitedException)?.retryAfterUntilEpochMs
            val remoteFailed = result.isFailure || result.getOrNull()?.staleMessage != null
            if (shouldHardRetryLiveUpdate(runAttemptCount, remoteFailed, retryUntil, System.currentTimeMillis())) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Worker error", e)
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "TyphoonLiveWorker"
        internal const val MAX_RETRIES = 3
        const val PERIOD_MINUTES = 60L
        const val BACKOFF_MINUTES = 15L
        const val UNIQUE_WORK = "typhoon_live_update"

        /**
         * Idempotent: KEEP leaves an existing schedule untouched.
         * Throws if the user has not accepted the current privacy policy — that path
         * must not call [WorkManager.getInstance].
         */
        fun schedule(context: Context) {
            AppWork.get(context).schedule()
        }

        /** Cancels the periodic refresh. No-op when WorkManager was never initialized. */
        fun cancel(context: Context) {
            AppWork.get(context).cancelScheduledWork()
        }

        internal fun enqueueNow(context: Context) {
            val request = PeriodicWorkRequestBuilder<TyphoonLiveUpdateWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_MINUTES, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(UNIQUE_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        internal fun cancelNow(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK)
        }
    }
}

/**
 * Do not let WorkManager retry while a relay `Retry-After` is still in the future;
 * the periodic schedule and pull-to-refresh both honour the same deadline.
 */
internal fun shouldHardRetryLiveUpdate(
    runAttemptCount: Int,
    remoteFailed: Boolean,
    retryAfterUntilMs: Long?,
    nowMs: Long,
    maxRetries: Int = TyphoonLiveUpdateWorker.MAX_RETRIES
): Boolean {
    if (retryAfterUntilMs != null && nowMs < retryAfterUntilMs) return false
    if (!remoteFailed) return false
    return runAttemptCount < maxRetries
}
