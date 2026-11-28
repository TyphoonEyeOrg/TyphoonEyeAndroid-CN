package seamain.org.typhooneyecn.ui.util

import androidx.compose.ui.graphics.Color
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.TyphoonPoint
import seamain.org.typhooneyecn.domain.model.UserLocation
import seamain.org.typhooneyecn.domain.util.distanceKmFrom
import seamain.org.typhooneyecn.domain.util.roundKm
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * 热带气旋等级，依据国家标准 GB/T 19201-2006《热带气旋等级》。
 * [minWindMs] 为该等级底层中心附近最大平均风速下限（m/s）。
 */
enum class IntensityLevel(
    val label: String,
    val shortLabel: String,
    val rank: Int,
    val minWindMs: Double,
    val forceRange: String
) {
    TD("热带低压", "TD", 1, 10.8, "6–7级"),
    TS("热带风暴", "TS", 2, 17.2, "8–9级"),
    STS("强热带风暴", "STS", 3, 24.5, "10–11级"),
    TY("台风", "TY", 4, 32.7, "12–13级"),
    STY("强台风", "STY", 5, 41.5, "14–15级"),
    SUPER("超强台风", "Super TY", 6, 51.0, "16级及以上"),
    UNKNOWN("未知", "?", 0, 0.0, "—");

    companion object {
        val graded: List<IntensityLevel> = listOf(TD, TS, STS, TY, STY, SUPER)
    }
}

fun resolveIntensity(strong: String, power: String = "", speedMs: Int = 0): IntensityLevel {
    val text = "$strong $power".lowercase(Locale.ROOT)
    return when {
        text.contains("超强") || text.contains("superty") || text.contains("super ty") -> IntensityLevel.SUPER
        text.contains("强台风") || text.contains("sty") -> IntensityLevel.STY
        text.contains("强热带风暴") || text.contains("sts") -> IntensityLevel.STS
        text.contains("台风") || text.trim() == "ty" || text.contains(" ty") -> IntensityLevel.TY
        text.contains("热带风暴") || text.contains("ts") -> IntensityLevel.TS
        text.contains("热带低压") || text.contains("td") -> IntensityLevel.TD
        else -> {
            val force = power.trim().toIntOrNull() ?: speedMs.takeIf { it > 0 }?.let { windForceLevel(it.toDouble()) }
            when {
                force == null -> IntensityLevel.UNKNOWN
                force >= 16 -> IntensityLevel.SUPER
                force >= 14 -> IntensityLevel.STY
                force >= 12 -> IntensityLevel.TY
                force >= 10 -> IntensityLevel.STS
                force >= 8 -> IntensityLevel.TS
                force > 0 -> IntensityLevel.TD
                else -> IntensityLevel.UNKNOWN
            }
        }
    }
}

/**
 * 蒲福风级（GB/T 28591-2012《风力等级》，含 13–17 级扩展）。
 * 输入为 2 分钟平均风速 m/s。
 */
fun windForceLevel(speedMs: Double): Int {
    val upper = doubleArrayOf(
        0.2, 1.5, 3.3, 5.4, 7.9, 10.7, 13.8, 17.1, 20.7, 24.4,
        28.4, 32.6, 36.9, 41.4, 46.1, 50.9, 56.0, 61.2
    )
    upper.forEachIndexed { level, max -> if (speedMs <= max) return level }
    return 18
}

/** 「13级」/「17级以上」 */
fun windForceLabel(speedMs: Int): String {
    if (speedMs <= 0) return "—"
    val level = windForceLevel(speedMs.toDouble())
    return if (level >= 18) "17级以上" else "${level}级"
}

/**
 * 路径点配色沿用中央气象台台风网习惯：
 * 热带低压绿、热带风暴蓝、强热带风暴黄、台风橙、强台风粉紫、超强台风红。
 */
fun intensityColor(level: IntensityLevel): Color = when (level) {
    IntensityLevel.TD -> Color(0xFF2EB85C)
    IntensityLevel.TS -> Color(0xFF2F7BFF)
    IntensityLevel.STS -> Color(0xFFF2B705)
    IntensityLevel.TY -> Color(0xFFFF8A00)
    IntensityLevel.STY -> Color(0xFFE040C8)
    IntensityLevel.SUPER -> Color(0xFFE5322D)
    IntensityLevel.UNKNOWN -> Color(0xFF8E8E93)
}

fun Typhoon.currentIntensity(): IntensityLevel {
    val last = points.lastOrNull()
    return resolveIntensity(strong.ifBlank { last?.strong.orEmpty() }, last?.power.orEmpty(), last?.speed ?: 0)
}

fun TyphoonPoint.intensity(): IntensityLevel = resolveIntensity(strong, power, speed)

fun Typhoon.latestPoint(): TyphoonPoint? = points.lastOrNull()

val Typhoon.isActive: Boolean get() = status == "active"

/** 年份内编号，例如 tfid 202609 → 「第 9 号」；无法识别时返回 null。 */
fun Typhoon.serialLabel(): String? {
    val digits = id.filter { it.isDigit() }
    if (digits.length < 6) return null
    val serial = digits.substring(4).toIntOrNull()?.takeIf { it in 1..99 } ?: return null
    return "${digits.substring(0, 4)}年第${serial}号"
}

/** 中文名；未命名的低压使用编号兜底。 */
fun Typhoon.displayName(): String {
    val cn = name.trim()
    val unnamed = cn.isBlank() || cn in INTENSITY_AS_NAME || cn.equals(id.trim(), ignoreCase = true)
    if (!unnamed) return cn
    val en = englishName.trim().takeUnless { it.isBlank() || it.equals("NAMELESS", ignoreCase = true) }
    if (en != null) return en
    return if (id.isNotBlank()) "热带低压 $id" else "活跃热带气旋"
}

/** 卡片副标题：英文名 · 编号 */
fun Typhoon.listSubtitle(): String {
    val en = englishName.trim()
    val showEnglish = en.isNotBlank() &&
        !en.equals("NAMELESS", ignoreCase = true) &&
        !en.equals(name.trim(), ignoreCase = true) &&
        !en.equals(id.trim(), ignoreCase = true)
    return buildList {
        if (showEnglish) add(en.uppercase(Locale.ROOT))
        serialLabel()?.let(::add) ?: id.takeIf { it.isNotBlank() }?.let(::add)
    }.joinToString(" · ")
}

fun TyphoonPoint.displayIntensity(): String = when {
    strong.isNotBlank() -> resolveIntensity(strong).takeIf { it != IntensityLevel.UNKNOWN }?.label ?: strong.trim()
    power.isNotBlank() -> "${power.trim()}级"
    else -> "—"
}

fun localizeDirection(raw: String): String {
    val t = raw.trim()
    if (t.isBlank()) return ""
    return DIRECTION_ZH[t.uppercase(Locale.ROOT)] ?: t
}

fun TyphoonPoint.moveLabel(): String {
    val dir = localizeDirection(moveDirection)
    val speed = moveSpeed.trim().takeIf { it.isNotBlank() && it != "0" }?.let { s ->
        if (s.contains("km", ignoreCase = true) || s.contains("公里")) s else "$s 公里/小时"
    }
    return listOfNotNull(dir.takeIf { it.isNotBlank() }, speed).joinToString(" · ").ifBlank { "—" }
}

fun formatPressure(hPa: Int): String = if (hPa > 0) "$hPa 百帕" else "—"

fun formatWind(speedMs: Int): String = if (speedMs > 0) "$speedMs 米/秒" else "—"

fun formatCoordinate(lat: Double, lng: Double): String {
    val latDir = if (lat >= 0) "北纬" else "南纬"
    val lngDir = if (lng >= 0) "东经" else "西经"
    return String.format(Locale.ROOT, "%s%.1f°，%s%.1f°", latDir, abs(lat), lngDir, abs(lng))
}

/** 本机位置的展示文本。不解析地名，约 1 公里精度，与发送给和风天气的精度一致。 */
fun UserLocation.coordinateLabel(): String {
    val latDir = if (latitude >= 0) "北纬" else "南纬"
    val lngDir = if (longitude >= 0) "东经" else "西经"
    return String.format(Locale.ROOT, "%s%.2f°，%s%.2f°", latDir, abs(latitude), lngDir, abs(longitude))
}

/** 分享文本：纯文本，便于粘贴到微信等。 */
fun Typhoon.shareText(userLocation: UserLocation? = null): String {
    val last = points.lastOrNull()
    return buildString {
        val title = displayName()
        val en = englishName.trim().takeUnless { it.isBlank() || it.equals("NAMELESS", true) }
        appendLine(if (en != null && en != title) "【台风眼】$title（$en）" else "【台风眼】$title")
        serialLabel()?.let { appendLine("编号：$it") }
        appendLine("强度：${currentIntensity().label}")
        if (positionDesc.isNotBlank()) appendLine("位置：$positionDesc")
        distanceKmFrom(userLocation)?.let { appendLine("距您约 ${it.roundKm()} 公里") }
        if (last != null) {
            appendLine("中心风力：${windForceLabel(last.speed)}（${formatWind(last.speed)}）")
            appendLine("中心气压：${formatPressure(last.pressure)}")
            appendLine("移动：${last.moveLabel()}")
            appendLine("观测时间：${formatObservationTime(last.time)}")
        }
        if (forecastText.isNotBlank()) appendLine("预报：$forecastText")
        append("数据仅供参考，请以中央气象台及当地气象部门发布为准。")
    }
}

private val CHINA_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

/** Accepts Juhe / QWeather forms; zoneless times are Beijing time. */
fun parseFlexibleDateTime(raw: String): Long? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    runCatching { return OffsetDateTime.parse(text).toInstant().toEpochMilli() }
    runCatching { return Instant.parse(text).toEpochMilli() }
    runCatching {
        return OffsetDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mmXXX"))
            .toInstant().toEpochMilli()
    }
    val local = text.replace(Regex("""([+-]\d{2}:?\d{2}|Z)$"""), "")
    for (pattern in LOCAL_PATTERNS) {
        runCatching {
            return LocalDateTime.parse(local, DateTimeFormatter.ofPattern(pattern))
                .atZone(CHINA_ZONE).toInstant().toEpochMilli()
        }
    }
    return null
}

private val LOCAL_PATTERNS = listOf(
    "yyyy-MM-dd HH:mm:ss",
    "yyyy-MM-dd HH:mm",
    "yyyy-MM-dd'T'HH:mm:ss",
    "yyyy-MM-dd'T'HH:mm",
    "yyyy/MM/dd HH:mm:ss",
    "yyyy/MM/dd HH:mm",
    "yyyyMMddHHmm"
)

/** 今天 14:00 / 昨天 14:00 / 7月10日 14:00 / 2025年7月10日 14:00（北京时间）。 */
fun formatObservationTime(raw: String, nowMs: Long = System.currentTimeMillis()): String {
    val epoch = parseFlexibleDateTime(raw) ?: return raw.trim().ifBlank { "—" }
    return formatFriendly(epoch, nowMs)
}

fun formatFriendly(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val dt = Instant.ofEpochMilli(epochMs).atZone(CHINA_ZONE)
    val now = Instant.ofEpochMilli(nowMs).atZone(CHINA_ZONE)
    val clock = dt.format(DateTimeFormatter.ofPattern("HH:mm"))
    return when {
        dt.toLocalDate() == now.toLocalDate() -> "今天 $clock"
        dt.toLocalDate() == now.toLocalDate().minusDays(1) -> "昨天 $clock"
        dt.toLocalDate() == now.toLocalDate().plusDays(1) -> "明天 $clock"
        dt.year == now.year -> dt.format(DateTimeFormatter.ofPattern("M月d日 HH:mm"))
        else -> dt.format(DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm"))
    }
}

/** 「刚刚更新」「5 分钟前更新」「今天 14:00 更新」 */
fun formatDataUpdatedAt(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (epochMs <= 0L) return "—"
    val deltaSec = ((nowMs - epochMs) / 1000L).coerceAtLeast(0L)
    return when {
        deltaSec < 45L -> "刚刚更新"
        deltaSec < 3600L -> "${(deltaSec / 60L).coerceAtLeast(1L)} 分钟前更新"
        else -> "${formatFriendly(epochMs, nowMs)} 更新"
    }
}

private val INTENSITY_AS_NAME = setOf(
    "热带低压", "热带风暴", "强热带风暴", "台风", "强台风", "超强台风", "热带扰动"
)

private val DIRECTION_ZH = mapOf(
    "N" to "北", "S" to "南", "E" to "东", "W" to "西",
    "NE" to "东北", "NW" to "西北", "SE" to "东南", "SW" to "西南",
    "NNE" to "北东北", "NNW" to "北西北", "ENE" to "东东北", "ESE" to "东东南",
    "SSE" to "南东南", "SSW" to "南西南", "WSW" to "西西南", "WNW" to "西西北"
)
