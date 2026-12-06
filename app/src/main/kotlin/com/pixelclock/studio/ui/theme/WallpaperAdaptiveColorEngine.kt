package com.pixelclock.studio.ui.theme

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import com.pixelclock.studio.model.MonetColorGroup
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Snapshot of the live Android OS Monet tonal ladders derived from the active wallpaper at time t.
 */
data class SystemMonetPalette(
  val a1Light: Int,
  val a1Mid: Int,
  val a1Deep: Int,
  val a1Dark: Int,
  val a2Light: Int,
  val a2Mid: Int,
  val a2Deep: Int,
  val a3Light: Int,
  val a3Mid: Int,
  val a3Deep: Int,
  val n1Light: Int,
  val n1Mid: Int,
  val n1Dark: Int,
  val n2Light: Int,
  val n2Mid: Int,
  val n2Dark: Int,
)

/**
 * Adaptive Monet color group ready to render both on the Monet picker UI and on the live widget.
 */
data class MonetAdaptiveSwatch(
  val group: MonetColorGroup,
  val colors: LockClockColors,
  val swatchTop: Color,
  val swatchBottomLeft: Color,
  val swatchBottomRight: Color,
  val contrastRatio: Double,
)

/**
 * Result of analyzing the active wallpaper / captured home-screen zone behind the clock widget.
 */
data class WallpaperZoneAnalysis(
  val backdropColor: Int,
  val secondaryBackdropColor: Int,
  val tertiaryBackdropColor: Int,
  val averageLuminance: Double,
  val contrastComplexity: Double,
  val prefersDarkForeground: Boolean,
  val isExactPixelSample: Boolean,
)

/**
 * Advanced Android System Monet & Perceptual Contrast Engine:
 * 1. Reads Android 12–17's live Monet tonal palettes (`system_accent1..3`, `system_neutral1..2`).
 * 2. Reads the exact widget zone pixels from the captured real home screen (or active wallpaper
 *    bitmap / `WallpaperManager.getWallpaperColors(FLAG_SYSTEM)` fallback).
 * 3. Adapts each Monet group (`Équilibré`, `Expressif`, `Vibrant`, `Bicolore`, `Pastel doux`,
 *    `Fidèle au fond`, `Monochrome`, `Contraste élevé`) while preserving distinct hue & chroma
 *    and strictly selecting the optimal high-contrast polarity against the real backdrop.
 */
object WallpaperAdaptiveColorEngine {

  fun readSystemMonetPalette(context: Context): SystemMonetPalette {
    fun sysColor(resId: Int, fallback: Int): Int = runCatching {
      ContextCompat.getColor(context, resId)
    }.getOrDefault(fallback)

    return SystemMonetPalette(
      a1Light = sysColor(android.R.color.system_accent1_100, 0xFFD3E3FD.toInt()),
      a1Mid = sysColor(android.R.color.system_accent1_400, 0xFF7CACF8.toInt()),
      a1Deep = sysColor(android.R.color.system_accent1_700, 0xFF0842A0.toInt()),
      a1Dark = sysColor(android.R.color.system_accent1_900, 0xFF041E49.toInt()),
      a2Light = sysColor(android.R.color.system_accent2_100, 0xFFC2E7FF.toInt()),
      a2Mid = sysColor(android.R.color.system_accent2_400, 0xFF7FCFFF.toInt()),
      a2Deep = sysColor(android.R.color.system_accent2_700, 0xFF004A77.toInt()),
      a3Light = sysColor(android.R.color.system_accent3_100, 0xFFEADDFF.toInt()),
      a3Mid = sysColor(android.R.color.system_accent3_400, 0xFFB69DF8.toInt()),
      a3Deep = sysColor(android.R.color.system_accent3_700, 0xFF4F378B.toInt()),
      n1Light = sysColor(android.R.color.system_neutral1_50, 0xFFF2F2F2.toInt()),
      n1Mid = sysColor(android.R.color.system_neutral1_400, 0xFF909094.toInt()),
      n1Dark = sysColor(android.R.color.system_neutral1_900, 0xFF1B1B1F.toInt()),
      n2Light = sysColor(android.R.color.system_neutral2_100, 0xFFE1E2EC.toInt()),
      n2Mid = sysColor(android.R.color.system_neutral2_500, 0xFF757780.toInt()),
      n2Dark = sysColor(android.R.color.system_neutral2_800, 0xFF2F3036.toInt()),
    )
  }

  private data class ZoneBoundsNorm(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
  )

  fun analyzeWidgetZone(
    context: Context,
    widgetWidthDp: Int = 260,
    widgetHeightDp: Int = 180,
  ): WallpaperZoneAnalysis {
    // 1. Sample the real active system wallpaper drawable directly when readable (API <= 33)
    val wm = runCatching { WallpaperManager.getInstance(context.applicationContext) }.getOrNull()
    sampleActiveWallpaperPixels(context, wm, widgetWidthDp, widgetHeightDp)?.let { return it }

    // 2. Active Android OS WallpaperColors(FLAG_SYSTEM) analysis (API 34+ privacy boundary & Live Wallpapers)
    val sysColors: WallpaperColors? = runCatching {
      wm?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
    }.getOrNull()

    if (sysColors != null) {
      val primary = sysColors.primaryColor.toArgb()
      val secondary = sysColors.secondaryColor?.toArgb()
        ?: ColorUtils.blendARGB(primary, android.graphics.Color.WHITE, 0.18f)
      val tertiary = sysColors.tertiaryColor?.toArgb()
        ?: ColorUtils.blendARGB(primary, android.graphics.Color.BLACK, 0.18f)

      val lumPrimary = ColorUtils.calculateLuminance(primary)
      val lumSecondary = ColorUtils.calculateLuminance(secondary)
      val avgLum = lumPrimary * 0.7 + lumSecondary * 0.3

      val hints = sysColors.colorHints
      val supportsDarkText = (hints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
      val supportsDarkTheme = (hints and WallpaperColors.HINT_SUPPORTS_DARK_THEME) != 0

      // Upper home screen widget zone frequently sits in sky/top space (`secondaryColor`):
      // blend toward lighter secondary when dark text is supported, or toward darker secondary
      // when system hints indicate a dark theme over saturated lower terrain (e.g. Mars sunset).
      val effectiveBackdrop = when {
        supportsDarkText && lumSecondary > lumPrimary ->
          ColorUtils.blendARGB(primary, secondary, 0.72f)
        !supportsDarkText && supportsDarkTheme && lumSecondary < lumPrimary ->
          ColorUtils.blendARGB(secondary, primary, 0.28f)
        else -> primary
      }
      val whiteContrast = ColorUtils.calculateContrast(
        android.graphics.Color.WHITE,
        ColorUtils.setAlphaComponent(effectiveBackdrop, 255),
      )
      val blackContrast = ColorUtils.calculateContrast(
        0xFF0E1117.toInt(),
        ColorUtils.setAlphaComponent(effectiveBackdrop, 255),
      )
      val prefersDarkFg = when {
        supportsDarkText -> true
        supportsDarkTheme -> false
        else -> blackContrast > whiteContrast
      }

      return WallpaperZoneAnalysis(
        backdropColor = effectiveBackdrop,
        secondaryBackdropColor = secondary,
        tertiaryBackdropColor = tertiary,
        averageLuminance = avgLum,
        contrastComplexity = abs(lumPrimary - lumSecondary),
        prefersDarkForeground = prefersDarkFg,
        isExactPixelSample = false,
      )
    }

    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      dynamicDarkColorScheme(context)
    } else {
      darkColorScheme()
    }
    val fallbackBg = scheme.surfaceContainerHighest.toArgb()
    val lum = ColorUtils.calculateLuminance(fallbackBg)
    return WallpaperZoneAnalysis(
      backdropColor = fallbackBg,
      secondaryBackdropColor = scheme.primaryContainer.toArgb(),
      tertiaryBackdropColor = scheme.tertiaryContainer.toArgb(),
      averageLuminance = lum,
      contrastComplexity = 0.25,
      prefersDarkForeground = lum > 0.32,
      isExactPixelSample = false,
    )
  }

  private fun sampleActiveWallpaperPixels(
    context: Context,
    wm: WallpaperManager?,
    widgetWidthDp: Int,
    widgetHeightDp: Int,
  ): WallpaperZoneAnalysis? {
    if (wm == null) return null
    val drawable = runCatching { wm.peekDrawable() ?: wm.drawable }.getOrNull() ?: return null
    val srcW = drawable.intrinsicWidth.takeIf { it > 0 } ?: return null
    val srcH = drawable.intrinsicHeight.takeIf { it > 0 } ?: return null

    val targetH = 320
    val targetW = ((srcW.toFloat() / srcH.toFloat()) * targetH).roundToInt().coerceIn(144, 960)
    val fullBmp = createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(fullBmp)
    drawable.bounds = Rect(0, 0, targetW, targetH)
    drawable.draw(canvas)

    val dm = context.resources.displayMetrics
    val screenWdp = (dm.widthPixels / dm.density).coerceAtLeast(320f)
    val screenHdp = (dm.heightPixels / dm.density).coerceAtLeast(640f)
    val screenAspect = screenWdp / screenHdp
    val viewportWNorm = ((targetH * screenAspect) / targetW.toFloat()).coerceIn(0.25f, 1.0f)
    val relW = (widgetWidthDp / screenWdp).coerceIn(0.32f, 0.92f) * viewportWNorm
    val relH = (widgetHeightDp / screenHdp).coerceIn(0.14f, 0.46f)

    val bounds = ZoneBoundsNorm(
      left = (0.5f - relW / 2f).coerceIn(0.02f, 0.85f),
      top = 0.08f,
      right = (0.5f + relW / 2f).coerceIn(0.15f, 0.98f),
      bottom = (0.08f + relH).coerceIn(0.22f, 0.48f),
    )

    val analysis = sampleBitmapRegion(fullBmp, bounds)
    val cropX = (bounds.left * targetW).roundToInt().coerceIn(0, targetW - 1)
    val cropY = (bounds.top * targetH).roundToInt().coerceIn(0, targetH - 1)
    val cropW = ((bounds.right - bounds.left) * targetW).roundToInt().coerceIn(1, targetW - cropX)
    val cropH = ((bounds.bottom - bounds.top) * targetH).roundToInt().coerceIn(1, targetH - cropY)
    runCatching {
      val cropped = Bitmap.createBitmap(fullBmp, cropX, cropY, cropW, cropH)
      val small = Bitmap.createScaledBitmap(cropped, 128, 128, true)
      if (cropped !== small) cropped.recycle()
      cachedBackdropCrop = small
    }
    fullBmp.recycle()
    return analysis
  }

  @Volatile
  private var cachedBackdropCrop: Bitmap? = null

  fun getCachedBackdropCrop(): Bitmap? = cachedBackdropCrop?.takeIf { !it.isRecycled }

  private fun sampleBitmapRegion(
    bmp: Bitmap,
    bounds: ZoneBoundsNorm,
  ): WallpaperZoneAnalysis? {
    val bmpW = bmp.width
    val bmpH = bmp.height
    if (bmpW <= 0 || bmpH <= 0) return null

    val left = (bounds.left * bmpW).roundToInt().coerceIn(0, bmpW - 1)
    val top = (bounds.top * bmpH).roundToInt().coerceIn(0, bmpH - 1)
    val right = (bounds.right * bmpW).roundToInt().coerceIn(left + 1, bmpW)
    val bottom = (bounds.bottom * bmpH).roundToInt().coerceIn(top + 1, bmpH)

    val zoneW = right - left
    val zoneH = bottom - top

    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    var count = 0
    val luminances = ArrayList<Double>(256)

    var vibrantColor = android.graphics.Color.GRAY
    var maxSatScore = -1f
    val hsl = FloatArray(3)

    val stepX = max(1, zoneW / 18)
    val stepY = max(1, zoneH / 18)
    var y = top
    while (y < bottom) {
      var x = left
      while (x < right) {
        val px = bmp.getPixel(x, y)
        sumR += android.graphics.Color.red(px)
        sumG += android.graphics.Color.green(px)
        sumB += android.graphics.Color.blue(px)
        count++

        luminances.add(ColorUtils.calculateLuminance(px))

        ColorUtils.colorToHSL(px, hsl)
        val satScore = hsl[1] * (1f - abs(hsl[2] - 0.5f) * 1.4f)
        if (satScore > maxSatScore) {
          maxSatScore = satScore
          vibrantColor = px
        }
        x += stepX
      }
      y += stepY
    }

    if (count == 0) return null

    val avgColor = android.graphics.Color.rgb(
      (sumR / count).toInt(),
      (sumG / count).toInt(),
      (sumB / count).toInt(),
    )

    luminances.sort()
    val medianLum = luminances[luminances.size / 2]
    val p10 = luminances[(luminances.size * 0.10).toInt().coerceIn(0, luminances.lastIndex)]
    val p90 = luminances[(luminances.size * 0.90).toInt().coerceIn(0, luminances.lastIndex)]
    val meanLum = luminances.average()
    val variance = luminances.sumOf { (it - meanLum) * (it - meanLum) } / luminances.size
    val complexity = sqrt(variance) + (p90 - p10) * 0.35

    val effectiveLum = medianLum * 0.65 + meanLum * 0.35
    val whiteContrast = ColorUtils.calculateContrast(android.graphics.Color.WHITE, avgColor)
    val darkContrast = ColorUtils.calculateContrast(0xFF0E1117.toInt(), avgColor)
    val prefersDarkFg = darkContrast > whiteContrast

    val tertiary = ColorUtils.blendARGB(
      avgColor,
      if (prefersDarkFg) android.graphics.Color.BLACK else android.graphics.Color.WHITE,
      0.24f,
    )

    return WallpaperZoneAnalysis(
      backdropColor = avgColor,
      secondaryBackdropColor = if (maxSatScore > 0.12f) vibrantColor else avgColor,
      tertiaryBackdropColor = tertiary,
      averageLuminance = effectiveLum,
      contrastComplexity = complexity.coerceIn(0.0, 1.0),
      prefersDarkForeground = prefersDarkFg,
      isExactPixelSample = true,
    )
  }

  /**
   * Generates all 8 adaptive Android System Monet color groups at moment t.
   */
  fun buildAdaptiveMonetGroups(
    context: Context,
    analysis: WallpaperZoneAnalysis,
    monet: SystemMonetPalette = readSystemMonetPalette(context),
    highContrastLightBackdrop: Boolean = false,
  ): List<MonetAdaptiveSwatch> = buildAdaptiveMonetGroups(analysis, monet, highContrastLightBackdrop)

  fun buildAdaptiveMonetGroups(
    analysis: WallpaperZoneAnalysis,
    monet: SystemMonetPalette,
    highContrastLightBackdrop: Boolean = false,
  ): List<MonetAdaptiveSwatch> {
    val opaqueBackdrop = ColorUtils.setAlphaComponent(analysis.backdropColor, 255)
    return MonetColorGroup.entries.map { group ->
      val resolved = resolveMonetGroupColors(group, analysis, monet, highContrastLightBackdrop)
      val contrast = ColorUtils.calculateContrast(resolved.primary.toArgb(), opaqueBackdrop)
      val isMono = group == MonetColorGroup.MONOCHROME
      val isHighContrast = group == MonetColorGroup.HIGH_CONTRAST
      MonetAdaptiveSwatch(
        group = group,
        colors = resolved,
        swatchTop = Color(toVividSwatchTone(resolved.primary.toArgb(), isMono, isHighContrast, highContrastLightBackdrop)),
        swatchBottomLeft = Color(toVividSwatchTone(resolved.secondary.toArgb(), isMono, isHighContrast, highContrastLightBackdrop)),
        swatchBottomRight = Color(toVividSwatchTone(resolved.accent.toArgb(), isMono, isHighContrast, highContrastLightBackdrop)),
        contrastRatio = contrast,
      )
    }
  }

  /**
   * Keeps the exact Monet hue & saturation of the applied clock color while lifting overly dark
   * light-wallpaper foregrounds into a legible picker range so tri-slice circles never look black
   * on dark-mode studio cards.
   */
  private fun toVividSwatchTone(
    argb: Int,
    isMonochrome: Boolean,
    isHighContrast: Boolean,
    highContrastLightBackdrop: Boolean = false,
  ): Int {
    if (isHighContrast) return argb
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(argb, it) }
    if (isMonochrome) {
      hsl[2] = if (highContrastLightBackdrop) 0.24f else hsl[2].coerceIn(0.32f, 0.88f)
    } else {
      hsl[1] = if (highContrastLightBackdrop) hsl[1].coerceAtLeast(0.45f) else hsl[1].coerceAtLeast(0.28f)
      hsl[2] = if (highContrastLightBackdrop) hsl[2].coerceIn(0.28f, 0.44f) else hsl[2].coerceIn(0.42f, 0.78f)
    }
    return ColorUtils.HSLToColor(hsl)
  }

  /**
   * Resolves a live adaptive Monet color group using the OS Monet tonal ladders +
   * WCAG perceptual contrast enforcement against the active wallpaper zone.
   */
  fun resolveMonetGroupColors(
    context: Context,
    group: MonetColorGroup,
    analysis: WallpaperZoneAnalysis,
    monet: SystemMonetPalette = readSystemMonetPalette(context),
    highContrastLightBackdrop: Boolean = false,
  ): LockClockColors = resolveMonetGroupColors(group, analysis, monet, highContrastLightBackdrop)

  fun resolveMonetGroupColors(
    group: MonetColorGroup,
    analysis: WallpaperZoneAnalysis,
    monet: SystemMonetPalette,
    highContrastLightBackdrop: Boolean = false,
  ): LockClockColors {
    val rawBackdrop = ColorUtils.setAlphaComponent(analysis.backdropColor, 255)
    val backdrop = if (highContrastLightBackdrop && ColorUtils.calculateLuminance(rawBackdrop) < 0.50) {
      0xFFF2EFEA.toInt()
    } else {
      rawBackdrop
    }
    val whiteContrast = ColorUtils.calculateContrast(android.graphics.Color.WHITE, backdrop)
    val darkContrast = ColorUtils.calculateContrast(0xFF0E1117.toInt(), backdrop)
    val prefersDarkFg = if (highContrastLightBackdrop) {
      true
    } else if (analysis.isExactPixelSample) {
      darkContrast > whiteContrast
    } else {
      analysis.prefersDarkForeground
    }

    val complexityBoost = (analysis.contrastComplexity * 0.45).coerceIn(0.0, 0.45)
    val isMonochrome = group == MonetColorGroup.MONOCHROME
    val isSpritz = group == MonetColorGroup.SPRITZ
    val isHighContrast = group == MonetColorGroup.HIGH_CONTRAST

    // Large clock typography (WCAG Large Text >= 3.0:1) preserves vivid Monet chroma & hue.
    // When [highContrastLightBackdrop] is active, deepen Monet tones toward strong contrast (>= 6.0:1)
    // specifically tailored for bright/light wallpapers while keeping each group's signature hue.
    val primaryMinContrast = when {
      isHighContrast -> 8.0
      highContrastLightBackdrop -> if (isSpritz) 5.2 else 6.4
      isMonochrome -> 5.2 + complexityBoost
      isSpritz -> 2.85 + complexityBoost * 0.35
      else -> 3.35 + complexityBoost
    }
    val secondaryMinContrast = when {
      isHighContrast -> 6.5
      highContrastLightBackdrop -> if (isSpritz) 4.6 else 5.4
      isMonochrome -> 4.2 + complexityBoost * 0.6
      isSpritz -> 2.75 + complexityBoost * 0.3
      else -> 3.05 + complexityBoost * 0.6
    }
    val accentMinContrast = when {
      isHighContrast -> 5.8
      highContrastLightBackdrop -> if (isSpritz) 4.8 else 5.6
      isMonochrome -> 4.6
      isSpritz -> 2.85 + complexityBoost * 0.3
      else -> 3.15 + complexityBoost * 0.6
    }

    // Generate genuinely distinct, vivid Monet palettes per group
    val (seedPrimary, seedSecondary, seedAccent, satBoost) = when (group) {
      MonetColorGroup.TONAL_SPOT -> Quad(
        if (prefersDarkFg) ColorUtils.blendARGB(monet.a1Mid, monet.a1Deep, 0.48f) else monet.a1Light,
        if (prefersDarkFg) ColorUtils.blendARGB(monet.a2Mid, monet.a2Deep, 0.42f) else monet.a1Mid,
        if (prefersDarkFg) ColorUtils.blendARGB(monet.a3Mid, monet.a3Deep, 0.45f) else monet.a3Light,
        0.16f,
      )

      MonetColorGroup.EXPRESSIVE -> Quad(
        rotateHue(if (prefersDarkFg) monet.a3Mid else monet.a3Light, -32f),
        rotateHue(if (prefersDarkFg) monet.a1Mid else monet.a1Light, 18f),
        rotateHue(if (prefersDarkFg) monet.a2Mid else monet.a2Light, -18f),
        0.30f,
      )

      MonetColorGroup.VIBRANT -> Quad(
        boostSaturation(monet.a1Mid, 0.42f),
        boostSaturation(monet.a3Mid, 0.40f),
        boostSaturation(monet.a2Mid, 0.38f),
        0.38f,
      )

      MonetColorGroup.FRUIT_SALAD -> Quad(
        boostSaturation(if (prefersDarkFg) monet.a1Mid else monet.a1Light, 0.25f),
        boostSaturation(rotateHue(monet.a1Mid, 165f), 0.38f),
        boostSaturation(rotateHue(monet.a1Mid, 75f), 0.32f),
        0.34f,
      )

      MonetColorGroup.SPRITZ -> Quad(
        if (prefersDarkFg) monet.a2Mid else monet.a2Light,
        if (prefersDarkFg) monet.n2Mid else monet.n2Light,
        if (prefersDarkFg) monet.a1Mid else monet.a1Light,
        -0.08f,
      )

      MonetColorGroup.CONTENT -> Quad(
        boostSaturation(analysis.secondaryBackdropColor, 0.22f),
        boostSaturation(rotateHue(analysis.secondaryBackdropColor, 38f), 0.24f),
        boostSaturation(rotateHue(analysis.backdropColor, -38f), 0.26f),
        0.24f,
      )

      MonetColorGroup.MONOCHROME -> Quad(
        if (prefersDarkFg) monet.n1Dark else monet.n1Light,
        if (prefersDarkFg) monet.n2Dark else monet.n2Light,
        if (prefersDarkFg) monet.n1Dark else monet.n1Light,
        0.0f,
      )

      MonetColorGroup.HIGH_CONTRAST -> Quad(
        if (prefersDarkFg) 0xFF0B0E14.toInt() else 0xFFFFFFFF.toInt(),
        if (prefersDarkFg) monet.a1Deep else monet.a1Light,
        if (prefersDarkFg) monet.a3Deep else monet.a3Light,
        0.18f,
      )
    }

    val minChromaticLightness = when {
      isMonochrome || isHighContrast -> 0.05f
      highContrastLightBackdrop -> if (isSpritz) 0.18f else 0.12f
      isSpritz -> 0.32f
      else -> 0.24f
    }
    val hcSatDelta = if (highContrastLightBackdrop && !isMonochrome) 0.16f else 0f

    val adaptedPrimary = enforceExpressiveContrast(
      seedColor = seedPrimary,
      backdropColor = backdrop,
      prefersDarkForeground = prefersDarkFg,
      minContrast = primaryMinContrast,
      saturationBoost = when {
        isMonochrome -> 0f
        isSpritz -> -0.08f + hcSatDelta
        else -> satBoost + hcSatDelta
      },
      keepNeutral = isMonochrome,
      minDarkLightness = minChromaticLightness,
    )
    val adaptedSecondary = enforceExpressiveContrast(
      seedColor = seedSecondary,
      backdropColor = backdrop,
      prefersDarkForeground = prefersDarkFg,
      minContrast = secondaryMinContrast,
      saturationBoost = when {
        isMonochrome -> 0f
        isSpritz -> -0.06f + hcSatDelta
        else -> satBoost + 0.08f + hcSatDelta
      },
      keepNeutral = isMonochrome,
      minDarkLightness = minChromaticLightness,
    )
    val adaptedAccent = enforceExpressiveContrast(
      seedColor = seedAccent,
      backdropColor = backdrop,
      prefersDarkForeground = prefersDarkFg,
      minContrast = accentMinContrast,
      saturationBoost = when {
        isMonochrome -> 0f
        isSpritz -> -0.04f + hcSatDelta
        else -> satBoost + 0.12f + hcSatDelta
      },
      keepNeutral = isMonochrome,
      minDarkLightness = minChromaticLightness,
    )

    return LockClockColors(
      primary = Color(adaptedPrimary),
      secondary = Color(adaptedSecondary),
      accent = Color(adaptedAccent),
    )
  }

  private fun boostSaturation(color: Int, delta: Float): Int {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(color, it) }
    hsl[1] = (hsl[1] + delta).coerceIn(0f, 0.96f)
    return ColorUtils.HSLToColor(hsl)
  }

  private fun rotateHue(color: Int, degrees: Float): Int {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(color, it) }
    hsl[0] = (hsl[0] + degrees + 360f) % 360f
    return ColorUtils.HSLToColor(hsl)
  }

  /**
   * Preserves the Expressive hue & rich chroma while shifting lightness ONLY as much as
   * necessary in the higher-contrast polarity until [minContrast] is satisfied.
   * Respects [minDarkLightness] on chromatic groups so light wallpapers never crush colors into black.
   */
  private fun enforceExpressiveContrast(
    seedColor: Int,
    backdropColor: Int,
    prefersDarkForeground: Boolean,
    minContrast: Double,
    saturationBoost: Float,
    keepNeutral: Boolean,
    minDarkLightness: Float = 0.22f,
  ): Int {
    val opaqueBackdrop = ColorUtils.setAlphaComponent(backdropColor, 255)
    val baseHsl = FloatArray(3).also { ColorUtils.colorToHSL(seedColor, it) }

    if (keepNeutral) {
      baseHsl[1] = baseHsl[1].coerceAtMost(0.05f)
    } else if (baseHsl[1] > 0.04f) {
      val minSat = if (saturationBoost < 0f) 0.18f else 0.34f
      val maxSat = if (saturationBoost < 0f) 0.42f else 0.94f
      baseHsl[1] = (baseHsl[1] + saturationBoost).coerceIn(minSat, maxSat)
    }

    fun searchDirection(goDark: Boolean): Pair<Int, Double> {
      val hsl = baseHsl.copyOf()
      hsl[2] = if (goDark) {
        hsl[2].coerceIn(minDarkLightness, 0.48f)
      } else {
        hsl[2].coerceIn(0.64f, 0.92f)
      }
      var candidate = ColorUtils.HSLToColor(hsl)
      var contrast = ColorUtils.calculateContrast(candidate, opaqueBackdrop)
      var steps = 0
      while (contrast < minContrast && steps < 20) {
        val nextL = if (goDark) {
          (hsl[2] - 0.022f).coerceAtLeast(minDarkLightness)
        } else {
          (hsl[2] + 0.022f).coerceAtMost(0.95f)
        }
        if (abs(nextL - hsl[2]) < 0.001f) break
        hsl[2] = nextL
        candidate = ColorUtils.HSLToColor(hsl)
        contrast = ColorUtils.calculateContrast(candidate, opaqueBackdrop)
        steps++
      }
      return candidate to contrast
    }

    val preferred = searchDirection(goDark = prefersDarkForeground)
    if (preferred.second >= minContrast) {
      return preferred.first
    }

    val opposite = searchDirection(goDark = !prefersDarkForeground)
    val winner = if (opposite.second > preferred.second) opposite else preferred

    // Only blend toward extreme black/white if contrast is genuinely poor (< 2.6)
    if (winner.second < 2.6) {
      val whiteContrast = ColorUtils.calculateContrast(android.graphics.Color.WHITE, opaqueBackdrop)
      val blackContrast = ColorUtils.calculateContrast(0xFF0A0D12.toInt(), opaqueBackdrop)
      val extreme = if (whiteContrast >= blackContrast) android.graphics.Color.WHITE else 0xFF0A0D12.toInt()
      val blended = ColorUtils.blendARGB(winner.first, extreme, 0.42f)
      return if (ColorUtils.calculateContrast(blended, opaqueBackdrop) >= winner.second) blended else extreme
    }

    return winner.first
  }

  private data class Quad(val p: Int, val s: Int, val a: Int, val sat: Float)
}
