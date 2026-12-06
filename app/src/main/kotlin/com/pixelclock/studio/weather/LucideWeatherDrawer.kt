package com.pixelclock.studio.weather

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Exact Kotlin Canvas + Compose port of the official animated Lucide weather icons from
 * https://animateicons.in/icons/lucide?q=weather (Avijit07x/animateicons).
 *
 * Matches the avd_lucide_weather_* AnimatedVectorDrawables 1:1 in path geometry, strokeWidth=2,
 * keyframe timings, trim-path stroke-drawing animations, and fast cycle speed.
 */
object LucideWeatherDrawer {

  private val pathCache = HashMap<String, Path>()

  private fun cachedPath(pathData: String): Path {
    return synchronized(pathCache) {
      pathCache.getOrPut(pathData) {
        PathParser.createPathFromPathData(pathData)
      }
    }
  }

  private fun easeInOut(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return 0.5f * (1f - cos(c * PI.toFloat()))
  }

  private fun easeOut(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    val inv = 1f - c
    return 1f - inv * inv
  }

  private fun evalKeyframes(
    t: Float,
    times: FloatArray,
    values: FloatArray,
    useEaseOut: Boolean = false,
  ): Float {
    val c = t.coerceIn(0f, 1f)
    if (c <= times.first()) return values.first()
    if (c >= times.last()) return values.last()
    for (i in 0 until times.size - 1) {
      val t0 = times[i]
      val t1 = times[i + 1]
      if (c in t0..t1) {
        val local = if (t1 > t0) (c - t0) / (t1 - t0) else 1f
        val eased = if (useEaseOut) easeOut(local) else easeInOut(local)
        return values[i] + (values[i + 1] - values[i]) * eased
      }
    }
    return values.last()
  }

  private fun Canvas.drawTrimmedPath(
    path: Path,
    paint: Paint,
    startFraction: Float,
    endFraction: Float,
  ) {
    val s = startFraction.coerceIn(0f, 1f)
    val e = endFraction.coerceIn(0f, 1f)
    if (e <= s) return
    if (s <= 0.001f && e >= 0.999f) {
      drawPath(path, paint)
      return
    }
    val pm = PathMeasure(path, false)
    val len = pm.length
    if (len <= 0f) return
    val out = Path()
    pm.getSegment(len * s, len * e, out, true)
    drawPath(out, paint)
  }

  // Exact SVG pathData strings from Avijit07x/animateicons/icons/lucide/*
  private const val PATH_SUN_CENTER = "M12,8 A4,4 0 1,0 12,16 A4,4 0 1,0 12,8 Z"
  private const val PATH_SUN_RAYS = "M12,2 v2 M12,20 v2 M4.93,4.93 l1.41,1.41 M17.66,17.66 l1.41,1.41 M2,12 h2 M20,12 h2 M6.34,17.66 l-1.41,1.41 M19.07,4.93 l-1.41,1.41"
  private const val PATH_MOON_STAR_MOON = "M20.985,12.486 a9,9 0 1,1 -9.473,-9.472 c0.405,-0.022 0.617,0.46 0.402,0.803 a6,6 0 0,0 8.268,8.268 c0.344,-0.215 0.825,-0.004 0.803,0.401"
  private const val PATH_MOON_STAR_PLUS = "M18,5 h4 M20,3 v4"
  private const val PATH_CLOUD_SUN_RAYS = "M12,2 v2 M4.93,4.93 l1.41,1.41 M20,12 h2 M19.07,4.93 l-1.41,1.41"
  private const val PATH_CLOUD_SUN_ARC = "M15.947,12.65 a4,4 0 0,0 -5.925,-4.128"
  private const val PATH_CLOUD_SMALL = "M13,22 H7 a5,5 0 1,1 4.9,-6 H13 a3,3 0 0,1 0,6 Z"
  private const val PATH_CLOUD_MOON_CLOUD = "M13,16 a3,3 0 0,1 0,6 H7 a5,5 0 1,1 4.9,-6 z"
  private const val PATH_CLOUD_MOON_CRESCENT = "M18.376,14.512 a6,6 0 0,0 3.461,-4.127 c0.148,-0.625 -0.659,-0.97 -1.248,-0.714 a4,4 0 0,1 -5.259,-5.26 c0.255,-0.589 -0.09,-1.395 -0.716,-1.248 a6,6 0 0,0 -4.594,5.36"
  private const val PATH_CLOUDY_BACK = "M21.832,9 A3,3 0 0,0 19,7 h-2.207 a5.5,5.5 0 0,0 -10.72,0.61"
  private const val PATH_CLOUDY_FRONT = "M17.5,12 a1,1 0 1,1 0,9 H9.006 a7,7 0 1,1 6.702,-9 z"
  private const val PATH_CLOUD_OPEN = "M4,14.899 A7,7 0 1,1 15.71,8 h1.79 a4.5,4.5 0 0,1 2.5,8.242"
  private const val PATH_FOG_1 = "M16,17 H7"
  private const val PATH_FOG_2 = "M17,21 H9"
  private const val PATH_RAIN_0 = "M8,14 v6"
  private const val PATH_RAIN_1 = "M12,16 v6"
  private const val PATH_RAIN_2 = "M16,14 v6"
  private const val PATH_RAIN_WIND_0 = "M9,13 l-3,7"
  private const val PATH_RAIN_WIND_1 = "M9.2,22 l3,-7"
  private const val PATH_RAIN_WIND_2 = "M17,13 l-3,7"
  private const val PATH_CLOUD_STORM = "M6,16.326 A7,7 0 1,1 15.71,8 h1.79 a4.5,4.5 0 0,1 0.5,8.973"
  private const val PATH_BOLT = "M13,12 l-3,5 h4 l-3,5"

  private val TIMES_CLOUD_X = floatArrayOf(0f, 0.35f, 0.7f, 1f)
  private val VALS_CLOUD_X = floatArrayOf(0f, 1f, -0.5f, 0f)
  private val VALS_CLOUD_WIND_X = floatArrayOf(0f, -1f, 0.5f, 0f)

  fun drawWeatherIcon(
    canvas: Canvas,
    condition: WeatherCondition,
    cx: Float,
    cy: Float,
    size: Float,
    phase: Float,
    tintArgb: Int = Color.WHITE,
    withShadow: Boolean = false,
  ) {
    val p = ((phase % 1f) + 1f) % 1f
    val scale = size / 24f
    val baseAlpha = Color.alpha(tintArgb)
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      color = tintArgb
      strokeWidth = 2f
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
      if (withShadow) {
        setShadowLayer(1.6f, 0f, 0.9f, Color.argb(95, 0, 0, 0))
      }
    }

    fun paintWithAlpha(alphaMul: Float): Paint {
      val a = (baseAlpha * alphaMul.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
      return Paint(strokePaint).apply { color = ColorUtils.setAlphaComponent(tintArgb, a) }
    }

    canvas.withSave {
      translate(cx - size / 2f, cy - size / 2f)
      scale(scale, scale)

      when (condition) {
        WeatherCondition.CLEAR_DAY -> {
          val rot = evalKeyframes(p, floatArrayOf(0f, 0.4f, 0.75f, 1f), floatArrayOf(0f, 14f, -6f, 0f))
          val coreScale = evalKeyframes(p, floatArrayOf(0f, 0.5f, 1f), floatArrayOf(1f, 1.18f, 1f))
          val rayAlpha = evalKeyframes(p, floatArrayOf(0f, 0.5f, 1f), floatArrayOf(1f, 0.65f, 1f))
          withRotation(rot, 12f, 12f) {
            withScale(coreScale, coreScale, 12f, 12f) {
              drawPath(cachedPath(PATH_SUN_CENTER), strokePaint)
            }
            drawPath(cachedPath(PATH_SUN_RAYS), paintWithAlpha(rayAlpha))
          }
        }

        WeatherCondition.CLEAR_NIGHT -> {
          val moonRot = evalKeyframes(p, floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f), floatArrayOf(0f, -8f, 6f, -3f, 0f))
          val starRot = evalKeyframes(p, floatArrayOf(0f, 0.18f, 0.92f, 1f), floatArrayOf(0f, 0f, 180f, 180f))
          val starScale = evalKeyframes(p, floatArrayOf(0f, 0.18f, 0.55f, 0.92f, 1f), floatArrayOf(1f, 1f, 1.3f, 1f, 1f))
          withSave {
            rotate(starRot, 20f, 5f)
            scale(starScale, starScale, 20f, 5f)
            drawPath(cachedPath(PATH_MOON_STAR_PLUS), strokePaint)
          }
          withRotation(moonRot, 12f, 12f) {
            drawPath(cachedPath(PATH_MOON_STAR_MOON), strokePaint)
          }
        }

        WeatherCondition.PARTLY_CLOUDY_DAY -> {
          val sunRot = evalKeyframes(p, floatArrayOf(0f, 0.4f, 0.75f, 1f), floatArrayOf(0f, 24f, -6f, 0f))
          val cloudX = evalKeyframes(p, TIMES_CLOUD_X, VALS_CLOUD_X)
          withRotation(sunRot, 12f, 12f) {
            drawPath(cachedPath(PATH_CLOUD_SUN_RAYS), strokePaint)
          }
          drawPath(cachedPath(PATH_CLOUD_SUN_ARC), strokePaint)
          withTranslation(cloudX, 0f) {
            drawPath(cachedPath(PATH_CLOUD_SMALL), strokePaint)
          }
        }

        WeatherCondition.PARTLY_CLOUDY_NIGHT -> {
          val moonRot = evalKeyframes(p, floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f), floatArrayOf(0f, -12f, 10f, -4f, 0f))
          val cloudX = evalKeyframes(p, TIMES_CLOUD_X, VALS_CLOUD_X)
          withTranslation(cloudX, 0f) {
            drawPath(cachedPath(PATH_CLOUD_MOON_CLOUD), strokePaint)
          }
          withRotation(moonRot, 16f, 9f) {
            drawPath(cachedPath(PATH_CLOUD_MOON_CRESCENT), strokePaint)
          }
        }

        WeatherCondition.CLOUDY -> {
          val backX = evalKeyframes(p, floatArrayOf(0f, 0.16f, 0.76f, 1f), floatArrayOf(-3f, -3f, 0f, 0f), useEaseOut = true)
          val backTrim = evalKeyframes(p, floatArrayOf(0f, 0.16f, 0.76f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
          val backAlpha = evalKeyframes(p, floatArrayOf(0f, 0.16f, 0.44f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
          withTranslation(backX, 0f) {
            drawTrimmedPath(cachedPath(PATH_CLOUDY_BACK), paintWithAlpha(backAlpha), 0f, backTrim)
          }

          val frontX = evalKeyframes(p, floatArrayOf(0f, 0.60f, 1f), floatArrayOf(-3f, 0f, 0f), useEaseOut = true)
          val frontTrim = evalKeyframes(p, floatArrayOf(0f, 0.60f, 1f), floatArrayOf(0f, 1f, 1f), useEaseOut = true)
          val frontAlpha = evalKeyframes(p, floatArrayOf(0f, 0.28f, 1f), floatArrayOf(0f, 1f, 1f), useEaseOut = true)
          withTranslation(frontX, 0f) {
            drawTrimmedPath(cachedPath(PATH_CLOUDY_FRONT), paintWithAlpha(frontAlpha), 0f, frontTrim)
          }
        }

        WeatherCondition.FOG -> {
          val cloudX = evalKeyframes(p, TIMES_CLOUD_X, VALS_CLOUD_X)
          withTranslation(cloudX, 0f) {
            drawPath(cachedPath(PATH_CLOUD_OPEN), strokePaint)
          }
          val fog1Start = evalKeyframes(p, floatArrayOf(0f, 0.18f, 0.65f, 1f), floatArrayOf(1f, 1f, 0f, 0f), useEaseOut = true)
          val fog1Alpha = evalKeyframes(p, floatArrayOf(0f, 0.18f, 0.48f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
          drawTrimmedPath(cachedPath(PATH_FOG_1), paintWithAlpha(fog1Alpha), fog1Start, 1f)

          val fog2Start = evalKeyframes(p, floatArrayOf(0f, 0.35f, 0.82f, 1f), floatArrayOf(1f, 1f, 0f, 0f), useEaseOut = true)
          val fog2Alpha = evalKeyframes(p, floatArrayOf(0f, 0.35f, 0.65f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
          drawTrimmedPath(cachedPath(PATH_FOG_2), paintWithAlpha(fog2Alpha), fog2Start, 1f)
        }

        WeatherCondition.DRIZZLE -> {
          val cloudX = evalKeyframes(p, TIMES_CLOUD_X, VALS_CLOUD_X)
          withTranslation(cloudX, 0f) {
            drawPath(cachedPath(PATH_CLOUD_OPEN), strokePaint)
          }
          val colXs = floatArrayOf(8f, 12f, 16f)
          val topYs = floatArrayOf(14f, 16f, 14f)
          val botYs = floatArrayOf(19f, 21f, 19f)
          val delays = floatArrayOf(0f, 0.14f, 0.28f)
          for (i in 0..2) {
            val d = delays[i]
            val local = ((p - d) / 0.68f).coerceIn(0f, 1f)
            val dy = evalKeyframes(local, floatArrayOf(0f, 0.48f, 1f), floatArrayOf(0f, -2f, 0f), useEaseOut = true)
            val alpha = evalKeyframes(local, floatArrayOf(0f, 0.18f, 0.47f, 0.75f, 1f), floatArrayOf(1f, 0.5f, 1f, 0.4f, 1f))
            val dp = paintWithAlpha(alpha)
            drawLine(colXs[i], topYs[i] + dy, colXs[i], topYs[i] + 1f + dy, dp)
            drawLine(colXs[i], botYs[i] + dy, colXs[i], botYs[i] + 1f + dy, dp)
          }
        }

        WeatherCondition.RAIN -> {
          val cloudX = evalKeyframes(p, TIMES_CLOUD_X, VALS_CLOUD_X)
          withTranslation(cloudX, 0f) {
            drawPath(cachedPath(PATH_CLOUD_OPEN), strokePaint)
          }
          val paths = arrayOf(PATH_RAIN_0, PATH_RAIN_1, PATH_RAIN_2)
          val delays = floatArrayOf(0f, 0.14f, 0.28f)
          for (i in 0..2) {
            val d = delays[i]
            val trimEnd = evalKeyframes(p, floatArrayOf(0f, d, d + 0.52f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
            val alpha = evalKeyframes(p, floatArrayOf(0f, d, d + 0.32f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
            drawTrimmedPath(cachedPath(paths[i]), paintWithAlpha(alpha), 0f, trimEnd)
          }
        }

        WeatherCondition.HEAVY_RAIN -> {
          val cloudX = evalKeyframes(p, TIMES_CLOUD_X, VALS_CLOUD_WIND_X)
          withTranslation(cloudX, 0f) {
            drawPath(cachedPath(PATH_CLOUD_OPEN), strokePaint)
          }
          // drop 0 (0 delay, forward)
          val t0 = evalKeyframes(p, floatArrayOf(0f, 0.52f, 1f), floatArrayOf(0f, 1f, 1f), useEaseOut = true)
          val a0 = evalKeyframes(p, floatArrayOf(0f, 0.32f, 1f), floatArrayOf(0f, 1f, 1f), useEaseOut = true)
          drawTrimmedPath(cachedPath(PATH_RAIN_WIND_0), paintWithAlpha(a0), 0f, t0)

          // drop 1 (0.14 delay, reverse path m9.2 22 3-7)
          val t1 = evalKeyframes(p, floatArrayOf(0f, 0.14f, 0.66f, 1f), floatArrayOf(1f, 1f, 0f, 0f), useEaseOut = true)
          val a1 = evalKeyframes(p, floatArrayOf(0f, 0.14f, 0.46f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
          drawTrimmedPath(cachedPath(PATH_RAIN_WIND_1), paintWithAlpha(a1), t1, 1f)

          // drop 2 (0.28 delay, forward)
          val t2 = evalKeyframes(p, floatArrayOf(0f, 0.28f, 0.80f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
          val a2 = evalKeyframes(p, floatArrayOf(0f, 0.28f, 0.60f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
          drawTrimmedPath(cachedPath(PATH_RAIN_WIND_2), paintWithAlpha(a2), 0f, t2)
        }

        WeatherCondition.SNOW -> {
          val cloudX = evalKeyframes(p, TIMES_CLOUD_X, VALS_CLOUD_X)
          withTranslation(cloudX, 0f) {
            drawPath(cachedPath(PATH_CLOUD_OPEN), strokePaint)
          }
          val pts = arrayOf(
            floatArrayOf(8f, 15f, 0f),
            floatArrayOf(12f, 17f, 0.06f),
            floatArrayOf(8f, 19f, 0.12f),
            floatArrayOf(16f, 15f, 0.12f),
            floatArrayOf(12f, 21f, 0.18f),
            floatArrayOf(16f, 19f, 0.24f),
          )
          val dotPaint = Paint(strokePaint).apply { style = Paint.Style.FILL }
          for (pt in pts) {
            val d = pt[2]
            val local = ((p - d) / 0.75f).coerceIn(0f, 1f)
            val dx = evalKeyframes(local, floatArrayOf(0f, 0.35f, 0.7f, 1f), floatArrayOf(0f, 0.8f, -0.5f, 0f))
            val dy = evalKeyframes(local, floatArrayOf(0f, 0.35f, 0.7f, 1f), floatArrayOf(0f, 1.5f, -0.4f, 0f))
            drawCircle(pt[0] + dx, pt[1] + dy, 1.05f, dotPaint)
          }
        }

        WeatherCondition.THUNDERSTORM -> {
          val cloudScale = evalKeyframes(p, floatArrayOf(0f, 0.28f, 0.52f, 0.76f, 1f), floatArrayOf(1f, 1f, 1.05f, 0.98f, 1f))
          withScale(cloudScale, cloudScale, 12f, 10f) {
            drawPath(cachedPath(PATH_CLOUD_STORM), strokePaint)
          }
          val boltTrim = evalKeyframes(p, floatArrayOf(0f, 0.12f, 0.48f, 1f), floatArrayOf(0f, 0f, 1f, 1f), useEaseOut = true)
          val boltAlpha = evalKeyframes(p, floatArrayOf(0f, 0.12f, 0.48f, 0.72f, 1f), floatArrayOf(0f, 0f, 1f, 0.3f, 1f))
          drawTrimmedPath(cachedPath(PATH_BOLT), paintWithAlpha(boltAlpha), 0f, boltTrim)
        }
      }
    }
  }
}

@Composable
fun LucideWeatherAnimatedIcon(
  condition: WeatherCondition,
  tintArgb: Int = Color.WHITE,
  modifier: Modifier = Modifier,
  size: Dp = 48.dp,
  animated: Boolean = true,
  withShadow: Boolean = false,
) {
  val anim = remember { Animatable(1f) }
  LaunchedEffect(animated) {
    if (!animated) {
      anim.snapTo(1f)
      return@LaunchedEffect
    }
    while (true) {
      anim.snapTo(0f)
      anim.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 780, easing = LinearEasing),
      )
      delay(5000L)
    }
  }
  val phase = anim.value

  ComposeCanvas(modifier = modifier.size(size)) {
    val side = minOf(this.size.width, this.size.height)
    drawIntoCanvas { canvas ->
      LucideWeatherDrawer.drawWeatherIcon(
        canvas = canvas.nativeCanvas,
        condition = condition,
        cx = this.size.width / 2f,
        cy = this.size.height / 2f,
        size = side * 0.94f,
        phase = phase,
        tintArgb = tintArgb,
        withShadow = withShadow,
      )
    }
  }
}
