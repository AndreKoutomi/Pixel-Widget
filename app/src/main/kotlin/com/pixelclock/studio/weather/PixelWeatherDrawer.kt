package com.pixelclock.studio.weather

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders animated Material 3 Expressive / Pixel Weather (Android 17) style icons:
 * scalloped geometric sun, crescent moon + twinkling 4-point stars, layered rounded clouds,
 * cascading cyan rain capsules, crystalline snowflakes, mist pills, and storm bolts.
 *
 * Shared identically between 60fps Compose Canvas previews and Pixel Launcher widget animation frames.
 */
object PixelWeatherDrawer {

  private const val TAU = (2.0 * PI).toFloat()

  fun drawWeatherIcon(
    canvas: Canvas,
    condition: WeatherCondition,
    cx: Float,
    cy: Float,
    size: Float,
    phase: Float,
    withShadow: Boolean = true,
  ) {
    val p = ((phase % 1f) + 1f) % 1f
    when (condition) {
      WeatherCondition.CLEAR_DAY -> drawExpressiveSun(
        canvas = canvas,
        cx = cx,
        cy = cy,
        radius = size * 0.42f,
        phase = p,
        withShadow = withShadow,
      )

      WeatherCondition.CLEAR_NIGHT -> drawExpressiveMoon(
        canvas = canvas,
        cx = cx,
        cy = cy,
        size = size,
        phase = p,
        withStars = true,
        withShadow = withShadow,
      )

      WeatherCondition.PARTLY_CLOUDY_DAY -> {
        val bob = sin(TAU * p) * size * 0.024f
        drawExpressiveSun(
          canvas = canvas,
          cx = cx + size * 0.14f,
          cy = cy - size * 0.14f,
          radius = size * 0.25f,
          phase = p,
          withShadow = withShadow,
        )
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx - size * 0.05f + bob,
          cy = cy + size * 0.10f,
          width = size * 0.72f,
          lightTop = 0xFFFFFFFF.toInt(),
          lightBot = 0xFFD9E4F0.toInt(),
          outlineAlpha = 46,
          withShadow = withShadow,
        )
      }

      WeatherCondition.PARTLY_CLOUDY_NIGHT -> {
        val bob = sin(TAU * p) * size * 0.024f
        drawExpressiveMoon(
          canvas = canvas,
          cx = cx + size * 0.16f,
          cy = cy - size * 0.13f,
          size = size * 0.56f,
          phase = p,
          withStars = false,
          withShadow = withShadow,
        )
        drawTwinkleStar(
          canvas = canvas,
          cx = cx - size * 0.24f,
          cy = cy - size * 0.28f,
          radius = size * 0.068f * (0.70f + 0.35f * sin(TAU * p)),
          alpha = (165 + 85 * sin(TAU * p)).roundToInt().coerceIn(80, 255),
        )
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx - size * 0.04f + bob,
          cy = cy + size * 0.11f,
          width = size * 0.72f,
          lightTop = 0xFFE9EFF6.toInt(),
          lightBot = 0xFFB8C9DC.toInt(),
          outlineAlpha = 50,
          withShadow = withShadow,
        )
      }

      WeatherCondition.CLOUDY -> {
        val backShift = sin(TAU * p) * size * 0.032f
        val frontShift = -sin(TAU * p) * size * 0.026f
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx + size * 0.11f + backShift,
          cy = cy - size * 0.08f,
          width = size * 0.58f,
          lightTop = 0xFFC8D6E5.toInt(),
          lightBot = 0xFF94ABC2.toInt(),
          outlineAlpha = 44,
          withShadow = false,
        )
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx - size * 0.05f + frontShift,
          cy = cy + size * 0.09f,
          width = size * 0.74f,
          lightTop = 0xFFFFFFFF.toInt(),
          lightBot = 0xFFD9E4F0.toInt(),
          outlineAlpha = 48,
          withShadow = withShadow,
        )
      }

      WeatherCondition.FOG -> {
        val cloudSway = sin(TAU * p) * size * 0.022f
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx + cloudSway,
          cy = cy - size * 0.08f,
          width = size * 0.68f,
          lightTop = 0xFFF2F6FA.toInt(),
          lightBot = 0xFFC5D3E2.toInt(),
          outlineAlpha = 44,
          withShadow = withShadow,
        )
        drawFogLines(canvas, cx, cy + size * 0.21f, size * 0.72f, size * 0.068f, p)
      }

      WeatherCondition.DRIZZLE -> {
        val sway = sin(TAU * p) * size * 0.018f
        drawFallingDrops(
          canvas = canvas,
          cx = cx,
          topY = cy + size * 0.07f,
          spreadW = size * 0.44f,
          dropLen = size * 0.11f,
          dropStroke = size * 0.052f,
          fallDist = size * 0.26f,
          count = 3,
          speedMult = 1f,
          phase = p,
          angleDeg = 14f,
        )
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx + sway,
          cy = cy - size * 0.08f,
          width = size * 0.72f,
          lightTop = 0xFFF4F8FC.toInt(),
          lightBot = 0xFFC5D4E3.toInt(),
          outlineAlpha = 48,
          withShadow = withShadow,
        )
      }

      WeatherCondition.RAIN -> {
        val sway = sin(TAU * p) * size * 0.018f
        drawFallingDrops(
          canvas = canvas,
          cx = cx,
          topY = cy + size * 0.05f,
          spreadW = size * 0.48f,
          dropLen = size * 0.145f,
          dropStroke = size * 0.064f,
          fallDist = size * 0.29f,
          count = 3,
          speedMult = 1f,
          phase = p,
          angleDeg = 17f,
        )
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx + sway,
          cy = cy - size * 0.10f,
          width = size * 0.74f,
          lightTop = 0xFFE8EFF6.toInt(),
          lightBot = 0xFFB0C3D6.toInt(),
          outlineAlpha = 52,
          withShadow = withShadow,
        )
      }

      WeatherCondition.HEAVY_RAIN -> {
        val sway = sin(TAU * p) * size * 0.02f
        drawFallingDrops(
          canvas = canvas,
          cx = cx,
          topY = cy + size * 0.04f,
          spreadW = size * 0.54f,
          dropLen = size * 0.165f,
          dropStroke = size * 0.062f,
          fallDist = size * 0.30f,
          count = 4,
          speedMult = 2f,
          phase = p,
          angleDeg = 19f,
        )
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx + sway,
          cy = cy - size * 0.11f,
          width = size * 0.76f,
          lightTop = 0xFFD5E0EB.toInt(),
          lightBot = 0xFF8FA4BA.toInt(),
          outlineAlpha = 56,
          withShadow = withShadow,
        )
      }

      WeatherCondition.SNOW -> {
        val sway = sin(TAU * p) * size * 0.018f
        drawFallingSnow(
          canvas = canvas,
          cx = cx,
          topY = cy + size * 0.07f,
          spreadW = size * 0.48f,
          flakeRadius = size * 0.066f,
          fallDist = size * 0.28f,
          phase = p,
        )
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx + sway,
          cy = cy - size * 0.10f,
          width = size * 0.74f,
          lightTop = 0xFFFFFFFF.toInt(),
          lightBot = 0xFFCFE0F0.toInt(),
          outlineAlpha = 48,
          withShadow = withShadow,
        )
      }

      WeatherCondition.THUNDERSTORM -> {
        val sway = sin(TAU * p) * size * 0.02f
        drawFallingDrops(
          canvas = canvas,
          cx = cx + size * 0.04f,
          topY = cy + size * 0.08f,
          spreadW = size * 0.48f,
          dropLen = size * 0.13f,
          dropStroke = size * 0.056f,
          fallDist = size * 0.26f,
          count = 2,
          speedMult = 2f,
          phase = p,
          angleDeg = 18f,
        )
        drawLightningBolt(
          canvas = canvas,
          cx = cx - size * 0.01f,
          topY = cy + size * 0.02f,
          boltH = size * 0.36f,
          phase = p,
          withShadow = withShadow,
        )
        drawExpressiveCloud(
          canvas = canvas,
          cx = cx + sway,
          cy = cy - size * 0.12f,
          width = size * 0.76f,
          lightTop = 0xFFC5D2DF.toInt(),
          lightBot = 0xFF7D92A8.toInt(),
          outlineAlpha = 58,
          withShadow = withShadow,
        )
      }
    }
  }

  fun renderAnimationFrames(
    condition: WeatherCondition,
    frameCount: Int = 12,
    framePx: Int = 72,
  ): List<Bitmap> {
    val safeCount = frameCount.coerceIn(4, 24)
    val safePx = framePx.coerceIn(32, 160)
    return List(safeCount) { idx ->
      val bmp = createBitmap(safePx, safePx, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bmp)
      val phase = idx.toFloat() / safeCount.toFloat()
      drawWeatherIcon(
        canvas = canvas,
        condition = condition,
        cx = safePx / 2f,
        cy = safePx / 2f,
        size = safePx * 0.90f,
        phase = phase,
        withShadow = true,
      )
      bmp
    }
  }

  private fun drawExpressiveSun(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    radius: Float,
    phase: Float,
    withShadow: Boolean,
  ) {
    val breath = 1f + 0.032f * sin(TAU * phase)
    val haloPoly = RoundedPolygon.star(
      numVerticesPerRadius = 10,
      radius = radius * 1.02f * breath,
      innerRadius = radius * 0.80f * breath,
      rounding = CornerRounding(radius * 0.24f),
      centerX = 0f,
      centerY = 0f,
    )
    val haloPath = haloPoly.toPath()

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = RadialGradient(
        -radius * 0.18f,
        -radius * 0.22f,
        radius * 1.2f,
        intArrayOf(0xFFFFEA61.toInt(), 0xFFFFB300.toInt(), 0xFFFF8F00.toInt()),
        floatArrayOf(0f, 0.65f, 1f),
        Shader.TileMode.CLAMP,
      )
      if (withShadow) {
        setShadowLayer(radius * 0.18f, 0f, radius * 0.08f, Color.argb(65, 255, 160, 0))
      }
    }
    val haloStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = (radius * 0.045f).coerceAtLeast(1f)
      color = Color.argb(56, 175, 92, 0)
    }

    canvas.withSave {
      translate(cx, cy)
      rotate(phase * 36f)
      drawPath(haloPath, haloPaint)
      drawPath(haloPath, haloStroke)
    }

    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = RadialGradient(
        cx - radius * 0.20f,
        cy - radius * 0.24f,
        radius * 0.92f,
        intArrayOf(0xFFFFF59D.toInt(), 0xFFFFCA28.toInt(), 0xFFFFA000.toInt()),
        floatArrayOf(0f, 0.58f, 1f),
        Shader.TileMode.CLAMP,
      )
    }
    canvas.drawCircle(cx, cy, radius * 0.66f * breath, corePaint)
  }

  private fun drawExpressiveMoon(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    size: Float,
    phase: Float,
    withStars: Boolean,
    withShadow: Boolean,
  ) {
    val r = size * (if (withStars) 0.31f else 0.36f)
    val outer = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
    val cutout = Path().apply { addCircle(cx + r * 0.52f, cy - r * 0.34f, r * 0.84f, Path.Direction.CW) }
    val crescent = Path().apply { op(outer, cutout, Path.Op.DIFFERENCE) }

    val tilt = sin(TAU * phase) * 4.5f
    val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = LinearGradient(
        cx - r,
        cy - r,
        cx + r,
        cy + r,
        0xFFFFF1A8.toInt(),
        0xFFFFAB00.toInt(),
        Shader.TileMode.CLAMP,
      )
      if (withShadow) {
        setShadowLayer(r * 0.22f, 0f, r * 0.09f, Color.argb(72, 255, 179, 0))
      }
    }
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = (r * 0.055f).coerceAtLeast(1f)
      color = Color.argb(60, 145, 86, 0)
    }

    canvas.withRotation(tilt, cx, cy) {
      drawPath(crescent, moonPaint)
      drawPath(crescent, rimPaint)
    }

    if (withStars) {
      val s1 = 0.72f + 0.35f * sin(TAU * phase)
      val s2 = 0.72f + 0.35f * sin(TAU * (phase + 0.45f))
      drawTwinkleStar(
        canvas = canvas,
        cx = cx + size * 0.22f,
        cy = cy - size * 0.22f,
        radius = size * 0.092f * s1,
        alpha = (170 + 85 * sin(TAU * phase)).roundToInt().coerceIn(85, 255),
      )
      drawTwinkleStar(
        canvas = canvas,
        cx = cx + size * 0.31f,
        cy = cy + size * 0.04f,
        radius = size * 0.062f * s2,
        alpha = (165 + 85 * sin(TAU * (phase + 0.45f))).roundToInt().coerceIn(80, 255),
      )
    }
  }

  private fun drawTwinkleStar(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    radius: Float,
    alpha: Int,
  ) {
    val r = radius.coerceAtLeast(1.5f)
    val path = Path().apply {
      moveTo(cx, cy - r)
      quadTo(cx, cy, cx + r, cy)
      quadTo(cx, cy, cx, cy + r)
      quadTo(cx, cy, cx - r, cy)
      quadTo(cx, cy, cx, cy - r)
      close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = ColorUtils.setAlphaComponent(0xFFFFE57F.toInt(), alpha)
    }
    canvas.drawPath(path, paint)
  }

  private fun drawExpressiveCloud(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    width: Float,
    lightTop: Int,
    lightBot: Int,
    outlineAlpha: Int,
    withShadow: Boolean,
  ) {
    val h = width * 0.56f
    val baseH = h * 0.52f
    val baseTop = cy + h * 0.50f - baseH
    val baseBot = cy + h * 0.50f
    val pill = Path().apply {
      addRoundRect(
        RectF(cx - width * 0.48f, baseTop, cx + width * 0.48f, baseBot),
        baseH / 2f,
        baseH / 2f,
        Path.Direction.CW,
      )
    }
    val mainDome = Path().apply {
      addCircle(cx - width * 0.08f, cy - h * 0.08f, width * 0.255f, Path.Direction.CW)
    }
    val rightDome = Path().apply {
      addCircle(cx + width * 0.19f, cy + h * 0.04f, width * 0.185f, Path.Direction.CW)
    }
    val cloudPath = Path().apply {
      op(pill, mainDome, Path.Op.UNION)
      op(this, rightDome, Path.Op.UNION)
    }

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = LinearGradient(
        cx,
        cy - h * 0.46f,
        cx,
        baseBot,
        lightTop,
        lightBot,
        Shader.TileMode.CLAMP,
      )
      if (withShadow) {
        setShadowLayer(width * 0.08f, 0f, width * 0.045f, Color.argb(60, 15, 23, 42))
      }
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = (width * 0.025f).coerceAtLeast(1.2f)
      color = Color.argb(outlineAlpha, 15, 23, 42)
    }

    canvas.drawPath(cloudPath, fillPaint)
    canvas.drawPath(cloudPath, borderPaint)
  }

  private fun drawFallingDrops(
    canvas: Canvas,
    cx: Float,
    topY: Float,
    spreadW: Float,
    dropLen: Float,
    dropStroke: Float,
    fallDist: Float,
    count: Int,
    speedMult: Float,
    phase: Float,
    angleDeg: Float,
  ) {
    val rad = Math.toRadians(angleDeg.toDouble())
    val dxVec = (-sin(rad)).toFloat()
    val dyVec = cos(rad).toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = dropStroke.coerceAtLeast(2f)
      strokeCap = Paint.Cap.ROUND
    }

    for (i in 0 until count) {
      val laneFrac = if (count == 1) 0f else (i.toFloat() / (count - 1).toFloat()) - 0.5f
      val t = ((phase * speedMult + i * (1f / count.toFloat())) % 1f)
      val alpha = (sin(PI * t).toFloat() * 245f).roundToInt().coerceIn(0, 255)
      val x0 = cx + laneFrac * spreadW + dxVec * (t * fallDist)
      val y0 = topY + t * fallDist
      val x1 = x0 + dxVec * dropLen
      val y1 = y0 + dyVec * dropLen
      paint.color = ColorUtils.setAlphaComponent(0xFF29B6F6.toInt(), alpha)
      canvas.drawLine(x0, y0, x1, y1, paint)
    }
  }

  private fun drawFallingSnow(
    canvas: Canvas,
    cx: Float,
    topY: Float,
    spreadW: Float,
    flakeRadius: Float,
    fallDist: Float,
    phase: Float,
  ) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = (flakeRadius * 0.36f).coerceAtLeast(1.4f)
      strokeCap = Paint.Cap.ROUND
    }
    val count = 3
    for (i in 0 until count) {
      val lane = (i - 1) * (spreadW * 0.42f)
      val t = (phase + i * 0.33f) % 1f
      val alpha = (sin(PI * t).toFloat() * 255f).roundToInt().coerceIn(0, 255)
      val fx = cx + lane + sin(TAU * (t + i * 0.25f)) * flakeRadius * 1.1f
      val fy = topY + t * fallDist
      paint.color = ColorUtils.setAlphaComponent(0xFFE1F5FE.toInt(), alpha)
      canvas.withRotation(phase * 120f + i * 25f, fx, fy) {
        for (arm in 0 until 3) {
          val a = Math.toRadians(arm * 60.0)
          val ax = (cos(a) * flakeRadius).toFloat()
          val ay = (sin(a) * flakeRadius).toFloat()
          drawLine(fx - ax, fy - ay, fx + ax, fy + ay, paint)
        }
      }
    }
  }

  private fun drawFogLines(
    canvas: Canvas,
    cx: Float,
    topY: Float,
    width: Float,
    strokeW: Float,
    phase: Float,
  ) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = strokeW.coerceAtLeast(2f)
      strokeCap = Paint.Cap.ROUND
    }
    val gap = strokeW * 1.65f
    val widths = floatArrayOf(0.88f, 1.0f, 0.72f)
    val colors = intArrayOf(0xFFE3ECF5.toInt(), 0xFFC8D7E6.toInt(), 0xFFB2C5D8.toInt())
    for (i in 0 until 3) {
      val shift = sin(TAU * (phase + i * 0.31f)) * width * 0.08f
      val halfW = (width * widths[i]) * 0.44f
      val y = topY + i * gap
      paint.color = colors[i]
      canvas.drawLine(cx - halfW + shift, y, cx + halfW + shift, y, paint)
    }
  }

  private fun drawLightningBolt(
    canvas: Canvas,
    cx: Float,
    topY: Float,
    boltH: Float,
    phase: Float,
    withShadow: Boolean,
  ) {
    // Smooth periodic double-flash shimmer inside the cycle
    val flash = when {
      phase in 0.14f..0.28f -> 1.0f
      phase in 0.34f..0.44f -> 0.92f
      else -> 0.58f + 0.18f * sin(TAU * phase)
    }.coerceIn(0.45f, 1f)

    val boltW = boltH * 0.62f
    val path = Path().apply {
      moveTo(cx + boltW * 0.12f, topY)
      lineTo(cx - boltW * 0.36f, topY + boltH * 0.52f)
      lineTo(cx + boltW * 0.04f, topY + boltH * 0.52f)
      lineTo(cx - boltW * 0.18f, topY + boltH)
      lineTo(cx + boltW * 0.38f, topY + boltH * 0.40f)
      lineTo(cx - boltW * 0.02f, topY + boltH * 0.40f)
      close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = LinearGradient(
        cx,
        topY,
        cx,
        topY + boltH,
        ColorUtils.blendARGB(0xFFFFD54F.toInt(), Color.WHITE, (flash - 0.5f).coerceAtLeast(0f)),
        0xFFFF8F00.toInt(),
        Shader.TileMode.CLAMP,
      )
      if (withShadow) {
        setShadowLayer(boltH * 0.16f, 0f, 0f, Color.argb((180 * flash).roundToInt(), 255, 213, 79))
      }
    }
    canvas.drawPath(path, paint)
  }
}

@Composable
fun PixelWeatherAnimatedIcon(
  condition: WeatherCondition,
  modifier: Modifier = Modifier,
  size: Dp = 36.dp,
  animated: Boolean = true,
) {
  val phase = if (animated) {
    val transition = rememberInfiniteTransition(label = "pixelWeatherIcon")
    val anim by transition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 3600, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "weatherPhase",
    )
    anim
  } else {
    0.18f
  }

  ComposeCanvas(modifier = modifier.size(size)) {
    drawIntoCanvas { canvas ->
      val iconDim = minOf(this.size.width, this.size.height)
      PixelWeatherDrawer.drawWeatherIcon(
        canvas = canvas.nativeCanvas,
        condition = condition,
        cx = this.size.width / 2f,
        cy = this.size.height / 2f,
        size = iconDim * 0.90f,
        phase = phase,
        withShadow = true,
      )
    }
  }
}
