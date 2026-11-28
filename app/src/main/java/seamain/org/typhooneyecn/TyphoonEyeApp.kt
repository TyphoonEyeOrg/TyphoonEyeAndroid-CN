package seamain.org.typhooneyecn

import android.app.Application

/**
 * Application deliberately does no work in onCreate: no SDK initialisation, no network,
 * no scheduling. Everything starts from [MainActivity] after the user accepts the
 * privacy policy (工信部 App 个人信息保护要求：同意前不得收集个人信息、不得初始化相关 SDK).
 */
class TyphoonEyeApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
