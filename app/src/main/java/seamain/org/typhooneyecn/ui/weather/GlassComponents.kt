package seamain.org.typhooneyecn.ui.weather

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import seamain.org.typhooneyecn.domain.model.TyphoonPoint
import seamain.org.typhooneyecn.ui.theme.Wind10Color
import seamain.org.typhooneyecn.ui.theme.Wind12Color
import seamain.org.typhooneyecn.ui.theme.Wind7Color
import seamain.org.typhooneyecn.ui.util.intensityColor
import seamain.org.typhooneyecn.ui.util.windForceLabel
import seamain.org.typhooneyecn.ui.util.windRadii10
import seamain.org.typhooneyecn.ui.util.windRadii12
import seamain.org.typhooneyecn.ui.util.windRadii7
import top.yukonga.miuix.kmp.basic.Text
import kotlin.math.cos
import kotlin.math.sin

/** Text colours on the sky. */
val OnSky = Color.White
val OnSkySecondary = Color.White.copy(alpha = 0.78f)
val OnSkyTertiary = Color.White.copy(alpha = 0.56f)

private val GlassShape = RoundedCornerShape(22.dp)

/** 半透明「玻璃」卡片：与 HyperOS 天气一致，压在动态天空上，按下时轻微下沉。 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "glass-press")
    Column(
        modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(GlassShape)
            .background(Color.White.copy(alpha = 0.14f))
            .then(if (onClick != null) Modifier.clickable(interaction, indication = null, onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content
    )
}

@Composable
fun GlassTitle(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 13.sp, color = OnSkyTertiary, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, fontSize = 12.sp, color = OnSkyTertiary)
    }
}

// ---------------------------------------------------------------------------------------------
// 路径预报（对应天气 App 的逐小时预报曲线）
// ---------------------------------------------------------------------------------------------

private val COLUMN_WIDTH = 64.dp

/**
 * Wind-speed curve through recent observations and the official forecast:
 * solid line for the past, dashed for the forecast, each point labelled with its wind force.
 */
@Composable
fun PathForecastCard(series: List<SeriesPoint>, nowMs: Long, onClick: (() -> Unit)? = null) {
    if (series.size < 2) return
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = OnSky, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    GlassCard(onClick = onClick) {
        GlassTitle("路径预报 · 中心最大风力", trailing = if (series.any { it.forecast }) "中央气象台" else null)
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Box(Modifier.width(COLUMN_WIDTH * series.size).height(150.dp)) {
                Canvas(Modifier.matchParentSize()) {
                    val colW = COLUMN_WIDTH.toPx()
                    val top = 44.dp.toPx()
                    val bottom = 96.dp.toPx()
                    val min = series.minOf { it.speed }.toFloat()
                    val max = series.maxOf { it.speed }.toFloat()
                    val span = (max - min).coerceAtLeast(6f)
                    fun pt(i: Int) = Offset(
                        colW * i + colW / 2,
                        bottom - (series[i].speed - min) / span * (bottom - top)
                    )
                    for (i in 0 until series.size - 1) {
                        val a = pt(i)
                        val b = pt(i + 1)
                        val mid = (a.x + b.x) / 2
                        val path = Path().apply {
                            moveTo(a.x, a.y)
                            cubicTo(mid, a.y, mid, b.y, b.x, b.y)
                        }
                        val forecast = series[i + 1].forecast
                        drawPath(
                            path,
                            color = if (forecast) OnSky.copy(alpha = 0.65f) else OnSky,
                            style = Stroke(
                                width = 2.2.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = if (forecast) PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) else null
                            )
                        )
                    }
                    series.forEachIndexed { i, p ->
                        val o = pt(i)
                        if (p.isNow) {
                            drawCircle(intensityColor(p.level).copy(alpha = 0.35f), 9.dp.toPx(), o)
                            drawCircle(OnSky, 5.dp.toPx(), o)
                            drawCircle(intensityColor(p.level), 3.dp.toPx(), o)
                        } else {
                            drawCircle(if (p.forecast) OnSky.copy(alpha = 0.7f) else OnSky, 3.dp.toPx(), o)
                        }
                        val label = measurer.measure(windForceLabel(p.speed), labelStyle)
                        drawText(
                            label,
                            topLeft = Offset(o.x - label.size.width / 2f, o.y - label.size.height - 8.dp.toPx())
                        )
                    }
                }
                Row(Modifier.matchParentSize()) {
                    series.forEach { p ->
                        Column(
                            Modifier.width(COLUMN_WIDTH).padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                seriesTimeLabel(p, nowMs),
                                fontSize = 12.sp,
                                color = if (p.isNow) OnSky else OnSkySecondary,
                                fontWeight = if (p.isNow) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1
                            )
                            Spacer(Modifier.weight(1f))
                            Box(Modifier.size(7.dp).background(intensityColor(p.level), CircleShape))
                            Spacer(Modifier.height(4.dp))
                            Text(p.level.label, fontSize = 11.sp, color = OnSkySecondary, maxLines = 1, overflow = TextOverflow.Clip)
                            Text(
                                if (p.pressure > 0) "${p.pressure}" else "—",
                                fontSize = 11.sp,
                                color = OnSkyTertiary
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 逐日强度（对应天气 App 的 15 日预报温度条）
// ---------------------------------------------------------------------------------------------

@Composable
fun DailyRangeCard(days: List<DayRange>) {
    if (days.isEmpty()) return
    val globalMin = days.minOf { it.minSpeed }.toFloat()
    val globalMax = days.maxOf { it.maxSpeed }.toFloat()
    val span = (globalMax - globalMin).coerceAtLeast(1f)
    GlassCard {
        GlassTitle("逐日强度", trailing = "风力范围")
        days.forEachIndexed { index, day ->
            if (index > 0) Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(64.dp)) {
                    Text(
                        day.dayLabel,
                        fontSize = 15.sp,
                        color = OnSky,
                        fontWeight = if (day.isToday) FontWeight.SemiBold else FontWeight.Normal
                    )
                    Text(if (day.forecast) "${day.dateLabel} 预报" else day.dateLabel, fontSize = 11.sp, color = OnSkyTertiary)
                }
                Box(Modifier.size(9.dp).background(intensityColor(day.maxLevel), CircleShape))
                Text(
                    windForceLabel(day.minSpeed),
                    fontSize = 14.sp,
                    color = OnSkySecondary,
                    modifier = Modifier.width(52.dp).padding(start = 10.dp)
                )
                Canvas(Modifier.weight(1f).height(6.dp)) {
                    val r = size.height / 2
                    drawRoundRect(Color.White.copy(alpha = 0.16f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
                    val x0 = (day.minSpeed - globalMin) / span * size.width
                    val x1 = ((day.maxSpeed - globalMin) / span * size.width).coerceAtLeast(x0 + size.height)
                    drawRoundRect(
                        Brush.horizontalGradient(
                            listOf(intensityColor(day.minLevel), intensityColor(day.maxLevel)),
                            startX = x0,
                            endX = x1
                        ),
                        topLeft = Offset(x0, 0f),
                        size = Size(x1 - x0, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
                        alpha = if (day.forecast) 0.75f else 1f
                    )
                }
                Text(
                    windForceLabel(day.maxSpeed),
                    fontSize = 14.sp,
                    color = OnSky,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.width(56.dp).padding(start = 10.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 方块信息卡（对应天气 App 的体感 / 湿度 / 风 / 气压等小卡）
// ---------------------------------------------------------------------------------------------

@Composable
fun TileRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
fun RowScope.InfoTile(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassCard(modifier = modifier.weight(1f).height(176.dp), onClick = onClick) {
        Text(title, fontSize = 13.sp, color = OnSkyTertiary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** 移动：罗盘 + 移向移速。 */
@Composable
fun RowScope.MovementTile(direction: String, speedLabel: String?, bearing: Float?) {
    InfoTile("移动") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(direction.ifBlank { "—" }, fontSize = 22.sp, color = OnSky, fontWeight = FontWeight.Medium, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Text(speedLabel ?: "移速未知", fontSize = 12.sp, color = OnSkySecondary)
            }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.align(Alignment.End)) { Compass(bearing) }
    }
}

@Composable
private fun Compass(bearing: Float?) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = OnSkyTertiary, fontSize = 9.sp)
    Canvas(Modifier.size(76.dp)) {
        val c = center
        val r = size.minDimension / 2 - 2.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.25f), r, c, style = Stroke(1.dp.toPx()))
        for (k in 0 until 24) {
            val a = Math.toRadians(k * 15.0)
            val inner = if (k % 6 == 0) r - 7.dp.toPx() else r - 4.dp.toPx()
            drawLine(
                Color.White.copy(alpha = if (k % 6 == 0) 0.6f else 0.25f),
                Offset(c.x + inner * sin(a).toFloat(), c.y - inner * cos(a).toFloat()),
                Offset(c.x + r * sin(a).toFloat(), c.y - r * cos(a).toFloat()),
                strokeWidth = 1.dp.toPx()
            )
        }
        listOf("北" to 0.0, "东" to 90.0, "南" to 180.0, "西" to 270.0).forEach { (t, deg) ->
            val m = measurer.measure(t, style)
            val a = Math.toRadians(deg)
            val rr = r - 15.dp.toPx()
            drawText(m, topLeft = Offset(c.x + rr * sin(a).toFloat() - m.size.width / 2f, c.y - rr * cos(a).toFloat() - m.size.height / 2f))
        }
        if (bearing != null) {
            rotate(bearing, c) {
                val tip = Offset(c.x, c.y - r + 9.dp.toPx())
                val tail = Offset(c.x, c.y + r - 14.dp.toPx())
                drawLine(OnSky.copy(alpha = 0.5f), tail, c, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                val head = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(c.x - 6.dp.toPx(), c.y + 2.dp.toPx())
                    lineTo(c.x + 6.dp.toPx(), c.y + 2.dp.toPx())
                    close()
                }
                drawPath(head, OnSky)
            }
        }
        drawCircle(OnSky, 2.5.dp.toPx(), c)
    }
}

/** 中心气压：880–1010 百帕仪表，越低越强。 */
@Composable
fun RowScope.PressureTile(pressure: Int, trend: IntensityTrend?) {
    InfoTile("中心气压") {
        Text(if (pressure > 0) "$pressure" else "—", fontSize = 30.sp, color = OnSky, fontWeight = FontWeight.Light)
        Text("百帕", fontSize = 12.sp, color = OnSkySecondary)
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                trend?.takeIf { it.deltaPressure != 0 }?.let {
                    "${it.hours}小时 ${if (it.deltaPressure < 0) "↓" else "↑"}${kotlin.math.abs(it.deltaPressure)}"
                } ?: "",
                fontSize = 12.sp,
                color = OnSkySecondary,
                modifier = Modifier.weight(1f)
            )
            Canvas(Modifier.size(width = 64.dp, height = 40.dp)) {
                val stroke = 5.dp.toPx()
                val arcSize = Size(size.width - stroke, (size.width - stroke))
                val topLeft = Offset(stroke / 2, stroke / 2)
                drawArc(Color.White.copy(alpha = 0.2f), 180f, 180f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                if (pressure > 0) {
                    // Low pressure = strong storm = needle to the right (red end).
                    val f = ((1010f - pressure) / (1010f - 880f)).coerceIn(0f, 1f)
                    drawArc(
                        Brush.sweepGradient(listOf(Wind7Color, Wind10Color, Wind12Color), center = Offset(size.width / 2, size.width / 2)),
                        180f, 180f * f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

/** 风圈半径：同心圆示意七 / 十 / 十二级风圈的相对大小。 */
@Composable
fun RowScope.WindCircleTile(point: TyphoonPoint?) {
    val r7 = point?.windRadii7()?.maxKm
    val r10 = point?.windRadii10()?.maxKm
    val r12 = point?.windRadii12()?.maxKm
    InfoTile("风圈半径") {
        if (r7 == null && r10 == null && r12 == null) {
            Text("暂无", fontSize = 22.sp, color = OnSky)
            Text("数据源未提供风圈", fontSize = 12.sp, color = OnSkySecondary)
            return@InfoTile
        }
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOfNotNull(
                    r7?.let { Triple("七级", it, Wind7Color) },
                    r10?.let { Triple("十级", it, Wind10Color) },
                    r12?.let { Triple("十二级", it, Wind12Color) }
                ).forEach { (label, km, color) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(color, CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text("$label ${km.toInt()}", fontSize = 13.sp, color = OnSky)
                    }
                }
                Text("单位：公里", fontSize = 11.sp, color = OnSkyTertiary)
            }
        }
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.size(64.dp).align(Alignment.End)) {
            val maxKm = listOfNotNull(r7, r10, r12).max()
            fun ring(km: Double?, color: Color) {
                km ?: return
                val rr = (km / maxKm).toFloat() * (size.minDimension / 2 - 2.dp.toPx())
                drawCircle(color.copy(alpha = 0.28f), rr, center)
                drawCircle(color, rr, center, style = Stroke(1.5.dp.toPx()))
            }
            ring(r7, Wind7Color)
            ring(r10, Wind10Color)
            ring(r12, Wind12Color)
            drawCircle(OnSky, 2.5.dp.toPx(), center)
        }
    }
}

/** 强度趋势：近 24 小时风速、气压变化 + 风速小折线。 */
@Composable
fun RowScope.TrendTile(trend: IntensityTrend?, history: List<Int>) {
    InfoTile("强度趋势") {
        Text(trend?.kind?.label ?: "数据不足", fontSize = 22.sp, color = OnSky, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        if (trend != null) {
            val sign = if (trend.deltaSpeed > 0) "+" else ""
            Text("${trend.hours}小时风速 $sign${trend.deltaSpeed} 米/秒", fontSize = 12.sp, color = OnSkySecondary)
        }
        Spacer(Modifier.weight(1f))
        if (history.size >= 2) {
            Canvas(Modifier.fillMaxWidth().height(40.dp)) {
                val min = history.min().toFloat()
                val span = (history.max() - min).coerceAtLeast(4f)
                val step = size.width / (history.size - 1)
                val path = Path()
                history.forEachIndexed { i, v ->
                    val p = Offset(i * step, size.height - (v - min) / span * (size.height - 4.dp.toPx()) - 2.dp.toPx())
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(path, OnSky.copy(alpha = 0.85f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

/** 距离：开启所在地预警后显示与台风中心的距离。 */
@Composable
fun RowScope.DistanceTile(distanceKm: Int?, place: String?, onEnable: () -> Unit) {
    InfoTile("距您", onClick = if (distanceKm == null) onEnable else null) {
        if (distanceKm == null) {
            Text("未开启", fontSize = 22.sp, color = OnSky)
            Spacer(Modifier.height(2.dp))
            Text("开启「所在地预警」后显示与台风中心的距离", fontSize = 12.sp, color = OnSkySecondary)
            Spacer(Modifier.weight(1f))
            Text("去开启 ›", fontSize = 13.sp, color = OnSky, fontWeight = FontWeight.Medium)
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$distanceKm", fontSize = 30.sp, color = OnSky, fontWeight = FontWeight.Light)
                Text(" 公里", fontSize = 13.sp, color = OnSkySecondary, modifier = Modifier.padding(bottom = 6.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    distanceKm <= 300 -> "台风中心已非常接近，请做好防御"
                    distanceKm <= 800 -> "可能受外围环流影响"
                    else -> "暂无直接影响"
                },
                fontSize = 12.sp,
                color = OnSkySecondary
            )
            if (!place.isNullOrBlank()) Text(place, fontSize = 11.sp, color = OnSkyTertiary, maxLines = 2)
        }
    }
}

/** 生命史：生成时长与编号。 */
@Composable
fun RowScope.LifetimeTile(lifetime: String?, serial: String?, position: String?) {
    InfoTile("生命史") {
        Text(lifetime ?: "—", fontSize = 18.sp, color = OnSky, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        serial?.let { Text(it, fontSize = 12.sp, color = OnSkySecondary) }
        Spacer(Modifier.weight(1f))
        position?.let { Text(it, fontSize = 12.sp, color = OnSkySecondary, maxLines = 2) }
    }
}
