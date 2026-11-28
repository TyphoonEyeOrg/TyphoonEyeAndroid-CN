package seamain.org.typhooneyecn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.TyphoonPoint
import seamain.org.typhooneyecn.ui.util.parseFlexibleDateTime
import seamain.org.typhooneyecn.ui.weather.TrendKind
import seamain.org.typhooneyecn.ui.weather.WeatherScene
import seamain.org.typhooneyecn.ui.weather.WeatherSimulation
import seamain.org.typhooneyecn.ui.weather.computeScene
import seamain.org.typhooneyecn.ui.weather.dailyRanges
import seamain.org.typhooneyecn.ui.weather.directionToBearing
import seamain.org.typhooneyecn.ui.weather.intensityTrend
import seamain.org.typhooneyecn.ui.weather.lerpScene
import seamain.org.typhooneyecn.ui.weather.lifetimeLabel
import seamain.org.typhooneyecn.ui.weather.seriesTimeLabel
import seamain.org.typhooneyecn.ui.weather.solarElevationDeg
import seamain.org.typhooneyecn.ui.weather.windSeries
import kotlin.math.abs

class WeatherSimulationTest {

    private fun ms(text: String) = parseFlexibleDateTime(text)!!

    private fun storm(
        speed: Int,
        strong: String,
        direction: String = "西北",
        status: String = "active",
        lat: Double = 23.4,
        lng: Double = 126.2
    ) = Typhoon(
        id = "202609",
        name = "巴威",
        englishName = "BAVI",
        status = status,
        strong = strong,
        startTime = "2026-07-06 08:00:00",
        points = listOf(
            TyphoonPoint("2026-07-09 14:00:00", 20.6, 129.9, 960, 38, "13", "台风", "西北", "20"),
            TyphoonPoint("2026-07-10 08:00:00", 22.0, 128.0, 950, 42, "14", "强台风", "西北", "20"),
            TyphoonPoint("2026-07-10 14:00:00", lat, lng, 940, speed, "", strong, direction, "20")
        ),
        forecastPoints = listOf(
            TyphoonPoint("2026-07-11 02:00:00", 25.0, 124.4, 945, 45, "14", "强台风"),
            TyphoonPoint("2026-07-11 14:00:00", 26.6, 122.7, 955, 42, "14", "强台风"),
            TyphoonPoint("2026-07-12 14:00:00", 28.6, 120.6, 980, 30, "11", "强热带风暴")
        )
    )

    @Test
    fun `sun is overhead at equinox noon on the equator and below the horizon at midnight`() {
        val noon = ms("2026-03-20T12:00:00Z")
        assertTrue(solarElevationDeg(0.0, 0.0, noon) > 85.0)
        assertTrue(solarElevationDeg(0.0, 180.0, noon) < -80.0)
        // Beijing time 14:00 in July over the western Pacific: daytime.
        assertTrue(solarElevationDeg(23.4, 126.2, ms("2026-07-10 14:00:00")) > 30.0)
        // 02:00 Beijing time: night.
        assertTrue(solarElevationDeg(23.4, 126.2, ms("2026-07-11 02:00:00")) < -20.0)
    }

    @Test
    fun `stronger storms rain harder, blow harder and flash more`() {
        val now = ms("2026-07-10 14:00:00")
        val ts = computeScene(storm(20, "热带风暴"), now)
        val sty = computeScene(storm(48, "强台风"), now)
        val superTy = computeScene(storm(60, "超强台风"), now)
        assertTrue(ts.rain < sty.rain && sty.rain <= superTy.rain)
        assertTrue(ts.wind < sty.wind)
        assertTrue(ts.lightningPerMinute < sty.lightningPerMinute && sty.lightningPerMinute < superTy.lightningPerMinute)
        assertEquals(1f, superTy.rain, 0.001f)
        assertTrue(sty.daylight > 0.9f)
    }

    @Test
    fun `westward storm pushes the rain to the left and eastward to the right`() {
        val now = ms("2026-07-10 14:00:00")
        assertTrue(computeScene(storm(40, "台风", direction = "西"), now).drift < -0.9f)
        assertTrue(computeScene(storm(40, "台风", direction = "东北"), now).drift > 0.5f)
    }

    @Test
    fun `no storm or a dissipated one gives a calm sky`() {
        val now = ms("2026-07-10 14:00:00")
        assertEquals(0f, computeScene(null, now).rain)
        val gone = computeScene(storm(40, "台风", status = "dissipated"), now)
        assertEquals(0f, gone.rain)
        assertEquals(0f, gone.lightningPerMinute)
    }

    @Test
    fun `scenes blend linearly while swiping between pages`() {
        val a = WeatherScene.Calm
        val b = a.copy(rain = 1f, daylight = 0f)
        val mid = lerpScene(a, b, 0.5f)
        assertEquals(0.5f, mid.rain, 1e-6f)
        assertEquals(0.5f, mid.daylight, 1e-6f)
        assertEquals(b, lerpScene(a, b, 2f))
    }

    @Test
    fun `series keeps recent history, marks now and appends the forecast`() {
        val series = storm(48, "强台风").windSeries()
        assertEquals(6, series.size)
        assertEquals(1, series.count { it.isNow })
        assertTrue(series[2].isNow)
        assertTrue(series.drop(3).all { it.forecast })
        assertTrue(series.zipWithNext().all { (x, y) -> x.epochMs < y.epochMs })
        val now = ms("2026-07-10 15:00:00")
        assertEquals("现在", seriesTimeLabel(series[2], now))
        assertEquals("明天02时", seriesTimeLabel(series[3], now))
    }

    @Test
    fun `daily ranges group by Beijing day with min and max wind`() {
        val days = storm(48, "强台风").dailyRanges(ms("2026-07-10 15:00:00"))
        assertEquals(listOf("昨天", "今天", "明天"), days.take(3).map { it.dayLabel })
        val today = days[1]
        assertEquals(42, today.minSpeed)
        assertEquals(48, today.maxSpeed)
        assertTrue(days.last().forecast)
    }

    @Test
    fun `falling pressure over 24 hours reads as strengthening`() {
        val trend = storm(48, "强台风").intensityTrend()
        assertNotNull(trend)
        assertEquals(TrendKind.Strengthening, trend!!.kind)
        assertEquals(-20, trend.deltaPressure)
        assertEquals(24, trend.hours)
    }

    @Test
    fun `movement directions map to compass bearings`() {
        assertEquals(315f, directionToBearing("西北"))
        assertEquals(292.5f, directionToBearing("西北偏西"))
        assertEquals(292.5f, directionToBearing("WNW"))
        assertNull(directionToBearing(""))
        assertNull(directionToBearing("少动"))
    }

    @Test
    fun `lifetime counts from the start time`() {
        assertEquals("已生成 4 天 6 小时", storm(48, "强台风").lifetimeLabel(ms("2026-07-10 14:00:00")))
        assertEquals("共持续 4 天 6 小时", storm(48, "强台风", status = "dissipated").lifetimeLabel(0L))
    }

    @Test
    fun `simulation keeps particles on screen and fires lightning`() {
        val sim = WeatherSimulation(seed = 1)
        sim.resize(1080f, 2400f, 3f)
        val scene = computeScene(storm(60, "超强台风"), ms("2026-07-10 14:00:00"))
        repeat(600) { sim.step(1f / 60f, scene, tilt = 0f) }
        // Heavy rain uses (almost) every drop.
        val drawn = sim.activeRain.sum()
        assertTrue("drawn=$drawn", drawn > WeatherSimulation.MAX_RAIN * 0.8)
        for (layer in 0 until WeatherSimulation.RAIN_LAYERS) {
            val start = WeatherSimulation.LAYER_START[layer]
            for (k in 0 until sim.activeRain[layer]) {
                val y = sim.rainY[start + k]
                assertTrue(y > -2400f && y < 2400f + 200f)
            }
        }
        // Westward storm: rain slants left.
        assertTrue(sim.slant < 0f)
        sim.strike(withBolt = true)
        assertTrue(sim.flash > 0.6f)
        assertNotNull(sim.bolt)
        assertTrue(sim.bolt!!.size % 4 == 0)
    }

    @Test
    fun `tilting the phone bends the rain toward the lower edge`() {
        val calmWind = WeatherScene.Calm.copy(rain = 0.6f, wind = 0f, gust = 0f)
        val left = WeatherSimulation(seed = 2).apply { resize(1000f, 2000f, 3f) }
        val right = WeatherSimulation(seed = 2).apply { resize(1000f, 2000f, 3f) }
        repeat(120) {
            left.step(1f / 60f, calmWind, tilt = -1f)
            right.step(1f / 60f, calmWind, tilt = 1f)
        }
        assertTrue(left.slant < -0.3f)
        assertTrue(right.slant > 0.3f)
        assertTrue(abs(left.slant + right.slant) < 0.05f)
    }
}
