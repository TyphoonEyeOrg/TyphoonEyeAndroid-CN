package seamain.org.typhooneyecn.ui.weather

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.ui.util.IntensityLevel
import seamain.org.typhooneyecn.ui.util.currentIntensity
import seamain.org.typhooneyecn.ui.util.latestPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Parameters of the simulated sky (天气模拟演算的输出). Every field is normalised so two
 * scenes can be blended while the user swipes between storms.
 */
data class WeatherScene(
    /** Rain density, 0 = none, 1 = torrential. */
    val rain: Float,
    /** Steady wind drive: rain slant and cloud speed. */
    val wind: Float,
    /** Gust variability on top of [wind]. */
    val gust: Float,
    /** -1 = wind blows to the left of the screen, +1 = to the right. */
    val drift: Float,
    val cloudCover: Float,
    /** 0 = white cumulus, 1 = near-black storm deck. */
    val cloudDarkness: Float,
    /** Lightning strikes per minute. */
    val lightningPerMinute: Float,
    /** Low mist / spray near the bottom of the screen. */
    val mist: Float,
    /** 0 = night, 1 = full day (from the sun's elevation at the storm centre). */
    val daylight: Float,
    /** Golden-hour tint, peaks around sunrise / sunset. */
    val dusk: Float
) {
    companion object {
        val Calm = WeatherScene(
            rain = 0f, wind = 0.1f, gust = 0.05f, drift = -1f, cloudCover = 0.25f, cloudDarkness = 0.05f,
            lightningPerMinute = 0f, mist = 0f, daylight = 1f, dusk = 0f
        )
    }
}

fun lerpScene(a: WeatherScene, b: WeatherScene, t: Float): WeatherScene {
    val f = t.coerceIn(0f, 1f)
    fun l(x: Float, y: Float) = x + (y - x) * f
    return WeatherScene(
        rain = l(a.rain, b.rain),
        wind = l(a.wind, b.wind),
        gust = l(a.gust, b.gust),
        drift = l(a.drift, b.drift),
        cloudCover = l(a.cloudCover, b.cloudCover),
        cloudDarkness = l(a.cloudDarkness, b.cloudDarkness),
        lightningPerMinute = l(a.lightningPerMinute, b.lightningPerMinute),
        mist = l(a.mist, b.mist),
        daylight = l(a.daylight, b.daylight),
        dusk = l(a.dusk, b.dusk)
    )
}

/** Default sky position when there is no storm: the South China coast. */
private const val CALM_LAT = 23.0
private const val CALM_LNG = 116.0

/**
 * 演算：把台风实况转换为天空参数。
 *
 * - 中心最大风速 → 雨量、雨丝倾斜、云速、阵风（按 10.8–55 m/s 归一化，热带低压起步即有雨）。
 * - 强度等级 → 雷暴频率（眼墙对流越强，闪电越密）。
 * - 移动方向的东西分量 → 风向（向西移动的台风，画面中雨丝向左飘）。
 * - 台风中心的太阳高度角 → 昼夜与晨昏色调。
 * - 已停编或无台风 → 晴朗或少云的平静天空。
 */
fun computeScene(typhoon: Typhoon?, nowMs: Long): WeatherScene {
    val last = typhoon?.latestPoint()
    val lat = last?.lat?.takeIf { it != 0.0 } ?: CALM_LAT
    val lng = last?.lng?.takeIf { it != 0.0 } ?: CALM_LNG
    val elevation = solarElevationDeg(lat, lng, nowMs)
    val daylight = smoothstep(-8.0, 8.0, elevation).toFloat()
    val dusk = (1.0 - abs(elevation - 1.0) / 9.0).coerceIn(0.0, 1.0).toFloat()

    if (typhoon == null || typhoon.status != "active" || last == null) {
        return WeatherScene.Calm.copy(
            cloudCover = if (typhoon == null) 0.25f else 0.45f,
            daylight = daylight,
            dusk = dusk
        )
    }

    val level = typhoon.currentIntensity()
    val speed = last.speed.takeIf { it > 0 }?.toDouble() ?: level.minWindMs
    val s = ((speed - 10.8) / (55.0 - 10.8)).coerceIn(0.0, 1.0).toFloat()
    val bearing = directionToBearing(last.moveDirection)
    val drift = bearing?.let { sin(it / 180.0 * PI).toFloat() }
        ?.let { if (abs(it) < 0.2f) -0.4f else it }  // due north/south: a gentle default slant
        ?: -1f

    return WeatherScene(
        rain = 0.35f + 0.65f * s,
        wind = 0.25f + 0.75f * s,
        gust = 0.2f + 0.8f * s * s,
        drift = drift.coerceIn(-1f, 1f),
        cloudCover = 0.75f + 0.25f * s,
        cloudDarkness = 0.35f + 0.55f * s,
        lightningPerMinute = when (level) {
            IntensityLevel.TD -> 0f
            IntensityLevel.TS -> 1f
            IntensityLevel.STS -> 2f
            IntensityLevel.TY -> 4f
            IntensityLevel.STY -> 6f
            IntensityLevel.SUPER -> 9f
            IntensityLevel.UNKNOWN -> 1f
        },
        mist = 0.15f + 0.45f * s,
        daylight = daylight,
        dusk = dusk
    )
}

/**
 * Sun elevation above the horizon in degrees (NOAA low-precision algorithm, ±1°),
 * enough to tell day, golden hour and night apart at the storm centre.
 */
fun solarElevationDeg(latDeg: Double, lngDeg: Double, epochMs: Long): Double {
    val n = epochMs / 86_400_000.0 + 2_440_587.5 - 2_451_545.0
    val meanLongitude = (280.460 + 0.9856474 * n).mod(360.0)
    val meanAnomaly = Math.toRadians((357.528 + 0.9856003 * n).mod(360.0))
    val eclipticLongitude = Math.toRadians(meanLongitude + 1.915 * sin(meanAnomaly) + 0.020 * sin(2 * meanAnomaly))
    val obliquity = Math.toRadians(23.439 - 0.0000004 * n)
    val declination = asin(sin(obliquity) * sin(eclipticLongitude))
    val rightAscension = atan2(cos(obliquity) * sin(eclipticLongitude), cos(eclipticLongitude))
    val gmstHours = (18.697374558 + 24.06570982441908 * n).mod(24.0)
    val hourAngle = Math.toRadians(gmstHours * 15.0 + lngDeg) - rightAscension
    val lat = Math.toRadians(latDeg)
    val sinElevation = sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(hourAngle)
    return Math.toDegrees(asin(sinElevation.coerceIn(-1.0, 1.0)))
}

private fun smoothstep(edge0: Double, edge1: Double, x: Double): Double {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
    return t * t * (3 - 2 * t)
}

/** Top / bottom sky colours for a scene: clear day, golden hour, night, darkened by the storm deck. */
fun skyColors(scene: WeatherScene): Pair<Color, Color> {
    val dayTop = Color(0xFF2E78D6)
    val dayBottom = Color(0xFF8CC4F2)
    val duskTop = Color(0xFF34477A)
    val duskBottom = Color(0xFFE59A6B)
    val nightTop = Color(0xFF070E1E)
    val nightBottom = Color(0xFF1F3152)
    val stormDayTop = Color(0xFF3A4350)
    val stormDayBottom = Color(0xFF7C8693)
    val stormNightTop = Color(0xFF07090C)
    val stormNightBottom = Color(0xFF20262E)

    var top = lerp(nightTop, dayTop, scene.daylight)
    var bottom = lerp(nightBottom, dayBottom, scene.daylight)
    top = lerp(top, duskTop, scene.dusk * 0.6f)
    bottom = lerp(bottom, duskBottom, scene.dusk * 0.75f)

    val stormTop = lerp(stormNightTop, stormDayTop, scene.daylight)
    val stormBottom = lerp(stormNightBottom, stormDayBottom, scene.daylight)
    val overcast = (scene.cloudDarkness * scene.cloudCover).coerceIn(0f, 1f)
    return lerp(top, stormTop, overcast) to lerp(bottom, stormBottom, overcast * 0.9f)
}
