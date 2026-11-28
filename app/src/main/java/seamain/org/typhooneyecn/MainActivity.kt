package seamain.org.typhooneyecn

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import seamain.org.typhooneyecn.live.AppWork
import seamain.org.typhooneyecn.live.TyphoonAlertNotifier
import seamain.org.typhooneyecn.live.TyphoonLiveNotifier
import seamain.org.typhooneyecn.ui.TyphoonApp
import seamain.org.typhooneyecn.ui.components.PrivacyConsentScreen
import seamain.org.typhooneyecn.ui.theme.LocalImmersiveSystemBars
import seamain.org.typhooneyecn.ui.theme.TyphoonEyeTheme
import seamain.org.typhooneyecn.ui.theme.resolveDark
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MainActivity : ComponentActivity() {

    /** Typhoon id from a notification tap. */
    private val pendingTyphoonId = MutableStateFlow<String?>(null)

    /** A warning notification was tapped: open the「预警」tab. */
    private val pendingOpenAlerts = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readIntent(intent)

        val container = (application as TyphoonEyeApp).container
        setContent {
            val settings by container.preferences.settings.collectAsState(initial = null)
            val scope = rememberCoroutineScope()
            val themeMode = settings?.themeMode ?: seamain.org.typhooneyecn.data.preferences.ThemeMode.System
            val dark = resolveDark(themeMode, isSystemInDarkTheme())

            // The weather home draws on a dark sky and asks for white status-bar icons.
            val immersiveBars = remember { mutableStateOf(false) }
            val lightIcons = dark || immersiveBars.value
            LaunchedEffect(lightIcons) {
                val style = if (lightIcons) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            CompositionLocalProvider(LocalImmersiveSystemBars provides immersiveBars) {
                TyphoonEyeTheme(themeMode = themeMode) {
                    val current = settings
                    when {
                        // DataStore not read yet: keep the window background (no flash of the consent dialog).
                        current == null -> Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface))

                        current.privacyConsentVersion < BuildConfig.PRIVACY_POLICY_VERSION -> PrivacyConsentScreen(
                            isUpdate = current.privacyConsentVersion > 0,
                            onAgree = {
                                scope.launch {
                                    // 先初始化，再写入同意版本。写入会切换到主界面，
                                    // 届时才可能调度后台任务。
                                    AppWork.get(this@MainActivity).onConsentGranted()
                                    container.preferences.acceptPrivacy(BuildConfig.PRIVACY_POLICY_VERSION)
                                }
                            },
                            onExit = { finishAndRemoveTask() }
                        )

                        else -> TyphoonApp(
                            pendingTyphoonId = pendingTyphoonId,
                            pendingOpenAlerts = pendingOpenAlerts,
                            onExitApp = { finishAndRemoveTask() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(TyphoonLiveNotifier.EXTRA_TYPHOON_ID)?.let { pendingTyphoonId.value = it }
        if (intent.getBooleanExtra(TyphoonAlertNotifier.EXTRA_OPEN_ALERTS, false)) {
            pendingOpenAlerts.value = true
            // Alerts open the warnings tab rather than the storm detail.
            pendingTyphoonId.value = null
        }
    }
}
