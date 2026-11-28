package seamain.org.typhooneyecn.ui.util

import seamain.org.typhooneyecn.BuildConfig
import java.net.URLEncoder

/**
 * 高德栅格底图（GCJ-02）。
 *
 * 中国大陆境内公开展示的地图须使用经审核的底图（完整国界线、南海诸岛等），
 * 本版本只使用高德瓦片，不再提供 OpenStreetMap 等境外底图。
 * 台风数据为 WGS-84，绘制前统一经 [seamain.org.typhooneyecn.domain.util.CoordTransform] 转换。
 */
object AmapBasemap {

    /** 地图角标与《第三方信息共享清单》使用的署名。 */
    val attribution: String
        get() = buildString {
            append("© 高德地图")
            BuildConfig.MAP_REVIEW_NO.trim().takeIf { it.isNotEmpty() }?.let { append(" 审图号：").append(it) }
        }

    /**
     * MapLibre style JSON. Dark mode inverts the raster (brightness-min > max) and rotates
     * the hue back by 180° so water stays blue: a readable night map without a second tile set.
     */
    fun styleJson(darkTheme: Boolean): String {
        val key = BuildConfig.AMAP_KEY.trim()
        val keyQuery = if (key.isNotEmpty()) "&key=" + URLEncoder.encode(key, Charsets.UTF_8.name()) else ""
        val tiles = (1..4).joinToString(",") { n ->
            "\"https://webrd0$n.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=7&x={x}&y={y}&z={z}$keyQuery\""
        }
        val paint = if (darkTheme) {
            """
            "raster-brightness-min": 0.92,
            "raster-brightness-max": 0.08,
            "raster-hue-rotate": 180,
            "raster-saturation": -0.35,
            "raster-contrast": 0.05
            """.trimIndent()
        } else {
            """
            "raster-saturation": -0.1
            """.trimIndent()
        }
        val background = if (darkTheme) "#0E1116" else "#F2F4F7"
        return """
            {
              "version": 8,
              "name": "TyphoonEye Amap",
              "sources": {
                "amap": {
                  "type": "raster",
                  "tiles": [$tiles],
                  "tileSize": 256,
                  "minzoom": 1,
                  "maxzoom": 18,
                  "attribution": "${attribution.replace("\"", "\\\"")}"
                }
              },
              "layers": [
                { "id": "background", "type": "background", "paint": { "background-color": "$background" } },
                { "id": "amap", "type": "raster", "source": "amap", "paint": { $paint } }
              ]
            }
        """.trimIndent()
    }
}
