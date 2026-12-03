package com.pixelclock.studio.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import com.pixelclock.studio.model.ClockAlignment
import com.pixelclock.studio.model.ClockBackgroundStyle
import com.pixelclock.studio.model.ClockDateFormat
import com.pixelclock.studio.model.ClockFont
import com.pixelclock.studio.model.ClockOrientation
import com.pixelclock.studio.model.ClockStyle
import com.pixelclock.studio.model.ClockWeight
import com.pixelclock.studio.model.ClockWidgetConfig
import com.pixelclock.studio.ui.theme.WallpaperAdaptiveColorEngine
import com.pixelclock.studio.ui.theme.WallpaperZoneAnalysis
import com.pixelclock.studio.ui.theme.resolveLockClockColors
import com.pixelclock.studio.weather.PixelWeatherDrawer
import com.pixelclock.studio.weather.WeatherCondition
import com.pixelclock.studio.weather.WeatherSnapshot
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class WeatherIconSlot(
  val centerX: Float,
  val centerY: Float,
  val size: Float,
  val condition: WeatherCondition,
)

data class ClockRenderResult(
  val bitmap: Bitmap,
  val weatherSlot: WeatherIconSlot? = null,
) {
  val hasWeatherIcon: Boolean get() = weatherSlot != null && weatherSlot.size > 0f
}

object PixelClockCanvasRenderer {

  const val MIN_CLOCK_SCALE = 0.40f
  const val MAX_CLOCK_SCALE = 2.00f
  const val MIN_DATE_GAP_SCALE = 0.10f
  const val MAX_DATE_GAP_SCALE = 2.50f

  fun clockFillRatio(sizeScale: Float, hasBackground: Boolean = false): Float {
    val s = sizeScale.coerceIn(MIN_CLOCK_SCALE, MAX_CLOCK_SCALE)
    val baseFill = if (s <= 1.0f) {
      0.62f * s
    } else {
      (0.62f + (s - 1.0f) * 0.38f).coerceIn(0.24f, 1.00f)
    }
    val bgInset = if (hasBackground) 0.88f else 1.00f
    return (baseFill * bgInset).coerceIn(0.22f, 1.00f)
  }

  private val typefaceCache = mutableMapOf<Int, Typeface>()

  fun loadTypeface(context: Context, font: ClockFont): Typeface {
    return typefaceCache.getOrPut(font.fontRes) {
      ResourcesCompat.getFont(context, font.fontRes) ?: Typeface.SANS_SERIF
    }
  }

  fun renderClockBitmap(
    context: Context,
    config: ClockWidgetConfig,
    widthPx: Int,
    heightPx: Int,
    darkTheme: Boolean = true,
    now: ZonedDateTime = ZonedDateTime.now(),
    drawAnalogHands: Boolean = true,
    wallpaperAnalysis: WallpaperZoneAnalysis? = null,
    weather: WeatherSnapshot = WeatherSnapshot(),
    drawWeatherIconStatic: Boolean = true,
  ): Bitmap = renderClock(
    context = context,
    config = config,
    widthPx = widthPx,
    heightPx = heightPx,
    darkTheme = darkTheme,
    now = now,
    drawAnalogHands = drawAnalogHands,
    wallpaperAnalysis = wallpaperAnalysis,
    weather = weather,
    drawWeatherIconStatic = drawWeatherIconStatic,
  ).bitmap

  fun renderClock(
    context: Context,
    config: ClockWidgetConfig,
    widthPx: Int,
    heightPx: Int,
    darkTheme: Boolean = true,
    now: ZonedDateTime = ZonedDateTime.now(),
    drawAnalogHands: Boolean = true,
    wallpaperAnalysis: WallpaperZoneAnalysis? = null,
    weather: WeatherSnapshot = WeatherSnapshot(),
    drawWeatherIconStatic: Boolean = true,
  ): ClockRenderResult {
    val safeW = widthPx.coerceAtLeast(180)
    val safeH = heightPx.coerceAtLeast(180)
    val bitmap = createBitmap(safeW, safeH)
    val canvas = Canvas(bitmap)

    val analysis = wallpaperAnalysis ?: WallpaperAdaptiveColorEngine.analyzeWidgetZone(context)
    val effectiveDarkBackdrop = !analysis.prefersDarkForeground
    val colors = resolveLockClockColors(context, config.monetGroup, analysis)
    val primary = colors.primary.toArgb()
    val secondary = colors.secondary.toArgb()
    val accent = colors.accent.toArgb()
    val typeface = loadTypeface(context, config.font)
    val dateTypeface = loadTypeface(context, config.effectiveDateFont)

    val hh = now.format(DateTimeFormatter.ofPattern(if (config.use24Hour) "HH" else "hh"))
    val mm = now.format(DateTimeFormatter.ofPattern("mm"))
    val scale = clockFillRatio(
      sizeScale = config.sizeScale,
      hasBackground = config.backgroundStyle != ClockBackgroundStyle.NONE,
    )
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)

    drawClockBackground(canvas, safeW, safeH, config.backgroundStyle, config.backgroundOpacity, secondary, effectiveDarkBackdrop)

    val alphaInt = (config.clockOpacity.coerceIn(0.35f, 1.0f) * 255f).roundToInt()
    val layerId = if (alphaInt < 255) {
      canvas.saveLayerAlpha(0f, 0f, safeW.toFloat(), safeH.toFloat(), alphaInt)
    } else {
      -1
    }

    val horizontal = config.orientation == ClockOrientation.HORIZONTAL
    var weatherSlot: WeatherIconSlot? = null
    val hasStandaloneWeatherFooter = config.showWeather && (
      config.style == ClockStyle.PIXEL_NUMERAL ||
        config.style == ClockStyle.PIXEL_INFLATE ||
        config.style == ClockStyle.PIXEL_METRO ||
        config.style == ClockStyle.PIXEL_ANALOG_BOLD
      )
    val clockH = if (hasStandaloneWeatherFooter) (safeH * 0.83f).roundToInt().coerceAtLeast(120) else safeH

    when (config.style) {
      ClockStyle.PIXEL_NUMERAL -> drawPixelNumeral(
        canvas, safeW, clockH, hh, mm, config.font, typeface, config.weight, primary, secondary,
        config.dropShadow, shadowIntensity, scale, spacing, config.alignment, horizontal,
      )
      ClockStyle.PIXEL_INFLATE -> drawPixelInflate(
        canvas, safeW, clockH, hh, mm, config.font, typeface, config.weight, primary, secondary,
        config.dropShadow, shadowIntensity, scale, spacing, config.alignment, horizontal,
      )
      ClockStyle.PIXEL_CLASSIC -> weatherSlot = if (horizontal) {
        drawPixelInline(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 1.0f, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
      } else {
        drawPixelStacked(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 1.0f, tight = false, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
      }
      ClockStyle.PIXEL_WEATHER -> weatherSlot = drawPixelWeather(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, horizontal, weather, drawWeatherIconStatic
      )
      ClockStyle.PIXEL_METRO -> drawPixelMetroStencil(
        canvas, safeW, clockH, hh, mm, config.font, typeface, config.weight, primary, secondary,
        config.dropShadow, shadowIntensity, scale, spacing, config.alignment, horizontal,
      )
      ClockStyle.PIXEL_TALL -> weatherSlot = if (horizontal) {
        drawPixelInline(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 0.82f, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
      } else {
        drawPixelStacked(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 0.82f, tight = true, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
      }
      ClockStyle.PIXEL_SLIM -> weatherSlot = if (horizontal) {
        drawPixelInline(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 0.72f, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
      } else {
        drawPixelStacked(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 0.72f, tight = false, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
      }
      ClockStyle.PIXEL_INLINE -> weatherSlot = if (horizontal) {
        drawPixelInline(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 1.0f, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
      } else {
        drawPixelStacked(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 1.0f, tight = false, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
      }
      ClockStyle.PIXEL_ANALOG_BOLD -> drawPixelAnalogBold(
        canvas, safeW, clockH, now, config, typeface, primary, secondary, accent, drawAnalogHands, scale
      )
      ClockStyle.ONEPLUS -> weatherSlot = drawOnePlusClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.LINED -> weatherSlot = drawLinedClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.COLOR_OS -> weatherSlot = drawColorOsClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.FROSTED_GLASS -> {
        drawGlassSurface(canvas, safeW, safeH, GlassKind.FROSTED, accent, effectiveDarkBackdrop)
        weatherSlot = if (horizontal) {
          drawPixelInline(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale * 0.86f, scaleX = 1.0f, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
        } else {
          drawPixelStacked(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale * 0.86f, scaleX = 1.0f, tight = false, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
        }
      }
      ClockStyle.TRANSLUCENT -> weatherSlot = drawTranslucentClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.GLASSMORPHISM -> {
        drawGlassSurface(canvas, safeW, safeH, GlassKind.GLASSMORPHISM, accent, effectiveDarkBackdrop)
        weatherSlot = if (horizontal) {
          drawPixelInline(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale * 0.86f, scaleX = 1.0f, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
        } else {
          drawPixelStacked(canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale * 0.86f, scaleX = 1.0f, tight = false, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
        }
      }
      ClockStyle.LIQUID_GLASS -> {
        drawGlassSurface(canvas, safeW, safeH, GlassKind.LIQUID_GLASS, accent, effectiveDarkBackdrop)
        weatherSlot = drawLiquidGlassClock(
          canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale * 0.84f, weather, drawWeatherIconStatic
        )
      }
      ClockStyle.HYPER_OS -> weatherSlot = drawHyperOsClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, horizontal, weather, drawWeatherIconStatic
      )
    }

    if (hasStandaloneWeatherFooter) {
      weatherSlot = drawWeatherFooterBadge(
        canvas = canvas,
        w = safeW,
        startY = clockH.toFloat(),
        totalH = safeH.toFloat(),
        config = config,
        dateTypeface = dateTypeface,
        primary = primary,
        shadowIntensity = shadowIntensity,
        weather = weather,
        drawWeatherIconStatic = drawWeatherIconStatic,
      )
    }

    if (layerId != -1) {
      canvas.restoreToCount(layerId)
    }

    return ClockRenderResult(bitmap = bitmap, weatherSlot = weatherSlot)
  }

  private fun drawClockBackground(
    canvas: Canvas,
    w: Int,
    h: Int,
    style: ClockBackgroundStyle,
    opacity: Float,
    tintColor: Int,
    darkTheme: Boolean,
  ) {
    if (style == ClockBackgroundStyle.NONE) return
    val baseColor = if (darkTheme) Color.rgb(18, 22, 32) else Color.rgb(248, 250, 255)
    val tinted = ColorUtils.blendARGB(baseColor, tintColor, 0.16f)
    val alpha = (opacity.coerceIn(0.10f, 0.85f) * 255f).roundToInt()

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = ColorUtils.setAlphaComponent(tinted, alpha)
      this.style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (darkTheme) Color.argb(46, 255, 255, 255) else Color.argb(30, 0, 0, 0)
      this.style = Paint.Style.STROKE
      strokeWidth = minOf(w, h) * 0.008f
    }

    val inset = minOf(w, h) * 0.025f
    val rect = RectF(inset, inset, w - inset, h - inset)
    when (style) {
      ClockBackgroundStyle.ROUNDED_CARD -> {
        val r = minOf(w, h) * 0.18f
        canvas.drawRoundRect(rect, r, r, fillPaint)
        canvas.drawRoundRect(rect, r, r, borderPaint)
      }
      ClockBackgroundStyle.FROSTED_PILL -> {
        val r = minOf(w, h) * 0.50f
        canvas.drawRoundRect(rect, r, r, fillPaint)
        canvas.drawRoundRect(rect, r, r, borderPaint)
      }
      ClockBackgroundStyle.CIRCLE -> {
        val radius = minOf(w, h) * 0.475f
        canvas.drawCircle(w / 2f, h / 2f, radius, fillPaint)
        canvas.drawCircle(w / 2f, h / 2f, radius, borderPaint)
      }
      ClockBackgroundStyle.NONE -> Unit
    }
  }

  private fun computeAnchorX(w: Int, contentW: Float, alignment: ClockAlignment): Float {
    val pad = w * 0.06f
    val half = (contentW / 2f).coerceAtMost((w / 2f - pad).coerceAtLeast(0f))
    return when (alignment) {
      ClockAlignment.START -> (pad + half).coerceAtMost(w / 2f)
      ClockAlignment.CENTER -> w / 2f
      ClockAlignment.END -> (w - pad - half).coerceAtLeast(w / 2f)
    }
  }

  private fun formatClockDate(now: ZonedDateTime, format: ClockDateFormat): String {
    return now.format(DateTimeFormatter.ofPattern(format.pattern, Locale.FRENCH))
      .replaceFirstChar { it.uppercase(Locale.FRENCH) }
  }

  private fun configurePaint(
    font: ClockFont,
    typeface: Typeface,
    color: Int,
    textSize: Float,
    weight: ClockWeight,
    dropShadow: Boolean,
    shadowIntensity: Float = 0.55f,
  ): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
    this.typeface = typeface
    this.color = color
    this.textSize = textSize
    this.textAlign = Paint.Align.CENTER
    if (font.isVariableWeight) {
      this.fontVariationSettings = "'wght' ${weight.wghtAxis}"
    } else {
      // Synthesize subtle stroke/width modulation for single-weight display fonts
      when (weight) {
        ClockWeight.LIGHT -> {
          this.textScaleX = 0.94f
        }
        ClockWeight.REGULAR -> {
          this.textScaleX = 0.98f
        }
        ClockWeight.BOLD -> {
          this.textScaleX = 1.0f
        }
        ClockWeight.BLACK -> {
          this.style = Paint.Style.FILL_AND_STROKE
          this.strokeWidth = textSize * 0.022f
          this.strokeJoin = Paint.Join.ROUND
        }
      }
    }
    if (dropShadow) {
      val clamped = shadowIntensity.coerceIn(0.10f, 1.0f)
      val alpha = (175f * clamped).roundToInt()
      val radius = textSize * (0.028f + 0.055f * clamped)
      setShadowLayer(radius, 0f, textSize * 0.024f, Color.argb(alpha, 0, 0, 0))
    }
  }

  private fun drawCenteredGlyph(canvas: Canvas, glyph: String, cx: Float, cy: Float, paint: Paint) {
    val savedAlign = paint.textAlign
    paint.textAlign = Paint.Align.LEFT
    val bounds = Rect()
    paint.getTextBounds(glyph, 0, glyph.length, bounds)
    val x = cx - bounds.exactCenterX()
    val y = cy - bounds.exactCenterY()
    canvas.drawText(glyph, x, y, paint)
    paint.textAlign = savedAlign
  }

  /**
   * 1. NUMERAL (01 / 32) — Exact match to Google Pixel's Saturn Lock Screen Clock:
   * Optical glyph bounding-box alignment so narrow digits ("1") lock snugly next to wide digits ("0"/"2"),
   * alternating primary & secondary tones, playful tilts.
   */
  private fun drawPixelNumeral(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    font: ClockFont,
    typeface: Typeface,
    weight: ClockWeight,
    primary: Int,
    secondary: Int,
    dropShadow: Boolean,
    shadowIntensity: Float,
    scale: Float,
    spacing: Float,
    alignment: ClockAlignment,
    horizontal: Boolean,
  ) {
    val refSize = maxOf(w, h) * 0.85f
    val effectiveWeight = if (weight == ClockWeight.LIGHT) ClockWeight.BOLD else weight
    val refPrimary = configurePaint(font, typeface, primary, refSize, effectiveWeight, dropShadow, shadowIntensity)
    val refSecondary = configurePaint(font, typeface, secondary, refSize, effectiveWeight, dropShadow, shadowIntensity)

    val h1 = hh.substring(0, 1)
    val h2 = hh.substring(1, 2)
    val m1 = mm.substring(0, 1)
    val m2 = mm.substring(1, 2)

    val rH1 = Rect().also { refPrimary.getTextBounds(h1, 0, 1, it) }
    val rH2 = Rect().also { refSecondary.getTextBounds(h2, 0, 1, it) }
    val rM1 = Rect().also { refSecondary.getTextBounds(m1, 0, 1, it) }
    val rM2 = Rect().also { refPrimary.getTextBounds(m2, 0, 1, it) }

    val tiltPad = refSize * 0.08f
    val fitFactor = if (horizontal) {
      val overlap = refSize * (0.04f / spacing)
      val groupGap = refSize * 0.14f * spacing
      val totalW = (rH1.width() + rH2.width() - overlap + groupGap + rM1.width() + rM2.width() - overlap + tiltPad).coerceAtLeast(1f)
      val rowH = (maxOf(rH1.height(), rH2.height(), rM1.height(), rM2.height()).toFloat() + tiltPad).coerceAtLeast(1f)
      minOf((w * 0.95f) / totalW, (h * 0.95f) / rowH)
    } else {
      val overlap = refSize * (0.04f / spacing)
      val topTotalW = rH1.width() + rH2.width() - overlap
      val botTotalW = rM1.width() + rM2.width() - overlap
      val rowH = maxOf(rH1.height(), rH2.height(), rM1.height(), rM2.height()).toFloat()
      val dy = rowH * 0.48f * spacing
      val maxW = (maxOf(topTotalW, botTotalW) + tiltPad).coerceAtLeast(1f)
      val totalH = (2f * dy + rowH + tiltPad).coerceAtLeast(1f)
      minOf((w * 0.95f) / maxW, (h * 0.95f) / totalH)
    }

    val digitSize = refSize * fitFactor * scale
    val pPrimary = configurePaint(font, typeface, primary, digitSize, effectiveWeight, dropShadow, shadowIntensity)
    val pSecondary = configurePaint(font, typeface, secondary, digitSize, effectiveWeight, dropShadow, shadowIntensity)

    val bH1 = Rect().also { pPrimary.getTextBounds(h1, 0, 1, it) }
    val bH2 = Rect().also { pSecondary.getTextBounds(h2, 0, 1, it) }
    val bM1 = Rect().also { pSecondary.getTextBounds(m1, 0, 1, it) }
    val bM2 = Rect().also { pPrimary.getTextBounds(m2, 0, 1, it) }

    val cy = h / 2f

    if (horizontal) {
      val overlap = digitSize * (0.04f / spacing)
      val groupGap = digitSize * 0.14f * spacing
      val totalW = bH1.width() + bH2.width() - overlap + groupGap + bM1.width() + bM2.width() - overlap
      val cx = computeAnchorX(w, totalW, alignment)
      val startX = cx - totalW / 2f
      val h1Cx = startX + bH1.width() / 2f
      val h2Cx = startX + bH1.width() - overlap + bH2.width() / 2f
      val m1Cx = h2Cx + bH2.width() / 2f + groupGap + bM1.width() / 2f
      val m2Cx = m1Cx + bM1.width() / 2f - overlap + bM2.width() / 2f

      canvas.withRotation(5f, h2Cx, cy) { drawCenteredGlyph(this, h2, h2Cx, cy, pSecondary) }
      canvas.withRotation(-6f, h1Cx, cy) { drawCenteredGlyph(this, h1, h1Cx, cy, pPrimary) }
      canvas.withRotation(-4f, m1Cx, cy) { drawCenteredGlyph(this, m1, m1Cx, cy, pSecondary) }
      canvas.withRotation(3f, m2Cx, cy) { drawCenteredGlyph(this, m2, m2Cx, cy, pPrimary) }
      return
    }

    val topOverlap = digitSize * (0.04f / spacing)
    val topTotalW = bH1.width() + bH2.width() - topOverlap
    val botOverlap = digitSize * (0.04f / spacing)
    val botTotalW = bM1.width() + bM2.width() - botOverlap
    val rowH = maxOf(bH1.height(), bH2.height(), bM1.height(), bM2.height()).toFloat()
    val dy = rowH * 0.48f * spacing
    val maxW = maxOf(topTotalW, botTotalW)

    val cx = computeAnchorX(w, maxW, alignment)
    val h1Cx = cx - topTotalW / 2f + bH1.width() / 2f
    val h2Cx = cx + topTotalW / 2f - bH2.width() / 2f
    val m1Cx = cx - botTotalW / 2f + bM1.width() / 2f
    val m2Cx = cx + botTotalW / 2f - bM2.width() / 2f

    // Draw back digits first so front digits overlap cleanly like Google's lock screen
    canvas.withRotation(5f, h2Cx, cy - dy) {
      drawCenteredGlyph(this, h2, h2Cx, cy - dy, pSecondary)
    }
    canvas.withRotation(-6f, h1Cx, cy - dy) {
      drawCenteredGlyph(this, h1, h1Cx, cy - dy, pPrimary)
    }
    canvas.withRotation(-4f, m1Cx, cy + dy) {
      drawCenteredGlyph(this, m1, m1Cx, cy + dy, pSecondary)
    }
    canvas.withRotation(2.5f, m2Cx, cy + dy) {
      drawCenteredGlyph(this, m2, m2Cx, cy + dy, pPrimary)
    }
  }

  /**
   * 2. BULLE INFLATE (12 / 45) — Crisp 3D puffy rounded bubble digits!
   * Draws each digit individually with a subtle dark separation rim + soft 3D top-left highlight
   * so inner counters stay 100% open and readable while digits overlap like soft cushions.
   */
  private fun drawPixelInflate(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    font: ClockFont,
    typeface: Typeface,
    weight: ClockWeight,
    primary: Int,
    secondary: Int,
    dropShadow: Boolean,
    shadowIntensity: Float,
    scale: Float,
    spacing: Float,
    alignment: ClockAlignment,
    horizontal: Boolean,
  ) {
    val refSize = maxOf(w, h) * 0.85f
    val refPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.typeface = typeface
      this.textSize = refSize
      if (font.isVariableWeight) {
        this.fontVariationSettings = "'wght' ${maxOf(weight.wghtAxis, 700)}"
      }
      style = Paint.Style.FILL_AND_STROKE
      strokeWidth = refSize * 0.038f
    }
    val h1 = hh.substring(0, 1)
    val h2 = hh.substring(1, 2)
    val m1 = mm.substring(0, 1)
    val m2 = mm.substring(1, 2)
    val bH1 = Rect().also { refPaint.getTextBounds(h1, 0, 1, it) }
    val bH2 = Rect().also { refPaint.getTextBounds(h2, 0, 1, it) }
    val bM1 = Rect().also { refPaint.getTextBounds(m1, 0, 1, it) }
    val bM2 = Rect().also { refPaint.getTextBounds(m2, 0, 1, it) }

    val rimPad = refSize * 0.11f
    val maxGW = maxOf(bH1.width(), bH2.width(), bM1.width(), bM2.width()).toFloat()
    val maxGH = maxOf(bH1.height(), bH2.height(), bM1.height(), bM2.height()).toFloat()

    val fitFactor = if (horizontal) {
      val step = refSize * 0.50f * spacing
      val gap = refSize * 0.14f * spacing
      val contentW = (step * 3f + gap + maxGW + rimPad).coerceAtLeast(1f)
      val contentH = (maxGH + rimPad).coerceAtLeast(1f)
      minOf((w * 0.95f) / contentW, (h * 0.95f) / contentH)
    } else {
      val dx = refSize * 0.27f * spacing
      val dy = refSize * 0.35f * spacing
      val contentW = (dx * 2f + maxGW + rimPad).coerceAtLeast(1f)
      val contentH = (dy * 2f + maxGH + rimPad).coerceAtLeast(1f)
      minOf((w * 0.95f) / contentW, (h * 0.95f) / contentH)
    }

    val digitSize = refSize * fitFactor * scale

    val rimColor = ColorUtils.blendARGB(primary, Color.BLACK, 0.55f)
    val rimAlphaColor = ColorUtils.setAlphaComponent(rimColor, 145)

    fun drawBubbleDigit(glyph: String, cx: Float, cy: Float, fillColor: Int, tiltDeg: Float) {
      val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        this.textSize = digitSize
        if (font.isVariableWeight) {
          val wght = maxOf(weight.wghtAxis, 700)
          this.fontVariationSettings = "'wght' $wght"
        }
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = digitSize * 0.038f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        shader = LinearGradient(
          cx - digitSize * 0.3f,
          cy - digitSize * 0.4f,
          cx + digitSize * 0.3f,
          cy + digitSize * 0.4f,
          ColorUtils.blendARGB(fillColor, Color.WHITE, 0.25f),
          ColorUtils.blendARGB(fillColor, Color.BLACK, 0.08f),
          Shader.TileMode.CLAMP,
        )
        if (dropShadow) {
          val clamped = shadowIntensity.coerceIn(0.10f, 1.0f)
          setShadowLayer(digitSize * (0.03f + 0.05f * clamped), 0f, digitSize * 0.025f, Color.argb((175f * clamped).roundToInt(), 0, 0, 0))
        }
      }

      val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        this.textSize = digitSize
        if (font.isVariableWeight) {
          val wght = maxOf(weight.wghtAxis, 700)
          this.fontVariationSettings = "'wght' $wght"
        }
        color = rimAlphaColor
        style = Paint.Style.STROKE
        strokeWidth = digitSize * 0.068f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
      }

      canvas.withRotation(tiltDeg, cx, cy) {
        if (dropShadow) {
          drawCenteredGlyph(this, glyph, cx, cy, rimPaint)
        }
        drawCenteredGlyph(this, glyph, cx, cy, fillPaint)
      }
    }

    val cy = h / 2f
    if (horizontal) {
      val step = digitSize * 0.50f * spacing
      val gap = digitSize * 0.14f * spacing
      val contentW = step * 3f + gap + digitSize * 0.65f
      val cx = computeAnchorX(w, contentW, alignment)
      drawBubbleDigit(h2, cx - step * 0.5f - gap * 0.5f, cy, secondary, 5f)
      drawBubbleDigit(h1, cx - step * 1.5f - gap * 0.5f, cy, primary, -6f)
      drawBubbleDigit(m1, cx + step * 0.5f + gap * 0.5f, cy, secondary, -4f)
      drawBubbleDigit(m2, cx + step * 1.5f + gap * 0.5f, cy, primary, 4f)
    } else {
      val dx = digitSize * 0.27f * spacing
      val dy = digitSize * 0.35f * spacing
      val contentW = dx * 2f + digitSize * 0.65f
      val cx = computeAnchorX(w, contentW, alignment)

      drawBubbleDigit(h2, cx + dx, cy - dy, secondary, 5f)
      drawBubbleDigit(h1, cx - dx, cy - dy, primary, -6f)
      drawBubbleDigit(m1, cx - dx, cy + dy, secondary, -4f)
      drawBubbleDigit(m2, cx + dx, cy + dy, primary, 4f)
    }
  }

  private fun buildWeatherTempText(config: ClockWidgetConfig, weather: WeatherSnapshot): String {
    val temp = weather.formattedTemp(config.weatherUnit)
    return if (config.showWeatherCity && weather.cityName.isNotBlank()) {
      "$temp · ${weather.cityName}"
    } else {
      temp
    }
  }

  private fun buildSubLineText(
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    weather: WeatherSnapshot,
  ): String {
    val dateStr = if (config.showDate) formatClockDate(now, config.dateFormat) else ""
    if (!config.showWeather) return dateStr
    val weatherStr = buildWeatherTempText(config, weather)
    return if (dateStr.isNotEmpty()) "$weatherStr  •  $dateStr" else weatherStr
  }

  private fun drawSubLineRow(
    canvas: Canvas,
    w: Int,
    config: ClockWidgetConfig,
    dateTypeface: Typeface,
    textColor: Int,
    shadowIntensity: Float,
    requestedTextSize: Float,
    subText: String,
    subCenterY: Float,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    if (subText.isBlank()) return null
    var subSize = requestedTextSize.coerceAtLeast(8f)
    var paint = configurePaint(
      config.effectiveDateFont, dateTypeface, textColor, subSize, ClockWeight.REGULAR, config.dropShadow, shadowIntensity
    )
    var bSub = Rect().also { paint.getTextBounds(subText, 0, subText.length, it) }

    if (config.showWeather) {
      var iconSize = subSize * 1.48f
      var iconGap = subSize * 0.34f
      var totalW = iconSize + iconGap + bSub.width().toFloat()
      if (totalW > w * 0.94f && totalW > 0f) {
        val ratio = (w * 0.94f) / totalW
        subSize *= ratio
        paint = configurePaint(
          config.effectiveDateFont, dateTypeface, textColor, subSize, ClockWeight.REGULAR, config.dropShadow, shadowIntensity
        )
        bSub = Rect().also { paint.getTextBounds(subText, 0, subText.length, it) }
        iconSize = subSize * 1.48f
        iconGap = subSize * 0.34f
        totalW = iconSize + iconGap + bSub.width().toFloat()
      }
      val cx = computeAnchorX(w, totalW, config.alignment)
      val startX = cx - totalW / 2f
      val iconCx = startX + iconSize / 2f
      val textCx = startX + iconSize + iconGap + bSub.width() / 2f
      if (drawWeatherIconStatic) {
        PixelWeatherDrawer.drawWeatherIcon(
          canvas = canvas,
          condition = weather.condition,
          cx = iconCx,
          cy = subCenterY,
          size = iconSize,
          phase = 0.18f,
          withShadow = config.dropShadow,
        )
      }
      drawCenteredGlyph(canvas, subText, textCx, subCenterY, paint)
      return WeatherIconSlot(iconCx, subCenterY, iconSize, weather.condition)
    }

    if (bSub.width() > w * 0.94f && bSub.width() > 0) {
      subSize *= (w * 0.94f) / bSub.width().toFloat()
      paint = configurePaint(
        config.effectiveDateFont, dateTypeface, textColor, subSize, ClockWeight.REGULAR, config.dropShadow, shadowIntensity
      )
      bSub = Rect().also { paint.getTextBounds(subText, 0, subText.length, it) }
    }
    val cx = computeAnchorX(w, bSub.width().toFloat(), config.alignment)
    drawCenteredGlyph(canvas, subText, cx, subCenterY, paint)
    return null
  }

  private fun drawWeatherFooterBadge(
    canvas: Canvas,
    w: Int,
    startY: Float,
    totalH: Float,
    config: ClockWidgetConfig,
    dateTypeface: Typeface,
    primary: Int,
    shadowIntensity: Float,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val bandH = (totalH - startY).coerceAtLeast(16f)
    val gapFactor = config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)
    val shiftY = ((gapFactor - 1f) * bandH * 0.14f).coerceIn(-bandH * 0.22f, bandH * 0.18f)
    val centerY = (startY + bandH * 0.46f + shiftY).coerceIn(startY + bandH * 0.2f, totalH - bandH * 0.2f)
    val dateScale = config.dateScale.coerceIn(0.60f, 1.80f)
    val textSize = minOf(bandH * 0.44f * dateScale, w * 0.085f * dateScale)
    val text = buildWeatherTempText(config, weather)
    return drawSubLineRow(
      canvas = canvas,
      w = w,
      config = config,
      dateTypeface = dateTypeface,
      textColor = primary,
      shadowIntensity = shadowIntensity,
      requestedTextSize = textSize,
      subText = text,
      subCenterY = centerY,
      weather = weather,
      drawWeatherIconStatic = drawWeatherIconStatic,
    )
  }

  /**
   * 3, 6, 8. CLASSIQUE / HAUTE / FINE — Precision optical vertical centering.
   */
  private fun drawPixelStacked(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    scale: Float,
    scaleX: Float,
    tight: Boolean,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val refSize = maxOf(w, h) * 0.90f
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val letterSp = (if (tight) -0.04f else -0.02f) + (spacing - 1f) * 0.14f
    val refTop = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
      this.textScaleX *= scaleX
      this.letterSpacing = letterSp
    }
    val refBot = configurePaint(config.font, typeface, secondary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
      this.textScaleX *= scaleX
      this.letterSpacing = letterSp
    }

    val rTop = Rect().also { refTop.getTextBounds(hh, 0, hh.length, it) }
    val rBot = Rect().also { refBot.getTextBounds(mm, 0, mm.length, it) }
    val dateScale = config.dateScale.coerceIn(0.60f, 1.80f)
    val dateGapScale = config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)
    val hasSubLine = config.showDate || config.showWeather
    val refGap = refSize * (if (tight) 0.07f else 0.105f) * spacing
    val refDateGap = refSize * 0.095f * dateGapScale
    val refDateSize = refSize * 0.145f * dateScale
    val subText = if (hasSubLine) buildSubLineText(now, config, weather) else ""
    val refDatePaint = if (hasSubLine && subText.isNotEmpty()) {
      configurePaint(config.effectiveDateFont, dateTypeface, primary, refDateSize, ClockWeight.REGULAR, config.dropShadow, shadowIntensity)
    } else {
      null
    }
    val rDate = if (hasSubLine && refDatePaint != null) {
      Rect().also { refDatePaint.getTextBounds(subText, 0, subText.length, it) }
    } else {
      Rect()
    }
    val refSubH = if (config.showWeather) maxOf(rDate.height().toFloat(), refDateSize * 1.48f) else rDate.height().toFloat()

    val maxDigitW = (maxOf(rTop.width(), rBot.width()).toFloat() + refSize * 0.03f).coerceAtLeast(1f)
    val refDigitsH = rTop.height() + refGap + rBot.height()
    val refTotalH = (if (hasSubLine) refDigitsH + refDateGap + refSubH else refDigitsH).coerceAtLeast(1f)
    val maxFitFactor = minOf(
      (w * 0.95f) / maxDigitW,
      (h * 0.95f) / refTotalH,
    )

    val digitSize = refSize * maxFitFactor * scale
    val gap = refGap * maxFitFactor * scale
    val dateGap = refDateGap * maxFitFactor * scale
    val dateSize = refDateSize * maxFitFactor * scale

    val pTop = configurePaint(config.font, typeface, primary, digitSize, config.weight, config.dropShadow, shadowIntensity).apply {
      this.textScaleX *= scaleX
      this.letterSpacing = letterSp
    }
    val pBot = configurePaint(config.font, typeface, secondary, digitSize, config.weight, config.dropShadow, shadowIntensity).apply {
      this.textScaleX *= scaleX
      this.letterSpacing = letterSp
    }
    val bTop = Rect().also { pTop.getTextBounds(hh, 0, hh.length, it) }
    val bBot = Rect().also { pBot.getTextBounds(mm, 0, mm.length, it) }
    val actualSubH = if (hasSubLine) refSubH * maxFitFactor * scale else 0f

    val maxW = maxOf(bTop.width().toFloat(), bBot.width().toFloat())
    val cx = computeAnchorX(w, maxW, config.alignment)
    val actualDigitsH = bTop.height() + gap + bBot.height()
    val actualTotalH = if (hasSubLine) actualDigitsH + dateGap + actualSubH else actualDigitsH
    val topEdge = (h - actualTotalH) / 2f

    val topCy = topEdge + bTop.height() / 2f
    val botCy = topEdge + bTop.height() + gap + bBot.height() / 2f

    drawCenteredGlyph(canvas, hh, cx, topCy, pTop)
    drawCenteredGlyph(canvas, mm, cx, botCy, pBot)

    if (!hasSubLine || subText.isEmpty()) return null
    val subCy = topEdge + actualDigitsH + dateGap + actualSubH / 2f
    return drawSubLineRow(
      canvas = canvas,
      w = w,
      config = config,
      dateTypeface = dateTypeface,
      textColor = primary,
      shadowIntensity = shadowIntensity,
      requestedTextSize = dateSize,
      subText = subText,
      subCenterY = subCy,
      weather = weather,
      drawWeatherIconStatic = drawWeatherIconStatic,
    )
  }

  /**
   * 4. MÉTÉO ÉDITO — Live weather + animated Pixel Weather icon layout.
   */
  private fun drawPixelWeather(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    accent: Int,
    scale: Float,
    horizontal: Boolean,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot {
    val refDim = 1000f
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val dateScale = config.dateScale.coerceIn(0.60f, 1.80f)
    val dateGapScale = config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)
    val timeStr = "$hh${config.colonStyle.separator}$mm"
    val dateStr = formatClockDate(now, config.dateFormat).uppercase(Locale.FRENCH)
    val tempStr = weather.formattedTemp(config.weatherUnit)

    val cy = h / 2f

    if (horizontal) {
      val rTimeP = configurePaint(config.font, typeface, primary, refDim * 0.24f, config.weight, config.dropShadow, shadowIntensity)
      val rMetaP = configurePaint(config.effectiveDateFont, dateTypeface, secondary, refDim * 0.085f * dateScale, ClockWeight.BOLD, config.dropShadow, shadowIntensity)
      val rTempP = configurePaint(config.font, typeface, primary, refDim * 0.11f, ClockWeight.BOLD, config.dropShadow, shadowIntensity)
      val rTime = Rect().also { rTimeP.getTextBounds(timeStr, 0, timeStr.length, it) }
      val rMeta = Rect().also { rMetaP.getTextBounds(dateStr, 0, dateStr.length, it) }
      val rTemp = Rect().also { rTempP.getTextBounds(tempStr, 0, tempStr.length, it) }
      val iconOuter = refDim * 0.115f
      val extraDateY = (dateGapScale - 1f) * refDim * 0.055f
      val leftExtent = refDim * 0.18f + rTime.width() / 2f
      val rightExtent = refDim * 0.22f + maxOf(rTemp.width() / 2f, rMeta.width() / 2f, iconOuter)
      val totalW = (leftExtent + rightExtent).coerceAtLeast(1f)
      val topExtent = maxOf(rTime.height() / 2f, refDim * 0.14f + iconOuter)
      val botExtent = maxOf(rTime.height() / 2f, (refDim * 0.16f + extraDateY).coerceAtLeast(refDim * 0.09f) + rMeta.height() / 2f)
      val totalH = (topExtent + botExtent).coerceAtLeast(1f)
      val dim = refDim * minOf((w * 0.94f) / totalW, (h * 0.94f) / totalH) * scale
      val contentW = totalW * (dim / refDim)
      val cx = computeAnchorX(w, contentW, config.alignment) - (rightExtent - leftExtent) * (dim / refDim) * 0.5f

      val timePaint = configurePaint(config.font, typeface, primary, dim * 0.24f, config.weight, config.dropShadow, shadowIntensity)
      val metaPaint = configurePaint(
        config.effectiveDateFont, dateTypeface, secondary, dim * 0.085f * dateScale, ClockWeight.BOLD, config.dropShadow, shadowIntensity
      )
      val tempPaint = configurePaint(config.font, typeface, primary, dim * 0.11f, ClockWeight.BOLD, config.dropShadow, shadowIntensity)

      drawCenteredGlyph(canvas, timeStr, cx - dim * 0.18f, cy, timePaint)

      val rightX = cx + dim * 0.22f
      val iconCy = cy - dim * 0.14f
      val iconSize = dim * 0.195f
      if (drawWeatherIconStatic) {
        PixelWeatherDrawer.drawWeatherIcon(
          canvas = canvas,
          condition = weather.condition,
          cx = rightX,
          cy = iconCy,
          size = iconSize,
          phase = 0.18f,
          withShadow = config.dropShadow,
        )
      }
      drawCenteredGlyph(canvas, tempStr, rightX, cy + dim * 0.02f, tempPaint)
      val dateCy = cy + dim * (0.16f + (dateGapScale - 1f) * 0.055f).coerceAtLeast(0.09f)
      drawCenteredGlyph(canvas, dateStr, rightX, dateCy, metaPaint)
      return WeatherIconSlot(rightX, iconCy, iconSize, weather.condition)
    }

    val rTimeP = configurePaint(config.font, typeface, primary, refDim * 0.19f, config.weight, config.dropShadow, shadowIntensity)
    val rMetaP = configurePaint(
      config.effectiveDateFont, dateTypeface, secondary, refDim * 0.115f * dateScale, ClockWeight.BOLD, config.dropShadow, shadowIntensity
    ).apply { letterSpacing = 0.06f }
    val rTempP = configurePaint(config.font, typeface, primary, refDim * 0.12f, ClockWeight.BOLD, config.dropShadow)
    val rTime = Rect().also { rTimeP.getTextBounds(timeStr, 0, timeStr.length, it) }
    val rMeta = Rect().also { rMetaP.getTextBounds(dateStr, 0, dateStr.length, it) }
    val rTemp = Rect().also { rTempP.getTextBounds(tempStr, 0, tempStr.length, it) }
    val metaFitRatio = if (rMeta.width() > refDim * 0.50f) (refDim * 0.50f) / rMeta.width() else 1f
    val iconOuter = refDim * 0.12f
    val gapShiftRef = (dateGapScale - 1f) * refDim * 0.065f
    val totalW = maxOf(
      rTime.width().toFloat(),
      refDim * 0.29f + (rMeta.height() * metaFitRatio) * 0.5f + maxOf(rTemp.height() * 0.5f, iconOuter),
    ).coerceAtLeast(1f)
    val topY = (refDim * 0.27f + gapShiftRef * 0.45f).coerceAtLeast(refDim * 0.18f) + rTime.height() / 2f
    val botY = maxOf(
      (refDim * 0.21f + gapShiftRef * 0.55f).coerceAtLeast(refDim * 0.12f) + rTemp.width() / 2f,
      (rMeta.width() * metaFitRatio) / 2f - (refDim * 0.08f + gapShiftRef * 0.3f),
    )
    val totalH = (topY + botY).coerceAtLeast(1f)
    val dim = refDim * minOf((w * 0.94f) / totalW, (h * 0.94f) / totalH) * scale
    val contentW = totalW * (dim / refDim)
    val cx = computeAnchorX(w, contentW, config.alignment)

    val gapShift = (dateGapScale - 1f) * dim * 0.065f
    val topCenterY = (cy - dim * 0.27f - gapShift * 0.45f).coerceAtMost(cy - dim * 0.18f)

    // Top row: "18:08"
    val timePaint = configurePaint(config.font, typeface, primary, dim * 0.19f, config.weight, config.dropShadow, shadowIntensity)
    drawCenteredGlyph(canvas, timeStr, cx, topCenterY, timePaint)

    // Left column: vertical rotated date
    val metaPaint = configurePaint(
      config.effectiveDateFont, dateTypeface, secondary, dim * 0.115f * dateScale * metaFitRatio, ClockWeight.BOLD, config.dropShadow, shadowIntensity
    ).apply {
      letterSpacing = 0.06f
    }
    val leftX = cx - dim * 0.15f
    val leftY = (cy + dim * 0.08f + gapShift * 0.55f).coerceAtLeast(cy - dim * 0.02f)
    canvas.withRotation(-90f, leftX, leftY) {
      drawCenteredGlyph(this, dateStr, leftX, leftY, metaPaint)
    }

    // Right column top: Animated Pixel Weather icon
    val rightX = cx + dim * 0.14f
    val iconCy = (cy - dim * 0.055f + gapShift * 0.45f).coerceAtLeast(cy - dim * 0.12f)
    val iconSize = dim * 0.225f
    if (drawWeatherIconStatic) {
      PixelWeatherDrawer.drawWeatherIcon(
        canvas = canvas,
        condition = weather.condition,
        cx = rightX,
        cy = iconCy,
        size = iconSize,
        phase = 0.18f,
        withShadow = config.dropShadow,
      )
    }

    // Right column bottom: vertical rotated temperature
    val tempPaint = configurePaint(config.font, typeface, primary, dim * 0.12f, ClockWeight.BOLD, config.dropShadow)
    val tempY = (cy + dim * 0.21f + gapShift * 0.55f).coerceAtLeast(iconCy + iconSize * 0.68f)
    canvas.withRotation(-90f, rightX, tempY) {
      drawCenteredGlyph(this, tempStr, rightX, tempY, tempPaint)
    }
    return WeatherIconSlot(rightX, iconCy, iconSize, weather.condition)
  }

  /**
   * 5. MÉTRO STENCIL (09 / 30) — Exact match to Screenshot 1, item 4!
   * Architectural capsule tiles with geometric diamond/pill negative-space stencil cutouts
   * using Path.Op.DIFFERENCE / XOR so the wallpaper shines right through the carved numerals!
   */
  private fun drawPixelMetroStencil(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    font: ClockFont,
    typeface: Typeface,
    weight: ClockWeight,
    primary: Int,
    secondary: Int,
    dropShadow: Boolean,
    shadowIntensity: Float,
    scale: Float,
    spacing: Float,
    alignment: ClockAlignment,
    horizontal: Boolean,
  ) {
    val refDim = 1000f
    val refTileW = refDim * (if (horizontal) 0.19f else 0.215f)
    val refTileH = refDim * (if (horizontal) 0.28f else 0.295f)
    val refGapX = refDim * 0.036f * spacing
    val refGapY = refDim * 0.045f * spacing
    val fitFactor = if (horizontal) {
      val groupGap = refGapX * 2.2f
      val totalW = (refTileW * 4f + refGapX * 2f + groupGap).coerceAtLeast(1f)
      minOf((w * 0.95f) / totalW, (h * 0.95f) / refTileH)
    } else {
      val totalW = (refTileW * 2f + refGapX).coerceAtLeast(1f)
      val totalH = (refTileH * 2f + refGapY).coerceAtLeast(1f)
      minOf((w * 0.95f) / totalW, (h * 0.95f) / totalH)
    }

    val dim = refDim * fitFactor * scale
    val tileW = dim * (if (horizontal) 0.19f else 0.215f)
    val tileH = dim * (if (horizontal) 0.28f else 0.295f)
    val gapX = dim * 0.036f * spacing
    val gapY = dim * 0.045f * spacing

    val clampedShadow = shadowIntensity.coerceIn(0.10f, 1.0f)
    val shadowAlpha = (175f * clampedShadow).roundToInt()
    val paintPrimary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = primary
      style = Paint.Style.FILL
      if (dropShadow) {
        setShadowLayer(dim * (0.015f + 0.025f * clampedShadow), 0f, dim * 0.012f, Color.argb(shadowAlpha, 0, 0, 0))
      }
    }
    val paintSecondary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = secondary
      style = Paint.Style.FILL
      if (dropShadow) {
        setShadowLayer(dim * (0.015f + 0.025f * clampedShadow), 0f, dim * 0.012f, Color.argb(shadowAlpha, 0, 0, 0))
      }
    }

    val textPaint = configurePaint(font, typeface, primary, tileH * 0.96f, ClockWeight.BLACK, false).apply {
      textAlign = Paint.Align.LEFT
      textScaleX = 0.88f
    }

    fun drawMetroDigitTile(glyph: String, centerX: Float, centerY: Float, paint: Paint) {
      val rect = RectF(
        centerX - tileW / 2f,
        centerY - tileH / 2f,
        centerX + tileW / 2f,
        centerY + tileH / 2f,
      )
      val pillPath = Path().apply {
        addRoundRect(rect, tileW * 0.42f, tileW * 0.42f, Path.Direction.CW)
      }

      val bounds = Rect()
      textPaint.getTextBounds(glyph, 0, glyph.length, bounds)
      val gx = centerX - bounds.exactCenterX()
      val gy = centerY - bounds.exactCenterY()

      val glyphPath = Path()
      textPaint.getTextPath(glyph, 0, glyph.length, gx, gy, glyphPath)

      // XOR between the rounded capsule tile and the bold sans-serif glyph creates
      // the exact high-fashion geometric inverted stencil from Screenshot 1, item 4!
      val stencilPath = Path()
      stencilPath.op(pillPath, glyphPath, Path.Op.XOR)
      canvas.drawPath(stencilPath, paint)
    }

    val cy = h / 2f
    if (horizontal) {
      val groupGap = gapX * 2.2f
      val totalW = tileW * 4f + gapX * 2f + groupGap
      val cx = computeAnchorX(w, totalW, alignment)
      val startX = cx - totalW / 2f + tileW / 2f
      drawMetroDigitTile(hh.substring(0, 1), startX, cy, paintPrimary)
      drawMetroDigitTile(hh.substring(1, 2), startX + tileW + gapX, cy, paintPrimary)
      drawMetroDigitTile(mm.substring(0, 1), startX + (tileW + gapX) * 2f + groupGap - gapX, cy, paintSecondary)
      drawMetroDigitTile(mm.substring(1, 2), startX + (tileW + gapX) * 3f + groupGap - gapX, cy, paintSecondary)
    } else {
      val dx = (tileW + gapX) / 2f
      val dy = (tileH + gapY) / 2f
      val cx = computeAnchorX(w, tileW * 2f + gapX, alignment)

      drawMetroDigitTile(hh.substring(0, 1), cx - dx, cy - dy, paintPrimary)
      drawMetroDigitTile(hh.substring(1, 2), cx + dx, cy - dy, paintPrimary)
      drawMetroDigitTile(mm.substring(0, 1), cx - dx, cy + dy, paintSecondary)
      drawMetroDigitTile(mm.substring(1, 2), cx + dx, cy + dy, paintSecondary)
    }
  }

  /**
   * 9. COMPACTE LIGNE — Single-line floating digital clock with crisp date below.
   */
  private fun drawPixelInline(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    scale: Float,
    scaleX: Float = 1.0f,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val timeStr = "$hh${config.colonStyle.separator}$mm"
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val letterSp = -0.03f + (spacing - 1f) * 0.16f
    val refSize = maxOf(w, h) * 0.85f
    val refTimePaint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
      this.textScaleX *= scaleX
      letterSpacing = letterSp
    }
    val rTime = Rect().also { refTimePaint.getTextBounds(timeStr, 0, timeStr.length, it) }

    val dateScale = config.dateScale.coerceIn(0.60f, 1.80f)
    val dateGapScale = config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)
    val hasSubLine = config.showDate || config.showWeather
    val subText = if (hasSubLine) buildSubLineText(now, config, weather) else ""
    val refDateSize = refSize * 0.24f * dateScale
    val refDatePaint = if (hasSubLine && subText.isNotEmpty()) {
      configurePaint(config.effectiveDateFont, dateTypeface, secondary, refDateSize, ClockWeight.REGULAR, config.dropShadow, shadowIntensity)
    } else {
      null
    }
    val rDate = if (hasSubLine && refDatePaint != null) {
      Rect().also { refDatePaint.getTextBounds(subText, 0, subText.length, it) }
    } else {
      Rect()
    }
    val refSubH = if (config.showWeather) maxOf(rDate.height().toFloat(), refDateSize * 1.48f) else rDate.height().toFloat()

    val refGap = refSize * 0.18f * dateGapScale
    val refTotalH = (if (hasSubLine) rTime.height() + refGap + refSubH else rTime.height().toFloat()).coerceAtLeast(1f)
    val refTimeW = (rTime.width().toFloat() + refSize * 0.03f).coerceAtLeast(1f)
    val maxFitFactor = minOf(
      (w * 0.95f) / refTimeW,
      (h * 0.95f) / refTotalH,
    )

    val maxTextSize = refSize * maxFitFactor * scale
    val timePaint = configurePaint(config.font, typeface, primary, maxTextSize, config.weight, config.dropShadow, shadowIntensity).apply {
      this.textScaleX *= scaleX
      letterSpacing = letterSp
    }
    val bTime = Rect().also { timePaint.getTextBounds(timeStr, 0, timeStr.length, it) }

    val dateSize = maxTextSize * 0.24f * dateScale
    val actualSubH = if (hasSubLine) refSubH * maxFitFactor * scale else 0f

    val maxW = bTime.width().toFloat()
    val cx = computeAnchorX(w, maxW, config.alignment)
    val actualGap = maxTextSize * 0.18f * dateGapScale
    val actualTotalH = if (hasSubLine) bTime.height() + actualGap + actualSubH else bTime.height().toFloat()
    val topEdge = (h - actualTotalH) / 2f
    val timeCy = topEdge + bTime.height() / 2f

    drawCenteredGlyph(canvas, timeStr, cx, timeCy, timePaint)

    if (!hasSubLine || subText.isEmpty()) return null
    val subCy = topEdge + bTime.height() + actualGap + actualSubH / 2f
    return drawSubLineRow(
      canvas = canvas,
      w = w,
      config = config,
      dateTypeface = dateTypeface,
      textColor = secondary,
      shadowIntensity = shadowIntensity,
      requestedTextSize = dateSize,
      subText = subText,
      subCenterY = subCy,
      weather = weather,
      drawWeatherIconStatic = drawWeatherIconStatic,
    )
  }

  /**
   * 7. ANALOGIQUE 12·3·6·9 — Exact match to Screenshot 2, item 3!
   * Cozy, bold cardinal numerals 12, 3, 6, 9 clustered closely in tonal shade,
   * with sleek Pixel pill-hands floating cleanly on top (and orbiting second dot safely outside numerals!).
   */
  private fun drawPixelAnalogBold(
    canvas: Canvas,
    w: Int,
    h: Int,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    primary: Int,
    secondary: Int,
    accent: Int,
    drawAnalogHands: Boolean,
    scale: Float,
  ) {
    val dim = minOf(w, h).toFloat()
    val cx = w / 2f
    val cy = h / 2f
    val radius = dim * 0.485f * scale

    // Subtle outer 12-tick ring
    val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = ColorUtils.setAlphaComponent(secondary, 110)
      strokeWidth = radius * 0.025f
      strokeCap = Paint.Cap.ROUND
    }
    for (i in 0 until 12) {
      if (i % 3 == 0) continue
      val a = (i * 30.0 - 90.0) * PI / 180.0
      canvas.drawCircle(
        cx + (cos(a) * radius * 0.86f).toFloat(),
        cy + (sin(a) * radius * 0.86f).toFloat(),
        radius * 0.022f,
        tickPaint,
      )
    }

    val numSize = radius * 0.56f
    val numPaint = configurePaint(config.font, typeface, secondary, numSize, ClockWeight.BLACK, config.dropShadow, config.shadowIntensity)
    val dist = radius * 0.62f

    drawCenteredGlyph(canvas, "12", cx, cy - dist, numPaint)
    drawCenteredGlyph(canvas, "3", cx + dist, cy, numPaint)
    drawCenteredGlyph(canvas, "6", cx, cy + dist, numPaint)
    drawCenteredGlyph(canvas, "9", cx - dist, cy, numPaint)

    if (!drawAnalogHands) return

    val hour = now.hour % 12
    val minute = now.minute
    val second = now.second

    val hourAngleDeg = (hour + minute / 60f) * 30f
    val minuteAngleDeg = (minute + second / 60f) * 6f
    val secondAngleRad = (second * 6f - 90f) * PI / 180.0

    // Sleek Google Pixel pill hour hand
    val hourHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = primary
      style = Paint.Style.FILL
      if (config.dropShadow) {
        setShadowLayer(6f, 0f, 3f, Color.argb(95, 0, 0, 0))
      }
    }
    canvas.withSave {
      canvas.rotate(hourAngleDeg, cx, cy)
      val hw = radius * 0.13f
      val rect = RectF(cx - hw / 2f, cy - radius * 0.48f, cx + hw / 2f, cy + radius * 0.08f)
      canvas.drawRoundRect(rect, hw / 2f, hw / 2f, hourHandPaint)
    }

    // Sleek Google Pixel outlined/slotted minute hand
    val minHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = primary
      style = Paint.Style.STROKE
      strokeWidth = radius * 0.055f
      if (config.dropShadow) {
        setShadowLayer(6f, 0f, 3f, Color.argb(95, 0, 0, 0))
      }
    }
    canvas.withSave {
      canvas.rotate(minuteAngleDeg, cx, cy)
      val mw = radius * 0.10f
      val rect = RectF(cx - mw / 2f, cy - radius * 0.74f, cx + mw / 2f, cy + radius * 0.10f)
      canvas.drawRoundRect(rect, mw / 2f, mw / 2f, minHandPaint)
    }

    val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = accent
      style = Paint.Style.FILL
    }
    if (config.showSeconds) {
      // Orbiting dot placed cleanly on outer perimeter (0.93r) so it NEVER collides with 12/3/6/9!
      canvas.drawCircle(
        cx + (cos(secondAngleRad) * radius * 0.93f).toFloat(),
        cy + (sin(secondAngleRad) * radius * 0.93f).toFloat(),
        radius * 0.052f,
        accentPaint,
      )
    }
    canvas.drawCircle(cx, cy, radius * 0.065f, accentPaint)
  }

  private enum class GlassKind { FROSTED, GLASSMORPHISM, LIQUID_GLASS }

  private fun drawGlassSurface(
    canvas: Canvas,
    w: Int,
    h: Int,
    kind: GlassKind,
    accent: Int,
    darkBackdrop: Boolean,
  ) {
    val inset = minOf(w, h) * 0.045f
    val rect = RectF(inset, inset, w - inset, h - inset)
    val radius = when (kind) {
      GlassKind.FROSTED -> minOf(w, h) * 0.16f
      GlassKind.GLASSMORPHISM -> minOf(w, h) * 0.20f
      GlassKind.LIQUID_GLASS -> minOf(w, h) * 0.36f
    }

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      setShadowLayer(minOf(w, h) * 0.045f, 0f, minOf(w, h) * 0.018f, Color.argb(if (darkBackdrop) 90 else 48, 0, 0, 0))
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = (minOf(w, h) * 0.014f).coerceAtLeast(2.2f)
    }

    when (kind) {
      GlassKind.FROSTED -> {
        val base = if (darkBackdrop) Color.argb(145, 24, 28, 38) else Color.argb(182, 255, 255, 255)
        fillPaint.color = ColorUtils.blendARGB(base, accent, 0.14f)
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        // Matte frosted top highlight
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(
              Color.argb(if (darkBackdrop) 62 else 120, 255, 255, 255),
              Color.argb(if (darkBackdrop) 12 else 28, 255, 255, 255),
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
          )
        }
        canvas.drawRoundRect(rect, radius, radius, sheenPaint)

        borderPaint.color = if (darkBackdrop) Color.argb(120, 255, 255, 255) else Color.argb(215, 255, 255, 255)
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
      }

      GlassKind.GLASSMORPHISM -> {
        val topLeft = ColorUtils.blendARGB(
          Color.argb(if (darkBackdrop) 120 else 170, 255, 255, 255),
          accent,
          0.28f,
        )
        val bottomRight = ColorUtils.blendARGB(
          Color.argb(if (darkBackdrop) 52 else 90, 255, 255, 255),
          accent,
          0.16f,
        )
        fillPaint.shader = LinearGradient(
          rect.left, rect.top, rect.right, rect.bottom,
          intArrayOf(topLeft, bottomRight),
          floatArrayOf(0f, 1f),
          Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        borderPaint.shader = LinearGradient(
          rect.left, rect.top, rect.right, rect.bottom,
          intArrayOf(
            Color.argb(if (darkBackdrop) 200 else 235, 255, 255, 255),
            ColorUtils.setAlphaComponent(accent, 95),
          ),
          floatArrayOf(0f, 1f),
          Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
      }

      GlassKind.LIQUID_GLASS -> {
        fillPaint.shader = LinearGradient(
          rect.left, rect.top, rect.right, rect.bottom,
          intArrayOf(
            ColorUtils.blendARGB(Color.argb(if (darkBackdrop) 138 else 195, 255, 255, 255), accent, 0.14f),
            ColorUtils.blendARGB(Color.argb(if (darkBackdrop) 64 else 118, 225, 240, 255), accent, 0.28f),
            ColorUtils.blendARGB(Color.argb(if (darkBackdrop) 110 else 165, 255, 255, 255), accent, 0.20f),
          ),
          floatArrayOf(0f, 0.50f, 1f),
          Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        // Top specular liquid crescent
        val glossRect = RectF(
          rect.left + inset * 0.5f,
          rect.top + inset * 0.35f,
          rect.right - inset * 0.5f,
          rect.top + rect.height() * 0.44f,
        )
        val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader = LinearGradient(
            glossRect.left, glossRect.top, glossRect.left, glossRect.bottom,
            Color.argb(if (darkBackdrop) 130 else 190, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
          )
        }
        canvas.drawRoundRect(glossRect, radius * 0.72f, radius * 0.72f, glossPaint)

        // Bright refractive rim border
        borderPaint.strokeWidth = (minOf(w, h) * 0.018f).coerceAtLeast(2.6f)
        borderPaint.shader = LinearGradient(
          rect.left, rect.top, rect.right, rect.bottom,
          intArrayOf(
            Color.argb(245, 255, 255, 255),
            ColorUtils.setAlphaComponent(accent, 140),
            Color.argb(215, 255, 255, 255),
          ),
          floatArrayOf(0f, 0.52f, 1f),
          Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
      }
    }
  }

  private fun drawLiquidGlassClock(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    accent: Int,
    scale: Float,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val timeStr = "$hh${config.colonStyle.separator}$mm"
    val (maxTextSize, dateSize, actualSubH) = measureInlineLayout(
      w, h, timeStr, now, config, typeface, dateTypeface, primary, secondary, scale, 1.0f, weather,
    )
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val letterSp = -0.03f + (spacing - 1f) * 0.16f
    val bTimeRef = configurePaint(config.font, typeface, primary, maxTextSize, config.weight, false, shadowIntensity).apply {
      letterSpacing = letterSp
    }
    val bTime = Rect().also { bTimeRef.getTextBounds(timeStr, 0, timeStr.length, it) }
    val hasSubLine = config.showDate || config.showWeather
    val subText = if (hasSubLine) buildSubLineText(now, config, weather) else ""
    val actualGap = maxTextSize * 0.18f * config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)
    val actualTotalH = if (hasSubLine) bTime.height() + actualGap + actualSubH else bTime.height().toFloat()
    val topEdge = (h - actualTotalH) / 2f
    val timeCy = topEdge + bTime.height() / 2f
    val cx = computeAnchorX(w, bTime.width().toFloat(), config.alignment)

    val glassTextPaint = configurePaint(config.font, typeface, primary, maxTextSize, config.weight, config.dropShadow, shadowIntensity).apply {
      letterSpacing = letterSp
      shader = LinearGradient(
        0f, topEdge, 0f, topEdge + bTime.height(),
        ColorUtils.blendARGB(primary, Color.WHITE, 0.32f),
        ColorUtils.blendARGB(primary, accent, 0.25f),
        Shader.TileMode.CLAMP,
      )
    }
    drawCenteredGlyph(canvas, timeStr, cx, timeCy, glassTextPaint)
    if (!hasSubLine || subText.isEmpty()) return null
    val subCy = topEdge + bTime.height() + actualGap + actualSubH / 2f
    return drawSubLineRow(canvas, w, config, dateTypeface, secondary, shadowIntensity, dateSize, subText, subCy, weather, drawWeatherIconStatic)
  }

  private fun measureInlineLayout(
    w: Int,
    h: Int,
    timeStr: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    scale: Float,
    scaleX: Float,
    weather: WeatherSnapshot,
  ): Triple<Float, Float, Float> {
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val letterSp = -0.03f + (spacing - 1f) * 0.16f
    val refSize = maxOf(w, h) * 0.85f
    val refTimePaint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
      this.textScaleX *= scaleX
      letterSpacing = letterSp
    }
    val rTime = Rect().also { refTimePaint.getTextBounds(timeStr, 0, timeStr.length, it) }
    val dateScale = config.dateScale.coerceIn(0.60f, 1.80f)
    val dateGapScale = config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)
    val hasSubLine = config.showDate || config.showWeather
    val subText = if (hasSubLine) buildSubLineText(now, config, weather) else ""
    val refDateSize = refSize * 0.24f * dateScale
    val refDatePaint = if (hasSubLine && subText.isNotEmpty()) {
      configurePaint(config.effectiveDateFont, dateTypeface, secondary, refDateSize, ClockWeight.REGULAR, config.dropShadow, shadowIntensity)
    } else null
    val rDate = if (hasSubLine && refDatePaint != null) {
      Rect().also { refDatePaint.getTextBounds(subText, 0, subText.length, it) }
    } else Rect()
    val refSubH = if (config.showWeather) maxOf(rDate.height().toFloat(), refDateSize * 1.48f) else rDate.height().toFloat()
    val refGap = refSize * 0.18f * dateGapScale
    val refTotalH = (if (hasSubLine) rTime.height() + refGap + refSubH else rTime.height().toFloat()).coerceAtLeast(1f)
    val refTimeW = (rTime.width().toFloat() + refSize * 0.03f).coerceAtLeast(1f)
    val maxFitFactor = minOf((w * 0.94f) / refTimeW, (h * 0.94f) / refTotalH)
    val maxTextSize = refSize * maxFitFactor * scale
    val actualSubH = if (hasSubLine) refSubH * maxFitFactor * scale else 0f
    return Triple(maxTextSize, maxTextSize * 0.24f * dateScale, actualSubH)
  }

  private fun drawOnePlusClock(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    scale: Float,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val timeStr = "$hh${config.colonStyle.separator}$mm"
    val (maxTextSize, dateSize, actualSubH) = measureInlineLayout(
      w, h, timeStr, now, config, typeface, dateTypeface, primary, secondary, scale, 1.0f, weather,
    )
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val basePaint = configurePaint(config.font, typeface, primary, maxTextSize, config.weight, config.dropShadow, shadowIntensity).apply {
      letterSpacing = -0.03f + (spacing - 1f) * 0.16f
      textAlign = Paint.Align.LEFT
    }
    val onePlusRed = Color.rgb(235, 0, 40)
    val hasDigitOne = timeStr.contains('1')
    val charWidths = FloatArray(timeStr.length) { idx -> basePaint.measureText(timeStr, idx, idx + 1) }
    val totalW = charWidths.sum()
    val bTime = Rect().also { basePaint.getTextBounds(timeStr, 0, timeStr.length, it) }
    val hasSubLine = config.showDate || config.showWeather
    val subText = if (hasSubLine) buildSubLineText(now, config, weather) else ""
    val actualGap = maxTextSize * 0.18f * config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)
    val actualTotalH = if (hasSubLine) bTime.height() + actualGap + actualSubH else bTime.height().toFloat()
    val topEdge = (h - actualTotalH) / 2f
    val timeCy = topEdge + bTime.height() / 2f
    val cx = computeAnchorX(w, totalW, config.alignment)
    val baseline = timeCy - (bTime.top + bTime.bottom) / 2f
    var cursorX = cx - totalW / 2f
    for (i in timeStr.indices) {
      val ch = timeStr[i].toString()
      val isAccentChar = if (hasDigitOne) timeStr[i] == '1' else i == 0
      basePaint.color = if (isAccentChar) onePlusRed else primary
      canvas.drawText(ch, cursorX, baseline, basePaint)
      cursorX += charWidths[i]
    }
    if (!hasSubLine || subText.isEmpty()) return null
    val subCy = topEdge + bTime.height() + actualGap + actualSubH / 2f
    return drawSubLineRow(canvas, w, config, dateTypeface, secondary, shadowIntensity, dateSize, subText, subCy, weather, drawWeatherIconStatic)
  }

  private fun drawLinedClock(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    scale: Float,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val timeStr = "$hh${config.colonStyle.separator}$mm"
    val (maxTextSize, dateSize, actualSubH) = measureInlineLayout(
      w, h, timeStr, now, config, typeface, dateTypeface, primary, secondary, scale, 1.0f, weather,
    )
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val letterSp = -0.02f + (spacing - 1f) * 0.16f
    val strokePaint = configurePaint(config.font, typeface, primary, maxTextSize, config.weight, config.dropShadow, shadowIntensity).apply {
      style = Paint.Style.STROKE
      strokeWidth = (maxTextSize * 0.042f).coerceAtLeast(2.2f)
      strokeJoin = Paint.Join.ROUND
      letterSpacing = letterSp
    }
    val innerFillPaint = configurePaint(config.font, typeface, ColorUtils.setAlphaComponent(primary, 26), maxTextSize, config.weight, false, shadowIntensity).apply {
      letterSpacing = letterSp
    }
    val bTime = Rect().also { strokePaint.getTextBounds(timeStr, 0, timeStr.length, it) }
    val hasSubLine = config.showDate || config.showWeather
    val subText = if (hasSubLine) buildSubLineText(now, config, weather) else ""
    val actualGap = maxTextSize * 0.18f * config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)
    val actualTotalH = if (hasSubLine) bTime.height() + actualGap + actualSubH else bTime.height().toFloat()
    val topEdge = (h - actualTotalH) / 2f
    val timeCy = topEdge + bTime.height() / 2f
    val cx = computeAnchorX(w, bTime.width().toFloat(), config.alignment)
    drawCenteredGlyph(canvas, timeStr, cx, timeCy, innerFillPaint)
    drawCenteredGlyph(canvas, timeStr, cx, timeCy, strokePaint)
    if (!hasSubLine || subText.isEmpty()) return null
    val subCy = topEdge + bTime.height() + actualGap + actualSubH / 2f
    return drawSubLineRow(canvas, w, config, dateTypeface, secondary, shadowIntensity, dateSize, subText, subCy, weather, drawWeatherIconStatic)
  }

  private fun drawColorOsClock(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    accent: Int,
    scale: Float,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val sep = config.colonStyle.separator
    val timeStr = "$hh$sep$mm"
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val letterSp = -0.03f + (spacing - 1f) * 0.16f

    // ColorOS Aquamorphic split: Time on left | Vertical accent bar | Date & Weather on right
    val hasSideMeta = (config.showDate || config.showWeather) && w >= h * 1.15f
    if (!hasSideMeta) {
      // Compact/square fallback: stacked HH (primary) over MM (accent/secondary) with left accent bar
      val refSize = h * 0.44f * scale
      val hhPaint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity)
      val mmPaint = configurePaint(config.font, typeface, accent, refSize, config.weight, config.dropShadow, shadowIntensity)
      val bHh = Rect().also { hhPaint.getTextBounds(hh, 0, hh.length, it) }
      val bMm = Rect().also { mmPaint.getTextBounds(mm, 0, mm.length, it) }
      val stackGap = refSize * 0.10f
      val totalH = bHh.height() + stackGap + bMm.height()
      val topY = (h - totalH) / 2f
      val barW = (refSize * 0.09f).coerceAtLeast(4f)
      val cx = w / 2f + barW * 0.8f
      val barX = (cx - maxOf(bHh.width(), bMm.width()) / 2f - barW * 2.1f).coerceAtLeast(w * 0.06f)
      val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
      canvas.drawRoundRect(RectF(barX, topY, barX + barW, topY + totalH), barW / 2f, barW / 2f, barPaint)
      drawCenteredGlyph(canvas, hh, cx, topY + bHh.height() / 2f, hhPaint)
      drawCenteredGlyph(canvas, mm, cx, topY + bHh.height() + stackGap + bMm.height() / 2f, mmPaint)
      return null
    }

    val timeAreaW = w * 0.56f
    val refSize = minOf(timeAreaW * 0.42f, h * 0.56f) * scale
    val paint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
      letterSpacing = letterSp
      textAlign = Paint.Align.LEFT
    }
    val wHh = paint.measureText(hh)
    val wSep = paint.measureText(sep)
    val wMm = paint.measureText(mm)
    val totalTimeW = wHh + wSep + wMm
    val fit = ((timeAreaW * 0.90f) / totalTimeW.coerceAtLeast(1f)).coerceAtMost(1.18f)
    paint.textSize = refSize * fit
    val bTime = Rect().also { paint.getTextBounds(timeStr, 0, timeStr.length, it) }
    val scaledW = paint.measureText(hh) + paint.measureText(sep) + paint.measureText(mm)
    val startX = (timeAreaW - scaledW) * 0.52f
    val baseline = h / 2f - (bTime.top + bTime.bottom) / 2f

    paint.color = primary
    canvas.drawText(hh, startX, baseline, paint)
    paint.color = accent
    canvas.drawText(sep, startX + paint.measureText(hh), baseline, paint)
    paint.color = secondary
    canvas.drawText(mm, startX + paint.measureText(hh) + paint.measureText(sep), baseline, paint)

    // Vertical Aquamorphic divider pill
    val barX = timeAreaW + w * 0.015f
    val barW = (refSize * 0.055f).coerceAtLeast(4f)
    val barTop = h * 0.24f
    val barBottom = h * 0.76f
    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
    canvas.drawRoundRect(RectF(barX, barTop, barX + barW, barBottom), barW / 2f, barW / 2f, barPaint)

    // Right column: Date + Weather
    val rightX = barX + barW + w * 0.035f
    val metaSize = (h * 0.145f * config.dateScale.coerceIn(0.6f, 1.5f)).coerceAtLeast(12f)
    val datePaint = configurePaint(config.effectiveDateFont, dateTypeface, primary, metaSize, ClockWeight.BOLD, config.dropShadow, shadowIntensity).apply {
      textAlign = Paint.Align.LEFT
    }
    val dateStr = if (config.showDate) formatClockDate(now, config.dateFormat) else ""
    val tempStr = if (config.showWeather) {
      val t = weather.formattedTemp(config.weatherUnit, withUnitLetter = false)
      if (config.showWeatherCity) "$t ${weather.cityName}" else t
    } else ""

    if (dateStr.isNotEmpty()) {
      canvas.drawText(dateStr, rightX, h * 0.44f, datePaint)
    }
    if (tempStr.isNotEmpty()) {
      val iconSize = metaSize * 1.25f
      val iconCx = rightX + iconSize / 2f
      val iconCy = if (dateStr.isNotEmpty()) h * 0.64f else h * 0.50f
      if (drawWeatherIconStatic) {
        PixelWeatherDrawer.drawWeatherIcon(
          canvas = canvas,
          condition = weather.condition,
          cx = iconCx,
          cy = iconCy,
          size = iconSize,
          phase = 0.25f,
        )
      }
      val tempPaint = configurePaint(config.effectiveDateFont, dateTypeface, secondary, metaSize * 0.95f, ClockWeight.REGULAR, config.dropShadow, shadowIntensity).apply {
        textAlign = Paint.Align.LEFT
      }
      canvas.drawText(tempStr, rightX + iconSize + metaSize * 0.35f, iconCy + metaSize * 0.32f, tempPaint)
      return WeatherIconSlot(iconCx, iconCy, iconSize, weather.condition)
    }
    return null
  }

  private fun drawTranslucentClock(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    scale: Float,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val timeStr = "$hh${config.colonStyle.separator}$mm"
    val (maxTextSize, dateSize, actualSubH) = measureInlineLayout(
      w, h, timeStr, now, config, typeface, dateTypeface, primary, secondary, scale, 1.0f, weather,
    )
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val letterSp = -0.03f + (spacing - 1f) * 0.16f
    val fillPaint = configurePaint(config.font, typeface, ColorUtils.setAlphaComponent(primary, 112), maxTextSize, config.weight, config.dropShadow, shadowIntensity * 0.7f).apply {
      letterSpacing = letterSp
    }
    val rimPaint = configurePaint(config.font, typeface, ColorUtils.setAlphaComponent(primary, 195), maxTextSize, config.weight, false, shadowIntensity).apply {
      style = Paint.Style.STROKE
      strokeWidth = (maxTextSize * 0.022f).coerceAtLeast(1.4f)
      letterSpacing = letterSp
    }
    val bTime = Rect().also { fillPaint.getTextBounds(timeStr, 0, timeStr.length, it) }
    val hasSubLine = config.showDate || config.showWeather
    val subText = if (hasSubLine) buildSubLineText(now, config, weather) else ""
    val actualGap = maxTextSize * 0.18f * config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)
    val actualTotalH = if (hasSubLine) bTime.height() + actualGap + actualSubH else bTime.height().toFloat()
    val topEdge = (h - actualTotalH) / 2f
    val timeCy = topEdge + bTime.height() / 2f
    val cx = computeAnchorX(w, bTime.width().toFloat(), config.alignment)
    drawCenteredGlyph(canvas, timeStr, cx, timeCy, fillPaint)
    drawCenteredGlyph(canvas, timeStr, cx, timeCy, rimPaint)
    if (!hasSubLine || subText.isEmpty()) return null
    val subCy = topEdge + bTime.height() + actualGap + actualSubH / 2f
    return drawSubLineRow(
      canvas, w, config, dateTypeface,
      ColorUtils.setAlphaComponent(secondary, 175),
      shadowIntensity, dateSize, subText, subCy, weather, drawWeatherIconStatic,
    )
  }

  private fun drawHyperOsClock(
    canvas: Canvas,
    w: Int,
    h: Int,
    hh: String,
    mm: String,
    now: ZonedDateTime,
    config: ClockWidgetConfig,
    typeface: Typeface,
    dateTypeface: Typeface,
    primary: Int,
    secondary: Int,
    accent: Int,
    scale: Float,
    horizontal: Boolean,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val hasFooter = config.showDate || config.showWeather
    val clockAreaH = if (hasFooter) (h * 0.78f).roundToInt().coerceAtLeast(100) else h
    if (horizontal) {
      drawPixelInline(canvas, w, clockAreaH, hh, mm, now, config.copy(showDate = false, showWeather = false), typeface, dateTypeface, primary, secondary, scale, scaleX = 0.78f, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
    } else {
      drawPixelStacked(canvas, w, clockAreaH, hh, mm, now, config.copy(showDate = false, showWeather = false), typeface, dateTypeface, primary, secondary, scale, scaleX = 0.78f, tight = true, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
    }
    if (!hasFooter) return null
    val pillCy = clockAreaH + (h - clockAreaH) / 2f
    val pillH = ((h - clockAreaH) * 0.76f).coerceAtLeast(24f)
    val pillW = (w * 0.72f).coerceAtLeast(pillH * 3.2f)
    val pillRect = RectF(
      (w - pillW) / 2f,
      pillCy - pillH / 2f,
      (w + pillW) / 2f,
      pillCy + pillH / 2f,
    )
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = ColorUtils.setAlphaComponent(accent, 48)
      style = Paint.Style.FILL
    }
    canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint)
    val subText = buildSubLineText(now, config, weather)
    if (subText.isEmpty()) return null
    return drawSubLineRow(
      canvas = canvas,
      w = w,
      config = config,
      dateTypeface = dateTypeface,
      textColor = primary,
      shadowIntensity = config.shadowIntensity,
      requestedTextSize = (pillH * 0.52f).coerceAtLeast(12f),
      subText = subText,
      subCenterY = pillCy,
      weather = weather,
      drawWeatherIconStatic = drawWeatherIconStatic,
    )
  }
}
