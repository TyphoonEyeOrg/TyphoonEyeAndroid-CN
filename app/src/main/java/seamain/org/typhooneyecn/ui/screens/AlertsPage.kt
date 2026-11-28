package seamain.org.typhooneyecn.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import seamain.org.typhooneyecn.domain.model.AlertSeverity
import seamain.org.typhooneyecn.domain.model.AlertSource
import seamain.org.typhooneyecn.domain.model.EmergencyAlert
import seamain.org.typhooneyecn.ui.AlertsUiState
import seamain.org.typhooneyecn.ui.components.EmptyState
import seamain.org.typhooneyecn.ui.components.FootNote
import seamain.org.typhooneyecn.ui.components.HyperCard
import seamain.org.typhooneyecn.ui.components.HyperPage
import seamain.org.typhooneyecn.ui.components.SectionTitle
import seamain.org.typhooneyecn.ui.components.StatusTag
import seamain.org.typhooneyecn.ui.util.formatObservationTime
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 台风预警信号的四个等级。 */
enum class SignalColor(val code: String, val label: String, val color: Color) {
    Blue("blue", "蓝色", Color(0xFF1E6FFF)),
    Yellow("yellow", "黄色", Color(0xFFF2B705)),
    Orange("orange", "橙色", Color(0xFFFF7A00)),
    Red("red", "红色", Color(0xFFE5322D));

    companion object {
        fun of(alert: EmergencyAlert): SignalColor = entries.find { it.code == alert.colorCode.lowercase() }
            ?: when (alert.severity) {
                AlertSeverity.Extreme -> Red
                AlertSeverity.Severe -> Orange
                AlertSeverity.Moderate -> Yellow
                else -> Blue
            }
    }
}

/** 《气象灾害预警信号及防御指南》中台风预警信号的发布标准。 */
private val SIGNAL_CRITERIA = listOf(
    SignalColor.Blue to "24 小时内可能或者已经受热带气旋影响，沿海或者陆地平均风力达 6 级以上，或者阵风 8 级以上并可能持续。",
    SignalColor.Yellow to "24 小时内可能或者已经受热带气旋影响，沿海或者陆地平均风力达 8 级以上，或者阵风 10 级以上并可能持续。",
    SignalColor.Orange to "12 小时内可能或者已经受热带气旋影响，沿海或者陆地平均风力达 10 级以上，或者阵风 12 级以上并可能持续。",
    SignalColor.Red to "6 小时内可能或者已经受热带气旋影响，沿海或者陆地平均风力达 12 级以上，或者阵风达 14 级以上并可能持续。"
)

@Composable
fun AlertsPage(
    state: AlertsUiState,
    hasOfficialSource: Boolean,
    locationAlertsEnabled: Boolean,
    locationLabel: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEnableLocationAlerts: () -> Unit,
    onOpenTyphoon: (String) -> Unit
) {
    HyperPage(
        title = "预警",
        onBack = onBack,
        isRefreshing = state.loading && state.loadedOnce,
        onRefresh = onRefresh
    ) {
        item("scope") {
            HyperCard(modifier = Modifier.padding(top = 4.dp)) {
                SuperArrow(
                    title = if (locationAlertsEnabled) "所在地预警已开启" else "开启所在地预警",
                    summary = if (locationAlertsEnabled) {
                        "按您的位置查询官方台风预警" + (locationLabel?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: "")
                    } else {
                        "当前按东南沿海主要城市查询。开启后按您的位置查询，并显示与台风的距离"
                    },
                    onClick = if (locationAlertsEnabled) null else onEnableLocationAlerts,
                    enabled = true
                )
            }
        }
        if (!hasOfficialSource) {
            item("no-source") {
                HyperCard(insideMargin = PaddingValues(16.dp)) {
                    Text("未配置官方预警数据源", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "当前仅显示台风眼根据台风强度生成的提醒。配置和风天气密钥后可显示各级气象台发布的台风预警信号。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }

        val official = state.alerts.filter { it.source == AlertSource.Official && !it.isCancel }
        val reminders = state.alerts.filter { it.source == AlertSource.Intensity }

        if (state.loadedOnce && official.isEmpty() && reminders.isEmpty()) {
            item("empty") {
                EmptyState(
                    title = if (state.error != null) "预警获取失败" else "当前没有台风预警",
                    summary = state.error ?: "台风预警信号由中央气象台及各地气象台发布，生效期间会显示在这里。",
                    icon = MiuixIcons.Ok,
                    primaryAction = if (state.error != null) "重试" to onRefresh else null
                )
            }
        }
        if (official.isNotEmpty()) {
            item("official-title") { SectionTitle("官方预警信号") }
            items(official, key = { "o-${it.id}" }) { alert -> AlertCard(alert, onOpenTyphoon) }
        }
        if (reminders.isNotEmpty()) {
            item("reminder-title") { SectionTitle("强度提醒（非官方）") }
            items(reminders, key = { "r-${it.id}" }) { alert -> AlertCard(alert, onOpenTyphoon) }
        }

        item("criteria-title") { SectionTitle("台风预警信号说明") }
        item("criteria") {
            HyperCard(insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                SIGNAL_CRITERIA.forEach { (signal, text) ->
                    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
                        SignalBadge(signal, size = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("台风${signal.label}预警信号", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(2.dp))
                            Text(text, fontSize = 12.sp, lineHeight = 18.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                    }
                }
            }
        }
        item("foot") {
            FootNote("官方预警信息来源于中国气象局及各地气象台，经和风天气汇总。请以当地气象部门正式发布为准，并遵从当地政府防御指令。")
        }
    }
}

@Composable
private fun AlertCard(alert: EmergencyAlert, onOpenTyphoon: (String) -> Unit) {
    val signal = SignalColor.of(alert)
    var expanded by rememberSaveable(alert.id) { mutableStateOf(false) }
    HyperCard(
        insideMargin = PaddingValues(16.dp),
        onClick = { expanded = !expanded }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SignalBadge(signal, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(alert.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.height(2.dp))
                Text(
                    listOfNotNull(
                        alert.sender.ifBlank { null },
                        alert.issuedTime.ifBlank { null }?.let { "${formatObservationTime(it)} 发布" }
                    ).joinToString(" · "),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
        if (alert.source == AlertSource.Intensity) {
            Spacer(Modifier.height(8.dp))
            StatusTag("台风眼提醒 · 非官方预警", MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            alert.body,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = MiuixTheme.colorScheme.onSurfaceSecondary,
            maxLines = if (expanded) Int.MAX_VALUE else 4
        )
        AnimatedVisibility(visible = expanded) {
            Column {
                if (alert.instruction.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text("防御指南", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = signal.color)
                    Spacer(Modifier.height(4.dp))
                    Text(alert.instruction, fontSize = 13.sp, lineHeight = 20.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                }
                if (alert.expireTime.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("有效期至 ${formatObservationTime(alert.expireTime)}", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantActions)
                }
                alert.relatedTyphoonId?.let { id ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "查看相关台风路径 ›",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { onOpenTyphoon(id) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
        if (!expanded && (alert.instruction.isNotBlank() || alert.relatedTyphoonId != null)) {
            Spacer(Modifier.height(6.dp))
            Text("展开防御指南", fontSize = 12.sp, color = MiuixTheme.colorScheme.primary)
        }
    }
}

/** 预警信号方块：彩色圆角底 + 「台风」字样，接近官方信号图标的识别方式。 */
@Composable
fun SignalBadge(signal: SignalColor, size: Dp) {
    Box(
        Modifier
            .size(size)
            .background(signal.color, RoundedCornerShape(size * 0.24f)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("台风", fontSize = (size.value * 0.27f).sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(signal.label.take(1), fontSize = (size.value * 0.22f).sp, color = Color.White.copy(alpha = 0.9f))
        }
    }
}
