package seamain.org.typhooneyecn.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import seamain.org.typhooneyecn.domain.model.TyphoonPoint
import seamain.org.typhooneyecn.ui.theme.Wind10Color
import seamain.org.typhooneyecn.ui.theme.Wind12Color
import seamain.org.typhooneyecn.ui.theme.Wind7Color
import seamain.org.typhooneyecn.ui.util.WindRadiiKm
import seamain.org.typhooneyecn.ui.util.intensity
import seamain.org.typhooneyecn.ui.util.intensityColor
import seamain.org.typhooneyecn.ui.util.unwrapLng
import seamain.org.typhooneyecn.ui.util.windCircleRing
import seamain.org.typhooneyecn.ui.util.windRadii10
import seamain.org.typhooneyecn.ui.util.windRadii12
import seamain.org.typhooneyecn.ui.util.windRadii7

/**
 * Schematic track without a basemap (no coastlines or borders are drawn), used in previews,
 * on the home cards and when the Amap basemap cannot load.
 */
@Composable
fun TrackCanvas(
    history: List<TyphoonPoint>,
    forecast: List<TyphoonPoint>,
    modifier: Modifier = Modifier,
    historyColor: Color,
    forecastColor: Color,
    showWindCircles: Boolean = true
) {
    val all = history + forecast
    if (all.isEmpty()) return

    Canvas(modifier = modifier) {
        val pad = 10f
        val current = history.lastOrNull()
        val rings = buildList {
            if (showWindCircles && current != null) {
                current.windRadii7()?.let { add(Wind7Color to it) }
                current.windRadii10()?.let { add(Wind10Color to it) }
                current.windRadii12()?.let { add(Wind12Color to it) }
            }
        }
        val refLng = (history.lastOrNull() ?: forecast.firstOrNull())?.lng
        fun lngOf(lng: Double): Double = refLng?.let { unwrapLng(lng, it) } ?: lng

        var minLat = all.minOf { it.lat }
        var maxLat = all.maxOf { it.lat }
        var minLng = all.minOf { lngOf(it.lng) }
        var maxLng = all.maxOf { lngOf(it.lng) }
        if (current != null) {
            rings.forEach { (_, radii) ->
                windCircleRing(current.lat, current.lng, radii, stepsPerQuadrant = 8).forEach { (lat, lng) ->
                    minLat = minOf(minLat, lat)
                    maxLat = maxOf(maxLat, lat)
                    minLng = minOf(minLng, lngOf(lng))
                    maxLng = maxOf(maxLng, lngOf(lng))
                }
            }
        }
        // Keep the aspect ratio so the track is not distorted.
        var latSpan = (maxLat - minLat).coerceAtLeast(0.5)
        var lngSpan = (maxLng - minLng).coerceAtLeast(0.5)
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        if (lngSpan / latSpan > w / h) {
            val newLat = lngSpan * h / w
            minLat -= (newLat - latSpan) / 2
            latSpan = newLat
        } else {
            val newLng = latSpan * w / h
            minLng -= (newLng - lngSpan) / 2
            lngSpan = newLng
        }
        val top = minLat + latSpan

        fun project(lat: Double, lng: Double) = Offset(
            pad + ((lngOf(lng) - minLng) / lngSpan * w).toFloat(),
            pad + ((top - lat) / latSpan * h).toFloat()
        )

        fun drawWind(radii: WindRadiiKm, color: Color) {
            val c = current ?: return
            val ring = windCircleRing(c.lat, c.lng, radii)
            if (ring.size < 3) return
            val path = Path()
            ring.forEachIndexed { i, (lat, lng) ->
                val p = project(lat, lng)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, color.copy(alpha = 0.18f))
            drawPath(path, color.copy(alpha = 0.8f), style = Stroke(width = 2f))
        }
        rings.forEach { (color, radii) -> drawWind(radii, color) }

        fun polyline(points: List<TyphoonPoint>, color: Color, dashed: Boolean) {
            if (points.size < 2) return
            val path = Path()
            points.forEachIndexed { i, pt ->
                val p = project(pt.lat, pt.lng)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(
                path,
                color,
                style = Stroke(
                    width = 4f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null
                )
            )
        }
        polyline(history, historyColor, dashed = false)
        polyline(listOfNotNull(history.lastOrNull()) + forecast, forecastColor, dashed = true)

        history.forEachIndexed { index, point ->
            val o = project(point.lat, point.lng)
            val c = intensityColor(point.intensity())
            if (index == history.lastIndex) {
                drawCircle(c.copy(alpha = 0.25f), radius = 18f, center = o)
                drawCircle(Color.White, radius = 10f, center = o)
                drawCircle(c, radius = 7.5f, center = o)
            } else {
                drawCircle(c, radius = 4.5f, center = o)
            }
        }
        forecast.forEach { point ->
            val o = project(point.lat, point.lng)
            drawCircle(Color.White, radius = 5f, center = o)
            drawCircle(intensityColor(point.intensity()), radius = 3.5f, center = o)
        }
    }
}
