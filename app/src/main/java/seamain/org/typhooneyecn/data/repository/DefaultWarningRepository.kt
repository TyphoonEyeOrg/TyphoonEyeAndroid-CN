package seamain.org.typhooneyecn.data.repository

import android.util.Log
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import seamain.org.typhooneyecn.data.api.QWeatherAuthInterceptor
import seamain.org.typhooneyecn.data.api.QWeatherWarningApi
import seamain.org.typhooneyecn.data.model.isTyphoonRelated
import seamain.org.typhooneyecn.data.model.toDomain
import seamain.org.typhooneyecn.domain.model.AlertSeverity
import seamain.org.typhooneyecn.domain.model.AlertSource
import seamain.org.typhooneyecn.domain.model.EmergencyAlert
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.UserLocation
import seamain.org.typhooneyecn.domain.repository.WarningRepository
import seamain.org.typhooneyecn.domain.util.distanceKmFrom
import seamain.org.typhooneyecn.domain.util.roundKm
import seamain.org.typhooneyecn.ui.util.IntensityLevel
import seamain.org.typhooneyecn.ui.util.currentIntensity
import seamain.org.typhooneyecn.ui.util.displayName
import seamain.org.typhooneyecn.ui.util.formatPressure
import seamain.org.typhooneyecn.ui.util.latestPoint
import seamain.org.typhooneyecn.ui.util.windForceLabel
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Official typhoon warning signals (QWeather, sourced from CMA and local meteorological
 * bureaus) plus app-generated intensity reminders, which are clearly labelled as not official.
 *
 * Location: the user's position is only used when location alerts are on, and is
 * rounded to two decimals (~1 km) before it leaves the device.
 */
class DefaultWarningRepository(
    private val warningApi: QWeatherWarningApi,
    private val qWeatherAuth: QWeatherAuthInterceptor
) : WarningRepository {

    override suspend fun fetchTyphoonAlerts(
        activeTyphoons: List<Typhoon>,
        userLocation: UserLocation?
    ): Result<List<EmergencyAlert>> = runCatching {
        val official = if (qWeatherAuth.hasCredentials) {
            fetchOfficialAlerts(activeTyphoons, userLocation)
        } else {
            emptyList()
        }
        val intensity = synthesizeIntensityAlerts(activeTyphoons, userLocation)
        (official + intensity)
            .distinctBy { it.id }
            .sortedWith(compareByDescending<EmergencyAlert> { it.source == AlertSource.Official }.thenByDescending { it.severity.rank })
    }

    private suspend fun fetchOfficialAlerts(
        activeTyphoons: List<Typhoon>,
        userLocation: UserLocation?
    ): List<EmergencyAlert> {
        val points = buildWatchPoints(activeTyphoons, userLocation)
        if (points.isEmpty()) return emptyList()
        return coroutineScope {
            points.map { (lat, lng, label) ->
                async {
                    runCatching {
                        val response = warningApi.getCurrentAlerts(
                            String.format(Locale.US, "%.2f", lat),
                            String.format(Locale.US, "%.2f", lng)
                        )
                        response.alerts.filter { it.isTyphoonRelated() }.map { it.toDomain() }
                    }.onFailure { e ->
                        Log.w(TAG, "Alert fetch failed for $label: ${e.message}")
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten().distinctBy { it.id }
        }
    }

    private fun synthesizeIntensityAlerts(
        activeTyphoons: List<Typhoon>,
        userLocation: UserLocation?
    ): List<EmergencyAlert> = activeTyphoons.mapNotNull { typhoon ->
        val level = typhoon.currentIntensity()
        val last = typhoon.latestPoint()
        val distanceKm = typhoon.distanceKmFrom(userLocation)

        // With a position: only storms nearby (or super typhoons, which matter regionally).
        if (userLocation != null && distanceKm != null) {
            val nearby = distanceKm <= NEARBY_STORM_KM
            if (!nearby && level != IntensityLevel.SUPER) return@mapNotNull null
        }

        val severity = when (level) {
            IntensityLevel.SUPER -> AlertSeverity.Extreme
            IntensityLevel.STY -> AlertSeverity.Severe
            IntensityLevel.TY -> AlertSeverity.Moderate
            else -> if (distanceKm != null && distanceKm <= NEARBY_STORM_KM) AlertSeverity.Minor else return@mapNotNull null
        }
        val color = when (severity) {
            AlertSeverity.Extreme -> "red"
            AlertSeverity.Severe -> "orange"
            AlertSeverity.Moderate -> "yellow"
            else -> "blue"
        }
        val name = typhoon.displayName()
        EmergencyAlert(
            id = "intensity-${typhoon.id}-${level.name}",
            title = if (distanceKm != null) {
                "${level.label}「$name」距您约 ${distanceKm.roundKm()} 公里"
            } else {
                "${level.label}「$name」强度提醒"
            },
            body = buildString {
                append("${level.label}「$name」")
                if (distanceKm != null) append("距您约 ${distanceKm.roundKm()} 公里，") else append("，")
                last?.let {
                    append("中心附近最大风力${windForceLabel(it.speed)}（${it.speed} 米/秒），")
                    append("中心气压 ${formatPressure(it.pressure)}")
                }
                if (typhoon.positionDesc.isNotBlank()) append("。${typhoon.positionDesc}")
                append("。此为台风眼根据台风强度生成的提醒，非官方预警信号。")
            },
            sender = "台风眼",
            eventName = "台风",
            severity = severity,
            colorCode = color,
            source = AlertSource.Intensity,
            relatedTyphoonId = typhoon.id
        )
    }

    /** Sample alerts for demo mode; marked as demo in the title. */
    override fun demoAlerts(): List<EmergencyAlert> = listOf(
        EmergencyAlert(
            id = "demo-typhoon-red-202609",
            title = "【演示】浙江省气象台发布台风红色预警信号",
            body = "受台风「巴威」影响，预计未来 24 小时我省沿海将出现 12～14 级大风，请立即进入应急防御状态。",
            sender = "浙江省气象台（演示）",
            eventName = "台风",
            severity = AlertSeverity.Extreme,
            colorCode = "red",
            issuedTime = "2026-07-10T14:00+08:00",
            instruction = "停止集会、停课、停业（除特殊行业外）；回港避风的船舶要视情况采取积极措施，妥善安排人员留守或者转移到安全地带；加固或者拆除易被风吹动的搭建物，人员切勿随意外出。",
            source = AlertSource.Official,
            relatedTyphoonId = "202609"
        ),
        EmergencyAlert(
            id = "demo-typhoon-orange-202609",
            title = "【演示】福建省气象台发布台风橙色预警信号",
            body = "「巴威」继续向西北方向移动，我省东部海域将出现 10～12 级大风，请加强防范。",
            sender = "福建省气象台（演示）",
            eventName = "台风",
            severity = AlertSeverity.Severe,
            colorCode = "orange",
            issuedTime = "2026-07-10T11:00+08:00",
            instruction = "停止室内外大型集会和高空等户外危险作业；相关水域水上作业和过往船舶应当回港避风，加固港口设施。",
            source = AlertSource.Official,
            relatedTyphoonId = "202609"
        )
    )

    companion object {
        private const val TAG = "WarningRepository"

        /** Intensity reminder radius when the user's position is known. */
        private const val NEARBY_STORM_KM = 800.0

        /** 东南沿海重点城市，用于未开启所在地预警时查询官方信号。 */
        private val COASTAL_WATCHPOINTS = listOf(
            Triple(22.54, 114.06, "深圳"),
            Triple(23.13, 113.26, "广州"),
            Triple(21.27, 110.36, "湛江"),
            Triple(20.03, 110.35, "海口"),
            Triple(24.48, 118.09, "厦门"),
            Triple(26.08, 119.30, "福州"),
            Triple(28.00, 120.65, "温州"),
            Triple(29.87, 121.55, "宁波"),
            Triple(31.23, 121.47, "上海"),
            Triple(36.07, 120.38, "青岛"),
            Triple(22.28, 114.16, "香港"),
            Triple(22.20, 113.55, "澳门"),
            Triple(25.03, 121.57, "台北")
        )

        internal fun buildWatchPoints(
            activeTyphoons: List<Typhoon>,
            userLocation: UserLocation?
        ): List<Triple<Double, Double, String>> {
            val fromStorms = activeTyphoons.mapNotNull { t ->
                val p = t.latestPoint() ?: return@mapNotNull null
                if (p.lat == 0.0 && p.lng == 0.0) return@mapNotNull null
                Triple(p.lat.round2(), p.lng.round2(), t.name)
            }
            if (userLocation != null && userLocation.isValid) {
                val me = Triple(userLocation.latitude.round2(), userLocation.longitude.round2(), "所在地")
                return (listOf(me) + fromStorms).distinctBy { "${it.first}|${it.second}" }
            }
            return (fromStorms + COASTAL_WATCHPOINTS).distinctBy { "${it.first}|${it.second}" }
        }

        private fun Double.round2(): Double = (this * 100).roundToInt() / 100.0
    }
}
