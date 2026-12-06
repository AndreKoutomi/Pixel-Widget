package com.pixelclock.studio.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelclock.studio.model.ClockWidgetConfig
import com.pixelclock.studio.ui.theme.WallpaperZoneAnalysis
import com.pixelclock.studio.weather.LucideWeatherAnimatedIcon
import com.pixelclock.studio.weather.PixelWeatherAnimatedIcon
import com.pixelclock.studio.weather.WeatherSnapshot
import com.pixelclock.studio.widget.ClockRenderResult
import com.pixelclock.studio.widget.PixelClockCanvasRenderer
import com.pixelclock.studio.widget.WeatherIconPack
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun rememberCurrentDateTime(): ZonedDateTime {
  var now by remember { mutableStateOf(ZonedDateTime.now()) }
  LaunchedEffect(Unit) {
    while (true) {
      now = ZonedDateTime.now()
      delay(1000L)
    }
  }
  return now
}

/**
 * WYSIWYG preview using [PixelClockCanvasRenderer] paired with live 60fps
 * animated Google Pixel Weather icons so preview and home-screen widget match 1:1.
 */
@Composable
fun ClockWidgetPreview(
  config: ClockWidgetConfig,
  darkTheme: Boolean = true,
  modifier: Modifier = Modifier,
  size: Dp = 220.dp,
  width: Dp = size,
  height: Dp = size,
  now: ZonedDateTime = rememberCurrentDateTime(),
  wallpaperAnalysis: WallpaperZoneAnalysis? = null,
  weather: WeatherSnapshot = WeatherSnapshot(),
  animateWeather: Boolean = true,
) {
  val context = LocalContext.current
  val density = LocalDensity.current.density
  val rawW = (width.value * density).coerceAtLeast(48f)
  val rawH = (height.value * density).coerceAtLeast(48f)
  val minSide = minOf(rawW, rawH)
  val upScale = if (minSide < 200f) 200f / minSide else 1f
  val maxSide = maxOf(rawW, rawH) * upScale
  val downScale = if (maxSide > 760f) 760f / maxSide else 1f
  val finalScale = upScale * downScale
  val pxW = (rawW * finalScale).roundToInt().coerceAtLeast(120)
  val pxH = (rawH * finalScale).roundToInt().coerceAtLeast(120)

  val tickKey = if (config.style.isAnalog && config.showSeconds) {
    now.toEpochSecond()
  } else {
    now.toEpochSecond() / 60L
  }

  val initialResult = remember {
    PixelClockCanvasRenderer.renderClock(
      context = context,
      config = config,
      widthPx = pxW,
      heightPx = pxH,
      darkTheme = darkTheme,
      now = now,
      drawAnalogHands = true,
      wallpaperAnalysis = wallpaperAnalysis,
      weather = weather,
      drawWeatherIconStatic = !animateWeather,
    )
  }

  val renderResult by produceState(
    initialValue = initialResult,
    key1 = config,
    key2 = Triple(darkTheme, pxW, pxH),
    key3 = Triple(tickKey, wallpaperAnalysis, Pair(weather, animateWeather)),
  ) {
    value = withContext(Dispatchers.Default) {
      PixelClockCanvasRenderer.renderClock(
        context = context,
        config = config,
        widthPx = pxW,
        heightPx = pxH,
        darkTheme = darkTheme,
        now = now,
        drawAnalogHands = true,
        wallpaperAnalysis = wallpaperAnalysis,
        weather = weather,
        drawWeatherIconStatic = !animateWeather,
      )
    }
  }
  val imageBitmap = remember(renderResult) { renderResult.bitmap.asImageBitmap() }

  BoxWithConstraints(
    modifier = modifier.size(width = width, height = height),
    contentAlignment = Alignment.Center,
  ) {
    Image(
      bitmap = imageBitmap,
      contentDescription = config.style.label,
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxSize(),
    )

    val slot = renderResult.weatherSlot
    if (animateWeather && slot != null && slot.size > 0f) {
      val bmpW = renderResult.bitmap.width.toFloat().coerceAtLeast(1f)
      val bmpH = renderResult.bitmap.height.toFloat().coerceAtLeast(1f)
      val fitScale = minOf(maxWidth.value / bmpW, maxHeight.value / bmpH)
      val offsetXdp = (maxWidth.value - bmpW * fitScale) / 2f
      val offsetYdp = (maxHeight.value - bmpH * fitScale) / 2f
      val iconSizeDp = (slot.size * fitScale).dp
      val leftDp = (offsetXdp + (slot.centerX - slot.size / 2f) * fitScale).dp
      val topDp = (offsetYdp + (slot.centerY - slot.size / 2f) * fitScale).dp

      Box(modifier = Modifier.fillMaxSize()) {
        when (slot.iconPack) {
          WeatherIconPack.PIXEL -> PixelWeatherAnimatedIcon(
            condition = slot.condition,
            size = iconSizeDp,
            animated = true,
            withShadow = slot.withShadow,
            modifier = Modifier.offset(x = leftDp, y = topDp),
          )
          WeatherIconPack.LUCIDE -> LucideWeatherAnimatedIcon(
            condition = slot.condition,
            tintArgb = slot.tintArgb ?: android.graphics.Color.WHITE,
            size = iconSizeDp,
            animated = true,
            withShadow = slot.withShadow,
            modifier = Modifier.offset(x = leftDp, y = topDp),
          )
        }
      }
    }
  }
}
