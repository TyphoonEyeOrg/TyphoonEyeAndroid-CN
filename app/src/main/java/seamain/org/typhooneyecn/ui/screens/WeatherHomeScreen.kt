package seamain.org.typhooneyecn.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import seamain.org.typhooneyecn.R
import seamain.org.typhooneyecn.domain.model.AlertSource
import seamain.org.typhooneyecn.domain.model.EmergencyAlert
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.UserLocation
import seamain.org.typhooneyecn.domain.util.distanceKmFrom
import seamain.org.typhooneyecn.domain.util.roundKm
import seamain.org.typhooneyecn.ui.DataMode
import seamain.org.typhooneyecn.ui.TyphoonUiState
import seamain.org.typhooneyecn.ui.components.TyphoonTrackMap
import seamain.org.typhooneyecn.ui.theme.TrackForecastColor
import seamain.org.typhooneyecn.ui.util.coordinateLabel
import seamain.org.typhooneyecn.ui.util.currentIntensity
import seamain.org.typhooneyecn.ui.util.displayName
import seamain.org.typhooneyecn.ui.util.formatDataUpdatedAt
import seamain.org.typhooneyecn.ui.util.formatObservationTime
import seamain.org.typhooneyecn.ui.util.isActive
import seamain.org.typhooneyecn.ui.util.latestPoint
import seamain.org.typhooneyecn.ui.util.listSubtitle
import seamain.org.typhooneyecn.ui.util.localizeDirection
import seamain.org.typhooneyecn.ui.util.serialLabel
import seamain.org.typhooneyecn.ui.util.windForceLevel
import seamain.org.typhooneyecn.ui.weather.DailyRangeCard
import seamain.org.typhooneyecn.ui.weather.DistanceTile
import seamain.org.typhooneyecn.ui.weather.GlassCard
import seamain.org.typhooneyecn.ui.weather.GlassTitle
import seamain.org.typhooneyecn.ui.weather.LifetimeTile
import seamain.org.typhooneyecn.ui.weather.MovementTile
import seamain.org.typhooneyecn.ui.weather.OnSky
import seamain.org.typhooneyecn.ui.weather.OnSkySecondary
import seamain.org.typhooneyecn.ui.weather.OnSkyTertiary
import seamain.org.typhooneyecn.ui.weather.PathForecastCard
import seamain.org.typhooneyecn.ui.weather.PressureTile
import seamain.org.typhooneyecn.ui.weather.TileRow
import seamain.org.typhooneyecn.ui.weather.TrendTile
import seamain.org.typhooneyecn.ui.weather.WeatherBackground
import seamain.org.typhooneyecn.ui.weather.WindCircleTile
import seamain.org.typhooneyecn.ui.weather.computeScene
import seamain.org.typhooneyecn.ui.weather.dailyRanges
import seamain.org.typhooneyecn.ui.weather.directionToBearing
import seamain.org.typhooneyecn.ui.weather.intensityTrend
import seamain.org.typhooneyecn.ui.weather.lerpScene
import seamain.org.typhooneyecn.ui.weather.lifetimeLabel
import seamain.org.typhooneyecn.ui.weather.windSeries
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ListView
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import kotlin.math.floor
import kotlin.math.min

private val TOP_BAR_HEIGHT = 56.dp

/**
 * 首页：参照 HyperOS 天气。
 *
 * 每个活跃台风是一页（如同天气里的城市），左右滑动切换；背后是按台风实况演算的
 * 实时天空。滑动过程中两个台风的天空参数连续插值。无台风时显示平静的天空。
 */
@Composable
fun WeatherHomeScreen(
    uiState: TyphoonUiState,
    isRefreshing: Boolean,
    dataMode: DataMode,
    lastUpdatedAtMs: Long?,
    userLocation: UserLocation?,
    alerts: List<EmergencyAlert>,
    showNotificationCard: Boolean,
    pageRequest: String?,
    onPageRequestConsumed: () -> Unit,
    onRefresh: () -> Unit,
    onLoadDemo: () -> Unit,
    onEnableNotifications: () -> Unit,
    onDismissNotificationCard: () -> Unit,
    onEnableLocation: () -> Unit,
    onOpenDetail: (Typhoon) -> Unit,
    onOpenMap: (Typhoon) -> Unit,
    onOpenList: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000)
            value = System.currentTimeMillis()
        }
    }
    val all = (uiState as? TyphoonUiState.Success)?.typhoons.orEmpty()
    val active = remember(all) { all.filter { it.isActive }.sortedByDescending { it.currentIntensity().rank } }
    val recent = remember(all) { all.filterNot { it.isActive } }
    val pageCount = active.size.coerceAtLeast(1)
    val pagerState = rememberPagerState { pageCount }
    val listStates = remember(active.map { it.id }) { List(pageCount) { LazyListState() } }

    LaunchedEffect(pageRequest, active) {
        val id = pageRequest ?: return@LaunchedEffect
        val index = active.indexOfFirst { it.id == id }
        if (index >= 0) pagerState.animateScrollToPage(index)
        onPageRequestConsumed()
    }

    // 演算：每页一个场景，滑动时按页面偏移插值。
    val scenes = remember(active, now) {
        if (active.isEmpty()) listOf(computeScene(null, now)) else active.map { computeScene(it, now) }
    }
    val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
    val base = floor(position).toInt().coerceIn(0, scenes.lastIndex)
    val scene = lerpScene(scenes[base], scenes[min(base + 1, scenes.lastIndex)], position - base)

    val density = LocalDensity.current
    val currentList = listStates.getOrNull(pagerState.currentPage)
    val collapse = currentList?.let { state ->
        if (state.firstVisibleItemIndex > 0) 1f
        else (state.firstVisibleItemScrollOffset / with(density) { 220.dp.toPx() }).coerceIn(0f, 1f)
    } ?: 0f

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val officialAlerts = alerts.filter { it.source == AlertSource.Official && !it.isCancel }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        WeatherBackground(scene = scene)
        // Scrolling up dims the sky so the cards stay readable, like the system weather app.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f * collapse)))

        PullToRefresh(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            pullToRefreshState = rememberPullToRefreshState(),
            contentPadding = PaddingValues(top = statusTop + TOP_BAR_HEIGHT),
            color = OnSky,
            refreshTexts = listOf("下拉刷新", "松开刷新", "正在更新台风数据…", "已更新"),
            refreshTextStyle = TextStyle(color = OnSkySecondary, fontSize = 13.sp)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .fadeUnderTopBar(statusTop + TOP_BAR_HEIGHT),
                beyondViewportPageCount = 1
            ) { page ->
                val listState = listStates[page]
                val contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = statusTop + TOP_BAR_HEIGHT,
                    bottom = navBottom + 24.dp
                )
                val typhoon = active.getOrNull(page)
                if (typhoon == null) {
                    CalmPage(
                        listState = listState,
                        contentPadding = contentPadding,
                        uiState = uiState,
                        dataMode = dataMode,
                        lastUpdatedAtMs = lastUpdatedAtMs,
                        recent = recent,
                        showNotificationCard = showNotificationCard,
                        nowMs = now,
                        onRefresh = onRefresh,
                        onLoadDemo = onLoadDemo,
                        onEnableNotifications = onEnableNotifications,
                        onDismissNotificationCard = onDismissNotificationCard,
                        onOpenDetail = onOpenDetail
                    )
                } else {
                    StormPage(
                        typhoon = typhoon,
                        listState = listState,
                        contentPadding = contentPadding,
                        dataMode = dataMode,
                        fromCache = (uiState as? TyphoonUiState.Success)?.fromCache == true,
                        notice = (uiState as? TyphoonUiState.Success)?.notice,
                        lastUpdatedAtMs = lastUpdatedAtMs,
                        userLocation = userLocation,
                        alerts = officialAlerts,
                        showNotificationCard = showNotificationCard,
                        nowMs = now,
                        onEnableNotifications = onEnableNotifications,
                        onDismissNotificationCard = onDismissNotificationCard,
                        onEnableLocation = onEnableLocation,
                        onOpenDetail = { onOpenDetail(typhoon) },
                        onOpenMap = { onOpenMap(typhoon) },
                        onOpenAlerts = onOpenAlerts
                    )
                }
            }
        }

        TopBar(
            title = active.getOrNull(pagerState.currentPage)?.let { t ->
                "${t.displayName()} · ${t.latestPoint()?.let { "${windForceLevel(it.speed.toDouble())}级" } ?: t.currentIntensity().label}"
            } ?: "西北太平洋",
            collapse = collapse,
            pageCount = if (active.size > 1) active.size else 0,
            currentPage = pagerState.currentPage,
            alertCount = officialAlerts.size,
            onOpenList = onOpenList,
            onOpenAlerts = onOpenAlerts,
            onOpenSettings = onOpenSettings,
            modifier = Modifier.statusBarsPadding()
        )
    }
}

@Composable
private fun TopBar(
    title: String,
    collapse: Float,
    pageCount: Int,
    currentPage: Int,
    alertCount: Int,
    onOpenList: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(TOP_BAR_HEIGHT)
            .padding(horizontal = 8.dp)
    ) {
        IconButton(onClick = onOpenList, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(MiuixIcons.ListView, contentDescription = "台风列表", tint = OnSky)
        }
        // Page dots fade out and the compact title fades in as the page scrolls.
        if (pageCount > 1) {
            Row(
                Modifier.align(Alignment.Center).graphicsLayer { alpha = 1f - collapse },
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(pageCount) { i ->
                    Box(
                        Modifier
                            .size(if (i == currentPage) 7.dp else 6.dp)
                            .background(if (i == currentPage) OnSky else OnSky.copy(alpha = 0.4f), CircleShape)
                    )
                }
            }
        }
        Text(
            title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = OnSky,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = collapse }
        )
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            Box {
                IconButton(onClick = onOpenAlerts) {
                    Icon(ImageVector.vectorResource(R.drawable.ic_nav_alert), contentDescription = "预警", tint = OnSky)
                }
                if (alertCount > 0) {
                    Text(
                        if (alertCount > 9) "9+" else alertCount.toString(),
                        fontSize = 10.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 4.dp)
                            .background(Color(0xFFE5322D), CircleShape)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(MiuixIcons.Settings, contentDescription = "设置", tint = OnSky)
            }
        }
    }
}

@Composable
private fun StormPage(
    typhoon: Typhoon,
    listState: LazyListState,
    contentPadding: PaddingValues,
    dataMode: DataMode,
    fromCache: Boolean,
    notice: String?,
    lastUpdatedAtMs: Long?,
    userLocation: UserLocation?,
    alerts: List<EmergencyAlert>,
    showNotificationCard: Boolean,
    nowMs: Long,
    onEnableNotifications: () -> Unit,
    onDismissNotificationCard: () -> Unit,
    onEnableLocation: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenAlerts: () -> Unit
) {
    val last = typhoon.latestPoint()
    val level = typhoon.currentIntensity()
    val series = remember(typhoon) { typhoon.windSeries() }
    val days = remember(typhoon, nowMs / 3_600_000L) { typhoon.dailyRanges(nowMs) }
    val trend = remember(typhoon) { typhoon.intensityTrend() }
    // Only this storm's warning; an unrelated storm's signal would be misleading here.
    val relatedAlert = alerts.firstOrNull { it.relatedTyphoonId == typhoon.id }

    PageList(listState, contentPadding) {
        item("header") {
            Column(Modifier.fillMaxWidth().padding(start = 8.dp, top = 28.dp, bottom = 40.dp).fadeWithScroll(listState)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(typhoon.displayName(), fontSize = 22.sp, color = OnSky, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(8.dp))
                    Text(typhoon.listSubtitle(), fontSize = 13.sp, color = OnSkySecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        last?.takeIf { it.speed > 0 }?.let { windForceLevel(it.speed.toDouble()).toString() } ?: "—",
                        fontSize = 116.sp,
                        lineHeight = 120.sp,
                        fontWeight = FontWeight.ExtraLight,
                        color = OnSky
                    )
                    Text("级", fontSize = 30.sp, color = OnSky, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 22.dp, start = 2.dp))
                }
                Text(
                    listOfNotNull(
                        level.label,
                        last?.takeIf { it.speed > 0 }?.let { "${it.speed} 米/秒" },
                        last?.takeIf { it.pressure > 0 }?.let { "${it.pressure} 百帕" }
                    ).joinToString("  "),
                    fontSize = 18.sp,
                    color = OnSky
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    relatedAlert?.let { alert ->
                        SkyPill(alert.title.substringAfter("发布").ifBlank { alert.title }, signalPillColor(alert.colorCode), onOpenAlerts)
                    }
                    SkyPill(
                        when {
                            dataMode == DataMode.Demo -> "演示数据"
                            fromCache -> "离线缓存"
                            else -> lastUpdatedAtMs?.let { formatDataUpdatedAt(it, nowMs) } ?: "实时"
                        }
                    )
                }
                if (typhoon.positionDesc.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(typhoon.positionDesc, fontSize = 14.sp, color = OnSkySecondary)
                }
            }
        }
        notice?.let { item("notice") { NoticeGlass(it) } }
        if (showNotificationCard) {
            item("notify") { NotificationGlass(onEnableNotifications, onDismissNotificationCard) }
        }
        item("series") { PathForecastCard(series, nowMs, onClick = onOpenDetail) }
        item("days") { DailyRangeCard(days) }
        item("map") {
            GlassCard {
                GlassTitle("路径图", trailing = "全屏 ›")
                Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp))) {
                    TyphoonTrackMap(
                        history = typhoon.points,
                        forecast = typhoon.forecastPoints,
                        historyLineColor = Color(0xFF5B6270),
                        forecastColor = TrackForecastColor,
                        userLocation = userLocation,
                        interactive = false,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null, onClick = onOpenMap))
                }
            }
        }
        item("tiles-1") {
            TileRow {
                MovementTile(
                    direction = last?.let { localizeDirection(it.moveDirection) }.orEmpty(),
                    speedLabel = last?.moveSpeed?.trim()?.takeIf { it.isNotBlank() && it != "0" }?.let { "$it 公里/小时" },
                    bearing = last?.let { directionToBearing(it.moveDirection) }
                )
                PressureTile(last?.pressure ?: 0, trend)
            }
        }
        item("tiles-2") {
            TileRow {
                WindCircleTile(last)
                TrendTile(trend, typhoon.points.takeLast(8).map { it.speed })
            }
        }
        item("tiles-3") {
            TileRow {
                DistanceTile(
                    distanceKm = typhoon.distanceKmFrom(userLocation)?.roundKm(),
                    place = userLocation?.coordinateLabel(),
                    onEnable = onEnableLocation
                )
                LifetimeTile(
                    lifetime = typhoon.lifetimeLabel(nowMs),
                    serial = typhoon.serialLabel(),
                    position = last?.time?.takeIf { it.isNotBlank() }?.let { "观测 ${formatObservationTime(it, nowMs)}" }
                )
            }
        }
        if (typhoon.forecastText.isNotBlank()) {
            item("bulletin") {
                GlassCard {
                    GlassTitle("预报结论")
                    Text(typhoon.forecastText, fontSize = 15.sp, lineHeight = 23.sp, color = OnSky)
                }
            }
        }
        item("more") {
            GlassCard(onClick = onOpenDetail) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("历史路径与详细数据", fontSize = 15.sp, color = OnSky, modifier = Modifier.weight(1f))
                    Text("›", fontSize = 20.sp, color = OnSkySecondary)
                }
            }
        }
        item("foot") { SkyFootNote() }
    }
}

@Composable
private fun CalmPage(
    listState: LazyListState,
    contentPadding: PaddingValues,
    uiState: TyphoonUiState,
    dataMode: DataMode,
    lastUpdatedAtMs: Long?,
    recent: List<Typhoon>,
    showNotificationCard: Boolean,
    nowMs: Long,
    onRefresh: () -> Unit,
    onLoadDemo: () -> Unit,
    onEnableNotifications: () -> Unit,
    onDismissNotificationCard: () -> Unit,
    onOpenDetail: (Typhoon) -> Unit
) {
    PageList(listState, contentPadding) {
        item("header") {
            Column(Modifier.fillMaxWidth().padding(start = 8.dp, top = 28.dp, bottom = 40.dp).fadeWithScroll(listState)) {
                Text("西北太平洋及南海", fontSize = 22.sp, color = OnSky, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.Top) {
                    Text("0", fontSize = 116.sp, lineHeight = 120.sp, fontWeight = FontWeight.ExtraLight, color = OnSky)
                    Text("个台风", fontSize = 26.sp, color = OnSky, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 24.dp, start = 4.dp))
                }
                Text(
                    when (uiState) {
                        TyphoonUiState.Loading -> "正在获取台风数据…"
                        is TyphoonUiState.Error -> "暂时无法获取台风数据"
                        is TyphoonUiState.Success -> "当前没有活跃的热带气旋"
                    },
                    fontSize = 18.sp,
                    color = OnSky
                )
                Spacer(Modifier.height(12.dp))
                if (uiState is TyphoonUiState.Loading) {
                    InfiniteProgressIndicator(color = OnSky)
                } else {
                    SkyPill(
                        when {
                            dataMode == DataMode.Demo -> "演示数据"
                            lastUpdatedAtMs != null -> formatDataUpdatedAt(lastUpdatedAtMs, nowMs)
                            else -> "尚未更新"
                        }
                    )
                }
            }
        }
        if (uiState is TyphoonUiState.Error) {
            item("error") {
                GlassCard {
                    GlassTitle("数据获取失败")
                    Text(uiState.message, fontSize = 14.sp, color = OnSky)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SkyButton("重试", onRefresh, Modifier.weight(1f))
                        SkyButton("加载演示数据", onLoadDemo, Modifier.weight(1f))
                    }
                }
            }
        } else if (uiState is TyphoonUiState.Success) {
            item("calm") {
                GlassCard {
                    GlassTitle("海面平静")
                    Text("有新的热带气旋生成时，这里会第一时间显示它的实况与预报路径。", fontSize = 14.sp, lineHeight = 21.sp, color = OnSky)
                    if (dataMode == DataMode.Live) {
                        Spacer(Modifier.height(14.dp))
                        SkyButton("加载演示数据预览", onLoadDemo, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (showNotificationCard && uiState !is TyphoonUiState.Loading) {
            item("notify") { NotificationGlass(onEnableNotifications, onDismissNotificationCard) }
        }
        if (recent.isNotEmpty()) {
            item("recent") {
                GlassCard {
                    GlassTitle("近期已停编")
                    recent.forEach { t ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenDetail(t) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(t.displayName(), fontSize = 16.sp, color = OnSky)
                                Text(t.listSubtitle(), fontSize = 12.sp, color = OnSkyTertiary)
                            }
                            Text(t.lifetimeLabel(nowMs).orEmpty(), fontSize = 12.sp, color = OnSkySecondary)
                            Text("  ›", fontSize = 18.sp, color = OnSkySecondary)
                        }
                    }
                }
            }
        }
        item("foot") { SkyFootNote() }
    }
}

@Composable
private fun PageList(
    listState: LazyListState,
    contentPadding: PaddingValues,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().scrollEndHaptic().overScrollVertical(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        overscrollEffect = null,
        content = content
    )
}

/**
 * Content scrolling up fades out just below the top bar instead of sliding under the icons,
 * as in the HyperOS weather app.
 */
private fun Modifier.fadeUnderTopBar(barBottom: androidx.compose.ui.unit.Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val end = barBottom.toPx()
            val start = end - 28.dp.toPx()
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    (start / size.height).coerceIn(0f, 1f) to Color.Transparent,
                    (end / size.height).coerceIn(0f, 1f) to Color.Black,
                    1f to Color.Black
                ),
                blendMode = BlendMode.DstIn
            )
        }

/** The big header fades and drifts up as the list scrolls (HyperOS weather behaviour). */
private fun Modifier.fadeWithScroll(state: LazyListState): Modifier = graphicsLayer {
    val offset = if (state.firstVisibleItemIndex > 0) size.height else state.firstVisibleItemScrollOffset.toFloat()
    val f = (offset / (size.height * 0.7f)).coerceIn(0f, 1f)
    alpha = 1f - f
    translationY = offset * 0.35f
}

@Composable
private fun SkyPill(text: String, color: Color = Color.White.copy(alpha = 0.18f), onClick: (() -> Unit)? = null) {
    Text(
        text,
        fontSize = 13.sp,
        color = OnSky,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

private fun signalPillColor(code: String): Color = when (code.lowercase()) {
    "red" -> Color(0xFFE5322D).copy(alpha = 0.85f)
    "orange" -> Color(0xFFFF7A00).copy(alpha = 0.85f)
    "yellow" -> Color(0xFFE0A800).copy(alpha = 0.85f)
    else -> Color(0xFF1E6FFF).copy(alpha = 0.8f)
}

@Composable
private fun SkyButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.22f))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 15.sp, color = OnSky, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun NoticeGlass(text: String) {
    GlassCard {
        Text(text, fontSize = 14.sp, color = OnSky)
    }
}

@Composable
private fun NotificationGlass(onEnable: () -> Unit, onDismiss: () -> Unit) {
    GlassCard {
        GlassTitle("台风提醒")
        Text("在通知栏常驻显示最强台风的实时状态，发布台风预警时及时提醒您。", fontSize = 14.sp, lineHeight = 21.sp, color = OnSky)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SkyButton("暂不开启", onDismiss, Modifier.weight(1f))
            SkyButton("开启提醒", onEnable, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SkyFootNote() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        Text(
            "台风数据来源于中央气象台，经聚合数据 / 和风天气提供，仅供参考。背景天空为根据台风强度演算的示意效果，并非实景。防灾避险请以当地气象部门发布的预警信号和政府指令为准。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = OnSkyTertiary
        )
    }
}
