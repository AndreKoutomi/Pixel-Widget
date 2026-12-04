package com.pixelclock.studio.widget

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import com.pixelclock.studio.ui.theme.WallpaperZoneAnalysis
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class OpticalGlassStyle {
  LIQUID_GLASS,
  FROSTED_GLASS,
  GLASSMORPHISM,
  TRANSLUCENT,
}

/**
 * Physically-inspired 2D Signed Distance Field (SDF) Optical Glass Typography Engine.
 *
 * Implements the real 5-stage optical pipeline used in iOS 26 Liquid Glass / ColorOS / Material Glass:
 *  1. Tight glyph alpha mask extraction (zero background card/box).
 *  2. Exact linear-time 2D Euclidean Distance Transform (Felzenszwalb-Huttenlocher) + smoothing.
 *  3. 3D convex meniscus surface normal field N(x, y) derived from the SDF gradient.
 *  4. Per-pixel Snell refraction, RGB chromatic dispersion, Schlick Fresnel rim reflection,
 *     dual Blinn-Phong specular + caustic bounce lighting, and light/dark wallpaper adaptive optics.
 *  5. Floating contact drop shadow compositing directly onto the target widget canvas.
 */
object OpticalGlassGlyphEngine {

  fun drawOpticalGlassText(
    targetCanvas: Canvas,
    width: Int,
    height: Int,
    drawMask: (Canvas, Paint) -> Unit,
    style: OpticalGlassStyle,
    strokeEstimatePx: Float,
    primaryArgb: Int,
    secondaryArgb: Int,
    accentArgb: Int,
    analysis: WallpaperZoneAnalysis,
    backdropBitmap: Bitmap? = null,
    dropShadow: Boolean = true,
    shadowIntensity: Float = 0.55f,
  ) {
    if (width <= 0 || height <= 0) return

    // 1. Render crisp anti-aliased glyph mask (pure white on transparent)
    val maskBitmap = createBitmap(width, height)
    val maskCanvas = Canvas(maskBitmap)
    val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      this.style = Paint.Style.FILL
    }
    drawMask(maskCanvas, maskPaint)

    val maskPixels = IntArray(width * height)
    maskBitmap.getPixels(maskPixels, 0, width, 0, 0, width, height)

    // Find tight glyph bounds
    var minX = width
    var minY = height
    var maxX = -1
    var maxY = -1
    for (y in 0 until height) {
      val row = y * width
      for (x in 0 until width) {
        if ((maskPixels[row + x] ushr 24) > 2) {
          if (x < minX) minX = x
          if (x > maxX) maxX = x
          if (y < minY) minY = y
          if (y > maxY) maxY = y
        }
      }
    }
    if (maxX < minX || maxY < minY) {
      maskBitmap.recycle()
      return
    }

    val bevelRadius = when (style) {
      OpticalGlassStyle.LIQUID_GLASS -> (strokeEstimatePx * 0.62f).coerceIn(7f, 34f)
      OpticalGlassStyle.FROSTED_GLASS -> (strokeEstimatePx * 0.46f).coerceIn(6f, 26f)
      OpticalGlassStyle.GLASSMORPHISM -> (strokeEstimatePx * 0.34f).coerceIn(5f, 20f)
      OpticalGlassStyle.TRANSLUCENT -> (strokeEstimatePx * 0.26f).coerceIn(4f, 16f)
    }

    val pad = (bevelRadius * 0.5f + 4f).roundToInt().coerceAtLeast(4)
    val x0 = (minX - pad).coerceAtLeast(0)
    val y0 = (minY - pad).coerceAtLeast(0)
    val x1 = (maxX + pad).coerceAtMost(width - 1)
    val y1 = (maxY + pad).coerceAtMost(height - 1)
    val bw = x1 - x0 + 1
    val bh = y1 - y0 + 1

    // Optional soft floating contact shadow beneath the glass glyphs
    if (dropShadow) {
      val shadowAlpha = when (style) {
        OpticalGlassStyle.LIQUID_GLASS -> (if (analysis.prefersDarkForeground) 66 else 96) * shadowIntensity.coerceIn(0.35f, 1f)
        OpticalGlassStyle.FROSTED_GLASS -> (if (analysis.prefersDarkForeground) 54 else 82) * shadowIntensity.coerceIn(0.35f, 1f)
        OpticalGlassStyle.GLASSMORPHISM -> (if (analysis.prefersDarkForeground) 58 else 88) * shadowIntensity.coerceIn(0.35f, 1f)
        OpticalGlassStyle.TRANSLUCENT -> (if (analysis.prefersDarkForeground) 42 else 68) * shadowIntensity.coerceIn(0.35f, 1f)
      }.roundToInt().coerceIn(22, 130)

      val blurR = (strokeEstimatePx * 0.26f).coerceIn(3f, 18f)
      val shadowOffsetY = (strokeEstimatePx * 0.14f).coerceIn(2f, 11f)
      val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(shadowAlpha, 0, 0, 0)
        maskFilter = BlurMaskFilter(blurR, BlurMaskFilter.Blur.NORMAL)
      }
      targetCanvas.save()
      targetCanvas.translate(0f, shadowOffsetY)
      drawMask(targetCanvas, shadowPaint)
      targetCanvas.restore()
    }

    // 2. Compute exact 2D Euclidean Distance Transform inside glyph bounds
    val alphaSub = IntArray(bw * bh)
    for (y in 0 until bh) {
      val srcRow = (y0 + y) * width + x0
      val dstRow = y * bw
      for (x in 0 until bw) {
        alphaSub[dstRow + x] = maskPixels[srcRow + x] ushr 24
      }
    }
    val dist = computeInsideEdt(alphaSub, bw, bh)
    val smoothDist = smoothField3x3(dist, bw, bh)

    // Pre-extract optional real backdrop pixels scaled to widget size
    val envPixels: IntArray?
    val envW: Int
    val envH: Int
    if (backdropBitmap != null && !backdropBitmap.isRecycled) {
      envW = 128
      envH = 128
      val scaled = Bitmap.createScaledBitmap(backdropBitmap, envW, envH, true)
      envPixels = IntArray(envW * envH)
      scaled.getPixels(envPixels, 0, envW, 0, 0, envW, envH)
      if (scaled !== backdropBitmap) scaled.recycle()
    } else {
      envPixels = null
      envW = 0
      envH = 0
    }

    // Light & environment colors adapted to active wallpaper
    val isLightBg = analysis.prefersDarkForeground
    val bgTop = ColorUtils.setAlphaComponent(analysis.backdropColor, 255)
    val bgMid = ColorUtils.setAlphaComponent(analysis.secondaryBackdropColor, 255)
    val bgBot = ColorUtils.setAlphaComponent(analysis.tertiaryBackdropColor, 255)

    // Pre-normalized Blinn-Phong light half-vectors
    // Key light: overhead-left (-0.52, -0.74, 0.42), View: (0, 0, 1)
    val h1 = normalize3(-0.52f, -0.74f, 1.42f)
    // Secondary caustic bounce light: bottom-right (0.58, 0.68, 0.44), View: (0, 0, 1)
    val h2 = normalize3(0.58f, 0.68f, 1.44f)
    // Top rim light: (0.0, -0.90, 0.44)
    val hTop = normalize3(0.0f, -0.90f, 1.44f)

    val outPixels = IntArray(bw * bh)
    val invBw = 1f / bw.coerceAtLeast(1)
    val invBh = 1f / bh.coerceAtLeast(1)
    val invW = 1f / width.coerceAtLeast(1)
    val invH = 1f / height.coerceAtLeast(1)

    val pr = Color.red(primaryArgb) / 255f
    val pg = Color.green(primaryArgb) / 255f
    val pb = Color.blue(primaryArgb) / 255f
    val ar = Color.red(accentArgb) / 255f
    val ag = Color.green(accentArgb) / 255f
    val ab = Color.blue(accentArgb) / 255f

    for (y in 0 until bh) {
      val row = y * bw
      val v = (y0 + y) * invH
      val vLocal = y * invBh
      val ym = (y - 1).coerceAtLeast(0) * bw
      val yp = (y + 1).coerceAtMost(bh - 1) * bw

      for (x in 0 until bw) {
        val idx = row + x
        val maskA = alphaSub[idx]
        if (maskA == 0) continue

        val d = smoothDist[idx]
        val xm = (x - 1).coerceAtLeast(0)
        val xp = (x + 1).coerceAtMost(bw - 1)

        // Central difference inward gradient of smooth SDF
        var gx = (smoothDist[row + xp] - smoothDist[row + xm]) * 0.5f
        var gy = (smoothDist[yp + x] - smoothDist[ym + x]) * 0.5f
        val gLen = sqrt(gx * gx + gy * gy)
        if (gLen > 1e-4f) {
          gx /= gLen
          gy /= gLen
        } else {
          gx = 0f
          gy = 0f
        }

        // Normalized distance inside bevel [0 = edge, 1 = flat interior]
        val t = (d / bevelRadius).coerceIn(0f, 1f)
        val rim = 1f - t // [1 at edge, 0 in center]

        // 3D convex meniscus normal (outward XY, positive Z)
        val curveSlope = when (style) {
          OpticalGlassStyle.LIQUID_GLASS -> rim.pow(1.22f) * 0.94f
          OpticalGlassStyle.FROSTED_GLASS -> rim.pow(1.45f) * 0.72f
          OpticalGlassStyle.GLASSMORPHISM -> rim.pow(1.85f) * 0.85f
          OpticalGlassStyle.TRANSLUCENT -> rim.pow(1.90f) * 0.60f
        }
        val nxRaw = -gx * curveSlope
        val nyRaw = -gy * curveSlope
        val nzRaw = sqrt((1f - (nxRaw * nxRaw + nyRaw * nyRaw).coerceAtMost(0.92f)).coerceAtLeast(0.08f))
        val nLen = sqrt(nxRaw * nxRaw + nyRaw * nyRaw + nzRaw * nzRaw)
        val nx = nxRaw / nLen
        val ny = nyRaw / nLen
        val nz = nzRaw / nLen

        // Physical Schlick Fresnel: strong reflection at curved grazing rim
        val fresnel = (0.06f + 0.94f * (1f - nz).pow(2.6f)).coerceIn(0f, 1f)

        // Blinn-Phong speculars
        val dotH1 = (nx * h1[0] + ny * h1[1] + nz * h1[2]).coerceAtLeast(0f)
        val dotH2 = (nx * h2[0] + ny * h2[1] + nz * h2[2]).coerceAtLeast(0f)
        val dotTop = (nx * hTop[0] + ny * hTop[1] + nz * hTop[2]).coerceAtLeast(0f)

        val u = (x0 + x) * invW
        val uLocal = x * invBw

        var outR: Float
        var outG: Float
        var outB: Float
        var outAlpha: Float

        when (style) {
          OpticalGlassStyle.LIQUID_GLASS -> {
            // Stage A: Snell refraction + Prismatic RGB chromatic dispersion at curved rim
            val refractAmt = (0.065f + 0.085f * rim) * (1f - t * 0.55f)
            val disp = 0.24f * rim // stronger rainbow dispersion right on the curved glass edge
            val rEnv = sampleEnvironmentChannel(u + nx * refractAmt * (1f + disp), v + ny * refractAmt * (1f + disp), 0, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)
            val gEnv = sampleEnvironmentChannel(u + nx * refractAmt, v + ny * refractAmt, 1, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)
            val bEnv = sampleEnvironmentChannel(u + nx * refractAmt * (1f - disp), v + ny * refractAmt * (1f - disp), 2, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)

            // Stage B: Physical internal reflection + adaptive tint for legibility on light vs dark wallpapers
            val specKey = dotH1.pow(34f) // razor-sharp wet liquid specular arc (top-left)
            val specCaustic = dotH2.pow(16f) // soft internal caustic bounce (bottom-right)
            val specCrown = dotTop.pow(22f) * rim // bright upper meniscus edge

            // Inner meniscus absorption ring (sells 3D glass thickness on light wallpapers!)
            val innerLensRing = sin(t * Math.PI.toFloat()).pow(1.4f) * (1f - t * 0.5f)
            val darkRefraction = if (isLightBg) {
              (0.28f * innerLensRing + 0.16f * (1f - dotH1).coerceAtLeast(0f) * rim)
            } else {
              (0.14f * innerLensRing)
            }

            // Base crystal refracted color blended gently with subtle specular lift
            val baseLift = if (isLightBg) 0.14f else 0.24f
            outR = rEnv * (1f - darkRefraction) + baseLift * (0.65f + 0.35f * pr)
            outG = gEnv * (1f - darkRefraction) + baseLift * (0.65f + 0.35f * pg)
            outB = bEnv * (1f - darkRefraction) + baseLift * (0.65f + 0.35f * pb)

            // Prismatic spectral tint along high-curvature edge
            val prismEdge = fresnel * rim
            outR += prismEdge * (0.28f + 0.14f * ar) + specKey * 0.95f + specCrown * 0.65f + specCaustic * (0.38f + 0.28f * ar)
            outG += prismEdge * (0.30f + 0.10f * ag) + specKey * 0.97f + specCrown * 0.68f + specCaustic * (0.40f + 0.20f * ag)
            outB += prismEdge * (0.36f + 0.18f * ab) + specKey * 1.00f + specCrown * 0.72f + specCaustic * (0.45f + 0.30f * ab)

            // Crisp razor thin bright liquid outline right on outermost 1.5px edge
            val outerEdge = (1f - (d / 2.2f).coerceIn(0f, 1f))
            if (isLightBg) {
              // Dark refraction contour on lower-right + bright white specular on upper-left
              val rimLightDir = (-nx * 0.6f - ny * 0.8f).coerceIn(-1f, 1f)
              if (rimLightDir > 0f) {
                val boost = outerEdge * rimLightDir * 0.85f
                outR += boost; outG += boost; outB += boost
              } else {
                val shade = outerEdge * (-rimLightDir) * 0.42f
                outR *= (1f - shade); outG *= (1f - shade); outB *= (1f - shade)
              }
            } else {
              val rimGlow = outerEdge * (0.45f + 0.55f * (dotH1 + dotH2).coerceAtMost(1f))
              outR += rimGlow; outG += rimGlow; outB += rimGlow
            }

            // Authentic iOS 26 Liquid Glass transparency: crystal-clear refractive interior, luminous optical rim
            outAlpha = (0.28f + 0.56f * fresnel + 0.44f * specKey + 0.30f * outerEdge + 0.14f * innerLensRing)
              .coerceIn(0.24f, 0.98f)
          }

          OpticalGlassStyle.FROSTED_GLASS -> {
            // Wide diffused frosted environment + matte milk-glass scattering + micro-frost grain
            val blurOff = 0.045f
            val e0 = sampleEnvironmentRgb(u, v, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)
            val e1 = sampleEnvironmentRgb(u + blurOff, v + blurOff, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)
            val e2 = sampleEnvironmentRgb(u - blurOff, v - blurOff, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)
            val e3 = sampleEnvironmentRgb(u + blurOff, v - blurOff, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)
            val e4 = sampleEnvironmentRgb(u - blurOff, v + blurOff, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)
            val fr = (e0[0] + e1[0] + e2[0] + e3[0] + e4[0]) * 0.2f
            val fg = (e0[1] + e1[1] + e2[1] + e3[1] + e4[1]) * 0.2f
            val fb = (e0[2] + e1[2] + e2[2] + e3[2] + e4[2]) * 0.2f

            // Fine sandblasted micro-frost grain (deterministic per pixel)
            val noise = (hashNoise(x0 + x, y0 + y) - 0.5f) * 0.085f
            val satinSpec = dotH1.pow(8f) * 0.32f + dotTop.pow(6f) * 0.16f

            // Matte frosted base: milky white-frost on dark wallpaper; crisp smoked-pearl frost on light wallpaper
            val milkMix = if (isLightBg) 0.48f else 0.62f
            val frostTintR = if (isLightBg) (0.72f * 0.65f + pr * 0.35f) else (0.94f * 0.85f + pr * 0.15f)
            val frostTintG = if (isLightBg) (0.72f * 0.65f + pg * 0.35f) else (0.95f * 0.85f + pg * 0.15f)
            val frostTintB = if (isLightBg) (0.74f * 0.65f + pb * 0.35f) else (0.97f * 0.85f + pb * 0.15f)

            val outerEdge = (1f - (d / 2.6f).coerceIn(0f, 1f))
            outR = fr * (1f - milkMix) + frostTintR * milkMix + satinSpec + fresnel * 0.22f + noise
            outG = fg * (1f - milkMix) + frostTintG * milkMix + satinSpec + fresnel * 0.22f + noise
            outB = fb * (1f - milkMix) + frostTintB * milkMix + satinSpec + fresnel * 0.24f + noise

            if (isLightBg) {
              // Subtle etched bevel shadow along bottom-right so frosted text reads sharply on bright snow
              val bottomRight = (nx * 0.55f + ny * 0.83f).coerceAtLeast(0f) * outerEdge
              outR = outR * (1f - bottomRight * 0.38f) + (1f - bottomRight) * outerEdge * 0.22f
              outG = outG * (1f - bottomRight * 0.38f) + (1f - bottomRight) * outerEdge * 0.22f
              outB = outB * (1f - bottomRight * 0.38f) + (1f - bottomRight) * outerEdge * 0.24f
            } else {
              outR += outerEdge * 0.30f
              outG += outerEdge * 0.30f
              outB += outerEdge * 0.32f
            }

            outAlpha = (0.72f + 0.22f * fresnel + 0.10f * outerEdge).coerceIn(0.68f, 0.96f)
          }

          OpticalGlassStyle.GLASSMORPHISM -> {
            // Modern cut-glass pane: diagonal reflective sheen + Monet chromatic tint + crisp chamfer border
            val env = sampleEnvironmentRgb(u + nx * 0.03f, v + ny * 0.03f, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)
            val diagSweep = (1f - abs((uLocal * 0.72f + vLocal * 0.58f) - 0.52f) * 2.1f).coerceIn(0f, 1f).pow(2.2f)
            val sharpChamfer = (1f - (d / 2.8f).coerceIn(0f, 1f))
            val topLeftLit = (-nx * 0.707f - ny * 0.707f).coerceIn(-1f, 1f)

            val glassBaseR = if (isLightBg) (pr * 0.55f + ar * 0.25f + 0.20f) else (0.78f + ar * 0.22f)
            val glassBaseG = if (isLightBg) (pg * 0.55f + ag * 0.25f + 0.20f) else (0.80f + ag * 0.20f)
            val glassBaseB = if (isLightBg) (pb * 0.55f + ab * 0.25f + 0.20f) else (0.84f + ab * 0.16f)

            outR = env[0] * 0.42f + glassBaseR * 0.58f + diagSweep * 0.32f + dotH1.pow(24f) * 0.45f
            outG = env[1] * 0.42f + glassBaseG * 0.58f + diagSweep * 0.33f + dotH1.pow(24f) * 0.46f
            outB = env[2] * 0.42f + glassBaseB * 0.58f + diagSweep * 0.36f + dotH1.pow(24f) * 0.48f

            // Crisp architectural 45-degree lit glass border
            if (topLeftLit > 0f) {
              val edgeBoost = sharpChamfer * (0.45f + 0.55f * topLeftLit)
              outR += edgeBoost * 0.85f
              outG += edgeBoost * 0.87f
              outB += edgeBoost * 0.92f
            } else {
              val edgeTint = sharpChamfer * (-topLeftLit)
              if (isLightBg) {
                outR = outR * (1f - edgeTint * 0.34f) + ar * edgeTint * 0.18f
                outG = outG * (1f - edgeTint * 0.34f) + ag * edgeTint * 0.18f
                outB = outB * (1f - edgeTint * 0.34f) + ab * edgeTint * 0.20f
              } else {
                outR += sharpChamfer * ar * 0.35f
                outG += sharpChamfer * ag * 0.35f
                outB += sharpChamfer * ab * 0.38f
              }
            }

            outAlpha = (0.58f + 0.34f * sharpChamfer + 0.14f * diagSweep).coerceIn(0.54f, 0.97f)
          }

          OpticalGlassStyle.TRANSLUCENT -> {
            // Ultra-clean Apple/One UI crystal translucent numerals: sheer body, delicate crisp hairline rim
            val env = sampleEnvironmentRgb(u + nx * 0.015f, v + ny * 0.015f, envPixels, envW, envH, bgTop, bgMid, bgBot, accentArgb)
            val hairline = (1f - (d / 1.9f).coerceIn(0f, 1f))
            val subtleSheen = (1f - vLocal).coerceIn(0f, 1f) * 0.16f + dotH1.pow(16f) * 0.22f

            val tintR = if (isLightBg) pr * 0.72f + 0.28f else 0.92f + pr * 0.08f
            val tintG = if (isLightBg) pg * 0.72f + 0.28f else 0.94f + pg * 0.06f
            val tintB = if (isLightBg) pb * 0.72f + 0.28f else 0.96f + pb * 0.04f

            outR = env[0] * 0.35f + tintR * 0.65f + subtleSheen
            outG = env[1] * 0.35f + tintG * 0.65f + subtleSheen
            outB = env[2] * 0.35f + tintB * 0.65f + subtleSheen

            if (isLightBg) {
              outR = outR * (1f - hairline * 0.25f)
              outG = outG * (1f - hairline * 0.25f)
              outB = outB * (1f - hairline * 0.25f)
            } else {
              outR += hairline * 0.35f
              outG += hairline * 0.35f
              outB += hairline * 0.38f
            }

            outAlpha = (0.34f + 0.42f * hairline + 0.10f * fresnel).coerceIn(0.32f, 0.84f)
          }
        }

        val finalAlpha = ((maskA / 255f) * outAlpha * 255f).roundToInt().coerceIn(0, 255)
        val rInt = (outR.coerceIn(0f, 1f) * 255f).roundToInt()
        val gInt = (outG.coerceIn(0f, 1f) * 255f).roundToInt()
        val bInt = (outB.coerceIn(0f, 1f) * 255f).roundToInt()
        outPixels[idx] = (finalAlpha shl 24) or (rInt shl 16) or (gInt shl 8) or bInt
      }
    }

    val glassBmp = createBitmap(bw, bh)
    glassBmp.setPixels(outPixels, 0, bw, 0, 0, bw, bh)
    targetCanvas.drawBitmap(glassBmp, x0.toFloat(), y0.toFloat(), null)
    glassBmp.recycle()
    maskBitmap.recycle()
  }

  /**
   * Exact linear-time 2D Euclidean Distance Transform (Felzenszwalb & Huttenlocher).
   * Uses Double precision and strict bounds guards so large spans never lose precision or underflow.
   */
  private fun computeInsideEdt(alpha: IntArray, w: Int, h: Int): FloatArray {
    val inf = 1e12
    val f = DoubleArray(w * h)
    for (i in alpha.indices) {
      f[i] = if (alpha[i] >= 128) inf else 0.0
    }

    val maxDim = max(w, h).coerceAtLeast(1)
    val v = IntArray(maxDim)
    val z = DoubleArray(maxDim + 1)
    val colIn = DoubleArray(h)
    val colOut = DoubleArray(h)

    // Pass 1: vertical (columns)
    for (x in 0 until w) {
      for (y in 0 until h) {
        colIn[y] = f[y * w + x]
      }
      edt1d(colIn, colOut, h, v, z)
      for (y in 0 until h) {
        f[y * w + x] = colOut[y]
      }
    }

    val rowIn = DoubleArray(w)
    val rowOut = DoubleArray(w)
    val out = FloatArray(w * h)
    // Pass 2: horizontal (rows)
    for (y in 0 until h) {
      val row = y * w
      System.arraycopy(f, row, rowIn, 0, w)
      edt1d(rowIn, rowOut, w, v, z)
      for (x in 0 until w) {
        val rawDist = sqrt(rowOut[x].coerceAtLeast(0.0)).toFloat()
        // Sub-pixel AA refinement at boundary for razor-smooth curved normals
        val aFrac = alpha[row + x] / 255f
        out[row + x] = if (rawDist <= 1.2f) (rawDist * 0.5f + aFrac * 0.7f) else rawDist
      }
    }
    return out
  }

  private fun edt1d(f: DoubleArray, d: DoubleArray, n: Int, v: IntArray, z: DoubleArray) {
    if (n <= 0) return
    var k = 0
    v[0] = 0
    z[0] = Double.NEGATIVE_INFINITY
    z[1] = Double.POSITIVE_INFINITY
    for (q in 1 until n) {
      val qd = q.toDouble()
      var vk = v[k].toDouble()
      var s = ((f[q] + qd * qd) - (f[v[k]] + vk * vk)) / (2.0 * (qd - vk))
      while (k > 0 && s <= z[k]) {
        k--
        vk = v[k].toDouble()
        s = ((f[q] + qd * qd) - (f[v[k]] + vk * vk)) / (2.0 * (qd - vk))
      }
      k++
      v[k] = q
      z[k] = s
      z[k + 1] = Double.POSITIVE_INFINITY
    }
    k = 0
    for (q in 0 until n) {
      while (z[k + 1] < q.toDouble()) k++
      val dx = (q - v[k]).toDouble()
      d[q] = dx * dx + f[v[k]]
    }
  }

  private fun smoothField3x3(src: FloatArray, w: Int, h: Int): FloatArray {
    val tmp = FloatArray(w * h)
    val dst = FloatArray(w * h)
    // Horizontal [1, 2, 1] / 4
    for (y in 0 until h) {
      val row = y * w
      for (x in 0 until w) {
        val xm = (x - 1).coerceAtLeast(0)
        val xp = (x + 1).coerceAtMost(w - 1)
        tmp[row + x] = (src[row + xm] + 2f * src[row + x] + src[row + xp]) * 0.25f
      }
    }
    // Vertical [1, 2, 1] / 4
    for (y in 0 until h) {
      val row = y * w
      val ym = (y - 1).coerceAtLeast(0) * w
      val yp = (y + 1).coerceAtMost(h - 1) * w
      for (x in 0 until w) {
        dst[row + x] = (tmp[ym + x] + 2f * tmp[row + x] + tmp[yp + x]) * 0.25f
      }
    }
    return dst
  }

  private fun sampleEnvironmentChannel(
    u: Float,
    v: Float,
    channel: Int,
    envPixels: IntArray?,
    envW: Int,
    envH: Int,
    bgTop: Int,
    bgMid: Int,
    bgBot: Int,
    accent: Int,
  ): Float {
    val rgb = sampleEnvironmentRgb(u, v, envPixels, envW, envH, bgTop, bgMid, bgBot, accent)
    return rgb[channel]
  }

  private fun sampleEnvironmentRgb(
    u: Float,
    v: Float,
    envPixels: IntArray?,
    envW: Int,
    envH: Int,
    bgTop: Int,
    bgMid: Int,
    bgBot: Int,
    accent: Int,
  ): FloatArray {
    val cu = u.coerceIn(0f, 0.999f)
    val cv = v.coerceIn(0f, 0.999f)
    if (envPixels != null && envW > 0 && envH > 0) {
      val fx = cu * (envW - 1)
      val fy = cv * (envH - 1)
      val x0 = fx.toInt()
      val y0 = fy.toInt()
      val x1 = (x0 + 1).coerceAtMost(envW - 1)
      val y1 = (y0 + 1).coerceAtMost(envH - 1)
      val tx = fx - x0
      val ty = fy - y0
      val c00 = envPixels[y0 * envW + x0]
      val c10 = envPixels[y0 * envW + x1]
      val c01 = envPixels[y1 * envW + x0]
      val c11 = envPixels[y1 * envW + x1]

      fun bilerp(shift: Int): Float {
        val v00 = ((c00 ushr shift) and 0xFF) / 255f
        val v10 = ((c10 ushr shift) and 0xFF) / 255f
        val v01 = ((c01 ushr shift) and 0xFF) / 255f
        val v11 = ((c11 ushr shift) and 0xFF) / 255f
        val top = v00 + (v10 - v00) * tx
        val bot = v01 + (v11 - v01) * tx
        return top + (bot - top) * ty
      }
      return floatArrayOf(bilerp(16), bilerp(8), bilerp(0))
    }

    // Synthetic studio environment map derived from real WallpaperZoneAnalysis colors
    val blended = if (cv < 0.5f) {
      ColorUtils.blendARGB(bgTop, bgMid, cv * 2f)
    } else {
      ColorUtils.blendARGB(bgMid, bgBot, (cv - 0.5f) * 2f)
    }
    // Subtle horizon sky/caustic light wave so Snell refraction creates realistic fluid bending
    val wave = (0.5f + 0.5f * sin((cu * 2.6f + cv * 1.8f) * Math.PI.toFloat())) * 0.18f
    val withAccent = ColorUtils.blendARGB(blended, accent, wave)
    val horizonBand = (1f - abs(cv - 0.32f) * 4.5f).coerceIn(0f, 1f).pow(2f) * 0.22f
    val r = ((Color.red(withAccent) / 255f) + horizonBand).coerceIn(0f, 1f)
    val g = ((Color.green(withAccent) / 255f) + horizonBand).coerceIn(0f, 1f)
    val b = ((Color.blue(withAccent) / 255f) + horizonBand * 1.05f).coerceIn(0f, 1f)
    return floatArrayOf(r, g, b)
  }

  private fun normalize3(x: Float, y: Float, z: Float): FloatArray {
    val l = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
    return floatArrayOf(x / l, y / l, z / l)
  }

  private fun hashNoise(x: Int, y: Int): Float {
    var n = x * 374761393 + y * 668265263
    n = (n xor (n ushr 13)) * 1274126177
    n = n xor (n ushr 16)
    return (n and 0xFFFF) / 65535f
  }
}
