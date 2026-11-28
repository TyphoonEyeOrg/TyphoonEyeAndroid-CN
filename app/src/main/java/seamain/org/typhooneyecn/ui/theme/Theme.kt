package seamain.org.typhooneyecn.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import seamain.org.typhooneyecn.data.preferences.ThemeMode
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * HyperOS 视觉：基于 miuix 默认配色（HyperOS 蓝 #3482FF、浅灰页面底色、白色卡片），
 * 不使用 Material You 动态取色，保持与系统应用一致的观感。
 */
@Composable
fun TyphoonEyeTheme(
    themeMode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val controller = remember(themeMode, systemDark) {
        ThemeController(
            colorSchemeMode = when (themeMode) {
                ThemeMode.System -> ColorSchemeMode.System
                ThemeMode.Light -> ColorSchemeMode.Light
                ThemeMode.Dark -> ColorSchemeMode.Dark
            },
            isDark = systemDark
        )
    }
    MiuixTheme(controller = controller, content = content)
}

/** True when the current miuix scheme is dark (follows the in-app theme setting, not only the system). */
val isDarkTheme: Boolean
    @Composable @ReadOnlyComposable
    get() = MiuixTheme.colorScheme.surface.luminance() < 0.5f

fun resolveDark(themeMode: ThemeMode, systemDark: Boolean): Boolean = when (themeMode) {
    ThemeMode.System -> systemDark
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** HyperOS 页面转场常用的减速曲线。 */
val HyperEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/** History track line: solid grey (map layers cannot use translucent theme colours). */
val trackHistoryColor: Color
    @Composable @ReadOnlyComposable
    get() = if (isDarkTheme) Color(0xFFB4BAC4) else Color(0xFF5B6270)

/** 预报路径（中国）/ 我的位置 */
val TrackForecastColor = Color(0xFFE5322D)
val UserLocationColor = Color(0xFF00B578)

/** 七级 / 十级 / 十二级风圈 */
val Wind7Color = Color(0xFFF2B705)
val Wind10Color = Color(0xFFFF8A00)
val Wind12Color = Color(0xFFE5322D)

/**
 * Screens drawn over a dark sky set this to true to get white status-bar icons regardless of
 * the app theme; [seamain.org.typhooneyecn.MainActivity] applies it.
 */
val LocalImmersiveSystemBars = staticCompositionLocalOf<MutableState<Boolean>?> { null }
