package seamain.org.typhooneyecn

import android.app.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import seamain.org.typhooneyecn.live.AppWork

/**
 * 同意当前版本隐私政策之前：不联网、不申请权限、不初始化 WorkManager。
 * 冷启动（含系统为了执行已调度任务而拉起进程）时，只有本机已经同意当前版本，
 * 才在这里初始化 WorkManager。首次启动、尚未同意时不做这件事。
 */
class TyphoonEyeApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        val storedConsent = runBlocking(Dispatchers.IO) {
            container.preferences.current().privacyConsentVersion
        }
        AppWork.get(this).onProcessStart(storedConsent, BuildConfig.PRIVACY_POLICY_VERSION)
    }
}
