package seamain.org.typhooneyecn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import seamain.org.typhooneyecn.domain.model.UserLocation
import seamain.org.typhooneyecn.ui.legal.GRAVITY_SENSOR_NOTICE
import seamain.org.typhooneyecn.ui.legal.LegalDocument
import seamain.org.typhooneyecn.ui.legal.inventory
import seamain.org.typhooneyecn.ui.legal.sections
import seamain.org.typhooneyecn.ui.util.coordinateLabel
import java.io.File

class PrivacyComplianceTest {

    @Test
    fun `gravity sensor notice matches PRIVACY md and the in-app policy`() {
        val policy = LegalDocument.PrivacyPolicy.sections().joinToString("\n") { section ->
            section.paragraphs.joinToString("\n")
        }
        val collected = LegalDocument.CollectedInfo.inventory()
            .joinToString("\n") { item -> item.title + item.fields.joinToString { it.second } }
        val summary = readRepo("PRIVACY.md", "../PRIVACY.md")

        assertTrue(policy.contains(GRAVITY_SENSOR_NOTICE))
        assertTrue(collected.contains(GRAVITY_SENSOR_NOTICE))
        assertTrue(summary.contains(GRAVITY_SENSOR_NOTICE))
        assertTrue(policy.contains("加速度"))
        assertTrue(collected.contains("加速度"))
    }

    @Test
    fun `privacy copy says coordinates are not reverse geocoded`() {
        val policy = LegalDocument.PrivacyPolicy.sections().joinToString("\n") { section ->
            section.paragraphs.joinToString("\n")
        }
        val sharingIntro = LegalDocument.ThirdPartySharing.sections().joinToString("\n") { section ->
            section.paragraphs.joinToString("\n")
        }
        val summary = readRepo("PRIVACY.md", "../PRIVACY.md")
        val titles = LegalDocument.ThirdPartySharing.inventory().map { it.title }

        assertTrue(policy.contains("不进行逆地理编码"))
        assertTrue(sharingIntro.contains("不进行逆地理编码"))
        assertTrue(summary.contains("不进行逆地理编码"))
        assertTrue(titles.none { it.contains("Geocoder") || it.contains("Google") })
        assertTrue(policy.contains("界面只显示坐标与距离"))
    }

    @Test
    fun `location is shown as coordinates rather than a place name`() {
        assertEquals("北纬30.25°，东经120.50°", UserLocation(30.25, 120.5).coordinateLabel())
        assertEquals("南纬1.50°，西经10.00°", UserLocation(-1.5, -10.0).coordinateLabel())
    }

    @Test
    fun `manifest removes the default WorkManager initializer`() {
        val manifest = readRepo(
            "src/main/AndroidManifest.xml",
            "app/src/main/AndroidManifest.xml"
        )
        val marker = "androidx.work.WorkManagerInitializer"
        val index = manifest.indexOf(marker)
        assertTrue(index >= 0)
        val window = manifest.substring(index, minOf(manifest.length, index + 160))
        assertTrue(window.contains("tools:node=\"remove\""))
    }

    @Test
    fun `sources do not call Geocoder`() {
        val root = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val text = file.readText()
                text.contains("import android.location.Geocoder") ||
                    text.contains("Geocoder(") ||
                    text.contains("getFromLocation")
            }
            .map { it.invariantSeparatorsPath }
            .toList()
        assertEquals(emptyList<String>(), offenders)
    }

    private fun readRepo(vararg candidates: String): String {
        val file = candidates.map { File(it) }.firstOrNull { it.isFile }
            ?: error("none of ${candidates.toList()} exists (cwd=${File(".").absolutePath})")
        return file.readText()
    }
}
