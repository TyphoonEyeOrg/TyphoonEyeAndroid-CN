package seamain.org.typhooneyecn.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import seamain.org.typhooneyecn.BuildConfig
import seamain.org.typhooneyecn.ui.components.AppIcon
import seamain.org.typhooneyecn.ui.components.FootNote
import seamain.org.typhooneyecn.ui.components.HyperCard
import seamain.org.typhooneyecn.ui.components.HyperPage
import seamain.org.typhooneyecn.ui.components.SectionTitle
import seamain.org.typhooneyecn.ui.util.AmapBasemap
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class OpenSourceLibrary(val name: String, val license: String, val url: String)

private val LIBRARIES = listOf(
    OpenSourceLibrary("Jetpack Compose / AndroidX", "Apache License 2.0", "https://developer.android.com/jetpack"),
    OpenSourceLibrary("miuix（HyperOS 风格组件库）", "Apache License 2.0", "https://github.com/compose-miuix-ui/miuix"),
    OpenSourceLibrary("MapLibre Native", "BSD 2-Clause", "https://github.com/maplibre/maplibre-native"),
    OpenSourceLibrary("Retrofit / OkHttp", "Apache License 2.0", "https://square.github.io/retrofit/"),
    OpenSourceLibrary("Kotlin / kotlinx.coroutines / kotlinx.serialization", "Apache License 2.0", "https://kotlinlang.org"),
    OpenSourceLibrary("EdDSA-Java", "CC0 1.0", "https://github.com/str4d/ed25519-java"),
    OpenSourceLibrary("TyphoonEye（原版台风眼）", "Apache License 2.0", "https://github.com/TyphoonEyeOrg/TyphoonEyeAndroid")
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    HyperPage(title = "关于台风眼", onBack = onBack) {
        item("logo") {
            Column(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AppIcon(size = 84)
                Spacer(Modifier.height(12.dp))
                Text("台风眼", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.height(2.dp))
                Text(
                    "版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
        item("info") {
            HyperCard {
                BasicComponent(title = "开发者", summary = BuildConfig.DEVELOPER_NAME)
                if (BuildConfig.CONTACT_EMAIL.isNotBlank()) {
                    SuperArrow(
                        title = "联系我们",
                        summary = BuildConfig.CONTACT_EMAIL,
                        onClick = { runCatching { uriHandler.openUri("mailto:${BuildConfig.CONTACT_EMAIL}") } }
                    )
                }
                BasicComponent(title = "数据来源", summary = "中央气象台；接口由聚合数据、和风天气提供")
                BasicComponent(title = "地图服务", summary = AmapBasemap.attribution)
            }
        }
        if (BuildConfig.ICP_FILING_NO.isNotBlank()) {
            item("icp") {
                HyperCard {
                    SuperArrow(
                        title = "APP 备案号",
                        summary = BuildConfig.ICP_FILING_NO,
                        onClick = { runCatching { uriHandler.openUri("https://beian.miit.gov.cn/") } }
                    )
                }
            }
        }
        item("oss-title") { SectionTitle("开源许可") }
        item("oss") {
            HyperCard {
                LIBRARIES.forEach { lib ->
                    SuperArrow(
                        title = lib.name,
                        summary = lib.license,
                        onClick = { runCatching { uriHandler.openUri(lib.url) } }
                    )
                }
            }
        }
        item("disclaimer") {
            HyperCard(insideMargin = PaddingValues(18.dp)) {
                Text("免责声明", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                Text(
                    "台风眼是基于开源项目 TyphoonEye 开发的第三方客户端，不是任何气象机构的官方产品。应用中的台风数据存在延迟与误差的可能，仅供参考。防灾避险请以中央气象台、当地气象台发布的预警信号和当地人民政府的指令为准。",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary
                )
            }
        }
        item("foot") {
            FootNote("本应用源代码基于 Apache License 2.0 开源。")
        }
    }
}
