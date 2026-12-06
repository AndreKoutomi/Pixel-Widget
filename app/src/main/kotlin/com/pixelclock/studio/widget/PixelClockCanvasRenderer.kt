package com.pixelclock.studio.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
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
import com.pixelclock.studio.model.AppLocaleHelper
import com.pixelclock.studio.model.ClockAlignment
import com.pixelclock.studio.model.ClockBackgroundStyle
import com.pixelclock.studio.model.ClockDateFormat
import com.pixelclock.studio.model.ClockFont
import com.pixelclock.studio.model.ClockOrientation
import com.pixelclock.studio.model.ClockStyle
import com.pixelclock.studio.model.ClockWeight
import com.pixelclock.studio.model.ClockWidgetConfig
import com.pixelclock.studio.model.MonetColorGroup
import com.pixelclock.studio.ui.theme.WallpaperAdaptiveColorEngine
import com.pixelclock.studio.ui.theme.WallpaperZoneAnalysis
import com.pixelclock.studio.ui.theme.resolveLockClockColors
import com.pixelclock.studio.weather.LucideWeatherDrawer
import com.pixelclock.studio.weather.PixelWeatherDrawer
import com.pixelclock.studio.weather.WeatherCondition
import com.pixelclock.studio.weather.WeatherSnapshot
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class WeatherIconPack {
  PIXEL,
  LUCIDE,
}

data class WeatherIconSlot(
  val centerX: Float,
  val centerY: Float,
  val size: Float,
  val condition: WeatherCondition,
  val iconPack: WeatherIconPack = WeatherIconPack.PIXEL,
  val tintArgb: Int? = null,
  val withShadow: Boolean = false,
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

  private data class ActiveWeightContext(
    val clockTypeface: Typeface,
    val dateTypeface: Typeface,
    val clockWeight: ClockWeight,
    val clockAxis: Int,
    val dateAxis: Int,
    val hasExplicitDateWeight: Boolean,
    val locale: Locale,
    val monetGroup: MonetColorGroup,
  )

  private val activeWeightContext = ThreadLocal<ActiveWeightContext?>()
  private val typefaceCache = ConcurrentHashMap<Pair<Int, Int>, Typeface>()

  fun loadTypeface(context: Context, font: ClockFont, weightAxis: Int = 500): Typeface {
    val snapped = if (font.isVariableWeight) {
      ((weightAxis.coerceIn(100, 900) + 5) / 10) * 10
    } else {
      0
    }
    return typefaceCache.getOrPut(font.fontRes to snapped) {
      if (font.isVariableWeight && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        runCatching {
          val fontObj = android.graphics.fonts.Font.Builder(context.resources, font.fontRes)
            .setFontVariationSettings("'wght' $snapped")
            .build()
          val family = android.graphics.fonts.FontFamily.Builder(fontObj).build()
          Typeface.CustomFallbackBuilder(family).build()
        }.getOrNull()
          ?: ResourcesCompat.getFont(context, font.fontRes)
          ?: Typeface.SANS_SERIF
      } else {
        ResourcesCompat.getFont(context, font.fontRes) ?: Typeface.SANS_SERIF
      }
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
    val colors = resolveLockClockColors(
      context = context,
      monetGroup = config.monetGroup,
      wallpaperAnalysis = analysis,
      highContrastLightBackdrop = config.highContrastLightBackdrop,
    )
    val primary = colors.primary.toArgb()
    val secondary = colors.secondary.toArgb()
    val accent = colors.accent.toArgb()
    val typeface = loadTypeface(context, config.font, config.effectiveWeightAxis)
    val dateTypeface = loadTypeface(context, config.effectiveDateFont, config.effectiveDateWeightAxis)

    activeWeightContext.set(
      ActiveWeightContext(
        clockTypeface = typeface,
        dateTypeface = dateTypeface,
        clockWeight = config.weight,
        clockAxis = config.effectiveWeightAxis,
        dateAxis = config.effectiveDateWeightAxis,
        hasExplicitDateWeight = config.dateFontWeightAxis != null,
        locale = AppLocaleHelper.resolveLocale(context),
        monetGroup = config.monetGroup,
      )
    )
    try {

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
      ClockStyle.HYPER_OS -> weatherSlot = drawHyperOsClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, horizontal, weather, drawWeatherIconStatic
      )
      ClockStyle.DUO_WEATHER -> weatherSlot = drawDuoWeatherClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.METEO_SIDE_CAPSULE -> weatherSlot = drawMeteoSideCapsuleClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.ATMOS_SPLIT -> weatherSlot = drawAtmosSplitClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, effectiveDarkBackdrop, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.LUCIDE_HORIZON -> weatherSlot = drawLucideHorizonClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.LUCIDE_STACK -> weatherSlot = drawLucideStackClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.LUCIDE_EDITORIAL -> weatherSlot = drawLucideEditorialClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, weather, drawWeatherIconStatic
      )
      ClockStyle.LUCIDE_HERO -> weatherSlot = drawLucideHeroClock(
        canvas, safeW, safeH, hh, mm, now, config, typeface, dateTypeface, primary, secondary, accent, scale, weather, drawWeatherIconStatic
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

    val finalWeatherSlot = weatherSlot?.copy(withShadow = config.weatherIconShadow)
    if (!drawWeatherIconStatic && config.weatherIconShadow && finalWeatherSlot != null && finalWeatherSlot.size > 0f) {
      val sR = finalWeatherSlot.size * 0.48f
      val sCx = finalWeatherSlot.centerX
      val sCy = finalWeatherSlot.centerY + finalWeatherSlot.size * 0.08f
      val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
          sCx,
          sCy,
          sR.coerceAtLeast(1f),
          intArrayOf(Color.argb(92, 0, 0, 0), Color.argb(36, 0, 0, 0), Color.TRANSPARENT),
          floatArrayOf(0f, 0.55f, 1f),
          Shader.TileMode.CLAMP,
        )
      }
      canvas.drawCircle(sCx, sCy, sR, shadowPaint)
    }

    if (layerId != -1) {
      canvas.restoreToCount(layerId)
    }

    return ClockRenderResult(bitmap = bitmap, weatherSlot = finalWeatherSlot)
    } finally {
      activeWeightContext.remove()
    }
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

  private fun activeLocale(): Locale = activeWeightContext.get()?.locale ?: Locale.getDefault()

  private fun weatherLabel(weather: WeatherSnapshot): String = weather.condition.localizedLabel(activeLocale())

  private fun formatClockDate(now: ZonedDateTime, format: ClockDateFormat): String {
    val locale = activeLocale()
    return now.format(DateTimeFormatter.ofPattern(format.pattern, locale))
      .replaceFirstChar { it.uppercase(locale) }
  }

  private fun resolveContinuousWeightAxis(
    typeface: Typeface,
    weight: ClockWeight,
    weightAxisOverride: Int? = null,
  ): Int {
    if (weightAxisOverride != null) return weightAxisOverride.coerceIn(100, 900)
    val ctx = activeWeightContext.get() ?: return weight.wghtAxis
    return when {
      ctx.hasExplicitDateWeight && typeface === ctx.dateTypeface && (typeface !== ctx.clockTypeface || weight != ctx.clockWeight) -> ctx.dateAxis
      weight == ctx.clockWeight && typeface === ctx.clockTypeface -> ctx.clockAxis
      else -> weight.wghtAxis
    }.coerceIn(100, 900)
  }

  private fun configurePaint(
    font: ClockFont,
    typeface: Typeface,
    color: Int,
    textSize: Float,
    weight: ClockWeight,
    dropShadow: Boolean,
    shadowIntensity: Float = 0.55f,
    weightAxisOverride: Int? = null,
  ): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
    val wght = resolveContinuousWeightAxis(typeface, weight, weightAxisOverride)
    this.typeface = typeface
    this.color = color
    this.textSize = textSize
    this.textAlign = Paint.Align.CENTER
    if (font.isVariableWeight) {
      this.fontVariationSettings = "'wght' $wght"
    } else {
      // Smooth continuous boldness synthesis for single-weight static fonts (100..900)
      if (wght > 500) {
        val boldFraction = ((wght - 500f) / 400f).coerceIn(0f, 1f)
        this.style = Paint.Style.FILL_AND_STROKE
        this.strokeWidth = textSize * (0.055f * boldFraction)
        this.strokeJoin = Paint.Join.ROUND
        this.strokeCap = Paint.Cap.ROUND
      } else if (wght < 500) {
        val thinFraction = ((500f - wght) / 400f).coerceIn(0f, 1f)
        this.textScaleX = 1.0f - 0.14f * thinFraction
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
    val refPrimary = configurePaint(font, typeface, primary, refSize, weight, dropShadow, shadowIntensity)
    val refSecondary = configurePaint(font, typeface, secondary, refSize, weight, dropShadow, shadowIntensity)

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
    val pPrimary = configurePaint(font, typeface, primary, digitSize, weight, dropShadow, shadowIntensity)
    val pSecondary = configurePaint(font, typeface, secondary, digitSize, weight, dropShadow, shadowIntensity)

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
    val activeWght = activeWeightContext.get()?.clockAxis ?: weight.wghtAxis
    val bubbleStrokeFactor = 0.014f + ((activeWght - 100f) / 800f).coerceIn(0f, 1f) * 0.044f
    val refPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.typeface = typeface
      this.textSize = refSize
      if (font.isVariableWeight) {
        this.fontVariationSettings = "'wght' $activeWght"
      }
      style = Paint.Style.FILL_AND_STROKE
      strokeWidth = refSize * bubbleStrokeFactor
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
          this.fontVariationSettings = "'wght' $activeWght"
        }
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = digitSize * bubbleStrokeFactor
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
          this.fontVariationSettings = "'wght' $activeWght"
        }
        color = rimAlphaColor
        style = Paint.Style.STROKE
        strokeWidth = digitSize * (bubbleStrokeFactor + 0.030f)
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
      config.effectiveDateFont, dateTypeface, textColor, subSize, ClockWeight.REGULAR, config.dropShadow, shadowIntensity, config.dateFontWeightAxis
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
          config.effectiveDateFont, dateTypeface, textColor, subSize, ClockWeight.REGULAR, config.dropShadow, shadowIntensity, config.dateFontWeightAxis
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
          withShadow = config.weatherIconShadow,
        )
      }
      drawCenteredGlyph(canvas, subText, textCx, subCenterY, paint)
      return WeatherIconSlot(iconCx, subCenterY, iconSize, weather.condition)
    }

    if (bSub.width() > w * 0.94f && bSub.width() > 0) {
      subSize *= (w * 0.94f) / bSub.width().toFloat()
      paint = configurePaint(
        config.effectiveDateFont, dateTypeface, textColor, subSize, ClockWeight.REGULAR, config.dropShadow, shadowIntensity, config.dateFontWeightAxis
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
    val dateStr = formatClockDate(now, config.dateFormat).uppercase(activeLocale())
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
          withShadow = config.weatherIconShadow,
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
    val linedWght = config.effectiveWeightAxis
    val linedStrokeRatio = 0.020f + ((linedWght - 100f) / 800f).coerceIn(0f, 1f) * 0.048f
    val strokePaint = configurePaint(config.font, typeface, primary, maxTextSize, config.weight, config.dropShadow, shadowIntensity).apply {
      style = Paint.Style.STROKE
      strokeWidth = (maxTextSize * linedStrokeRatio).coerceAtLeast(2.0f)
      strokeJoin = Paint.Join.ROUND
      strokeCap = Paint.Cap.ROUND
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
          withShadow = config.weatherIconShadow,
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
    return if (horizontal) {
      drawPixelInline(canvas, w, h, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 0.78f, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
    } else {
      drawPixelStacked(canvas, w, h, hh, mm, now, config, typeface, dateTypeface, primary, secondary, scale, scaleX = 0.78f, tight = true, weather = weather, drawWeatherIconStatic = drawWeatherIconStatic)
    }
  }

  /**
   * Blends the wallpaper's Monet accent with a subtle weather-condition tone so floating numerals
   * and indicators stay cohesive with the home screen while reacting dynamically to the weather.
   */
  private fun resolveAdaptiveWeatherAccent(accent: Int, condition: WeatherCondition): Int {
    if (activeWeightContext.get()?.monetGroup == MonetColorGroup.MONOCHROME) return accent
    val weatherTone = when (condition) {
      WeatherCondition.CLEAR_DAY -> Color.rgb(255, 183, 77)
      WeatherCondition.CLEAR_NIGHT,
      WeatherCondition.PARTLY_CLOUDY_NIGHT,
      -> Color.rgb(140, 158, 255)
      WeatherCondition.PARTLY_CLOUDY_DAY -> Color.rgb(255, 213, 79)
      WeatherCondition.CLOUDY,
      WeatherCondition.FOG,
      -> Color.rgb(144, 164, 174)
      WeatherCondition.DRIZZLE,
      WeatherCondition.RAIN,
      WeatherCondition.HEAVY_RAIN,
      -> Color.rgb(79, 195, 247)
      WeatherCondition.SNOW -> Color.rgb(179, 229, 252)
      WeatherCondition.THUNDERSTORM -> Color.rgb(179, 136, 255)
    }
    return ColorUtils.blendARGB(accent, weatherTone, 0.22f)
  }

  private fun fitSingleLineTextSize(
    paint: Paint,
    text: String,
    maxWidth: Float,
    initialSize: Float,
    minSize: Float = 9f,
  ): Float {
    paint.textSize = initialSize
    val w = paint.measureText(text)
    return if (w > maxWidth && w > 0f) {
      (initialSize * (maxWidth / w)).coerceAtLeast(minSize)
    } else {
      initialSize
    }
  }

  /**
   * Duo Météo — Frameless floating sculptural stacked HH/MM paired with open side weather.
   * Adapts smoothly between wide and compact/square widgets with zero background fill.
   */
  private fun drawDuoWeatherClock(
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
    val adaptiveAccent = resolveAdaptiveWeatherAccent(accent, weather.condition)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val letterSp = -0.04f + (spacing - 1f) * 0.14f
    val dateScale = config.dateScale.coerceIn(0.60f, 1.50f)

    val padX = w * 0.045f
    val padY = h * 0.06f
    val availW = (w - padX * 2f).coerceAtLeast(100f)
    val availH = (h - padY * 2f).coerceAtLeast(80f)
    val isWide = w >= h * 1.15f
    val maxLeftW = availW * if (isWide) 0.42f else 0.48f

    // Measure stacked HH / MM
    val refSize = minOf(maxLeftW * 0.84f, availH * 0.48f)
    val refPaint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
      letterSpacing = letterSp
    }
    val bHh = Rect().also { refPaint.getTextBounds(hh, 0, hh.length, it) }
    val bMm = Rect().also { refPaint.getTextBounds(mm, 0, mm.length, it) }
    val refStackGap = refSize * 0.07f
    val refTotalH = (bHh.height() + refStackGap + bMm.height()).coerceAtLeast(1f)
    val refMaxW = maxOf(bHh.width(), bMm.width()).toFloat().coerceAtLeast(1f)
    val fit = minOf((maxLeftW * 0.96f) / refMaxW, (availH * 0.94f) / refTotalH) * scale
    val digitSize = refSize * fit

    val hhPaint = configurePaint(config.font, typeface, primary, digitSize, config.weight, config.dropShadow, shadowIntensity).apply {
      letterSpacing = letterSp
    }
    val mmPaint = configurePaint(config.font, typeface, adaptiveAccent, digitSize, config.weight, config.dropShadow, shadowIntensity).apply {
      letterSpacing = letterSp
    }
    val sHh = Rect().also { hhPaint.getTextBounds(hh, 0, hh.length, it) }
    val sMm = Rect().also { mmPaint.getTextBounds(mm, 0, mm.length, it) }
    val stackGap = digitSize * 0.07f
    val digitsW = maxOf(sHh.width(), sMm.width()).toFloat().coerceAtLeast(1f)
    val digitsH = (sHh.height() + stackGap + sMm.height()).coerceAtLeast(1f)
    val digitsTop = (h - digitsH) / 2f

    val gapW = (availW * 0.065f).coerceIn(10f, 32f)
    val maxRightW = (availW - digitsW - gapW).coerceAtLeast(availW * 0.36f)
    val tempStr = weather.formattedTemp(config.weatherUnit)

    if (isWide) {
      val iconSize = minOf(digitsH * 0.38f, maxRightW * 0.32f).coerceAtLeast(18f)
      val iconTextGap = iconSize * 0.24f
      val tempPaint = configurePaint(
        config.font, typeface, primary, (digitsH * 0.32f).coerceAtLeast(13f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      tempPaint.textSize = fitSingleLineTextSize(tempPaint, tempStr, (maxRightW - iconSize - iconTextGap).coerceAtLeast(24f), tempPaint.textSize, 11f)
      val bTemp = Rect().also { tempPaint.getTextBounds(tempStr, 0, tempStr.length, it) }
      val row1W = iconSize + iconTextGap + bTemp.width()

      val condStr = if (config.showWeatherCity && weather.cityName.isNotBlank()) {
        "${weatherLabel(weather)} · ${weather.cityName}"
      } else {
        weatherLabel(weather)
      }
      val condPaint = configurePaint(
        config.effectiveDateFont, dateTypeface, adaptiveAccent, (digitsH * 0.165f * dateScale).coerceAtLeast(10f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      condPaint.textSize = fitSingleLineTextSize(condPaint, condStr, maxRightW, condPaint.textSize, 9f)
      val bCond = Rect().also { condPaint.getTextBounds(condStr, 0, condStr.length, it) }

      val dateStr = if (config.showDate) formatClockDate(now, config.dateFormat) else ""
      val datePaint = configurePaint(
        config.effectiveDateFont, dateTypeface, secondary, (digitsH * 0.155f * dateScale).coerceAtLeast(9.5f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      val bDate = if (dateStr.isNotEmpty()) {
        datePaint.textSize = fitSingleLineTextSize(datePaint, dateStr, maxRightW, datePaint.textSize, 8.5f)
        Rect().also { datePaint.getTextBounds(dateStr, 0, dateStr.length, it) }
      } else Rect()

      val rightContentW = maxOf(row1W, bCond.width().toFloat(), bDate.width().toFloat()).coerceAtMost(maxRightW)
      val totalCompW = digitsW + gapW + rightContentW
      val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

      val leftCx = compLeft + digitsW / 2f
      drawCenteredGlyph(canvas, hh, leftCx, digitsTop + sHh.height() / 2f, hhPaint)
      drawCenteredGlyph(canvas, mm, leftCx, digitsTop + sHh.height() + stackGap + sMm.height() / 2f, mmPaint)

      val rightLeft = compLeft + digitsW + gapW
      val rowGap = digitsH * 0.10f * config.dateGapScale.coerceIn(0.45f, 1.35f)
      val row1H = maxOf(iconSize, bTemp.height().toFloat())
      val rightBlockH = row1H + rowGap + bCond.height() + if (dateStr.isNotEmpty()) (rowGap * 0.85f + bDate.height()) else 0f
      val rightTop = (h - rightBlockH) / 2f

      val row1Cy = rightTop + row1H / 2f
      val iconCx = rightLeft + iconSize / 2f
      if (drawWeatherIconStatic) {
        PixelWeatherDrawer.drawWeatherIcon(
          canvas = canvas,
          condition = weather.condition,
          cx = iconCx,
          cy = row1Cy,
          size = iconSize,
          phase = 0.20f,
          withShadow = config.weatherIconShadow,
        )
      }
      canvas.drawText(tempStr, rightLeft + iconSize + iconTextGap, row1Cy - (bTemp.top + bTemp.bottom) / 2f, tempPaint)

      val condCy = rightTop + row1H + rowGap + bCond.height() / 2f
      canvas.drawText(condStr, rightLeft, condCy - (bCond.top + bCond.bottom) / 2f, condPaint)

      if (dateStr.isNotEmpty()) {
        val dateCy = rightTop + row1H + rowGap + bCond.height() + rowGap * 0.85f + bDate.height() / 2f
        canvas.drawText(dateStr, rightLeft, dateCy - (bDate.top + bDate.bottom) / 2f, datePaint)
      }
      return WeatherIconSlot(iconCx, row1Cy, iconSize, weather.condition)
    } else {
      // Compact/square adaptive layout: floating centered weather stack beside HH/MM
      val iconSize = minOf(digitsH * 0.36f, maxRightW * 0.62f).coerceAtLeast(18f)
      val tempPaint = configurePaint(
        config.font, typeface, primary, (digitsH * 0.25f).coerceAtLeast(12f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
      )
      tempPaint.textSize = fitSingleLineTextSize(tempPaint, tempStr, maxRightW, tempPaint.textSize, 10f)
      val bTemp = Rect().also { tempPaint.getTextBounds(tempStr, 0, tempStr.length, it) }

      val metaStr = if (config.showDate) formatClockDate(now, config.dateFormat) else weatherLabel(weather)
      val metaPaint = configurePaint(
        config.effectiveDateFont, dateTypeface, secondary, (digitsH * 0.135f * dateScale).coerceAtLeast(9f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
      )
      metaPaint.textSize = fitSingleLineTextSize(metaPaint, metaStr, maxRightW, metaPaint.textSize, 8.5f)
      val bMeta = Rect().also { metaPaint.getTextBounds(metaStr, 0, metaStr.length, it) }

      val rightContentW = maxOf(iconSize, bTemp.width().toFloat(), bMeta.width().toFloat()).coerceAtMost(maxRightW)
      val totalCompW = digitsW + gapW + rightContentW
      val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

      val leftCx = compLeft + digitsW / 2f
      drawCenteredGlyph(canvas, hh, leftCx, digitsTop + sHh.height() / 2f, hhPaint)
      drawCenteredGlyph(canvas, mm, leftCx, digitsTop + sHh.height() + stackGap + sMm.height() / 2f, mmPaint)

      val rightCx = compLeft + digitsW + gapW + rightContentW / 2f
      val vGap = digitsH * 0.08f
      val stackH = iconSize + vGap + bTemp.height() + vGap + bMeta.height()
      val rTop = (h - stackH) / 2f
      val iconCy = rTop + iconSize / 2f
      if (drawWeatherIconStatic) {
        PixelWeatherDrawer.drawWeatherIcon(
          canvas = canvas,
          condition = weather.condition,
          cx = rightCx,
          cy = iconCy,
          size = iconSize,
          phase = 0.20f,
          withShadow = config.weatherIconShadow,
        )
      }
      drawCenteredGlyph(canvas, tempStr, rightCx, rTop + iconSize + vGap + bTemp.height() / 2f, tempPaint)
      drawCenteredGlyph(canvas, metaStr, rightCx, rTop + iconSize + vGap + bTemp.height() + vGap + bMeta.height() / 2f, metaPaint)
      return WeatherIconSlot(rightCx, iconCy, iconSize, weather.condition)
    }
  }

  /**
   * Météo Latérale — Frameless wide inline clock + thin dynamic accent hairline + floating side weather.
   * Automatically adapts to stacked numerals on compact/square widgets with zero background fill.
   */
  private fun drawMeteoSideCapsuleClock(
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
    val adaptiveAccent = resolveAdaptiveWeatherAccent(accent, weather.condition)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val letterSp = -0.03f + (spacing - 1f) * 0.14f
    val sep = config.colonStyle.separator
    val timeStr = "$hh$sep$mm"
    val dateScale = config.dateScale.coerceIn(0.60f, 1.50f)
    val dateGapScale = config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)

    val padX = w * 0.045f
    val padY = h * 0.07f
    val availW = (w - padX * 2f).coerceAtLeast(100f)
    val availH = (h - padY * 2f).coerceAtLeast(80f)
    val isWide = w >= h * 1.15f
    val dividerW = (minOf(w, h) * 0.014f).coerceIn(2f, 4f)
    val sideGap = (availW * 0.042f).coerceIn(8f, 24f)

    val tempStr = weather.formattedTemp(config.weatherUnit)
    val subLabel = if (config.showWeatherCity && weather.cityName.isNotBlank()) weather.cityName else weatherLabel(weather)

    if (isWide) {
      val maxLeftW = availW * 0.62f
      val refSize = minOf(maxLeftW * 0.40f, availH * 0.62f) * scale
      val timePaint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
        letterSpacing = letterSp
        textAlign = Paint.Align.LEFT
      }
      val rawTimeW = (timePaint.measureText(hh) + timePaint.measureText(sep) + timePaint.measureText(mm)).coerceAtLeast(1f)
      val fit = minOf((maxLeftW * 0.96f) / rawTimeW, (availH * 0.68f) / refSize).coerceAtMost(1.20f)
      timePaint.textSize = refSize * fit

      val bTime = Rect().also { timePaint.getTextBounds(timeStr, 0, timeStr.length, it) }
      val scaledTimeW = timePaint.measureText(hh) + timePaint.measureText(sep) + timePaint.measureText(mm)

      val dateStr = if (config.showDate) formatClockDate(now, config.dateFormat) else ""
      val datePaint = configurePaint(
        config.effectiveDateFont, dateTypeface, secondary, (timePaint.textSize * 0.25f * dateScale).coerceAtLeast(10f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      val bDate = if (dateStr.isNotEmpty()) {
        datePaint.textSize = fitSingleLineTextSize(datePaint, dateStr, maxLeftW * 0.96f, datePaint.textSize, 9f)
        Rect().also { datePaint.getTextBounds(dateStr, 0, dateStr.length, it) }
      } else Rect()

      val dateGap = if (dateStr.isNotEmpty()) timePaint.textSize * 0.20f * dateGapScale else 0f
      val leftBlockW = maxOf(scaledTimeW, bDate.width().toFloat())
      val leftBlockH = (bTime.height() + dateGap + bDate.height()).coerceAtLeast(availH * 0.45f)

      val maxRightW = (availW - leftBlockW - sideGap * 2f - dividerW).coerceAtLeast(availW * 0.24f)
      val iconSize = minOf(leftBlockH * 0.46f, maxRightW * 0.56f).coerceAtLeast(18f)
      val tempPaint = configurePaint(
        config.font, typeface, primary, (leftBlockH * 0.30f).coerceAtLeast(12f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
      )
      tempPaint.textSize = fitSingleLineTextSize(tempPaint, tempStr, maxRightW, tempPaint.textSize, 10f)
      val bTemp = Rect().also { tempPaint.getTextBounds(tempStr, 0, tempStr.length, it) }

      val subPaint = configurePaint(
        config.effectiveDateFont, dateTypeface, adaptiveAccent, (leftBlockH * 0.165f).coerceAtLeast(9f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
      )
      subPaint.textSize = fitSingleLineTextSize(subPaint, subLabel, maxRightW, subPaint.textSize, 8.5f)
      val bSub = Rect().also { subPaint.getTextBounds(subLabel, 0, subLabel.length, it) }

      val rightContentW = maxOf(iconSize, bTemp.width().toFloat(), bSub.width().toFloat()).coerceAtMost(maxRightW)
      val totalCompW = leftBlockW + sideGap * 2f + dividerW + rightContentW
      val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

      val blockTop = (h - leftBlockH) / 2f
      val timeCy = blockTop + bTime.height() / 2f
      val timeBaseline = timeCy - (bTime.top + bTime.bottom) / 2f
      val wHh = timePaint.measureText(hh)
      val wSep = timePaint.measureText(sep)

      timePaint.color = primary
      canvas.drawText(hh, compLeft, timeBaseline, timePaint)
      timePaint.color = adaptiveAccent
      canvas.drawText(sep, compLeft + wHh, timeBaseline, timePaint)
      timePaint.color = secondary
      canvas.drawText(mm, compLeft + wHh + wSep, timeBaseline, timePaint)

      if (dateStr.isNotEmpty()) {
        val dateCy = blockTop + bTime.height() + dateGap + bDate.height() / 2f
        canvas.drawText(dateStr, compLeft, dateCy - (bDate.top + bDate.bottom) / 2f, datePaint)
      }

      // Thin dynamic accent hairline divider (no background surface)
      val dividerX = compLeft + leftBlockW + sideGap
      val dividerH = maxOf(leftBlockH * 0.86f, availH * 0.56f).coerceAtMost(availH * 0.88f)
      val dividerTop = (h - dividerH) / 2f
      val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(adaptiveAccent, 190)
      }
      canvas.drawRoundRect(
        RectF(dividerX, dividerTop, dividerX + dividerW, dividerTop + dividerH),
        dividerW / 2f,
        dividerW / 2f,
        dividerPaint,
      )

      // Floating right weather column
      val rightCx = dividerX + dividerW + sideGap + rightContentW / 2f
      val rGap = leftBlockH * 0.08f
      val rTotalH = iconSize + rGap + bTemp.height() + rGap * 0.8f + bSub.height()
      val rTop = (h - rTotalH) / 2f
      val iconCy = rTop + iconSize / 2f
      if (drawWeatherIconStatic) {
        PixelWeatherDrawer.drawWeatherIcon(
          canvas = canvas,
          condition = weather.condition,
          cx = rightCx,
          cy = iconCy,
          size = iconSize,
          phase = 0.22f,
          withShadow = config.weatherIconShadow,
        )
      }
      drawCenteredGlyph(canvas, tempStr, rightCx, rTop + iconSize + rGap + bTemp.height() / 2f, tempPaint)
      drawCenteredGlyph(canvas, subLabel, rightCx, rTop + iconSize + rGap + bTemp.height() + rGap * 0.8f + bSub.height() / 2f, subPaint)

      return WeatherIconSlot(rightCx, iconCy, iconSize, weather.condition)
    } else {
      // Compact/square adaptive layout: stacked HH/MM + hairline + floating weather stack
      val maxLeftW = availW * 0.45f
      val refSize = minOf(maxLeftW * 0.82f, availH * 0.44f) * scale
      val pHh = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
      val pMm = configurePaint(config.font, typeface, secondary, refSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
      val bHh = Rect().also { pHh.getTextBounds(hh, 0, hh.length, it) }
      val bMm = Rect().also { pMm.getTextBounds(mm, 0, mm.length, it) }
      val gap = refSize * 0.08f
      val leftW = maxOf(bHh.width(), bMm.width()).toFloat().coerceAtLeast(1f)
      val leftH = (bHh.height() + gap + bMm.height()).coerceAtLeast(1f)

      val maxRightW = (availW - leftW - sideGap * 2f - dividerW).coerceAtLeast(availW * 0.34f)
      val iconSize = minOf(leftH * 0.38f, maxRightW * 0.62f).coerceAtLeast(16f)
      val tempPaint = configurePaint(config.font, typeface, primary, (leftH * 0.24f).coerceAtLeast(11f), ClockWeight.BOLD, config.dropShadow, shadowIntensity)
      tempPaint.textSize = fitSingleLineTextSize(tempPaint, tempStr, maxRightW, tempPaint.textSize, 9.5f)
      val bTemp = Rect().also { tempPaint.getTextBounds(tempStr, 0, tempStr.length, it) }

      val metaStr = if (config.showDate) formatClockDate(now, config.dateFormat) else subLabel
      val metaPaint = configurePaint(config.effectiveDateFont, dateTypeface, adaptiveAccent, (leftH * 0.135f * dateScale).coerceAtLeast(8.5f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity)
      metaPaint.textSize = fitSingleLineTextSize(metaPaint, metaStr, maxRightW, metaPaint.textSize, 8f)
      val bMeta = Rect().also { metaPaint.getTextBounds(metaStr, 0, metaStr.length, it) }

      val rightContentW = maxOf(iconSize, bTemp.width().toFloat(), bMeta.width().toFloat()).coerceAtMost(maxRightW)
      val totalCompW = leftW + sideGap * 2f + dividerW + rightContentW
      val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

      val leftCx = compLeft + leftW / 2f
      val leftTop = (h - leftH) / 2f
      drawCenteredGlyph(canvas, hh, leftCx, leftTop + bHh.height() / 2f, pHh)
      drawCenteredGlyph(canvas, mm, leftCx, leftTop + bHh.height() + gap + bMm.height() / 2f, pMm)

      val dividerX = compLeft + leftW + sideGap
      val dividerTop = (h - leftH * 0.86f) / 2f
      val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(adaptiveAccent, 190) }
      canvas.drawRoundRect(RectF(dividerX, dividerTop, dividerX + dividerW, dividerTop + leftH * 0.86f), dividerW / 2f, dividerW / 2f, dividerPaint)

      val rightCx = dividerX + dividerW + sideGap + rightContentW / 2f
      val rGap = leftH * 0.08f
      val rTotalH = iconSize + rGap + bTemp.height() + rGap + bMeta.height()
      val rTop = (h - rTotalH) / 2f
      val iconCy = rTop + iconSize / 2f
      if (drawWeatherIconStatic) {
        PixelWeatherDrawer.drawWeatherIcon(canvas, weather.condition, rightCx, iconCy, iconSize, 0.22f, config.weatherIconShadow)
      }
      drawCenteredGlyph(canvas, tempStr, rightCx, rTop + iconSize + rGap + bTemp.height() / 2f, tempPaint)
      drawCenteredGlyph(canvas, metaStr, rightCx, rTop + iconSize + rGap + bTemp.height() + rGap + bMeta.height() / 2f, metaPaint)
      return WeatherIconSlot(rightCx, iconCy, iconSize, weather.condition)
    }
  }

  /**
   * Atmos Split — Frameless adaptive clock + live minute-progress hairline + floating side weather.
   * Zero background fill; adapts between wide horizontal and compact stacked clock layouts.
   */
  private fun drawAtmosSplitClock(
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
    effectiveDarkBackdrop: Boolean,
    scale: Float,
    weather: WeatherSnapshot,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot? {
    val adaptiveAccent = resolveAdaptiveWeatherAccent(accent, weather.condition)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val letterSp = -0.03f + (spacing - 1f) * 0.14f
    val sep = config.colonStyle.separator
    val timeStr = "$hh$sep$mm"
    val dateScale = config.dateScale.coerceIn(0.60f, 1.50f)

    val padX = w * 0.045f
    val padY = h * 0.07f
    val availW = (w - padX * 2f).coerceAtLeast(100f)
    val availH = (h - padY * 2f).coerceAtLeast(80f)
    val isWide = w >= h * 1.25f
    val barW = (minOf(w, h) * 0.022f).coerceIn(2.5f, 5.5f)
    val gap = (availW * 0.042f).coerceIn(8f, 24f)

    // Measure left clock block
    val maxLeftW = availW * if (isWide) 0.52f else 0.44f
    val leftW: Float
    val leftH: Float
    val inlinePaint: Paint?
    val stackHhPaint: Paint?
    val stackMmPaint: Paint?
    val bInline: Rect?
    val bStackHh: Rect?
    val bStackMm: Rect?
    val stackGap: Float

    if (isWide) {
      val refSize = minOf(maxLeftW * 0.42f, availH * 0.62f) * scale
      val p = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
        letterSpacing = letterSp
        textAlign = Paint.Align.LEFT
      }
      val rawW = (p.measureText(hh) + p.measureText(sep) + p.measureText(mm)).coerceAtLeast(1f)
      val fit = minOf((maxLeftW * 0.96f) / rawW, (availH * 0.78f) / refSize).coerceAtMost(1.18f)
      p.textSize = refSize * fit
      val b = Rect().also { p.getTextBounds(timeStr, 0, timeStr.length, it) }
      leftW = p.measureText(hh) + p.measureText(sep) + p.measureText(mm)
      leftH = b.height().toFloat().coerceAtLeast(availH * 0.46f)
      inlinePaint = p
      bInline = b
      stackHhPaint = null
      stackMmPaint = null
      bStackHh = null
      bStackMm = null
      stackGap = 0f
    } else {
      val refSize = minOf(maxLeftW * 0.80f, availH * 0.44f) * scale
      val pHh = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
      val pMm = configurePaint(config.font, typeface, secondary, refSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
      val rHh = Rect().also { pHh.getTextBounds(hh, 0, hh.length, it) }
      val rMm = Rect().also { pMm.getTextBounds(mm, 0, mm.length, it) }
      val g = refSize * 0.08f
      leftW = maxOf(rHh.width(), rMm.width()).toFloat().coerceAtLeast(1f)
      leftH = (rHh.height() + g + rMm.height()).coerceAtLeast(1f)
      inlinePaint = null
      bInline = null
      stackHhPaint = pHh
      stackMmPaint = pMm
      bStackHh = rHh
      bStackMm = rMm
      stackGap = g
    }

    // Measure right floating weather block
    val maxRightW = (availW - leftW - gap * 2f - barW).coerceAtLeast(availW * 0.34f)
    val iconSize = minOf(maxRightW * 0.34f, availH * 0.30f).coerceAtLeast(18f)
    val iconTempGap = iconSize * 0.24f
    val tempStr = weather.formattedTemp(config.weatherUnit)
    val tempPaint = configurePaint(
      config.font, typeface, primary, (availH * 0.24f).coerceAtLeast(13f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
    ).apply { textAlign = Paint.Align.LEFT }
    tempPaint.textSize = fitSingleLineTextSize(tempPaint, tempStr, (maxRightW - iconSize - iconTempGap).coerceAtLeast(24f), tempPaint.textSize, 10f)
    val bTemp = Rect().also { tempPaint.getTextBounds(tempStr, 0, tempStr.length, it) }
    val row1W = iconSize + iconTempGap + bTemp.width()

    val condStr = if (config.showWeatherCity && weather.cityName.isNotBlank()) {
      "${weatherLabel(weather)} · ${weather.cityName}"
    } else {
      weatherLabel(weather)
    }
    val condPaint = configurePaint(
      config.effectiveDateFont, dateTypeface, adaptiveAccent, (availH * 0.13f * dateScale).coerceAtLeast(9.5f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
    ).apply { textAlign = Paint.Align.LEFT }
    condPaint.textSize = fitSingleLineTextSize(condPaint, condStr, maxRightW, condPaint.textSize, 8.5f)
    val bCond = Rect().also { condPaint.getTextBounds(condStr, 0, condStr.length, it) }

    val dateStr = if (config.showDate) formatClockDate(now, config.dateFormat) else ""
    val datePaint = configurePaint(
      config.effectiveDateFont, dateTypeface, secondary, (availH * 0.125f * dateScale).coerceAtLeast(9f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
    ).apply { textAlign = Paint.Align.LEFT }
    val bDate = if (dateStr.isNotEmpty()) {
      datePaint.textSize = fitSingleLineTextSize(datePaint, dateStr, maxRightW, datePaint.textSize, 8.5f)
      Rect().also { datePaint.getTextBounds(dateStr, 0, dateStr.length, it) }
    } else Rect()

    val rightContentW = maxOf(row1W, bCond.width().toFloat(), bDate.width().toFloat()).coerceAtMost(maxRightW)
    val totalCompW = leftW + gap * 2f + barW + rightContentW
    val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

    // Draw left clock
    if (inlinePaint != null && bInline != null) {
      val baseline = h / 2f - (bInline.top + bInline.bottom) / 2f
      val wHh = inlinePaint.measureText(hh)
      val wSep = inlinePaint.measureText(sep)
      inlinePaint.color = primary
      canvas.drawText(hh, compLeft, baseline, inlinePaint)
      inlinePaint.color = adaptiveAccent
      canvas.drawText(sep, compLeft + wHh, baseline, inlinePaint)
      inlinePaint.color = primary
      canvas.drawText(mm, compLeft + wHh + wSep, baseline, inlinePaint)
    } else if (stackHhPaint != null && stackMmPaint != null && bStackHh != null && bStackMm != null) {
      val leftCx = compLeft + leftW / 2f
      val topY = (h - leftH) / 2f
      drawCenteredGlyph(canvas, hh, leftCx, topY + bStackHh.height() / 2f, stackHhPaint)
      drawCenteredGlyph(canvas, mm, leftCx, topY + bStackHh.height() + stackGap + bStackMm.height() / 2f, stackMmPaint)
    }

    // Center dynamic minute-progress hairline
    val row1H = maxOf(iconSize, bTemp.height().toFloat())
    val rGap = availH * 0.085f
    val rightBlockH = row1H + rGap + bCond.height() + if (dateStr.isNotEmpty()) (rGap * 0.85f + bDate.height()) else 0f
    val barH = maxOf(leftH, rightBlockH).coerceIn(availH * 0.56f, availH * 0.88f)
    val barX = compLeft + leftW + gap
    val barTop = (h - barH) / 2f
    val barBottom = barTop + barH

    val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = ColorUtils.setAlphaComponent(secondary, if (effectiveDarkBackdrop) 52 else 42)
    }
    canvas.drawRoundRect(RectF(barX, barTop, barX + barW, barBottom), barW / 2f, barW / 2f, trackPaint)
    val progress = ((now.minute.coerceIn(0, 59) + 1) / 60f).coerceIn(0.08f, 1f)
    val fillTop = barBottom - barH * progress
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = adaptiveAccent }
    canvas.drawRoundRect(RectF(barX, fillTop, barX + barW, barBottom), barW / 2f, barW / 2f, fillPaint)

    // Draw right floating weather block
    val rightLeft = barX + barW + gap
    val rightTop = (h - rightBlockH) / 2f
    val row1Cy = rightTop + row1H / 2f
    val iconCx = rightLeft + iconSize / 2f

    if (drawWeatherIconStatic) {
      PixelWeatherDrawer.drawWeatherIcon(
        canvas = canvas,
        condition = weather.condition,
        cx = iconCx,
        cy = row1Cy,
        size = iconSize,
        phase = 0.24f,
        withShadow = config.dropShadow,
      )
    }
    canvas.drawText(tempStr, rightLeft + iconSize + iconTempGap, row1Cy - (bTemp.top + bTemp.bottom) / 2f, tempPaint)

    val condCy = rightTop + row1H + rGap + bCond.height() / 2f
    canvas.drawText(condStr, rightLeft, condCy - (bCond.top + bCond.bottom) / 2f, condPaint)

    if (dateStr.isNotEmpty()) {
      val dateCy = rightTop + row1H + rGap + bCond.height() + rGap * 0.85f + bDate.height() / 2f
      canvas.drawText(dateStr, rightLeft, dateCy - (bDate.top + bDate.bottom) / 2f, datePaint)
    }

    return WeatherIconSlot(iconCx, row1Cy, iconSize, weather.condition)
  }

  private fun drawLucideWeatherIfStatic(
    canvas: Canvas,
    condition: WeatherCondition,
    cx: Float,
    cy: Float,
    size: Float,
    tintArgb: Int,
    dropShadow: Boolean,
    drawWeatherIconStatic: Boolean,
  ): WeatherIconSlot {
    if (drawWeatherIconStatic) {
      LucideWeatherDrawer.drawWeatherIcon(
        canvas = canvas,
        condition = condition,
        cx = cx,
        cy = cy,
        size = size,
        phase = 0.18f,
        tintArgb = tintArgb,
        withShadow = dropShadow,
      )
    }
    return WeatherIconSlot(
      centerX = cx,
      centerY = cy,
      size = size,
      condition = condition,
      iconPack = WeatherIconPack.LUCIDE,
      tintArgb = tintArgb,
    )
  }

  /**
   * Lucide Horizon — Large animated Lucide weather icon on the left + frameless inline time & weather meta on the right.
   */
  private fun drawLucideHorizonClock(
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
  ): WeatherIconSlot {
    val adaptiveAccent = resolveAdaptiveWeatherAccent(accent, weather.condition)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val letterSp = -0.03f + (spacing - 1f) * 0.14f
    val sep = config.colonStyle.separator
    val timeStr = "$hh$sep$mm"
    val dateScale = config.dateScale.coerceIn(0.60f, 1.50f)
    val dateGapScale = config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)

    val padX = w * 0.04f
    val padY = h * 0.06f
    val availW = (w - padX * 2f).coerceAtLeast(100f)
    val availH = (h - padY * 2f).coerceAtLeast(80f)
    val isWide = w >= h * 1.15f

    val iconSize = minOf(
      availH * (if (isWide) 0.68f else 0.50f) * scale.coerceIn(0.75f, 1.15f),
      availW * (if (isWide) 0.34f else 0.44f),
    ).coerceAtLeast(28f)
    val gap = (availW * 0.055f).coerceIn(10f, 28f)
    val maxRightW = (availW - iconSize - gap).coerceAtLeast(availW * 0.46f)

    val tempStr = weather.formattedTemp(config.weatherUnit)
    val metaLine = buildString {
      append(tempStr)
      if (config.showWeatherCity && weather.cityName.isNotBlank()) {
        append(" · ").append(weather.cityName)
      } else {
        append(" · ").append(weatherLabel(weather))
      }
      if (config.showDate) {
        append(" • ").append(formatClockDate(now, config.dateFormat))
      }
    }

    if (isWide) {
      val refSize = minOf(maxRightW * 0.42f, availH * 0.58f) * scale
      val timePaint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
        letterSpacing = letterSp
        textAlign = Paint.Align.LEFT
      }
      val rawW = (timePaint.measureText(hh) + timePaint.measureText(sep) + timePaint.measureText(mm)).coerceAtLeast(1f)
      val fit = minOf((maxRightW * 0.96f) / rawW, (availH * 0.64f) / refSize).coerceAtMost(1.18f)
      timePaint.textSize = refSize * fit
      val bTime = Rect().also { timePaint.getTextBounds(timeStr, 0, timeStr.length, it) }
      val scaledTimeW = timePaint.measureText(hh) + timePaint.measureText(sep) + timePaint.measureText(mm)

      val metaPaint = configurePaint(
        config.effectiveDateFont, dateTypeface, secondary, (timePaint.textSize * 0.25f * dateScale).coerceAtLeast(10f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      metaPaint.textSize = fitSingleLineTextSize(metaPaint, metaLine, maxRightW * 0.98f, metaPaint.textSize, 9f)
      val bMeta = Rect().also { metaPaint.getTextBounds(metaLine, 0, metaLine.length, it) }

      val rightW = maxOf(scaledTimeW, bMeta.width().toFloat()).coerceAtMost(maxRightW)
      val totalCompW = iconSize + gap + rightW
      val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

      val iconCx = compLeft + iconSize / 2f
      val iconCy = h / 2f

      val rightLeft = compLeft + iconSize + gap
      val metaGap = timePaint.textSize * 0.20f * dateGapScale
      val rightH = bTime.height() + metaGap + bMeta.height()
      val rightTop = (h - rightH) / 2f
      val timeCy = rightTop + bTime.height() / 2f
      val timeBase = timeCy - (bTime.top + bTime.bottom) / 2f
      val wHh = timePaint.measureText(hh)
      val wSep = timePaint.measureText(sep)

      timePaint.color = primary
      canvas.drawText(hh, rightLeft, timeBase, timePaint)
      timePaint.color = adaptiveAccent
      canvas.drawText(sep, rightLeft + wHh, timeBase, timePaint)
      timePaint.color = secondary
      canvas.drawText(mm, rightLeft + wHh + wSep, timeBase, timePaint)

      val metaCy = rightTop + bTime.height() + metaGap + bMeta.height() / 2f
      canvas.drawText(metaLine, rightLeft, metaCy - (bMeta.top + bMeta.bottom) / 2f, metaPaint)

      return drawLucideWeatherIfStatic(canvas, weather.condition, iconCx, iconCy, iconSize, adaptiveAccent, config.weatherIconShadow, drawWeatherIconStatic)
    } else {
      // Compact/square layout: big Lucide icon on left + stacked HH/MM & temp on right
      val refSize = minOf(maxRightW * 0.80f, availH * 0.38f) * scale
      val pHh = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
      val pMm = configurePaint(config.font, typeface, secondary, refSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
      val bHh = Rect().also { pHh.getTextBounds(hh, 0, hh.length, it) }
      val bMm = Rect().also { pMm.getTextBounds(mm, 0, mm.length, it) }
      val tempPaint = configurePaint(config.effectiveDateFont, dateTypeface, adaptiveAccent, (availH * 0.17f * dateScale).coerceAtLeast(10f), ClockWeight.BOLD, config.dropShadow, shadowIntensity)
      val compactMeta = if (config.showDate) "$tempStr · ${formatClockDate(now, ClockDateFormat.SHORT)}" else tempStr
      tempPaint.textSize = fitSingleLineTextSize(tempPaint, compactMeta, maxRightW, tempPaint.textSize, 9f)
      val bMeta = Rect().also { tempPaint.getTextBounds(compactMeta, 0, compactMeta.length, it) }

      val rightW = maxOf(bHh.width(), bMm.width(), bMeta.width()).toFloat().coerceAtMost(maxRightW)
      val totalCompW = iconSize + gap + rightW
      val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

      val iconCx = compLeft + iconSize / 2f
      val iconCy = h / 2f
      val rightCx = compLeft + iconSize + gap + rightW / 2f

      val stackGap = refSize * 0.08f
      val totalH = bHh.height() + stackGap + bMm.height() + stackGap * 1.4f + bMeta.height()
      val topY = (h - totalH) / 2f
      drawCenteredGlyph(canvas, hh, rightCx, topY + bHh.height() / 2f, pHh)
      drawCenteredGlyph(canvas, mm, rightCx, topY + bHh.height() + stackGap + bMm.height() / 2f, pMm)
      drawCenteredGlyph(canvas, compactMeta, rightCx, topY + bHh.height() + stackGap + bMm.height() + stackGap * 1.4f + bMeta.height() / 2f, tempPaint)

      return drawLucideWeatherIfStatic(canvas, weather.condition, iconCx, iconCy, iconSize, adaptiveAccent, config.weatherIconShadow, drawWeatherIconStatic)
    }
  }

  /**
   * Lucide Duo — Sculptural stacked HH/MM paired with a large animated Lucide icon & temperature stack on the side.
   */
  private fun drawLucideStackClock(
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
  ): WeatherIconSlot {
    val adaptiveAccent = resolveAdaptiveWeatherAccent(accent, weather.condition)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val letterSp = -0.04f + (spacing - 1f) * 0.14f
    val dateScale = config.dateScale.coerceIn(0.60f, 1.50f)

    val padX = w * 0.045f
    val padY = h * 0.055f
    val availW = (w - padX * 2f).coerceAtLeast(100f)
    val availH = (h - padY * 2f).coerceAtLeast(80f)
    val maxLeftW = availW * 0.45f

    val refSize = minOf(maxLeftW * 0.85f, availH * 0.48f)
    val refPaint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
    val rHh = Rect().also { refPaint.getTextBounds(hh, 0, hh.length, it) }
    val rMm = Rect().also { refPaint.getTextBounds(mm, 0, mm.length, it) }
    val refGap = refSize * 0.07f
    val fit = minOf(
      (maxLeftW * 0.96f) / maxOf(rHh.width(), rMm.width()).toFloat().coerceAtLeast(1f),
      (availH * 0.94f) / (rHh.height() + refGap + rMm.height()).coerceAtLeast(1f),
    ) * scale
    val digitSize = refSize * fit

    val pHh = configurePaint(config.font, typeface, primary, digitSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
    val pMm = configurePaint(config.font, typeface, secondary, digitSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
    val bHh = Rect().also { pHh.getTextBounds(hh, 0, hh.length, it) }
    val bMm = Rect().also { pMm.getTextBounds(mm, 0, mm.length, it) }
    val stackGap = digitSize * 0.07f
    val digitsW = maxOf(bHh.width(), bMm.width()).toFloat().coerceAtLeast(1f)
    val digitsH = (bHh.height() + stackGap + bMm.height()).coerceAtLeast(1f)

    val gapW = (availW * 0.065f).coerceIn(10f, 30f)
    val maxRightW = (availW - digitsW - gapW).coerceAtLeast(availW * 0.42f)

    // Large Lucide icon above bold temp + date/city
    val iconSize = minOf(availH * 0.52f, maxRightW * 0.64f).coerceAtLeast(28f)
    val tempStr = weather.formattedTemp(config.weatherUnit)
    val tempPaint = configurePaint(config.font, typeface, primary, (availH * 0.24f).coerceAtLeast(13f), ClockWeight.BOLD, config.dropShadow, shadowIntensity)
    tempPaint.textSize = fitSingleLineTextSize(tempPaint, tempStr, maxRightW, tempPaint.textSize, 10f)
    val bTemp = Rect().also { tempPaint.getTextBounds(tempStr, 0, tempStr.length, it) }

    val subStr = buildString {
      if (config.showDate) append(formatClockDate(now, config.dateFormat))
      if (config.showWeatherCity && weather.cityName.isNotBlank()) {
        if (isNotEmpty()) append(" · ")
        append(weather.cityName)
      }
      if (isEmpty()) append(weatherLabel(weather))
    }
    val subPaint = configurePaint(config.effectiveDateFont, dateTypeface, secondary, (availH * 0.135f * dateScale).coerceAtLeast(9f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity)
    subPaint.textSize = fitSingleLineTextSize(subPaint, subStr, maxRightW, subPaint.textSize, 8.5f)
    val bSub = Rect().also { subPaint.getTextBounds(subStr, 0, subStr.length, it) }

    val rightW = maxOf(iconSize, bTemp.width().toFloat(), bSub.width().toFloat()).coerceAtMost(maxRightW)
    val totalCompW = digitsW + gapW + rightW
    val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

    val leftCx = compLeft + digitsW / 2f
    val digitsTop = (h - digitsH) / 2f
    drawCenteredGlyph(canvas, hh, leftCx, digitsTop + bHh.height() / 2f, pHh)
    drawCenteredGlyph(canvas, mm, leftCx, digitsTop + bHh.height() + stackGap + bMm.height() / 2f, pMm)

    val rightCx = compLeft + digitsW + gapW + rightW / 2f
    val vGap = availH * 0.055f
    val rightH = iconSize + vGap + bTemp.height() + vGap * 0.9f + bSub.height()
    val rightTop = (h - rightH) / 2f
    val iconCy = rightTop + iconSize / 2f

    drawCenteredGlyph(canvas, tempStr, rightCx, rightTop + iconSize + vGap + bTemp.height() / 2f, tempPaint)
    drawCenteredGlyph(canvas, subStr, rightCx, rightTop + iconSize + vGap + bTemp.height() + vGap * 0.9f + bSub.height() / 2f, subPaint)

    return drawLucideWeatherIfStatic(canvas, weather.condition, rightCx, iconCy, iconSize, adaptiveAccent, config.weatherIconShadow, drawWeatherIconStatic)
  }

  /**
   * Lucide Éditorial — Clean architectural typography + hairline + large Lucide icon next to bold temperature.
   */
  private fun drawLucideEditorialClock(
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
  ): WeatherIconSlot {
    val adaptiveAccent = resolveAdaptiveWeatherAccent(accent, weather.condition)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val letterSp = -0.02f + (spacing - 1f) * 0.14f
    val sep = config.colonStyle.separator
    val timeStr = "$hh$sep$mm"
    val dateScale = config.dateScale.coerceIn(0.60f, 1.50f)
    val dateGapScale = config.dateGapScale.coerceIn(MIN_DATE_GAP_SCALE, MAX_DATE_GAP_SCALE)

    val padX = w * 0.045f
    val padY = h * 0.07f
    val availW = (w - padX * 2f).coerceAtLeast(100f)
    val availH = (h - padY * 2f).coerceAtLeast(80f)
    val isWide = w >= h * 1.20f
    val dividerW = (minOf(w, h) * 0.012f).coerceIn(2f, 3.5f)
    val gap = (availW * 0.042f).coerceIn(8f, 24f)

    // Left block: editorial clock + date
    val maxLeftW = availW * if (isWide) 0.50f else 0.44f
    val dateStr = if (config.showDate) formatClockDate(now, config.dateFormat) else ""

    val leftW: Float
    val leftH: Float
    val timePaint: Paint?
    val bTime: Rect?
    val pHh: Paint?
    val pMm: Paint?
    val bHh: Rect?
    val bMm: Rect?
    val stackGap: Float
    val datePaint = configurePaint(
      config.effectiveDateFont, dateTypeface, secondary, (availH * 0.145f * dateScale).coerceAtLeast(9.5f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
    ).apply { textAlign = Paint.Align.LEFT }
    val bDate = if (dateStr.isNotEmpty()) {
      datePaint.textSize = fitSingleLineTextSize(datePaint, dateStr, maxLeftW * 0.96f, datePaint.textSize, 8.5f)
      Rect().also { datePaint.getTextBounds(dateStr, 0, dateStr.length, it) }
    } else Rect()

    if (isWide) {
      val refSize = minOf(maxLeftW * 0.42f, availH * 0.58f) * scale
      val p = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
        letterSpacing = letterSp
        textAlign = Paint.Align.LEFT
      }
      val rawW = p.measureText(timeStr).coerceAtLeast(1f)
      val fit = minOf((maxLeftW * 0.96f) / rawW, (availH * 0.64f) / refSize).coerceAtMost(1.18f)
      p.textSize = refSize * fit
      val b = Rect().also { p.getTextBounds(timeStr, 0, timeStr.length, it) }
      val dGap = if (dateStr.isNotEmpty()) p.textSize * 0.18f * dateGapScale else 0f
      leftW = maxOf(p.measureText(timeStr), bDate.width().toFloat())
      leftH = b.height() + dGap + bDate.height()
      timePaint = p; bTime = b; pHh = null; pMm = null; bHh = null; bMm = null; stackGap = dGap
    } else {
      val refSize = minOf(maxLeftW * 0.80f, availH * 0.42f) * scale
      val ph = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
      val pm = configurePaint(config.font, typeface, secondary, refSize, config.weight, config.dropShadow, shadowIntensity).apply { letterSpacing = letterSp }
      val rh = Rect().also { ph.getTextBounds(hh, 0, hh.length, it) }
      val rm = Rect().also { pm.getTextBounds(mm, 0, mm.length, it) }
      val g = refSize * 0.08f
      leftW = maxOf(rh.width(), rm.width()).toFloat().coerceAtLeast(1f)
      leftH = rh.height() + g + rm.height()
      timePaint = null; bTime = null; pHh = ph; pMm = pm; bHh = rh; bMm = rm; stackGap = g
    }

    // Right block: large Lucide icon side-by-side with oversized temp + condition below
    val maxRightW = (availW - leftW - gap * 2f - dividerW).coerceAtLeast(availW * 0.36f)
    val iconSize = minOf(availH * 0.54f, maxRightW * 0.48f).coerceAtLeast(26f)
    val iconTempGap = iconSize * 0.18f
    val tempStr = weather.formattedTemp(config.weatherUnit)
    val tempPaint = configurePaint(
      config.font, typeface, primary, (availH * 0.34f).coerceAtLeast(14f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
    ).apply { textAlign = Paint.Align.LEFT }
    tempPaint.textSize = fitSingleLineTextSize(tempPaint, tempStr, (maxRightW - iconSize - iconTempGap).coerceAtLeast(24f), tempPaint.textSize, 11f)
    val bTemp = Rect().also { tempPaint.getTextBounds(tempStr, 0, tempStr.length, it) }
    val row1W = iconSize + iconTempGap + bTemp.width()

    val condStr = if (config.showWeatherCity && weather.cityName.isNotBlank()) {
      "${weatherLabel(weather)} · ${weather.cityName}"
    } else {
      weatherLabel(weather)
    }
    val condPaint = configurePaint(
      config.effectiveDateFont, dateTypeface, adaptiveAccent, (availH * 0.145f * dateScale).coerceAtLeast(9.5f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
    ).apply { textAlign = Paint.Align.LEFT }
    condPaint.textSize = fitSingleLineTextSize(condPaint, condStr, maxRightW, condPaint.textSize, 8.5f)
    val bCond = Rect().also { condPaint.getTextBounds(condStr, 0, condStr.length, it) }

    val rightW = maxOf(row1W, bCond.width().toFloat()).coerceAtMost(maxRightW)
    val totalCompW = leftW + gap * 2f + dividerW + rightW
    val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

    // Draw left clock
    if (timePaint != null && bTime != null) {
      val topY = (h - leftH) / 2f
      val tCy = topY + bTime.height() / 2f
      val tBase = tCy - (bTime.top + bTime.bottom) / 2f
      val wHh = timePaint.measureText(hh)
      val wSep = timePaint.measureText(sep)
      timePaint.color = primary
      canvas.drawText(hh, compLeft, tBase, timePaint)
      timePaint.color = adaptiveAccent
      canvas.drawText(sep, compLeft + wHh, tBase, timePaint)
      timePaint.color = secondary
      canvas.drawText(mm, compLeft + wHh + wSep, tBase, timePaint)
      if (dateStr.isNotEmpty()) {
        val dCy = topY + bTime.height() + stackGap + bDate.height() / 2f
        canvas.drawText(dateStr, compLeft, dCy - (bDate.top + bDate.bottom) / 2f, datePaint)
      }
    } else if (pHh != null && pMm != null && bHh != null && bMm != null) {
      val leftCx = compLeft + leftW / 2f
      val topY = (h - leftH) / 2f
      drawCenteredGlyph(canvas, hh, leftCx, topY + bHh.height() / 2f, pHh)
      drawCenteredGlyph(canvas, mm, leftCx, topY + bHh.height() + stackGap + bMm.height() / 2f, pMm)
    }

    // Thin vertical accent hairline
    val row1H = maxOf(iconSize, bTemp.height().toFloat())
    val rGap = availH * 0.08f
    val rightH = row1H + rGap + bCond.height()
    val divX = compLeft + leftW + gap
    val divH = maxOf(leftH, rightH).coerceIn(availH * 0.56f, availH * 0.86f)
    val divTop = (h - divH) / 2f
    val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(adaptiveAccent, 180) }
    canvas.drawRoundRect(RectF(divX, divTop, divX + dividerW, divTop + divH), dividerW / 2f, dividerW / 2f, divPaint)

    // Draw right floating weather
    val rightLeft = divX + dividerW + gap
    val rightTop = (h - rightH) / 2f
    val row1Cy = rightTop + row1H / 2f
    val iconCx = rightLeft + iconSize / 2f

    canvas.drawText(tempStr, rightLeft + iconSize + iconTempGap, row1Cy - (bTemp.top + bTemp.bottom) / 2f, tempPaint)
    val condCy = rightTop + row1H + rGap + bCond.height() / 2f
    canvas.drawText(condStr, rightLeft, condCy - (bCond.top + bCond.bottom) / 2f, condPaint)

    return drawLucideWeatherIfStatic(canvas, weather.condition, iconCx, row1Cy, iconSize, adaptiveAccent, config.weatherIconShadow, drawWeatherIconStatic)
  }

  /**
   * Lucide Météo+ — Hero-sized animated Lucide weather icon paired with a frameless 3-beat minimalist dashboard.
   */
  private fun drawLucideHeroClock(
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
  ): WeatherIconSlot {
    val adaptiveAccent = resolveAdaptiveWeatherAccent(accent, weather.condition)
    val shadowIntensity = config.shadowIntensity.coerceIn(0.10f, 1.0f)
    val spacing = config.digitSpacing.coerceIn(0.70f, 1.40f)
    val letterSp = -0.03f + (spacing - 1f) * 0.14f
    val sep = config.colonStyle.separator
    val timeStr = "$hh$sep$mm"
    val dateScale = config.dateScale.coerceIn(0.60f, 1.50f)

    val padX = w * 0.04f
    val padY = h * 0.055f
    val availW = (w - padX * 2f).coerceAtLeast(100f)
    val availH = (h - padY * 2f).coerceAtLeast(80f)
    val isUltraWide = w >= h * 1.40f

    // Hero-sized animated Lucide icon!
    val iconSize = minOf(
      availH * (if (isUltraWide) 0.74f else 0.56f) * scale.coerceIn(0.78f, 1.15f),
      availW * (if (isUltraWide) 0.28f else 0.44f),
    ).coerceAtLeast(30f)
    val gap = (availW * 0.045f).coerceIn(10f, 26f)
    val tempStr = weather.formattedTemp(config.weatherUnit)
    val condStr = if (config.showWeatherCity && weather.cityName.isNotBlank()) weather.cityName else weatherLabel(weather)
    val dateStr = if (config.showDate) formatClockDate(now, config.dateFormat) else ""

    if (isUltraWide) {
      // 3-beat horizontal showcase: [Hero Lucide Icon]  [HH:mm + Date]  [Temp + Condition/City]
      val maxMidW = availW * 0.40f
      val refSize = minOf(maxMidW * 0.44f, availH * 0.58f) * scale
      val timePaint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
        letterSpacing = letterSp
        textAlign = Paint.Align.LEFT
      }
      val rawW = timePaint.measureText(timeStr).coerceAtLeast(1f)
      val fit = minOf((maxMidW * 0.96f) / rawW, (availH * 0.62f) / refSize).coerceAtMost(1.18f)
      timePaint.textSize = refSize * fit
      val bTime = Rect().also { timePaint.getTextBounds(timeStr, 0, timeStr.length, it) }
      val scaledTimeW = timePaint.measureText(timeStr)

      val datePaint = configurePaint(
        config.effectiveDateFont, dateTypeface, secondary, (timePaint.textSize * 0.26f * dateScale).coerceAtLeast(10f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      val bDate = if (dateStr.isNotEmpty()) {
        datePaint.textSize = fitSingleLineTextSize(datePaint, dateStr, maxMidW, datePaint.textSize, 9f)
        Rect().also { datePaint.getTextBounds(dateStr, 0, dateStr.length, it) }
      } else Rect()
      val midW = maxOf(scaledTimeW, bDate.width().toFloat()).coerceAtMost(maxMidW)

      val maxRightW = (availW - iconSize - midW - gap * 2f).coerceAtLeast(availW * 0.18f)
      val tempPaint = configurePaint(
        config.font, typeface, adaptiveAccent, (availH * 0.36f).coerceAtLeast(14f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      tempPaint.textSize = fitSingleLineTextSize(tempPaint, tempStr, maxRightW, tempPaint.textSize, 11f)
      val bTemp = Rect().also { tempPaint.getTextBounds(tempStr, 0, tempStr.length, it) }

      val condPaint = configurePaint(
        config.effectiveDateFont, dateTypeface, secondary, (availH * 0.145f * dateScale).coerceAtLeast(9f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      condPaint.textSize = fitSingleLineTextSize(condPaint, condStr, maxRightW, condPaint.textSize, 8.5f)
      val bCond = Rect().also { condPaint.getTextBounds(condStr, 0, condStr.length, it) }
      val rightW = maxOf(bTemp.width(), bCond.width()).toFloat().coerceAtMost(maxRightW)

      val totalCompW = iconSize + gap + midW + gap + rightW
      val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

      val iconCx = compLeft + iconSize / 2f
      val iconCy = h / 2f

      val midLeft = compLeft + iconSize + gap
      val midGap = if (dateStr.isNotEmpty()) timePaint.textSize * 0.18f else 0f
      val midH = bTime.height() + midGap + bDate.height()
      val midTop = (h - midH) / 2f
      canvas.drawText(timeStr, midLeft, midTop + bTime.height() / 2f - (bTime.top + bTime.bottom) / 2f, timePaint)
      if (dateStr.isNotEmpty()) {
        canvas.drawText(dateStr, midLeft, midTop + bTime.height() + midGap + bDate.height() / 2f - (bDate.top + bDate.bottom) / 2f, datePaint)
      }

      val rightLeft = midLeft + midW + gap
      val rGap = availH * 0.08f
      val rightH = bTemp.height() + rGap + bCond.height()
      val rightTop = (h - rightH) / 2f
      canvas.drawText(tempStr, rightLeft, rightTop + bTemp.height() / 2f - (bTemp.top + bTemp.bottom) / 2f, tempPaint)
      canvas.drawText(condStr, rightLeft, rightTop + bTemp.height() + rGap + bCond.height() / 2f - (bCond.top + bCond.bottom) / 2f, condPaint)

      return drawLucideWeatherIfStatic(canvas, weather.condition, iconCx, iconCy, iconSize, adaptiveAccent, config.weatherIconShadow, drawWeatherIconStatic)
    } else {
      // Compact/medium layout: Hero Lucide Icon on left + Time, Temp & Date stacked on right
      val maxRightW = (availW - iconSize - gap).coerceAtLeast(availW * 0.45f)
      val refSize = minOf(maxRightW * 0.46f, availH * 0.42f) * scale
      val timePaint = configurePaint(config.font, typeface, primary, refSize, config.weight, config.dropShadow, shadowIntensity).apply {
        letterSpacing = letterSp
        textAlign = Paint.Align.LEFT
      }
      timePaint.textSize = fitSingleLineTextSize(timePaint, timeStr, maxRightW, refSize, 13f)
      val bTime = Rect().also { timePaint.getTextBounds(timeStr, 0, timeStr.length, it) }

      val tempPaint = configurePaint(
        config.font, typeface, adaptiveAccent, (availH * 0.24f).coerceAtLeast(12f), ClockWeight.BOLD, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      val tempCondStr = "$tempStr · $condStr"
      tempPaint.textSize = fitSingleLineTextSize(tempPaint, tempCondStr, maxRightW, tempPaint.textSize, 9.5f)
      val bTemp = Rect().also { tempPaint.getTextBounds(tempCondStr, 0, tempCondStr.length, it) }

      val datePaint = configurePaint(
        config.effectiveDateFont, dateTypeface, secondary, (availH * 0.145f * dateScale).coerceAtLeast(9f), ClockWeight.REGULAR, config.dropShadow, shadowIntensity
      ).apply { textAlign = Paint.Align.LEFT }
      val bDate = if (dateStr.isNotEmpty()) {
        datePaint.textSize = fitSingleLineTextSize(datePaint, dateStr, maxRightW, datePaint.textSize, 8.5f)
        Rect().also { datePaint.getTextBounds(dateStr, 0, dateStr.length, it) }
      } else Rect()

      val rightW = maxOf(timePaint.measureText(timeStr), bTemp.width().toFloat(), bDate.width().toFloat()).coerceAtMost(maxRightW)
      val totalCompW = iconSize + gap + rightW
      val compLeft = computeAnchorX(w, totalCompW, config.alignment) - totalCompW / 2f

      val iconCx = compLeft + iconSize / 2f
      val iconCy = h / 2f
      val rightLeft = compLeft + iconSize + gap

      val vGap = availH * 0.08f
      val rightH = bTime.height() + vGap + bTemp.height() + if (dateStr.isNotEmpty()) (vGap * 0.85f + bDate.height()) else 0f
      val rightTop = (h - rightH) / 2f

      canvas.drawText(timeStr, rightLeft, rightTop + bTime.height() / 2f - (bTime.top + bTime.bottom) / 2f, timePaint)
      canvas.drawText(tempCondStr, rightLeft, rightTop + bTime.height() + vGap + bTemp.height() / 2f - (bTemp.top + bTemp.bottom) / 2f, tempPaint)
      if (dateStr.isNotEmpty()) {
        canvas.drawText(
          dateStr,
          rightLeft,
          rightTop + bTime.height() + vGap + bTemp.height() + vGap * 0.85f + bDate.height() / 2f - (bDate.top + bDate.bottom) / 2f,
          datePaint,
        )
      }

      return drawLucideWeatherIfStatic(canvas, weather.condition, iconCx, iconCy, iconSize, adaptiveAccent, config.weatherIconShadow, drawWeatherIconStatic)
    }
  }
}
