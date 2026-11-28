package seamain.org.typhooneyecn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import seamain.org.typhooneyecn.data.preferences.PermissionCooldown
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.TyphoonPoint
import seamain.org.typhooneyecn.ui.util.IntensityLevel
import seamain.org.typhooneyecn.ui.util.displayName
import seamain.org.typhooneyecn.ui.util.formatCoordinate
import seamain.org.typhooneyecn.ui.util.formatObservationTime
import seamain.org.typhooneyecn.ui.util.localizeDirection
import seamain.org.typhooneyecn.ui.util.moveLabel
import seamain.org.typhooneyecn.ui.util.parseFlexibleDateTime
import seamain.org.typhooneyecn.ui.util.resolveIntensity
import seamain.org.typhooneyecn.ui.util.serialLabel
import seamain.org.typhooneyecn.ui.util.windForceLabel
import seamain.org.typhooneyecn.ui.util.windForceLevel

class MainlandConventionsTest {

    @Test
    fun `wind force follows GB T 28591 boundaries`() {
        assertEquals(6, windForceLevel(10.8))
        assertEquals(7, windForceLevel(17.1))
        assertEquals(8, windForceLevel(17.2))
        assertEquals(12, windForceLevel(32.7))
        assertEquals(13, windForceLevel(41.4))
        assertEquals(14, windForceLevel(41.5))
        assertEquals(16, windForceLevel(51.0))
        assertEquals(17, windForceLevel(61.2))
        assertEquals(18, windForceLevel(65.0))
        assertEquals("17级以上", windForceLabel(70))
        assertEquals("—", windForceLabel(0))
    }

    @Test
    fun `intensity grades follow GB T 19201`() {
        assertEquals(IntensityLevel.SUPER, resolveIntensity("超强台风"))
        assertEquals(IntensityLevel.STY, resolveIntensity("强台风"))
        assertEquals(IntensityLevel.STS, resolveIntensity("强热带风暴"))
        assertEquals(IntensityLevel.TY, resolveIntensity("台风"))
        assertEquals(IntensityLevel.TS, resolveIntensity("热带风暴"))
        assertEquals(IntensityLevel.TD, resolveIntensity("热带低压"))
        // QWeather type codes
        assertEquals(IntensityLevel.STY, resolveIntensity("", "STY"))
        assertEquals(IntensityLevel.SUPER, resolveIntensity("", "SuperTY"))
        // No label: fall back to Juhe wind force, then to the wind speed
        assertEquals(IntensityLevel.TY, resolveIntensity("", "13"))
        assertEquals(IntensityLevel.STS, resolveIntensity("", "", speedMs = 28))
        assertEquals(IntensityLevel.UNKNOWN, resolveIntensity(""))
    }

    @Test
    fun `serial label reads the yearly number from the tfid`() {
        assertEquals("2026年第9号", storm(id = "202609").serialLabel())
        assertEquals("2026年第12号", storm(id = "202612").serialLabel())
        assertNull(storm(id = "NP_2609").serialLabel())
    }

    @Test
    fun `unnamed depressions fall back to the id`() {
        assertEquals("巴威", storm(name = "巴威").displayName())
        assertEquals("热带低压 20260015", storm(id = "20260015", name = "热带低压", en = "NAMELESS").displayName())
        assertEquals("BAVI", storm(name = "", en = "BAVI").displayName())
    }

    @Test
    fun `directions and coordinates are shown in Chinese`() {
        assertEquals("西北", localizeDirection("NW"))
        assertEquals("西北偏西", localizeDirection("西北偏西"))
        assertEquals("北纬23.4°，东经126.2°", formatCoordinate(23.4, 126.2))
        val p = TyphoonPoint("2026-07-10 14:00:00", 23.4, 126.2, 940, 48, "15", moveDirection = "NW", moveSpeed = "20")
        assertEquals("西北 · 20 公里/小时", p.moveLabel())
    }

    @Test
    fun `zoneless times are Beijing time`() {
        val beijing = parseFlexibleDateTime("2026-07-10 14:00:00")
        val explicit = parseFlexibleDateTime("2026-07-10T14:00+08:00")
        assertEquals(explicit, beijing)
        val now = parseFlexibleDateTime("2026-07-10 20:00:00")!!
        assertEquals("今天 14:00", formatObservationTime("2026-07-10 14:00:00", now))
        assertEquals("昨天 14:00", formatObservationTime("2026-07-09 14:00", now))
    }

    @Test
    fun `permission prompt is not repeated within 48 hours of a refusal`() {
        val deniedAt = 1_000_000L
        assertFalse(PermissionCooldown.inCooldown(0L, deniedAt))
        assertTrue(PermissionCooldown.inCooldown(deniedAt, deniedAt + 47L * 3600_000))
        assertFalse(PermissionCooldown.inCooldown(deniedAt, deniedAt + 48L * 3600_000))
    }

    private fun storm(id: String = "202609", name: String = "巴威", en: String = "BAVI") =
        Typhoon(id = id, name = name, englishName = en, status = "active")
}
