package seamain.org.typhooneyecn.live

import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager

/**
 * WorkManager 只在用户同意**当前版本**隐私政策之后才初始化。
 *
 * 清单里移除了 androidx.startup 的 [androidx.work.WorkManagerInitializer]，
 * 因此进程启动本身不会创建 WorkManager。未同意时 [schedule] 会失败，
 * 也不会调用 [WorkManager.getInstance]。
 *
 * 曾经同意过、但政策版本已过期时，只初始化一次用来取消旧的周期任务，
 * 仍然不允许排入新任务，直到用户再次同意。
 */
internal class ConsentWorkManager(
    private val scheduler: WorkScheduler
) {
    @Volatile
    private var schedulingAllowed = false

    fun onProcessStart(storedConsentVersion: Int, requiredVersion: Int) {
        if (storedConsentVersion <= 0 || requiredVersion <= 0) {
            schedulingAllowed = false
            return
        }
        if (storedConsentVersion < requiredVersion) {
            scheduler.initialize()
            scheduler.cancel()
            schedulingAllowed = false
            return
        }
        scheduler.initialize()
        schedulingAllowed = true
    }

    /** 用户在同意页点击「同意」之后调用。 */
    fun onConsentGranted() {
        scheduler.initialize()
        schedulingAllowed = true
    }

    /**
     * 撤回同意：停掉已调度的任务，并且在本进程内不再允许重新调度。
     * WorkManager 没有反初始化 API；下次冷启动若同意版本为 0，则不会再初始化。
     */
    fun onConsentWithdrawn() {
        schedulingAllowed = false
        cancelScheduledWork()
    }

    fun schedule() {
        check(schedulingAllowed && scheduler.isInitialized) {
            "WorkManager is not initialized because the user has not accepted the current privacy policy."
        }
        scheduler.enqueuePeriodic()
    }

    /** 关闭通知时取消周期任务，但不撤销「已同意」状态。 */
    fun cancelScheduledWork() {
        if (!scheduler.isInitialized) return
        scheduler.cancel()
    }
}

internal interface WorkScheduler {
    val isInitialized: Boolean
    fun initialize()
    fun enqueuePeriodic()
    fun cancel()
}

internal class AndroidWorkScheduler(context: Context) : WorkScheduler {
    private val appContext: Context = context.applicationContext ?: context

    override val isInitialized: Boolean
        get() = WorkManager.isInitialized()

    override fun initialize() {
        if (WorkManager.isInitialized()) return
        synchronized(this) {
            if (WorkManager.isInitialized()) return
            WorkManager.initialize(appContext, Configuration.Builder().build())
        }
    }

    override fun enqueuePeriodic() {
        TyphoonLiveUpdateWorker.enqueueNow(appContext)
    }

    override fun cancel() {
        TyphoonLiveUpdateWorker.cancelNow(appContext)
    }
}

internal object AppWork {
    @Volatile
    private var instance: ConsentWorkManager? = null

    fun get(context: Context): ConsentWorkManager {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            return ConsentWorkManager(AndroidWorkScheduler(context)).also { instance = it }
        }
    }
}
