package seamain.org.typhooneyecn.ui.weather

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * 天气模拟引擎（与渲染分离，便于测试）。
 *
 * State lives in flat arrays so a frame allocates nothing. [step] advances the world by
 * `dt` seconds under the current [WeatherScene]; the renderer only reads the arrays.
 *
 * Layers, back to front: stars → sun / moon → far clouds → far rain → near clouds →
 * near rain → lightning → mist → raindrops on the glass.
 */
class WeatherSimulation(seed: Int = 20260925) {

    private val rnd = Random(seed)

    var width = 0f
        private set
    var height = 0f
        private set
    /** Pixels per dp, so sizes look the same on every screen. */
    var density = 1f
        private set

    /** Seconds since start; drives twinkle and gust oscillation. */
    var time = 0f
        private set

    // ---- Rain: three depth layers, index ranges [layerStart[k], layerStart[k+1]) ----
    val rainX = FloatArray(MAX_RAIN)
    val rainY = FloatArray(MAX_RAIN)
    val rainLen = FloatArray(MAX_RAIN)
    val rainSpeed = FloatArray(MAX_RAIN)
    /** Current horizontal / vertical velocity ratio shared by all drops (rain slant). */
    var slant = 0f
        private set
    /** Number of drops drawn per layer this frame (density follows the scene). */
    val activeRain = IntArray(RAIN_LAYERS)

    // ---- Clouds ----
    val cloudX = FloatArray(MAX_CLOUDS)
    val cloudY = FloatArray(MAX_CLOUDS)
    val cloudScale = FloatArray(MAX_CLOUDS)
    val cloudLayer = IntArray(MAX_CLOUDS)
    /** Per cloud: BLOBS × (dx, dy, r) relative to the cloud's unit size. */
    val cloudBlobs = FloatArray(MAX_CLOUDS * BLOBS * 3)

    // ---- Stars ----
    val starX = FloatArray(STARS)
    val starY = FloatArray(STARS)
    val starSize = FloatArray(STARS)
    val starPhase = FloatArray(STARS)

    // ---- Raindrops on the glass ----
    val dropX = FloatArray(MAX_DROPS)
    val dropY = FloatArray(MAX_DROPS)
    val dropR = FloatArray(MAX_DROPS)
    val dropAlpha = FloatArray(MAX_DROPS)
    val dropVy = FloatArray(MAX_DROPS)
    /** Y where a sliding drop started, for its trail. */
    val dropTrailTop = FloatArray(MAX_DROPS)
    private val dropAge = FloatArray(MAX_DROPS)
    private val dropLife = FloatArray(MAX_DROPS)
    var activeDrops = 0
        private set

    // ---- Lightning ----
    /** Whole-sky flash brightness 0..1. */
    var flash = 0f
        private set
    /** Bolt polyline as x0,y0,x1,y1,… segment pairs (main channel then branches); null when none. */
    var bolt: FloatArray? = null
        private set
    var boltAlpha = 0f
        private set
    private var secondFlashIn = -1f

    /** Smoothed gust value applied on top of the steady wind. */
    var gustNow = 0f
        private set

    private var initialised = false

    fun resize(w: Float, h: Float, density: Float) {
        if (w <= 0f || h <= 0f) return
        val changed = w != width || h != height
        width = w
        height = h
        this.density = density
        if (!initialised || changed) seed()
    }

    private fun seed() {
        initialised = true
        for (i in 0 until MAX_RAIN) respawnRain(i, anywhere = true)
        for (i in 0 until MAX_CLOUDS) seedCloud(i, anywhere = true)
        for (i in 0 until STARS) {
            starX[i] = rnd.nextFloat() * width
            starY[i] = rnd.nextFloat() * height * 0.6f
            starSize[i] = (0.6f + rnd.nextFloat() * 1.4f) * density
            starPhase[i] = rnd.nextFloat() * 2f * PI.toFloat()
        }
        for (i in 0 until MAX_DROPS) respawnDrop(i, fresh = true)
    }

    private fun layerOf(index: Int): Int = when {
        index < LAYER_START[1] -> 0
        index < LAYER_START[2] -> 1
        else -> 2
    }

    private fun respawnRain(i: Int, anywhere: Boolean) {
        val layer = layerOf(i)
        val depth = (layer + 1) / RAIN_LAYERS.toFloat()           // 1/3 far … 1 near
        // Spawn wide enough that slanted rain still covers the screen.
        val margin = width * 0.6f
        rainX[i] = -margin + rnd.nextFloat() * (width + margin * 2)
        rainY[i] = if (anywhere) rnd.nextFloat() * height else -rnd.nextFloat() * height * 0.3f
        rainLen[i] = (10f + 22f * depth + rnd.nextFloat() * 10f) * density
        rainSpeed[i] = (420f + 520f * depth + rnd.nextFloat() * 160f) * density
    }

    private fun seedCloud(i: Int, anywhere: Boolean) {
        val layer = i % CLOUD_LAYERS
        cloudLayer[i] = layer
        val scale = width * (0.32f + 0.12f * layer + rnd.nextFloat() * 0.18f)
        cloudScale[i] = scale
        cloudX[i] = if (anywhere) -scale + rnd.nextFloat() * (width + scale * 2) else width + scale
        cloudY[i] = height * (0.02f + 0.10f * layer + rnd.nextFloat() * 0.16f)
        for (b in 0 until BLOBS) {
            val o = (i * BLOBS + b) * 3
            val along = b / (BLOBS - 1f) - 0.5f
            cloudBlobs[o] = along * 1.4f + (rnd.nextFloat() - 0.5f) * 0.2f
            cloudBlobs[o + 1] = (rnd.nextFloat() - 0.5f) * 0.22f - (0.25f - along * along) * 0.4f
            cloudBlobs[o + 2] = 0.30f + rnd.nextFloat() * 0.25f + (0.25f - along * along) * 0.5f
        }
    }

    private fun respawnDrop(i: Int, fresh: Boolean) {
        dropX[i] = rnd.nextFloat() * width
        dropY[i] = rnd.nextFloat() * height
        dropR[i] = (2.5f + rnd.nextFloat() * rnd.nextFloat() * 7f) * density
        dropAlpha[i] = 0f
        dropVy[i] = 0f
        dropTrailTop[i] = dropY[i]
        dropAge[i] = if (fresh) -rnd.nextFloat() * 6f else 0f
        dropLife[i] = 3f + rnd.nextFloat() * 6f
    }

    /**
     * Advance the world.
     * @param tilt device tilt, -1 (left edge down) … +1; rain follows gravity like on HyperOS.
     */
    fun step(dtRaw: Float, scene: WeatherScene, tilt: Float = 0f) {
        if (!initialised) return
        val dt = dtRaw.coerceIn(0f, 0.05f)
        time += dt

        // Gusts: two incommensurate sines, smoothed so the slant breathes instead of jittering.
        val targetGust = scene.gust * (0.55f * sin(time * 0.71f) + 0.3f * sin(time * 1.93f + 1.3f) + 0.15f * sin(time * 4.1f))
        gustNow += (targetGust - gustNow) * min(1f, dt * 3f)
        val windDrive = (scene.wind * 0.55f + gustNow * 0.35f) * scene.drift
        val targetSlant = (windDrive + tilt * 0.45f).coerceIn(-1.2f, 1.2f)
        slant += (targetSlant - slant) * min(1f, dt * 4f)

        stepRain(dt, scene)
        stepClouds(dt, scene, windDrive)
        stepDrops(dt, scene, tilt)
        stepLightning(dt, scene)
    }

    private fun stepRain(dt: Float, scene: WeatherScene) {
        for (layer in 0 until RAIN_LAYERS) {
            val start = LAYER_START[layer]
            val count = LAYER_START[layer + 1] - start
            // Near layer fills up last so light rain looks distant and sparse.
            val weight = when (layer) { 0 -> 1f; 1 -> 0.85f; else -> 0.65f }
            activeRain[layer] = (count * (scene.rain * weight).coerceIn(0f, 1f)).toInt()
            val speedBoost = 0.75f + 0.5f * scene.rain
            for (k in 0 until activeRain[layer]) {
                val i = start + k
                val vy = rainSpeed[i] * speedBoost
                rainY[i] += vy * dt
                rainX[i] += vy * slant * dt
                if (rainY[i] - rainLen[i] > height || rainX[i] < -width * 0.7f || rainX[i] > width * 1.7f) {
                    respawnRain(i, anywhere = false)
                }
            }
        }
    }

    private fun stepClouds(dt: Float, scene: WeatherScene, windDrive: Float) {
        val base = (6f + 70f * scene.wind) * density
        val dir = if (windDrive == 0f) -1f else windDrive / kotlin.math.abs(windDrive)
        for (i in 0 until MAX_CLOUDS) {
            val parallax = 0.5f + 0.5f * cloudLayer[i]
            cloudX[i] += dir * base * parallax * dt
            val s = cloudScale[i]
            if (cloudX[i] > width + s * 1.2f) {
                seedCloud(i, anywhere = false)
                cloudX[i] = -s * 1.1f
            } else if (cloudX[i] < -s * 1.2f) {
                seedCloud(i, anywhere = false)
                cloudX[i] = width + s * 1.1f
            }
        }
    }

    private fun stepDrops(dt: Float, scene: WeatherScene, tilt: Float) {
        activeDrops = (MAX_DROPS * ((scene.rain - 0.3f) / 0.7f)).toInt().coerceIn(0, MAX_DROPS)
        for (i in 0 until MAX_DROPS) {
            if (i >= activeDrops) {
                dropAlpha[i] = max(0f, dropAlpha[i] - dt * 1.5f)
                continue
            }
            dropAge[i] += dt
            if (dropAge[i] < 0f) continue
            val fadeIn = min(1f, dropAge[i] / 0.6f)
            val fadeOut = min(1f, (dropLife[i] - dropAge[i]) / 0.8f)
            dropAlpha[i] = max(0f, min(fadeIn, fadeOut))
            // Big drops overcome surface tension and slide, accelerating; small ones just sit.
            if (dropVy[i] == 0f && dropR[i] > 6f * density && rnd.nextFloat() < dt * 0.25f) {
                dropVy[i] = 20f * density
                dropTrailTop[i] = dropY[i]
            }
            if (dropVy[i] > 0f) {
                dropVy[i] = min(dropVy[i] + 140f * density * dt, 260f * density)
                dropY[i] += dropVy[i] * dt
                dropX[i] += (sin(time * 9f + i) * 6f + tilt * 40f) * density * dt
                dropAge[i] = min(dropAge[i], dropLife[i] - 0.8f)  // stay visible while sliding
            }
            if (dropAge[i] >= dropLife[i] || dropY[i] - dropR[i] > height) respawnDrop(i, fresh = false)
        }
    }

    private fun stepLightning(dt: Float, scene: WeatherScene) {
        flash *= exp(-dt * 7.5f)
        boltAlpha *= exp(-dt * 5.5f)
        if (boltAlpha < 0.02f) bolt = null
        if (secondFlashIn > 0f) {
            secondFlashIn -= dt
            if (secondFlashIn <= 0f) {
                flash = max(flash, 0.55f + rnd.nextFloat() * 0.3f)
                boltAlpha = max(boltAlpha, 0.7f)
            }
        }
        val chance = scene.lightningPerMinute / 60f * dt
        if (chance > 0f && rnd.nextFloat() < chance) strike(withBolt = rnd.nextFloat() < 0.55f)
    }

    /** Trigger a strike now (also used by tests). */
    fun strike(withBolt: Boolean) {
        flash = 0.7f + rnd.nextFloat() * 0.3f
        secondFlashIn = 0.08f + rnd.nextFloat() * 0.1f   // the familiar double flicker
        if (withBolt) {
            bolt = buildBolt()
            boltAlpha = 1f
        }
    }

    private fun buildBolt(): FloatArray {
        val segments = ArrayList<Float>(96)
        fun channel(x0: Float, y0: Float, length: Float, heading: Float, depth: Int) {
            var x = x0
            var y = y0
            val steps = if (depth == 0) 14 else 6
            val stepLen = length / steps
            for (s in 0 until steps) {
                val nx = x + (heading + (rnd.nextFloat() - 0.5f) * 0.9f) * stepLen
                val ny = y + stepLen * (0.8f + rnd.nextFloat() * 0.4f)
                segments += x; segments += y; segments += nx; segments += ny
                if (depth < 1 && s in 2..steps - 4 && rnd.nextFloat() < 0.28f) {
                    channel(nx, ny, length * 0.35f, heading + (if (rnd.nextBoolean()) 0.7f else -0.7f), depth + 1)
                }
                x = nx
                y = ny
            }
        }
        channel(width * (0.15f + rnd.nextFloat() * 0.7f), height * 0.05f, height * (0.35f + rnd.nextFloat() * 0.2f), (rnd.nextFloat() - 0.5f) * 0.4f, 0)
        return segments.toFloatArray()
    }

    companion object {
        const val RAIN_LAYERS = 3
        const val MAX_RAIN = 420
        /** Far, middle, near: far layer has the most drops (they are small). */
        val LAYER_START = intArrayOf(0, 180, 330, MAX_RAIN)
        const val CLOUD_LAYERS = 3
        const val MAX_CLOUDS = 12
        const val BLOBS = 6
        const val STARS = 70
        const val MAX_DROPS = 26
    }
}
