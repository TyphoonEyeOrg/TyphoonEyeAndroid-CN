package seamain.org.typhooneyecn.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import seamain.org.typhooneyecn.BuildConfig
import seamain.org.typhooneyecn.data.preferences.ThemeMode
import seamain.org.typhooneyecn.data.preferences.UserSettings
import seamain.org.typhooneyecn.ui.DataMode
import seamain.org.typhooneyecn.ui.components.FootNote
import seamain.org.typhooneyecn.ui.components.HyperCard
import seamain.org.typhooneyecn.ui.components.HyperPage
import seamain.org.typhooneyecn.ui.components.SectionTitle
import seamain.org.typhooneyecn.ui.legal.LegalDocument
import seamain.org.typhooneyecn.ui.util.coordinateLabel
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.extra.SuperDialog
import top.yukonga.miuix.kmp.extra.SuperDropdown
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SettingsPage(
    settings: UserSettings,
    notificationsGranted: Boolean,
    locationGranted: Boolean,
    dataMode: DataMode,
    hasLiveDataSource: Boolean,
    hasOfficialWarnings: Boolean,
    onBack: () -> Unit,
    onLiveChange: (Boolean) -> Unit,
    onAlertsChange: (Boolean) -> Unit,
    onLocationChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBackgroundSettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onLoadDemo: () -> Unit,
    onSendDemoAlerts: () -> Unit,
    onBackToLive: () -> Unit,
    onOpenDocument: (LegalDocument) -> Unit,
    onWithdrawConsent: () -> Unit,
    onOpenAbout: () -> Unit,
    onCheckUpdate: () -> Unit
) {
    var showWithdraw by remember { mutableStateOf(false) }
    val notificationsOn = settings.liveActivityEnabled || settings.emergencyAlertsEnabled

    HyperPage(title = "设置", onBack = onBack) {
        item("notify-title") { SectionTitle("通知") }
        item("notify") {
            HyperCard {
                SuperSwitch(
                    title = "台风实时状态",
                    summary = "在通知栏常驻显示最强台风的强度、风力与位置，支持 HyperOS 状态栏实时通知",
                    checked = settings.liveActivityEnabled,
                    onCheckedChange = onLiveChange
                )
                SuperSwitch(
                    title = "台风预警通知",
                    summary = if (hasOfficialWarnings) {
                        "台风预警信号发布时提醒您，同一条预警只提醒一次"
                    } else {
                        "未配置官方预警数据源，仅推送强台风强度提醒"
                    },
                    checked = settings.emergencyAlertsEnabled,
                    onCheckedChange = onAlertsChange
                )
                if (notificationsOn && !notificationsGranted) {
                    SuperArrow(
                        title = "通知权限未开启",
                        titleColor = BasicComponentDefaults.titleColor(color = MiuixTheme.colorScheme.error),
                        summary = "系统已关闭本应用通知，点击前往开启",
                        onClick = onOpenNotificationSettings
                    )
                }
                SuperArrow(
                    title = "后台运行与省电策略",
                    summary = "如后台刷新不及时，请将省电策略设为「无限制」",
                    onClick = onOpenBackgroundSettings
                )
            }
        }

        item("location-title") { SectionTitle("位置") }
        item("location") {
            HyperCard {
                SuperSwitch(
                    title = "所在地预警",
                    summary = when {
                        settings.locationAlertsEnabled && !locationGranted -> "位置权限未授予，功能暂不可用"
                        settings.locationAlertsEnabled -> settings.cachedUserLocation
                            ?.let { "当前位置：${it.coordinateLabel()}" }
                            ?: "已开启，按您的位置查询预警并显示距离"
                        else -> "使用位置计算与台风的距离、查询所在地预警。默认关闭"
                    },
                    checked = settings.locationAlertsEnabled,
                    onCheckedChange = onLocationChange
                )
            }
        }

        item("display-title") { SectionTitle("显示") }
        item("display") {
            HyperCard {
                SuperDropdown(
                    title = "深色模式",
                    items = ThemeMode.entries.map { it.label },
                    selectedIndex = settings.themeMode.ordinal,
                    onSelectedIndexChange = { onThemeModeChange(ThemeMode.entries[it]) }
                )
            }
        }

        item("data-title") { SectionTitle("数据") }
        item("data") {
            HyperCard {
                BasicComponent(
                    title = "数据来源",
                    summary = listOfNotNull(
                        "聚合数据".takeIf { BuildConfig.JUHE_KEY.isNotBlank() },
                        "和风天气".takeIf { hasOfficialWarnings }
                    ).let { sources ->
                        if (!hasLiveDataSource || sources.isEmpty()) {
                            "当前构建未配置数据源密钥，可使用演示数据预览界面"
                        } else {
                            "中央气象台，经${sources.joinToString("、")}提供"
                        }
                    }
                )
                if (dataMode == DataMode.Demo) {
                    SuperArrow(title = "返回实时数据", summary = "当前正在显示演示数据", onClick = onBackToLive)
                } else {
                    SuperArrow(title = "加载演示数据", summary = "使用内置示例台风预览界面", onClick = onLoadDemo)
                }
                SuperArrow(title = "发送演示预警通知", summary = "预览预警通知样式，需已开启通知权限", onClick = onSendDemoAlerts)
            }
        }

        item("privacy-title") { SectionTitle("隐私") }
        item("privacy") {
            HyperCard {
                SuperArrow(title = "隐私政策", onClick = { onOpenDocument(LegalDocument.PrivacyPolicy) })
                SuperArrow(title = "用户协议", onClick = { onOpenDocument(LegalDocument.UserAgreement) })
                SuperArrow(title = "个人信息收集清单", onClick = { onOpenDocument(LegalDocument.CollectedInfo) })
                SuperArrow(title = "第三方信息共享清单", onClick = { onOpenDocument(LegalDocument.ThirdPartySharing) })
                SuperArrow(title = "系统权限管理", summary = "查看或修改位置、通知等权限", onClick = onOpenAppSettings)
                SuperArrow(
                    title = "撤回隐私政策同意",
                    titleColor = BasicComponentDefaults.titleColor(color = MiuixTheme.colorScheme.error),
                    summary = "停止后台任务、删除本地数据并退出应用",
                    onClick = { showWithdraw = true }
                )
            }
        }

        item("about-title") { SectionTitle("关于") }
        item("about") {
            HyperCard {
                SuperArrow(title = "关于台风眼", summary = "版本 ${BuildConfig.VERSION_NAME}", onClick = onOpenAbout)
                SuperArrow(title = "检查更新", summary = "前往应用商店查看新版本", onClick = onCheckUpdate)
            }
        }
        item("foot") {
            FootNote("台风眼为开源第三方客户端，并非气象部门官方产品。紧急情况下请以官方预警与当地政府指令为准。")
        }
    }

    SuperDialog(
        show = showWithdraw,
        title = "撤回隐私政策同意",
        summary = "撤回后，台风眼将停止后台刷新、撤下所有通知，删除本机缓存的台风数据、位置与设置，并退出应用。下次打开时需重新阅读并同意隐私政策。",
        onDismissRequest = { showWithdraw = false }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            TextButton(text = "取消", onClick = { showWithdraw = false }, modifier = Modifier.weight(1f))
            TextButton(
                text = "撤回并退出",
                onClick = {
                    showWithdraw = false
                    onWithdrawConsent()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.textButtonColors(
                    color = MiuixTheme.colorScheme.error,
                    textColor = MiuixTheme.colorScheme.onError
                )
            )
        }
    }
}
