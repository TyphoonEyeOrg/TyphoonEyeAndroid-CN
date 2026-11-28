package seamain.org.typhooneyecn.ui.weather

import android.content.Context
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.isActive
import kotlin.math.exp
import kotlin.math.sin

/**
 * HyperOS 天气式动态背景：实时渲染 [WeatherSimulation]。
 *
 * - The scene eases toward [scene] (so data refreshes and page swipes blend instead of cutting).
 * - Rain follows the phone's gravity sensor, like the system weather app.
 * - Pauses when the screen is not resumed; draws one still frame when animations are
 *   turned off in system settings (accessibility: reduce motion).
 */
@Composable
fun WeatherBackground(
    scene: WeatherScene,
    modifier: Modifier = Modifier,
    animate: Boolean = true
) {
    val sim = remember { WeatherSimulation() }
    val paints = remember { WeatherPaints() }
    val target by rememberUpdatedState(scene)
    val rendered = remember { arrayOf(scene) }
    val density = LocalDensity.current.density
    val reduceMotion = rememberReduceMotion()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val running = animate && !reduceMotion && !LocalInspectionMode.current &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val tilt = rememberGravityTilt(enabled = running)
    var frame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(running) {
        while (sim.width == 0f) withFrameNanos { }
        if (!running) {
            // Still frame: settle the scene and let particles spread out once.
            rendered[0] = target
            repeat(45) { sim.step(1f / 30f, rendered[0], 0f) }
            frame++
            return@LaunchedEffect
        }
        var last = 0L
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 60f else (now - last) / 1_000_000_000f
                last = now
                rendered[0] = lerpScene(rendered[0], target, 1f - exp(-dt * 3.5f))
                sim.step(dt, rendered[0], tilt.value)
                frame = now
            }
        }
    }

    Canvas(
        modifier
            .fillMaxSize()
            .onSizeChanged { sim.resize(it.width.toFloat(), it.height.toFloat(), density) }
    ) {
        @Suppress("UNUSED_EXPRESSION") frame // invalidate the draw phase every frame
        drawWeather(sim, rendered[0], paints)
    }
}

/** Static sky gradient for small surfaces (typhoon list cards); no particles. */
fun skyBrush(scene: WeatherScene): Brush {
    val (top, bottom) = skyColors(scene)
    return Brush.verticalGradient(listOf(top, bottom))
}

private class WeatherPaints {
    val rain = Array(WeatherSimulation.RAIN_LAYERS) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    }
    val rainBuffer = FloatArray(WeatherSimulation.MAX_RAIN * 4)
    val boltGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    val boltCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
}

private val RAIN_ALPHA = floatArrayOf(0.20f, 0.30f, 0.42f)
private val RAIN_WIDTH_DP = floatArrayOf(0.8f, 1.15f, 1.7f)

private fun DrawScope.drawWeather(sim: WeatherSimulation, scene: WeatherScene, paints: WeatherPaints) {
    val w = size.width
    val h = size.height
    val d = sim.density
    val (top, bottom) = skyColors(scene)
    drawRect(Brush.verticalGradient(listOf(top, bottom)))

    val clearness = (1f - scene.cloudCover * (0.4f + 0.8f * scene.cloudDarkness)).coerceIn(0f, 1f)

    // Stars on clear nights.
    val starAlpha = ((1f - scene.daylight) * clearness * 1.3f).coerceIn(0f, 1f)
    if (starAlpha > 0.02f) {
        for (i in 0 until WeatherSimulation.STARS) {
            val a = starAlpha * (0.55f + 0.45f * sin(sim.time * 1.3f + sim.starPhase[i]))
            drawCircle(Color.White.copy(alpha = a), sim.starSize[i], Offset(sim.starX[i], sim.starY[i]))
        }
    }

    // Sun by day, moon by night, both hidden behind a storm deck.
    val bodyCenter = Offset(w * 0.8f, h * 0.11f)
    val sunAlpha = (scene.daylight * clearness).coerceIn(0f, 1f)
    if (sunAlpha > 0.03f) {
        val warm = lerp(Color(0xFFFFF4D6), Color(0xFFFFB374), scene.dusk)
        drawCircle(
            Brush.radialGradient(
                0f to warm.copy(alpha = 0.9f * sunAlpha),
                0.12f to warm.copy(alpha = 0.55f * sunAlpha),
                1f to Color.Transparent,
                center = bodyCenter,
                radius = w * 0.55f
            ),
            radius = w * 0.55f,
            center = bodyCenter
        )
    }
    val moonAlpha = ((1f - scene.daylight) * clearness).coerceIn(0f, 1f)
    if (moonAlpha > 0.03f) {
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFDDE6F5).copy(alpha = 0.35f * moonAlpha),
                1f to Color.Transparent,
                center = bodyCenter,
                radius = 90f * d
            ),
            radius = 90f * d,
            center = bodyCenter
        )
        drawCircle(Color(0xFFF1F4FA).copy(alpha = 0.9f * moonAlpha), 17f * d, bodyCenter)
        drawCircle(lerp(top, bottom, 0.15f).copy(alpha = 0.95f * moonAlpha), 15f * d, bodyCenter + Offset(8f * d, -5f * d))
    }

    // Overcast deck behind the individual clouds.
    val cloudBase = lerp(
        lerp(Color(0xFF39404B), Color(0xFF15181D), scene.cloudDarkness),
        lerp(Color(0xFFF4F6F8), Color(0xFF8E97A2), scene.cloudDarkness),
        scene.daylight
    )
    val deck = ((scene.cloudCover - 0.5f) * 1.4f).coerceIn(0f, 0.85f)
    if (deck > 0f) {
        drawRect(
            Brush.verticalGradient(
                0f to cloudBase.copy(alpha = deck),
                0.55f to cloudBase.copy(alpha = deck * 0.35f),
                1f to Color.Transparent
            )
        )
    }

    val rainColor = lerp(Color(0xFFAFC0D6), Color.White, scene.daylight)
    for (layer in 0 until WeatherSimulation.CLOUD_LAYERS) {
        drawCloudLayer(sim, scene, layer, cloudBase)
        drawRainLayer(sim, layer, paints, rainColor)
    }

    // Lightning: glow + core of the bolt, then the whole-sky flash.
    sim.bolt?.let { segments ->
        val a = sim.boltAlpha.coerceIn(0f, 1f)
        drawIntoCanvas { canvas ->
            paints.boltGlow.color = Color(0xFFD9E2FF).copy(alpha = 0.35f * a).toArgb()
            paints.boltGlow.strokeWidth = 7f * d
            canvas.nativeCanvas.drawLines(segments, paints.boltGlow)
            paints.boltCore.color = Color.White.copy(alpha = a).toArgb()
            paints.boltCore.strokeWidth = 1.8f * d
            canvas.nativeCanvas.drawLines(segments, paints.boltCore)
        }
    }
    if (sim.flash > 0.01f) {
        drawRect(Color(0xFFE8EEFF).copy(alpha = (sim.flash * (0.22f + 0.2f * (1f - scene.daylight))).coerceIn(0f, 0.5f)))
    }

    // Mist / sea spray along the bottom.
    if (scene.mist > 0.01f) {
        val mistColor = lerp(Color(0xFF39414D), Color(0xFFCAD2DB), scene.daylight)
        drawRect(
            Brush.verticalGradient(
                0.45f to Color.Transparent,
                1f to mistColor.copy(alpha = scene.mist * 0.6f)
            )
        )
    }

    drawGlassDrops(sim)
}

private fun DrawScope.drawCloudLayer(sim: WeatherSimulation, scene: WeatherScene, layer: Int, base: Color) {
    val visibleFraction = 0.3f + 0.7f * scene.cloudCover
    val shade = lerp(base, Color.Black, 0.08f * layer * scene.cloudDarkness)
    val alpha = (0.28f + 0.5f * scene.cloudCover) * (0.75f + 0.12f * layer)
    for (i in 0 until WeatherSimulation.MAX_CLOUDS) {
        if (sim.cloudLayer[i] != layer) continue
        if (i.toFloat() / WeatherSimulation.MAX_CLOUDS >= visibleFraction) continue
        val s = sim.cloudScale[i]
        for (b in 0 until WeatherSimulation.BLOBS) {
            val o = (i * WeatherSimulation.BLOBS + b) * 3
            val center = Offset(sim.cloudX[i] + sim.cloudBlobs[o] * s * 0.5f, sim.cloudY[i] + sim.cloudBlobs[o + 1] * s * 0.5f)
            val r = sim.cloudBlobs[o + 2] * s * 0.55f
            drawCircle(
                Brush.radialGradient(
                    0f to shade.copy(alpha = alpha),
                    0.55f to shade.copy(alpha = alpha * 0.7f),
                    1f to Color.Transparent,
                    center = center,
                    radius = r
                ),
                radius = r,
                center = center
            )
        }
    }
}

private fun DrawScope.drawRainLayer(sim: WeatherSimulation, layer: Int, paints: WeatherPaints, color: Color) {
    val count = sim.activeRain[layer]
    if (count == 0) return
    val start = WeatherSimulation.LAYER_START[layer]
    val buf = paints.rainBuffer
    var n = 0
    for (k in 0 until count) {
        val i = start + k
        val len = sim.rainLen[i]
        val x = sim.rainX[i]
        val y = sim.rainY[i]
        buf[n++] = x
        buf[n++] = y
        buf[n++] = x - sim.slant * len
        buf[n++] = y - len
    }
    val paint = paints.rain[layer]
    paint.color = color.copy(alpha = RAIN_ALPHA[layer]).toArgb()
    paint.strokeWidth = RAIN_WIDTH_DP[layer] * sim.density
    drawIntoCanvas { it.nativeCanvas.drawLines(buf, 0, n, paint) }
}

/** Raindrops clinging to the "window", the big ones sliding down with a wet trail. */
private fun DrawScope.drawGlassDrops(sim: WeatherSimulation) {
    val d = sim.density
    for (i in 0 until WeatherSimulation.MAX_DROPS) {
        val a = sim.dropAlpha[i]
        if (a < 0.02f) continue
        val r = sim.dropR[i]
        val c = Offset(sim.dropX[i], sim.dropY[i])
        if (sim.dropVy[i] > 0f && sim.dropY[i] - sim.dropTrailTop[i] > r) {
            drawLine(
                Color.White.copy(alpha = 0.10f * a),
                Offset(c.x, sim.dropTrailTop[i]),
                Offset(c.x, c.y - r * 0.6f),
                strokeWidth = r * 0.55f
            )
        }
        drawCircle(Color.Black.copy(alpha = 0.10f * a), r * 0.95f, c + Offset(0f, r * 0.22f))
        drawCircle(Color.White.copy(alpha = 0.12f * a), r, c)
        drawCircle(Color.White.copy(alpha = 0.28f * a), r, c, style = Stroke(width = 0.8f * d))
        drawCircle(Color.White.copy(alpha = 0.6f * a), r * 0.26f, c + Offset(-r * 0.35f, -r * 0.38f))
    }
}

/** Honour「关闭动画」in developer / accessibility settings. */
@Composable
private fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Sideways tilt from the gravity sensor, low-pass filtered: -1 when the left edge points
 * down, +1 for the right edge. The sensor is only registered while [enabled].
 */
@Composable
private fun rememberGravityTilt(enabled: Boolean): State<Float> {
    val context = LocalContext.current
    val tilt = remember { mutableFloatStateOf(0f) }
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // values[0] reads +g when the left edge is down; rain should fall toward that edge.
                val raw = (-event.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
                tilt.floatValue += (raw - tilt.floatValue) * 0.15f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (manager != null && sensor != null) {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { manager?.unregisterListener(listener) }
    }
    return tilt
}
