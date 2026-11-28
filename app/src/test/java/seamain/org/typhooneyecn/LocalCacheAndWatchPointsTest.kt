package seamain.org.typhooneyecn

import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import seamain.org.typhooneyecn.data.local.TyphoonLocalDataSource
import seamain.org.typhooneyecn.data.repository.DefaultWarningRepository
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.TyphoonPoint
import seamain.org.typhooneyecn.domain.model.UserLocation
import seamain.org.typhooneyecn.ui.legal.LegalDocument
import seamain.org.typhooneyecn.ui.legal.inventory
import seamain.org.typhooneyecn.ui.legal.sections
import seamain.org.typhooneyecn.ui.util.AmapBasemap
import java.io.File

class LocalCacheAndWatchPointsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val storm = Typhoon(
        id = "202609",
        name = "巴威",
        englishName = "BAVI",
        status = "active",
        points = listOf(TyphoonPoint("2026-07-10 14:00:00", 23.456, 126.789, 940, 48, "15", radius7 = "380|350|320|360")),
        forecastPoints = listOf(TyphoonPoint("2026-07-11 14:00:00", 26.6, 122.7, 955, 42, "14"))
    )

    @Test
    fun `json cache round-trips, upserts and orders newest first`() = runTest {
        var clock = 1_000L
        val file = File(tmp.root, "cache/typhoons.json")
        val cache = TyphoonLocalDataSource(file, now = { clock })

        cache.replaceAll(listOf(storm))
        assertEquals(listOf(storm), cache.getAll())
        assertEquals(1_000L, cache.getCachedAtMs("202609"))

        clock = 2_000L
        val other = storm.copy(id = "202610", name = "美莎克")
        cache.upsert(other)
        assertEquals(listOf("202610", "202609"), cache.getAll().map { it.id })
        assertEquals(2_000L, cache.latestCachedAtMs())

        // A fresh instance reads what the first one wrote.
        assertEquals(other, TyphoonLocalDataSource(file).getById("202610"))

        cache.clear()
        assertTrue(cache.getAll().isEmpty())
        assertNull(cache.getById("202609"))
    }

    @Test
    fun `corrupt cache file reads as empty instead of crashing`() = runTest {
        val file = tmp.newFile("typhoons.json").apply { writeText("{not json") }
        assertTrue(TyphoonLocalDataSource(file).getAll().isEmpty())
    }

    @Test
    fun `user position is rounded to two decimals and replaces the coastal fan-out`() {
        val me = UserLocation(latitude = 30.27456, longitude = 120.15519)
        val points = DefaultWarningRepository.buildWatchPoints(listOf(storm), me)
        assertEquals(Triple(30.27, 120.16, "所在地"), points.first())
        assertEquals(2, points.size)
        assertEquals(23.46 to 126.79, points[1].first to points[1].second)
    }

    @Test
    fun `without location only storm centres and coastal cities are queried`() {
        val points = DefaultWarningRepository.buildWatchPoints(listOf(storm), userLocation = null)
        assertTrue(points.none { it.third == "所在地" })
        assertTrue(points.any { it.third == "深圳" })
    }

    @Test
    fun `amap style is valid json with gcj tiles in both themes`() {
        for (dark in listOf(false, true)) {
            val style = JSONObject(AmapBasemap.styleJson(dark))
            val tiles = style.getJSONObject("sources").getJSONObject("amap").getJSONArray("tiles")
            assertEquals(4, tiles.length())
            assertTrue(tiles.getString(0).startsWith("https://webrd01.is.autonavi.com/"))
        }
    }

    @Test
    fun `every compliance document has content and the sharing list names each service`() {
        LegalDocument.entries.forEach { doc -> assertTrue(doc.title, doc.sections().isNotEmpty()) }
        val shared = LegalDocument.ThirdPartySharing.inventory().joinToString { it.title }
        listOf("聚合数据", "和风天气", "高德").forEach { assertTrue(it, shared.contains(it)) }
        assertTrue(LegalDocument.CollectedInfo.inventory().any { it.title.startsWith("位置信息") })
    }
}
