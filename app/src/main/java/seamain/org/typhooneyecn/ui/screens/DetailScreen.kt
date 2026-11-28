package seamain.org.typhooneyecn.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.TyphoonPoint
import seamain.org.typhooneyecn.domain.model.UserLocation
import seamain.org.typhooneyecn.domain.util.distanceKmFrom
import seamain.org.typhooneyecn.domain.util.roundKm
import seamain.org.typhooneyecn.ui.components.FootNote
import seamain.org.typhooneyecn.ui.components.HyperCard
import seamain.org.typhooneyecn.ui.components.HyperPage
import seamain.org.typhooneyecn.ui.components.IntensityTag
import seamain.org.typhooneyecn.ui.components.LegendDot
import seamain.org.typhooneyecn.ui.components.MetricItem
import seamain.org.typhooneyecn.ui.components.PageHorizontalPadding
import seamain.org.typhooneyecn.ui.components.SectionTitle
import seamain.org.typhooneyecn.ui.components.TyphoonTrackMap
import seamain.org.typhooneyecn.ui.components.intensityTextColor
import seamain.org.typhooneyecn.ui.theme.TrackForecastColor
import seamain.org.typhooneyecn.ui.theme.trackHistoryColor
import seamain.org.typhooneyecn.ui.theme.UserLocationColor
import seamain.org.typhooneyecn.ui.theme.Wind10Color
import seamain.org.typhooneyecn.ui.theme.Wind12Color
import seamain.org.typhooneyecn.ui.theme.Wind7Color
import seamain.org.typhooneyecn.ui.theme.isDarkTheme
import seamain.org.typhooneyecn.ui.util.WindRadiiKm
import seamain.org.typhooneyecn.ui.util.currentIntensity
import seamain.org.typhooneyecn.ui.util.displayIntensity
import seamain.org.typhooneyecn.ui.util.displayLabel
import seamain.org.typhooneyecn.ui.util.displayName
import seamain.org.typhooneyecn.ui.util.coordinateLabel
import seamain.org.typhooneyecn.ui.util.formatCoordinate
import seamain.org.typhooneyecn.ui.util.formatObservationTime
import seamain.org.typhooneyecn.ui.util.intensity
import seamain.org.typhooneyecn.ui.util.intensityColor
import seamain.org.typhooneyecn.ui.util.isActive
import seamain.org.typhooneyecn.ui.util.latestPoint
import seamain.org.typhooneyecn.ui.util.listSubtitle
import seamain.org.typhooneyecn.ui.util.moveLabel
import seamain.org.typhooneyecn.ui.util.quadrants
import seamain.org.typhooneyecn.ui.util.serialLabel
import seamain.org.typhooneyecn.ui.util.windForceLabel
import seamain.org.typhooneyecn.ui.util.windRadii10
import seamain.org.typhooneyecn.ui.util.windRadii12
import seamain.org.typhooneyecn.ui.util.windRadii7
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Share
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val TABS = listOf("概况", "历史路径", "预报路径")

@Composable
fun DetailScreen(
    typhoon: Typhoon,
    loading: Boolean,
    userLocation: UserLocation?,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onOpenMap: () -> Unit
) {
    var tab by rememberSaveable(typhoon.id) { mutableIntStateOf(0) }
    val historyLine = trackHistoryColor

    HyperPage(
        title = typhoon.displayName(),
        onBack = onBack,
        actions = {
            IconButton(onClick = onShare, modifier = Modifier.padding(end = 16.dp)) {
                Icon(MiuixIcons.Share, contentDescription = "分享", tint = MiuixTheme.colorScheme.onBackground)
            }
        }
    ) {
        item("hero") { HeroCard(typhoon, loading) }
        item("map") {
            HyperCard(onClick = onOpenMap) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                ) {
                    TyphoonTrackMap(
                        history = typhoon.points,
                        forecast = typhoon.forecastPoints,
                        historyLineColor = historyLine,
                        forecastColor = TrackForecastColor,
                        userLocation = userLocation,
                        interactive = false,
                        modifier = Modifier.fillMaxSize()
                    )
                    // MapView swallows touches even with gestures off; this overlay keeps the preview tappable.
                    Box(
                        Modifier
                            .matchParentSize()
                            .clickable(interactionSource = null, indication = null, onClick = onOpenMap)
                    )
                    Text(
                        "全屏查看 ›",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                TrackLegend(typhoon, userLocation != null, historyLine)
            }
        }
        item("tabs") {
            TabRow(
                tabs = TABS,
                selectedTabIndex = tab,
                onTabSelected = { tab = it },
                modifier = Modifier.padding(horizontal = PageHorizontalPadding).padding(bottom = 12.dp)
            )
        }
        when (tab) {
            0 -> overview(typhoon, userLocation)
            1 -> {
                val history = typhoon.points.asReversed()
                if (history.isEmpty()) {
                    item("h-empty") { EmptyLine("暂无历史路径") }
                } else {
                    itemsIndexed(history, key = { i, p -> "h-$i-${p.time}" }) { index, point ->
                        TimelineRow(point, isFirst = index == 0, isLast = index == history.lastIndex, highlight = index == 0)
                    }
                }
            }
            else -> {
                val forecast = typhoon.forecastPoints
                if (forecast.isEmpty()) {
                    item("f-empty") { EmptyLine(if (typhoon.isActive) "暂无预报路径" else "该台风已停止编号，无预报路径") }
                } else {
                    item("f-agency") {
                        Text(
                            "中央气象台预报",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp)
                        )
                    }
                    itemsIndexed(forecast, key = { i, p -> "f-$i-${p.time}" }) { index, point ->
                        TimelineRow(point, isFirst = index == 0, isLast = index == forecast.lastIndex, highlight = false, forecast = true)
                    }
                }
            }
        }
        item("foot") {
            Spacer(Modifier.height(8.dp))
            FootNote("路径与预报来源于中央气象台，仅供参考。台风预警信号及防御指令请以当地气象部门、人民政府发布为准。")
        }
    }
}

@Composable
private fun HeroCard(typhoon: Typhoon, loading: Boolean) {
    val level = typhoon.currentIntensity()
    val last = typhoon.latestPoint()
    val accent = intensityColor(level)
    val dark = isDarkTheme
    val gradient = remember(accent, dark) {
        Brush.verticalGradient(listOf(accent.copy(alpha = if (dark) 0.32f else 0.18f), accent.copy(alpha = 0.02f)))
    }
    HyperCard(modifier = Modifier.padding(top = 4.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IntensityTag(level)
                Spacer(Modifier.width(8.dp))
                Text(
                    typhoon.listSubtitle(),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                Spacer(Modifier.weight(1f))
                if (loading) InfiniteProgressIndicator(color = MiuixTheme.colorScheme.onSurfaceVariantSummary, size = 18.dp)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = last?.let { windForceLabel(it.speed) } ?: "—",
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    color = intensityTextColor(level)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.padding(bottom = 10.dp)) {
                    Text("中心附近最大风力", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    Text(
                        last?.takeIf { it.speed > 0 }?.let { "${it.speed} 米/秒" } ?: "—",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary
                    )
                }
            }
            if (typhoon.positionDesc.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(typhoon.positionDesc, fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
            }
            last?.time?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    "观测时间 ${formatObservationTime(it)}" + if (!typhoon.isActive) " · 已停止编号" else "",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions
                )
            }
        }
    }
}

@Composable
private fun TrackLegend(typhoon: Typhoon, hasUser: Boolean, historyLine: Color) {
    val current = typhoon.latestPoint()
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegendDot(historyLine, "历史路径")
        if (typhoon.forecastPoints.isNotEmpty()) LegendDot(TrackForecastColor, "中国预报", dashed = true)
        if (hasUser) LegendDot(UserLocationColor, "我的位置")
        if (current?.windRadii7() != null) LegendDot(Wind7Color, "七级风圈")
        if (current?.windRadii10() != null) LegendDot(Wind10Color, "十级风圈")
        if (current?.windRadii12() != null) LegendDot(Wind12Color, "十二级风圈")
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.overview(typhoon: Typhoon, userLocation: UserLocation?) {
    val last = typhoon.latestPoint()
    item("metrics") {
        HyperCard(insideMargin = PaddingValues(18.dp)) {
            Row(Modifier.fillMaxWidth()) {
                MetricItem("中心气压", last?.takeIf { it.pressure > 0 }?.let { "${it.pressure}" } ?: "—", Modifier.weight(1f), supporting = "百帕")
                MetricItem("移动方向与速度", last?.moveLabel() ?: "—", Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                MetricItem(
                    "中心位置",
                    last?.takeIf { it.lat != 0.0 || it.lng != 0.0 }?.let { formatCoordinate(it.lat, it.lng) } ?: "—",
                    Modifier.weight(1f)
                )
                MetricItem(
                    "距您",
                    typhoon.distanceKmFrom(userLocation)?.let { "${it.roundKm()} 公里" } ?: "未开启",
                    Modifier.weight(1f),
                    supporting = if (userLocation == null) {
                        "开启「所在地预警」后显示"
                    } else {
                        userLocation.coordinateLabel()
                    }
                )
            }
        }
    }

    val radii = listOfNotNull(
        last?.windRadii7()?.let { Triple("七级风圈", Wind7Color, it) },
        last?.windRadii10()?.let { Triple("十级风圈", Wind10Color, it) },
        last?.windRadii12()?.let { Triple("十二级风圈", Wind12Color, it) }
    )
    if (radii.isNotEmpty()) {
        item("radius-title") { SectionTitle("风圈半径") }
        item("radius") {
            HyperCard(insideMargin = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
                radii.forEach { (label, color, value) -> WindRadiusRow(label, color, value) }
            }
        }
    }

    if (typhoon.forecastText.isNotBlank()) {
        item("bulletin-title") { SectionTitle("预报结论") }
        item("bulletin") {
            HyperCard(insideMargin = PaddingValues(18.dp)) {
                Text(typhoon.forecastText, fontSize = 14.sp, lineHeight = 22.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
            }
        }
    }

    item("info-title") { SectionTitle("基本信息") }
    item("info") {
        HyperCard {
            InfoRow("编号", typhoon.serialLabel() ?: typhoon.id)
            if (typhoon.startTime.isNotBlank()) InfoRow("生成时间", formatObservationTime(typhoon.startTime))
            last?.time?.takeIf { it.isNotBlank() }?.let { InfoRow("最新观测", formatObservationTime(it)) }
            InfoRow("路径点", "历史 ${typhoon.points.size} · 预报 ${typhoon.forecastPoints.size}")
            InfoRow("状态", if (typhoon.isActive) "活跃" else "已停止编号")
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    BasicComponent(
        title = label,
        endActions = {
            Text(value, fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurfaceVariantActions)
        }
    )
}

@Composable
private fun WindRadiusRow(label: String, color: Color, radii: WindRadiiKm) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            Text(radii.displayLabel(), fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        if (!radii.isSymmetric) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                radii.quadrants().forEach { q ->
                    Column(
                        Modifier
                            .weight(1f)
                            .background(color.copy(alpha = if (isDarkTheme) 0.18f else 0.10f), RoundedCornerShape(10.dp))
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(q.label, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        Text(if (q.km > 0) "${q.km}" else "—", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineRow(
    point: TyphoonPoint,
    isFirst: Boolean,
    isLast: Boolean,
    highlight: Boolean,
    forecast: Boolean = false
) {
    val level = point.intensity()
    val color = intensityColor(level)
    val lineColor = MiuixTheme.colorScheme.dividerLine
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageHorizontalPadding)
            .background(
                MiuixTheme.colorScheme.surfaceContainer,
                RoundedCornerShape(
                    topStart = if (isFirst) 16.dp else 0.dp,
                    topEnd = if (isFirst) 16.dp else 0.dp,
                    bottomStart = if (isLast) 16.dp else 0.dp,
                    bottomEnd = if (isLast) 16.dp else 0.dp
                )
            )
            .padding(horizontal = 16.dp)
    ) {
        Column(Modifier.width(78.dp).padding(top = 14.dp)) {
            Text(
                formatObservationTime(point.time),
                fontSize = 12.sp,
                fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
                color = if (highlight) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        Column(Modifier.width(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(1.5.dp).height(16.dp).background(if (isFirst) Color.Transparent else lineColor))
            Box(
                Modifier
                    .size(if (highlight) 12.dp else 9.dp)
                    .then(
                        if (forecast) Modifier.border(2.dp, color, CircleShape) else Modifier.background(color, CircleShape)
                    )
            )
            Box(Modifier.width(1.5.dp).height(46.dp).background(if (isLast) Color.Transparent else lineColor))
        }
        Column(Modifier.weight(1f).padding(start = 8.dp, top = 10.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(point.displayIntensity(), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = intensityTextColor(level))
                Spacer(Modifier.width(8.dp))
                Text(
                    listOfNotNull(
                        point.speed.takeIf { it > 0 }?.let { "${windForceLabel(it)} · $it 米/秒" },
                        point.pressure.takeIf { it > 0 }?.let { "$it 百帕" }
                    ).joinToString(" · "),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                listOfNotNull(
                    formatCoordinate(point.lat, point.lng),
                    point.moveLabel().takeIf { it != "—" }
                ).joinToString(" · "),
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun EmptyLine(text: String) {
    HyperCard(insideMargin = PaddingValues(24.dp)) {
        Text(
            text,
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}
