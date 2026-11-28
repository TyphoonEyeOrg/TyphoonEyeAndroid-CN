package seamain.org.typhooneyecn.ui.weather

import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.ui.util.IntensityLevel
import seamain.org.typhooneyecn.ui.util.intensity
import seamain.org.typhooneyecn.ui.util.parseFlexibleDateTime
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Derived views of a storm track used by the weather-style home page:
 * the "hourly" curve, the "daily" ranges, the intensity trend and the movement bearing.
 * Pure functions so they can be unit-tested.
 */

private val BEIJING: ZoneId = ZoneId.of("Asia/Shanghai")

/** One column of the path-forecast curve (the weather app's hourly strip). */
data class SeriesPoint(
    val epochMs: Long,
    val speed: Int,
    val pressure: Int,
    val level: IntensityLevel,
    val forecast: Boolean,
    val isNow: Boolean
)

/**
 * Recent history (up to [historyCount] observations, the latest marked "now") followed by
 * every forecast point, in time order. Points without a parseable time are dropped.
 */
fun Typhoon.windSeries(historyCount: Int = 4): List<SeriesPoint> {
    val history = points.mapNotNull { p ->
        parseFlexibleDateTime(p.time)?.let { SeriesPoint(it, p.speed, p.pressure, p.intensity(), false, false) }
    }.sortedBy { it.epochMs }.takeLast(historyCount)
    val now = history.lastOrNull()?.copy(isNow = true)
    val past = history.dropLast(1) + listOfNotNull(now)
    val future = forecastPoints.mapNotNull { p ->
        parseFlexibleDateTime(p.time)?.let { SeriesPoint(it, p.speed, p.pressure, p.intensity(), true, false) }
    }.filter { now == null || it.epochMs > now.epochMs }.sortedBy { it.epochMs }
    return past + future
}

/** 「现在」「14时」「明天02时」「7日08时」, Beijing time. */
fun seriesTimeLabel(point: SeriesPoint, nowMs: Long): String {
    if (point.isNow) return "现在"
    val t = Instant.ofEpochMilli(point.epochMs).atZone(BEIJING)
    val today = Instant.ofEpochMilli(nowMs).atZone(BEIJING).toLocalDate()
    val hour = t.format(DateTimeFormatter.ofPattern("HH时"))
    return when (t.toLocalDate()) {
        today -> hour
        today.plusDays(1) -> "明天$hour"
        today.minusDays(1) -> "昨天$hour"
        else -> "${t.dayOfMonth}日$hour"
    }
}

/** One row of the daily intensity card (the weather app's 15-day forecast). */
data class DayRange(
    val dayLabel: String,
    val dateLabel: String,
    val minSpeed: Int,
    val maxSpeed: Int,
    val maxLevel: IntensityLevel,
    val minLevel: IntensityLevel,
    val forecast: Boolean,
    val isToday: Boolean
)

/** Groups observations and forecasts by Beijing calendar day; a day is "forecast" when all its points are. */
fun Typhoon.dailyRanges(nowMs: Long): List<DayRange> {
    data class P(val ms: Long, val speed: Int, val level: IntensityLevel, val forecast: Boolean)
    val all = points.mapNotNull { p -> parseFlexibleDateTime(p.time)?.let { P(it, p.speed, p.intensity(), false) } } +
        forecastPoints.mapNotNull { p -> parseFlexibleDateTime(p.time)?.let { P(it, p.speed, p.intensity(), true) } }
    val today = Instant.ofEpochMilli(nowMs).atZone(BEIJING).toLocalDate()
    return all.filter { it.speed > 0 }
        .groupBy { Instant.ofEpochMilli(it.ms).atZone(BEIJING).toLocalDate() }
        .toSortedMap()
        .map { (date, list) ->
            val min = list.minBy { it.speed }
            val max = list.maxBy { it.speed }
            DayRange(
                dayLabel = when (date) {
                    today -> "今天"
                    today.plusDays(1) -> "明天"
                    today.minusDays(1) -> "昨天"
                    else -> WEEKDAYS.getValue(date.dayOfWeek)
                },
                dateLabel = "${date.monthValue}/${date.dayOfMonth}",
                minSpeed = min.speed,
                maxSpeed = max.speed,
                maxLevel = max.level,
                minLevel = min.level,
                forecast = list.all { it.forecast },
                isToday = date == today
            )
        }
}

private val WEEKDAYS = mapOf(
    DayOfWeek.MONDAY to "周一", DayOfWeek.TUESDAY to "周二", DayOfWeek.WEDNESDAY to "周三",
    DayOfWeek.THURSDAY to "周四", DayOfWeek.FRIDAY to "周五", DayOfWeek.SATURDAY to "周六",
    DayOfWeek.SUNDAY to "周日"
)

enum class TrendKind(val label: String) { Strengthening("正在加强"), Weakening("正在减弱"), Steady("强度维持") }

data class IntensityTrend(
    val kind: TrendKind,
    /** Change of the maximum wind (m/s) over [hours]. */
    val deltaSpeed: Int,
    /** Change of the central pressure (hPa) over [hours]; negative = deepening. */
    val deltaPressure: Int,
    val hours: Int
)

/**
 * Compares the latest observation with the one closest to [windowHours] earlier.
 * Pressure leads: a deepening centre is strengthening even before the wind estimate moves.
 */
fun Typhoon.intensityTrend(windowHours: Int = 24): IntensityTrend? {
    val timed = points.mapNotNull { p -> parseFlexibleDateTime(p.time)?.let { it to p } }.sortedBy { it.first }
    val (lastMs, last) = timed.lastOrNull() ?: return null
    val target = lastMs - windowHours * 3_600_000L
    val (refMs, ref) = timed.dropLast(1).minByOrNull { abs(it.first - target) } ?: return null
    val hours = ((lastMs - refMs) / 3_600_000L).toInt().takeIf { it > 0 } ?: return null
    val dv = last.speed - ref.speed
    val dp = if (last.pressure > 0 && ref.pressure > 0) last.pressure - ref.pressure else 0
    val kind = when {
        dp <= -3 || dv >= 3 -> TrendKind.Strengthening
        dp >= 3 || dv <= -3 -> TrendKind.Weakening
        else -> TrendKind.Steady
    }
    return IntensityTrend(kind, dv, dp, hours)
}

/**
 * Compass bearing (degrees clockwise from north) of a movement direction,
 * Chinese (西北偏西) or English (WNW). Null when unknown or stationary.
 */
fun directionToBearing(raw: String): Float? {
    val t = raw.trim().uppercase()
    if (t.isEmpty()) return null
    ENGLISH_BEARINGS[t]?.let { return it }
    CHINESE_BEARINGS[raw.trim()]?.let { return it }
    return null
}

private val ENGLISH_BEARINGS = mapOf(
    "N" to 0f, "NNE" to 22.5f, "NE" to 45f, "ENE" to 67.5f, "E" to 90f, "ESE" to 112.5f,
    "SE" to 135f, "SSE" to 157.5f, "S" to 180f, "SSW" to 202.5f, "SW" to 225f, "WSW" to 247.5f,
    "W" to 270f, "WNW" to 292.5f, "NW" to 315f, "NNW" to 337.5f
)

private val CHINESE_BEARINGS = mapOf(
    "北" to 0f, "北东北" to 22.5f, "北偏东" to 22.5f, "东北偏北" to 22.5f, "东北" to 45f,
    "东东北" to 67.5f, "东北偏东" to 67.5f, "东" to 90f, "东东南" to 112.5f, "东南偏东" to 112.5f,
    "东南" to 135f, "南东南" to 157.5f, "东南偏南" to 157.5f, "南" to 180f, "南西南" to 202.5f,
    "西南偏南" to 202.5f, "西南" to 225f, "西西南" to 247.5f, "西南偏西" to 247.5f, "西" to 270f,
    "西西北" to 292.5f, "西北偏西" to 292.5f, "西北" to 315f, "北西北" to 337.5f, "西北偏北" to 337.5f
)

/** 「已生成 3 天 5 小时」; null without a start time. */
fun Typhoon.lifetimeLabel(nowMs: Long): String? {
    val start = parseFlexibleDateTime(startTime)
        ?: points.firstNotNullOfOrNull { parseFlexibleDateTime(it.time) }
        ?: return null
    val end = if (status == "active") nowMs else (points.lastOrNull()?.let { parseFlexibleDateTime(it.time) } ?: nowMs)
    val hours = ((end - start) / 3_600_000.0).roundToInt().coerceAtLeast(0)
    val days = hours / 24
    val rest = hours % 24
    val span = when {
        days == 0 -> "$rest 小时"
        rest == 0 -> "$days 天"
        else -> "$days 天 $rest 小时"
    }
    return if (status == "active") "已生成 $span" else "共持续 $span"
}
