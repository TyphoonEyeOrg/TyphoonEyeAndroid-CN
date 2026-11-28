package seamain.org.typhooneyecn.ui.components

import android.graphics.Color as AndroidColor
import android.os.Build
import android.util.Log
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import seamain.org.typhooneyecn.domain.model.TyphoonPoint
import seamain.org.typhooneyecn.domain.model.UserLocation
import seamain.org.typhooneyecn.domain.util.CoordTransform
import seamain.org.typhooneyecn.ui.theme.UserLocationColor
import seamain.org.typhooneyecn.ui.theme.Wind10Color
import seamain.org.typhooneyecn.ui.theme.Wind12Color
import seamain.org.typhooneyecn.ui.theme.Wind7Color
import seamain.org.typhooneyecn.ui.theme.isDarkTheme
import seamain.org.typhooneyecn.ui.util.AmapBasemap
import seamain.org.typhooneyecn.ui.util.CameraFit
import seamain.org.typhooneyecn.ui.util.GeoPoint
import seamain.org.typhooneyecn.ui.util.WindRadiiKm
import seamain.org.typhooneyecn.ui.util.computeCameraFit
import seamain.org.typhooneyecn.ui.util.intensity
import seamain.org.typhooneyecn.ui.util.intensityColor
import seamain.org.typhooneyecn.ui.util.trackReferenceLng
import seamain.org.typhooneyecn.ui.util.unwrapLng
import seamain.org.typhooneyecn.ui.util.unwrapRing
import seamain.org.typhooneyecn.ui.util.unwrapTrack
import seamain.org.typhooneyecn.ui.util.windCircleRing
import seamain.org.typhooneyecn.ui.util.windRadii10
import seamain.org.typhooneyecn.ui.util.windRadii12
import seamain.org.typhooneyecn.ui.util.windRadii7
import seamain.org.typhooneyecn.ui.util.zoomForSpan
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val TAG = "TyphoonTrackMap"
private const val STYLE_TIMEOUT_MS = 9_000L

private const val SOURCE_HISTORY = "ty-history"
private const val SOURCE_FORECAST = "ty-forecast"
private const val SOURCE_POINTS = "ty-points"
private const val SOURCE_WIND7 = "ty-wind-7"
private const val SOURCE_WIND10 = "ty-wind-10"
private const val SOURCE_WIND12 = "ty-wind-12"
private const val SOURCE_USER = "ty-user"
private const val SOURCE_USER_LINK = "ty-user-link"
private const val LAYER_HISTORY = "ty-history-layer"
private const val LAYER_FORECAST = "ty-forecast-layer"
private const val LAYER_POINTS = "ty-points-layer"
private const val LAYER_CURRENT_HALO = "ty-current-halo"
private const val LAYER_CURRENT = "ty-current-layer"
private const val LAYER_USER_LINK = "ty-user-link-layer"
private const val LAYER_USER = "ty-user-layer"

private val ALL_LAYERS = listOf(
    LAYER_USER, LAYER_USER_LINK, LAYER_CURRENT, LAYER_CURRENT_HALO, LAYER_POINTS,
    LAYER_FORECAST, LAYER_HISTORY,
    "$SOURCE_WIND12-line", "$SOURCE_WIND12-fill",
    "$SOURCE_WIND10-line", "$SOURCE_WIND10-fill",
    "$SOURCE_WIND7-line", "$SOURCE_WIND7-fill"
)
private val ALL_SOURCES = listOf(
    SOURCE_USER, SOURCE_USER_LINK, SOURCE_HISTORY, SOURCE_FORECAST, SOURCE_POINTS,
    SOURCE_WIND7, SOURCE_WIND10, SOURCE_WIND12
)

private fun isRobolectricRuntime(): Boolean = Build.FINGERPRINT.lowercase().contains("robolectric")

/**
 * Interactive typhoon track on the Amap basemap (MapLibre renderer).
 * Falls back to the schematic [TrackCanvas] in previews or when the basemap cannot load.
 *
 * Lifecycle note: MapView must not receive onStart/onResume before it is attached.
 */
@Composable
fun TyphoonTrackMap(
    history: List<TyphoonPoint>,
    forecast: List<TyphoonPoint>,
    modifier: Modifier = Modifier,
    historyLineColor: Color,
    forecastColor: Color,
    userLocation: UserLocation? = null,
    interactive: Boolean = true
) {
    var useFallback by remember { mutableStateOf(false) }
    if (LocalInspectionMode.current || isRobolectricRuntime() || useFallback) {
        Box(modifier) {
            TrackCanvas(
                history = history,
                forecast = forecast,
                historyColor = historyLineColor,
                forecastColor = forecastColor,
                modifier = Modifier.fillMaxSize().padding(12.dp)
            )
            if (useFallback) {
                MapBadge(
                    text = "底图加载失败，已显示示意图",
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                )
            }
        }
        return
    }

    val dark = isDarkTheme
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapReady by remember(dark) { mutableStateOf(false) }
    val mapViewRef = remember { mutableStateOf<MapView?>(null) }
    val mapRef = remember { mutableStateOf<MapLibreMap?>(null) }
    val styleRef = remember { mutableStateOf<Style?>(null) }
    val historyHex = historyLineColor.toHexRgb()
    val forecastHex = forecastColor.toHexRgb()
    val currentHistory by rememberUpdatedState(history)
    val currentForecast by rememberUpdatedState(forecast)
    val currentUser by rememberUpdatedState(userLocation)
    val userKey = userLocation?.let { "${it.latitude},${it.longitude}" }.orEmpty()

    LaunchedEffect(history, forecast, historyHex, forecastHex, mapReady, userKey) {
        val style = styleRef.value ?: return@LaunchedEffect
        val map = mapRef.value ?: return@LaunchedEffect
        if (!mapReady) return@LaunchedEffect
        runCatching {
            applyTrackLayers(style, history, forecast, historyHex, forecastHex, userLocation)
            fitCamera(map, history, forecast, userLocation)
        }.onFailure { Log.e(TAG, "Failed to refresh track layers", it) }
    }

    LaunchedEffect(dark) {
        kotlinx.coroutines.delay(STYLE_TIMEOUT_MS)
        if (!mapReady) {
            Log.w(TAG, "Amap style not ready after ${STYLE_TIMEOUT_MS}ms, using schematic")
            useFallback = true
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val mapView = mapViewRef.value ?: return@LifecycleEventObserver
            if (!mapView.isAttachedToWindow) return@LifecycleEventObserver
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_START -> mapView.onStart()
                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                    Lifecycle.Event.ON_STOP -> mapView.onStop()
                    else -> Unit
                }
            }.onFailure { Log.e(TAG, "MapView lifecycle error: $event", it) }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapViewRef.value?.let { mv ->
                runCatching {
                    if (mv.isAttachedToWindow) {
                        mv.onPause()
                        mv.onStop()
                    }
                    mv.onDestroy()
                }.onFailure { Log.e(TAG, "MapView destroy error", it) }
            }
            mapViewRef.value = null
            mapRef.value = null
            styleRef.value = null
        }
    }

    Box(modifier.background(MiuixTheme.colorScheme.surfaceContainerHigh)) {
        key(dark) {
            AndroidView(
                factory = { ctx ->
                    runCatching { MapLibre.getInstance(ctx.applicationContext) }
                        .onFailure { Log.e(TAG, "MapLibre init failed", it) }
                    MapView(ctx).apply {
                        mapViewRef.value = this
                        onCreate(null)
                        if (interactive) {
                            // Let the map own the gesture while a finger is down inside it.
                            setOnTouchListener { v, event ->
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                                        v.parent?.requestDisallowInterceptTouchEvent(true)
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                        v.parent?.requestDisallowInterceptTouchEvent(false)
                                }
                                false
                            }
                        }
                        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                            override fun onViewAttachedToWindow(v: View) {
                                runCatching { onStart(); onResume() }
                                    .onFailure { useFallback = true }
                            }

                            override fun onViewDetachedFromWindow(v: View) {
                                runCatching { onPause(); onStop() }
                            }
                        })
                        getMapAsync { map ->
                            mapRef.value = map
                            map.uiSettings.apply {
                                isLogoEnabled = false
                                isAttributionEnabled = false
                                isCompassEnabled = interactive
                                isRotateGesturesEnabled = false
                                isTiltGesturesEnabled = false
                                setAllGesturesEnabled(interactive)
                                isRotateGesturesEnabled = false
                                isTiltGesturesEnabled = false
                            }
                            map.setMinZoomPreference(2.0)
                            map.setMaxZoomPreference(12.0)
                            map.setStyle(Style.Builder().fromJson(AmapBasemap.styleJson(dark))) { style ->
                                try {
                                    styleRef.value = style
                                    applyTrackLayers(style, currentHistory, currentForecast, historyHex, forecastHex, currentUser)
                                    fitCamera(map, currentHistory, currentForecast, currentUser)
                                    post { mapReady = true }
                                } catch (e: Exception) {
                                    Log.e(TAG, "Failed to draw track layers", e)
                                    post { useFallback = true }
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (!mapReady) {
            InfiniteProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        MapBadge(
            text = AmapBasemap.attribution,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
        )
    }
}

@Composable
fun MapBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        fontSize = 10.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
    )
}

private fun applyTrackLayers(
    style: Style,
    history: List<TyphoonPoint>,
    forecast: List<TyphoonPoint>,
    historyHex: String,
    forecastHex: String,
    userLocation: UserLocation?
) {
    ALL_LAYERS.forEach { runCatching { style.removeLayer(it) } }
    ALL_SOURCES.forEach { runCatching { style.removeSource(it) } }

    // GCJ-02 first, then unwrap every coordinate against the current position (antimeridian).
    val mappedHistory = history.map { gcj(it.lng, it.lat) }
    val mappedForecast = forecast.map { gcj(it.lng, it.lat) }
    val refLng = trackReferenceLng(mappedHistory, mappedForecast)
    val drawHistory = unwrapTrack(mappedHistory, refLng)
    val drawForecast = unwrapTrack(mappedForecast, refLng)

    history.lastOrNull()?.let { current ->
        addWindCircle(style, SOURCE_WIND7, current, current.windRadii7(), Wind7Color, 0.16f, refLng)
        addWindCircle(style, SOURCE_WIND10, current, current.windRadii10(), Wind10Color, 0.20f, refLng)
        addWindCircle(style, SOURCE_WIND12, current, current.windRadii12(), Wind12Color, 0.26f, refLng)
    }

    if (drawHistory.size >= 2) {
        style.addSource(GeoJsonSource(SOURCE_HISTORY, lineString(drawHistory)))
        style.addLayer(
            LineLayer(LAYER_HISTORY, SOURCE_HISTORY).withProperties(
                PropertyFactory.lineColor(historyHex),
                PropertyFactory.lineWidth(2.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineOpacity(0.9f)
            )
        )
    }

    val forecastLine = buildList {
        if (drawHistory.isNotEmpty() && drawForecast.isNotEmpty()) add(drawHistory.last())
        addAll(drawForecast)
    }
    if (forecastLine.size >= 2) {
        style.addSource(GeoJsonSource(SOURCE_FORECAST, lineString(forecastLine)))
        style.addLayer(
            LineLayer(LAYER_FORECAST, SOURCE_FORECAST).withProperties(
                PropertyFactory.lineColor(forecastHex),
                PropertyFactory.lineWidth(2.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineDasharray(arrayOf(2f, 1.6f)),
                PropertyFactory.lineOpacity(0.95f)
            )
        )
    }

    val features = ArrayList<Feature>()
    history.forEachIndexed { index, point ->
        val p = drawHistory[index]
        features += Feature.fromGeometry(Point.fromLngLat(p.lng, p.lat)).apply {
            addBooleanProperty("current", index == history.lastIndex)
            addBooleanProperty("forecast", false)
            addStringProperty("color", intensityColor(point.intensity()).toHexRgb())
        }
    }
    forecast.forEachIndexed { index, point ->
        val p = drawForecast[index]
        features += Feature.fromGeometry(Point.fromLngLat(p.lng, p.lat)).apply {
            addBooleanProperty("current", false)
            addBooleanProperty("forecast", true)
            addStringProperty("color", intensityColor(point.intensity()).toHexRgb())
        }
    }
    if (features.isNotEmpty()) {
        style.addSource(GeoJsonSource(SOURCE_POINTS, FeatureCollection.fromFeatures(features)))
        style.addLayer(
            CircleLayer(LAYER_POINTS, SOURCE_POINTS)
                .withFilter(Expression.neq(Expression.get("current"), Expression.literal(true)))
                .withProperties(
                    PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                    PropertyFactory.circleRadius(
                        Expression.switchCase(Expression.get("forecast"), Expression.literal(3.5f), Expression.literal(4.5f))
                    ),
                    PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
                    PropertyFactory.circleStrokeWidth(1.2f)
                )
        )
        style.addLayer(
            CircleLayer(LAYER_CURRENT_HALO, SOURCE_POINTS)
                .withFilter(Expression.eq(Expression.get("current"), Expression.literal(true)))
                .withProperties(
                    PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                    PropertyFactory.circleRadius(16f),
                    PropertyFactory.circleOpacity(0.25f)
                )
        )
        style.addLayer(
            CircleLayer(LAYER_CURRENT, SOURCE_POINTS)
                .withFilter(Expression.eq(Expression.get("current"), Expression.literal(true)))
                .withProperties(
                    PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                    PropertyFactory.circleRadius(8f),
                    PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
                    PropertyFactory.circleStrokeWidth(2.5f)
                )
        )
    }

    val user = userLocation?.takeIf { it.isValid } ?: return
    val mapped = gcj(user.longitude, user.latitude)
    val uLng = refLng?.let { unwrapLng(mapped.lng, it) } ?: mapped.lng
    val userHex = UserLocationColor.toHexRgb()
    drawHistory.lastOrNull()?.let { storm ->
        style.addSource(
            GeoJsonSource(
                SOURCE_USER_LINK,
                LineString.fromLngLats(listOf(Point.fromLngLat(uLng, mapped.lat), Point.fromLngLat(storm.lng, storm.lat)))
            )
        )
        style.addLayer(
            LineLayer(LAYER_USER_LINK, SOURCE_USER_LINK).withProperties(
                PropertyFactory.lineColor(userHex),
                PropertyFactory.lineWidth(1.6f),
                PropertyFactory.lineDasharray(arrayOf(1f, 1.5f)),
                PropertyFactory.lineOpacity(0.85f)
            )
        )
    }
    style.addSource(GeoJsonSource(SOURCE_USER, Feature.fromGeometry(Point.fromLngLat(uLng, mapped.lat))))
    style.addLayer(
        CircleLayer(LAYER_USER, SOURCE_USER).withProperties(
            PropertyFactory.circleColor(userHex),
            PropertyFactory.circleRadius(6.5f),
            PropertyFactory.circleStrokeColor(AndroidColor.WHITE),
            PropertyFactory.circleStrokeWidth(2.5f)
        )
    )
}

private fun addWindCircle(
    style: Style,
    sourceId: String,
    center: TyphoonPoint,
    radii: WindRadiiKm?,
    color: Color,
    fillOpacity: Float,
    refLng: Double?
) {
    if (radii == null || !radii.hasAny) return
    val ring = windCircleRing(center.lat, center.lng, radii)
    if (ring.size < 4) return
    val mapped = ring.map { (lat, lng) -> gcj(lng, lat).let { it.lat to it.lng } }
    val coords = unwrapRing(mapped, refLng).map { (lat, lng) -> Point.fromLngLat(lng, lat) }
    style.addSource(GeoJsonSource(sourceId, Polygon.fromLngLats(listOf(coords))))
    val hex = color.toHexRgb()
    style.addLayer(
        FillLayer("$sourceId-fill", sourceId).withProperties(
            PropertyFactory.fillColor(hex),
            PropertyFactory.fillOpacity(fillOpacity)
        )
    )
    style.addLayer(
        LineLayer("$sourceId-line", sourceId).withProperties(
            PropertyFactory.lineColor(hex),
            PropertyFactory.lineWidth(1.4f),
            PropertyFactory.lineOpacity(0.85f)
        )
    )
}

private fun fitCamera(
    map: MapLibreMap,
    history: List<TyphoonPoint>,
    forecast: List<TyphoonPoint>,
    userLocation: UserLocation?
) {
    val track = (history + forecast)
        .filter { it.lat in -90.0..90.0 && it.lng in -180.0..180.0 }
        .map { gcj(it.lng, it.lat) }
    val currentPoint = history.lastOrNull()?.takeIf { it.lat in -90.0..90.0 && it.lng in -180.0..180.0 }
    val windKm = currentPoint?.let { p ->
        listOfNotNull(p.windRadii7()?.maxKm, p.windRadii10()?.maxKm, p.windRadii12()?.maxKm).maxOrNull()
    } ?: 0.0
    val user = userLocation?.takeIf { it.isValid }?.let { gcj(it.longitude, it.latitude) }

    when (val fit = computeCameraFit(track, currentPoint?.let { gcj(it.lng, it.lat) }, windKm, user) ?: return) {
        is CameraFit.Center -> map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(fit.lat, fit.lng), fit.zoom))
        is CameraFit.Bounds -> runCatching {
            map.moveCamera(
                CameraUpdateFactory.newLatLngBounds(LatLngBounds.from(fit.north, fit.east, fit.south, fit.west), 64)
            )
        }.onFailure {
            map.moveCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(fit.centerLat, fit.centerLng), zoomForSpan(fit.lngSpan, fit.latSpan))
            )
        }
    }
}

private fun gcj(lng: Double, lat: Double): GeoPoint =
    CoordTransform.wgs84ToGcj02(lng, lat).let { GeoPoint(it.lat, it.lng) }

private fun lineString(points: List<GeoPoint>): LineString =
    LineString.fromLngLats(points.map { Point.fromLngLat(it.lng, it.lat) })

private fun Color.toHexRgb(): String = String.format("#%06X", 0xFFFFFF and toArgb())
