package seamain.org.typhooneyecn.ui

import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.TyphoonPoint
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Bundled sample storms for previewing the UI without data-source keys.
 * Times are generated relative to now so the demo always looks current.
 */
object DemoData {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun typhoons(now: ZonedDateTime = ZonedDateTime.now(zone)): List<Typhoon> {
        val base = now.truncatedTo(ChronoUnit.HOURS).minusHours((now.hour % 3).toLong())
        fun t(hours: Long) = base.plusHours(hours).format(fmt)
        val year = base.year

        return listOf(
            Typhoon(
                id = "${year}09",
                name = "巴威",
                englishName = "BAVI",
                status = "active",
                strong = "强台风",
                positionDesc = "距离浙江省温州市东南方向约 620 公里的洋面上",
                forecastText = "「巴威」将以每小时 20 公里左右的速度向西北方向移动，强度维持或略有加强，" +
                    "逐渐向浙江南部到福建北部沿海靠近。",
                startTime = t(-120),
                endTime = t(0),
                points = listOf(
                    TyphoonPoint(t(-120), 13.1, 141.6, 1000, 18, "8", "热带风暴", "西北", "18"),
                    TyphoonPoint(t(-96), 14.6, 139.0, 990, 23, "9", "热带风暴", "西北偏西", "20"),
                    TyphoonPoint(t(-72), 16.0, 136.4, 975, 30, "11", "强热带风暴", "西北偏西", "22"),
                    TyphoonPoint(t(-48), 17.8, 133.5, 960, 38, "13", "台风", "西北", "22"),
                    TyphoonPoint(t(-24), 20.6, 129.9, 945, 45, "14", "强台风", "西北", "20"),
                    TyphoonPoint(
                        time = t(0),
                        lat = 23.4,
                        lng = 126.2,
                        pressure = 940,
                        speed = 48,
                        power = "15",
                        strong = "强台风",
                        moveDirection = "西北",
                        moveSpeed = "20",
                        radius7 = "380|350|320|360",
                        radius10 = "160|150|130|150",
                        radius12 = "70|60|50|60"
                    )
                ),
                forecastPoints = listOf(
                    TyphoonPoint(t(12), 25.0, 124.4, 945, 45, "14", "强台风"),
                    TyphoonPoint(t(24), 26.6, 122.7, 955, 42, "14", "强台风"),
                    TyphoonPoint(t(48), 28.6, 120.6, 980, 30, "11", "强热带风暴"),
                    TyphoonPoint(t(72), 30.4, 119.1, 995, 18, "8", "热带风暴")
                )
            ),
            Typhoon(
                id = "${year}10",
                name = "美莎克",
                englishName = "MAYSAK",
                status = "active",
                strong = "热带风暴",
                positionDesc = "位于菲律宾以东洋面上",
                forecastText = "「美莎克」将以每小时 15 公里左右的速度向西北偏西方向移动，强度逐渐加强。",
                startTime = t(-36),
                endTime = t(0),
                points = listOf(
                    TyphoonPoint(t(-36), 10.6, 138.9, 1002, 15, "7", "热带低压", "西北偏西", "15"),
                    TyphoonPoint(t(-24), 11.2, 137.6, 998, 18, "8", "热带风暴", "西北偏西", "15"),
                    TyphoonPoint(
                        time = t(0),
                        lat = 12.5,
                        lng = 135.2,
                        pressure = 995,
                        speed = 20,
                        power = "8",
                        strong = "热带风暴",
                        moveDirection = "西北偏西",
                        moveSpeed = "15",
                        radius7 = "180|160|150|170"
                    )
                ),
                forecastPoints = listOf(
                    TyphoonPoint(t(24), 13.8, 132.8, 985, 25, "10", "强热带风暴"),
                    TyphoonPoint(t(48), 15.4, 130.1, 970, 33, "12", "台风")
                )
            ),
            Typhoon(
                id = "${year}05",
                name = "海高斯",
                englishName = "HIGOS",
                status = "dissipated",
                strong = "热带低压",
                startTime = t(-24 * 20),
                endTime = t(-24 * 16),
                points = listOf(
                    TyphoonPoint(t(-24 * 18), 18.6, 116.8, 985, 28, "10", "强热带风暴", "西北", "20"),
                    TyphoonPoint(t(-24 * 17), 21.3, 113.9, 990, 23, "9", "热带风暴", "西北", "18"),
                    TyphoonPoint(t(-24 * 16), 22.9, 111.6, 1000, 13, "6", "热带低压", "西北", "15")
                )
            )
        )
    }
}
