package seamain.org.typhooneyecn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import seamain.org.typhooneyecn.ui.legal.LegalDocument
import seamain.org.typhooneyecn.ui.legal.sections
import seamain.org.typhooneyecn.ui.util.AmapBasemap
import java.io.File

/**
 * 合并进安装包的权限必须在应用内《隐私政策》和 PRIVACY.md 里各有一条说明。
 * 读的是 processDebug/ReleaseManifestForPackage 的产物，不是源清单。
 */
class ManifestPermissionDisclosureTest {

    @Test
    fun `packaged manifests list the same permissions and each one is explained`() {
        val debug = permissions(manifest("debug"))
        // release 清单若已生成则必须与 debug 一致。单测不依赖 processRelease*，
        // 那些任务会带上 checkReleaseStoreListing，未填写上架信息时会失败。
        manifestOrNull("release")?.let { release ->
            assertEquals(debug, permissions(release))
        }

        val removed = listOf(
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.WAKE_LOCK",
            "android.permission.FOREGROUND_SERVICE"
        )
        removed.forEach { name ->
            assertFalse("$name must stay out of the packaged manifest", name in debug)
        }
        assertTrue(
            "foreground-service type permissions are unused",
            debug.none { it.startsWith("android.permission.FOREGROUND_SERVICE") }
        )
        assertTrue(debug.isNotEmpty())

        val disclosure = permissionSection()
        val privacy = root().resolve("PRIVACY.md").readText()
        val missingInApp = debug.filter { name -> disclosure.none { it.contains(name) } }
        val missingInPrivacy = debug.filter { name -> !privacy.contains(name) }
        assertEquals(emptyList<String>(), missingInApp)
        assertEquals(emptyList<String>(), missingInPrivacy)

        debug.forEach { name ->
            val paragraph = disclosure.first { it.contains(name) }
            assertTrue("$name must state why", paragraph.contains("用途"))
            assertTrue("$name must state when", paragraph.contains("使用时机"))
            assertTrue("$name must state whether a runtime prompt is required", paragraph.contains("运行时"))
            val row = privacy.lines().firstOrNull { it.contains(name) }
            assertTrue("$name row missing from PRIVACY.md", row != null && row.contains("运行时"))
        }
    }

    @Test
    fun `map tiles stay on amap https and the map does not turn on location`() {
        val style = AmapBasemap.styleJson(darkTheme = false)
        assertTrue(style.contains("https://webrd01.is.autonavi.com/appmaptile"))
        assertTrue(style.contains("https://webrd04.is.autonavi.com/appmaptile"))
        assertTrue(AmapBasemap.styleJson(darkTheme = true).contains("https://webrd01.is.autonavi.com/appmaptile"))

        val map = source("app/src/main/java/seamain/org/typhooneyecn/ui/components/TyphoonTrackMap.kt")
        assertFalse(map.contains("LocationComponent"))
        assertFalse(map.contains("locationComponent"))
    }

    @Test
    fun `location and background refresh do not depend on the removed permissions`() {
        val location = source("app/src/main/java/seamain/org/typhooneyecn/data/location/LocationProvider.kt")
        assertTrue(location.contains("ACCESS_FINE_LOCATION"))
        assertTrue(location.contains("ACCESS_COARSE_LOCATION"))
        assertFalse(location.contains("requestPermissions"))

        val worker = source("app/src/main/java/seamain/org/typhooneyecn/live/TyphoonLiveUpdateWorker.kt")
        assertTrue(worker.contains("PeriodicWorkRequestBuilder"))
        assertTrue(worker.contains("NetworkType.CONNECTED"))
        assertTrue(worker.contains("privacyConsentVersion < BuildConfig.PRIVACY_POLICY_VERSION"))

        val foregroundCallers = File(root(), "app/src/main").walkTopDown()
            .filter { it.extension == "kt" }
            .filter { file ->
                val text = file.readText()
                text.contains("setExpedited") || text.contains("ForegroundInfo") || text.contains("setForeground(")
            }
            .map { it.name }
            .toList()
        assertEquals(emptyList<String>(), foregroundCallers)
    }

    @Test
    fun `runtime permission prompts exist only after the privacy consent screen`() {
        val requesters = File(root(), "app/src/main").walkTopDown()
            .filter { it.extension == "kt" }
            .filter { file ->
                val text = file.readText()
                text.contains("RequestPermission") ||
                    text.contains("RequestMultiplePermissions") ||
                    text.contains("requestPermissions(")
            }
            .map { it.name }
            .sorted()
            .toList()
        assertEquals(listOf("TyphoonApp.kt"), requesters)

        val main = source("app/src/main/java/seamain/org/typhooneyecn/MainActivity.kt")
        val consentAt = main.indexOf("PrivacyConsentScreen")
        val appAt = main.indexOf("TyphoonApp(")
        assertTrue(consentAt >= 0 && appAt > consentAt)
        assertTrue(main.contains("privacyConsentVersion < BuildConfig.PRIVACY_POLICY_VERSION -> PrivacyConsentScreen"))

        val application = source("app/src/main/java/seamain/org/typhooneyecn/TyphoonEyeApp.kt")
        assertTrue(application.contains("onProcessStart"))
        assertFalse(application.contains("RequestPermission"))
        assertFalse(application.contains("requestPermissions("))

        val disclosure = permissionSection().joinToString("\n")
        assertTrue(disclosure.contains("同意《用户协议》和本政策之前"))
    }

    private fun permissionSection(): List<String> =
        LegalDocument.PrivacyPolicy.sections()
            .first { it.heading == "二、设备权限调用说明" }
            .paragraphs

    private fun permissions(manifest: File): Set<String> {
        val names = PERMISSION.findAll(manifest.readText()).map { it.groupValues[1] }.toSet()
        assertTrue("No uses-permission in ${manifest.path}", names.isNotEmpty())
        return names
    }

    private fun manifest(variant: String): File =
        manifestOrNull(variant) ?: error("Processed manifest not found for $variant")

    private fun manifestOrNull(variant: String): File? {
        val variantCap = variant.replaceFirstChar { it.uppercase() }
        val file = File(
            root(),
            "app/build/intermediates/packaged_manifests/$variant/process${variantCap}ManifestForPackage/AndroidManifest.xml"
        )
        return file.takeIf { it.isFile }
    }

    private fun source(relative: String): String = File(root(), relative).readText()

    private fun root(): File {
        val path = System.getProperty("typhoon.rootDir")
        assertFalse("typhoon.rootDir was not set by the unit-test task", path.isNullOrBlank())
        return File(path!!)
    }

    private companion object {
        val PERMISSION: Regex = Regex("""<uses-permission\b[^>]*android:name="([^"]+)"""")
    }
}
