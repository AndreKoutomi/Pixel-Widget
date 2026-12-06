package com.pixelclock.studio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.pixelclock.studio.R
import com.pixelclock.studio.data.ClockConfigRepository
import com.pixelclock.studio.model.ClockBackgroundStyle
import com.pixelclock.studio.model.ClockWidgetConfig
import com.pixelclock.studio.model.WidgetTapAction
import com.pixelclock.studio.ui.theme.WallpaperAdaptiveColorEngine
import com.pixelclock.studio.ui.theme.resolveLockClockColors
import com.pixelclock.studio.weather.WeatherCondition
import com.pixelclock.studio.weather.WeatherRepository
import com.pixelclock.studio.weather.WeatherSnapshot
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object PixelClockWidget {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  suspend fun refreshAllWidgets(context: Context) {
    val appContext = context.applicationContext
    val manager = AppWidgetManager.getInstance(appContext)
    val provider = ComponentName(appContext, PixelClockWidgetReceiver::class.java)
    val ids = manager.getAppWidgetIds(provider)
    refreshWidgets(appContext, manager, ids)
  }

  suspend fun refreshWidget(context: Context, appWidgetId: Int) {
    val appContext = context.applicationContext
    val manager = AppWidgetManager.getInstance(appContext)
    refreshWidgets(appContext, manager, intArrayOf(appWidgetId))
  }

  internal suspend fun refreshWidgets(
    context: Context,
    manager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) = withContext(Dispatchers.Default) {
    if (appWidgetIds.isEmpty()) return@withContext
    val repo = ClockConfigRepository(context)
    val now = ZonedDateTime.now()
    val density = context.resources.displayMetrics.density.coerceAtLeast(2f)

    val configs = appWidgetIds.associateWith { id -> repo.getWidgetConfig(id) }
    var weather = repo.getWeatherSnapshot()
    if (configs.values.any { it.hasEffectiveWeather } && weather.isStale()) {
      WeatherRepository.refreshSnapshot(context, weather)?.let { fresh ->
        weather = fresh
        repo.saveWeatherSnapshot(fresh)
      }
    }

    for (appWidgetId in appWidgetIds) {
      val config = configs[appWidgetId] ?: continue
      updateSingleWidget(context, manager, appWidgetId, config, density, now, weather)
    }
  }

  internal fun launchInScope(block: suspend CoroutineScope.() -> Unit) {
    scope.launch(block = block)
  }

  fun resolveWidgetSizeDp(context: Context, options: Bundle): Pair<Int, Int> {
    val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val sizes: List<SizeF>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
      } else {
        @Suppress("DEPRECATION")
        options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES)
      }
      if (!sizes.isNullOrEmpty()) {
        val picked = if (isLandscape) {
          sizes.maxByOrNull { it.width }
        } else {
          sizes.maxByOrNull { it.height }
        } ?: sizes.first()
        return picked.width.roundToInt().coerceAtLeast(100) to picked.height.roundToInt().coerceAtLeast(100)
      }
    }
    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 220).coerceAtLeast(100)
    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 220).coerceAtLeast(100)
    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 220).coerceAtLeast(100)
    val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 220).coerceAtLeast(100)
    return if (isLandscape) maxW to minH else minW to maxH
  }

  private val weatherAvdViewIds = mapOf(
    WeatherCondition.CLEAR_DAY to R.id.weather_avd_clear_day,
    WeatherCondition.CLEAR_NIGHT to R.id.weather_avd_clear_night,
    WeatherCondition.PARTLY_CLOUDY_DAY to R.id.weather_avd_partly_cloudy_day,
    WeatherCondition.PARTLY_CLOUDY_NIGHT to R.id.weather_avd_partly_cloudy_night,
    WeatherCondition.CLOUDY to R.id.weather_avd_cloudy,
    WeatherCondition.FOG to R.id.weather_avd_fog,
    WeatherCondition.DRIZZLE to R.id.weather_avd_drizzle,
    WeatherCondition.RAIN to R.id.weather_avd_rain,
    WeatherCondition.HEAVY_RAIN to R.id.weather_avd_heavy_rain,
    WeatherCondition.SNOW to R.id.weather_avd_snow,
    WeatherCondition.THUNDERSTORM to R.id.weather_avd_thunderstorm,
  )

  private val lucideWeatherAvdViewIds = mapOf(
    WeatherCondition.CLEAR_DAY to R.id.lucide_avd_clear_day,
    WeatherCondition.CLEAR_NIGHT to R.id.lucide_avd_clear_night,
    WeatherCondition.PARTLY_CLOUDY_DAY to R.id.lucide_avd_partly_cloudy_day,
    WeatherCondition.PARTLY_CLOUDY_NIGHT to R.id.lucide_avd_partly_cloudy_night,
    WeatherCondition.CLOUDY to R.id.lucide_avd_cloudy,
    WeatherCondition.FOG to R.id.lucide_avd_fog,
    WeatherCondition.DRIZZLE to R.id.lucide_avd_drizzle,
    WeatherCondition.RAIN to R.id.lucide_avd_rain,
    WeatherCondition.HEAVY_RAIN to R.id.lucide_avd_heavy_rain,
    WeatherCondition.SNOW to R.id.lucide_avd_snow,
    WeatherCondition.THUNDERSTORM to R.id.lucide_avd_thunderstorm,
  )

  private fun applyWeatherAnimatedAvd(
    views: RemoteViews,
    slot: WeatherIconSlot?,
    hostW: Int,
    hostH: Int,
    bmpW: Int,
    bmpH: Int,
    density: Float,
    supportsLucide: Boolean = true,
  ) {
    if (slot == null || slot.size <= 0f) {
      views.setViewVisibility(R.id.weather_container, View.GONE)
      weatherAvdViewIds.values.forEach { viewId ->
        views.setViewVisibility(viewId, View.GONE)
      }
      if (supportsLucide) {
        lucideWeatherAvdViewIds.values.forEach { viewId ->
          views.setViewVisibility(viewId, View.GONE)
        }
      }
      return
    }
    val fitS = minOf(hostW.toFloat() / bmpW.toFloat().coerceAtLeast(1f), hostH.toFloat() / bmpH.toFloat().coerceAtLeast(1f))
    val offsetX = (hostW - bmpW * fitS) / 2f
    val offsetY = (hostH - bmpH * fitS) / 2f
    val iconSidePx = (slot.size * fitS).roundToInt().coerceAtLeast((14f * density).roundToInt())
    val leftPx = (offsetX + slot.centerX * fitS - iconSidePx / 2f).roundToInt().coerceAtLeast(0)
    val topPx = (offsetY + slot.centerY * fitS - iconSidePx / 2f).roundToInt().coerceAtLeast(0)

    val useLucide = supportsLucide && slot.iconPack == WeatherIconPack.LUCIDE
    val activeViewId = if (useLucide) {
      lucideWeatherAvdViewIds[slot.condition] ?: R.id.lucide_avd_clear_day
    } else {
      weatherAvdViewIds[slot.condition] ?: R.id.weather_avd_clear_day
    }

    weatherAvdViewIds.values.forEach { viewId ->
      views.setViewVisibility(viewId, if (viewId == activeViewId) View.VISIBLE else View.GONE)
    }
    if (supportsLucide) {
      lucideWeatherAvdViewIds.values.forEach { viewId ->
        views.setViewVisibility(viewId, if (viewId == activeViewId) View.VISIBLE else View.GONE)
      }
    }

    if (useLucide && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val tint = slot.tintArgb ?: Color.WHITE
      views.setColorStateList(activeViewId, "setIndeterminateTintList", ColorStateList.valueOf(tint))
    }

    views.setViewVisibility(R.id.weather_container, View.VISIBLE)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      views.setViewLayoutWidth(R.id.weather_container, iconSidePx.toFloat(), TypedValue.COMPLEX_UNIT_PX)
      views.setViewLayoutHeight(R.id.weather_container, iconSidePx.toFloat(), TypedValue.COMPLEX_UNIT_PX)
      views.setViewLayoutMargin(R.id.weather_container, RemoteViews.MARGIN_LEFT, leftPx.toFloat(), TypedValue.COMPLEX_UNIT_PX)
      views.setViewLayoutMargin(R.id.weather_container, RemoteViews.MARGIN_TOP, topPx.toFloat(), TypedValue.COMPLEX_UNIT_PX)
    }
  }

  private fun updateSingleWidget(
    context: Context,
    manager: AppWidgetManager,
    appWidgetId: Int,
    config: ClockWidgetConfig,
    density: Float,
    now: ZonedDateTime,
    weather: WeatherSnapshot,
  ) {
    val options = manager.getAppWidgetOptions(appWidgetId)
    val (widthDp, heightDp) = resolveWidgetSizeDp(context, options)
    val rawW = (widthDp * density).roundToInt().coerceAtLeast(180)
    val rawH = (heightDp * density).roundToInt().coerceAtLeast(180)
    val maxPixels = 1_100_000f
    val totalPixels = rawW.toFloat() * rawH.toFloat()
    val downscale = if (totalPixels > maxPixels) sqrt(maxPixels / totalPixels) else 1f
    val pxW = (rawW * downscale).roundToInt().coerceAtLeast(180)
    val pxH = (rawH * downscale).roundToInt().coerceAtLeast(180)

    val zoneAnalysis = WallpaperAdaptiveColorEngine.analyzeWidgetZone(context, widthDp, heightDp)
    val effectiveDarkBackdrop = !zoneAnalysis.prefersDarkForeground

    val pendingIntent = createWidgetClickPendingIntent(context, appWidgetId, config)

    val views = if (config.style.isAnalog) {
      val renderResult = PixelClockCanvasRenderer.renderClock(
        context = context,
        config = config,
        widthPx = pxW,
        heightPx = pxH,
        darkTheme = effectiveDarkBackdrop,
        now = now,
        drawAnalogHands = false,
        wallpaperAnalysis = zoneAnalysis,
        weather = weather,
        drawWeatherIconStatic = false,
      )
      val colors = resolveLockClockColors(
        context = context,
        monetGroup = config.monetGroup,
        wallpaperAnalysis = zoneAnalysis,
        highContrastLightBackdrop = config.highContrastLightBackdrop,
      )
      val primaryColor = colors.primary.toArgb()
      val secondaryColor = colors.secondary.toArgb()
      val accentColor = colors.accent.toArgb()
      val analogScale = PixelClockCanvasRenderer.clockFillRatio(
        sizeScale = config.sizeScale,
        hasBackground = config.backgroundStyle != ClockBackgroundStyle.NONE,
      )
      val dialAreaH = if (config.showWeather) rawH * 0.83f else rawH.toFloat()
      val dialDim = minOf(rawW.toFloat(), dialAreaH)
      val analogSize = dialDim * analogScale
      val dialCx = rawW / 2f
      val dialCy = dialAreaH / 2f
      val padL = (dialCx - analogSize / 2f).roundToInt().coerceAtLeast(0)
      val padT = (dialCy - analogSize / 2f).roundToInt().coerceAtLeast(0)
      val padR = (rawW - dialCx - analogSize / 2f).roundToInt().coerceAtLeast(0)
      val padB = (rawH - dialCy - analogSize / 2f).roundToInt().coerceAtLeast(0)

      RemoteViews(context.packageName, R.layout.widget_clock_analog).apply {
        setImageViewBitmap(R.id.clock_dial, renderResult.bitmap)
        setViewPadding(R.id.analog_clock, padL, padT, padR, padB)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          setColorStateList(
            R.id.analog_clock,
            "setHourHandTintList",
            ColorStateList.valueOf(primaryColor),
          )
          setColorStateList(
            R.id.analog_clock,
            "setMinuteHandTintList",
            ColorStateList.valueOf(secondaryColor),
          )
          setColorStateList(
            R.id.analog_clock,
            "setSecondHandTintList",
            ColorStateList.valueOf(if (config.showSeconds) accentColor else Color.TRANSPARENT),
          )
        }
        applyWeatherAnimatedAvd(
          views = this,
          slot = renderResult.weatherSlot,
          hostW = rawW,
          hostH = rawH,
          bmpW = renderResult.bitmap.width,
          bmpH = renderResult.bitmap.height,
          density = density,
          supportsLucide = false,
        )
        if (pendingIntent != null) {
          setOnClickPendingIntent(R.id.widget_root, pendingIntent)
        }
      }
    } else {
      val renderResult = PixelClockCanvasRenderer.renderClock(
        context = context,
        config = config,
        widthPx = pxW,
        heightPx = pxH,
        darkTheme = effectiveDarkBackdrop,
        now = now,
        drawAnalogHands = true,
        wallpaperAnalysis = zoneAnalysis,
        weather = weather,
        drawWeatherIconStatic = false,
      )
      RemoteViews(context.packageName, R.layout.widget_clock_bitmap).apply {
        setImageViewBitmap(R.id.clock_image, renderResult.bitmap)
        applyWeatherAnimatedAvd(
          views = this,
          slot = renderResult.weatherSlot,
          hostW = rawW,
          hostH = rawH,
          bmpW = renderResult.bitmap.width,
          bmpH = renderResult.bitmap.height,
          density = density,
          supportsLucide = true,
        )
        if (pendingIntent != null) {
          setOnClickPendingIntent(R.id.widget_root, pendingIntent)
        }
      }
    }

    manager.updateAppWidget(appWidgetId, views)
  }

  private fun createWidgetClickPendingIntent(
    context: Context,
    appWidgetId: Int,
    config: ClockWidgetConfig,
  ): PendingIntent? {
    val targetIntent = when (config.tapAction) {
      WidgetTapAction.NONE -> return null
      WidgetTapAction.OPEN_STUDIO -> Intent(context, WidgetConfigActivity::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
      WidgetTapAction.SYSTEM_CLOCK -> resolveNativeClockIntent(context)
    }

    return PendingIntent.getActivity(
      context,
      appWidgetId * 10 + config.tapAction.ordinal,
      targetIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun resolveNativeClockIntent(context: Context): Intent {
    val pm = context.packageManager
    val knownClockPackages = listOf(
      "com.google.android.deskclock",
      "com.android.deskclock",
      "com.sec.android.app.clockpackage",
      "com.oneplus.deskclock",
      "com.miui.clock",
    )
    for (pkg in knownClockPackages) {
      val launch = pm.getLaunchIntentForPackage(pkg)
      if (launch != null) {
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launch
      }
    }

    val showAlarms = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (showAlarms.resolveActivity(pm) != null) {
      return showAlarms
    }

    return Intent(context, WidgetConfigActivity::class.java).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
  }
}

class PixelClockWidgetReceiver : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val pendingResult = goAsync()
    val appContext = context.applicationContext
    PixelClockWidget.launchInScope {
      try {
        PixelClockWidget.refreshWidgets(appContext, appWidgetManager, appWidgetIds)
        PixelClockTickScheduler.scheduleNextMinuteTick(appContext)
      } finally {
        pendingResult.finish()
      }
    }
  }

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle,
  ) {
    val pendingResult = goAsync()
    val appContext = context.applicationContext
    PixelClockWidget.launchInScope {
      try {
        PixelClockWidget.refreshWidgets(appContext, appWidgetManager, intArrayOf(appWidgetId))
      } finally {
        pendingResult.finish()
      }
    }
  }

  override fun onDeleted(context: Context, appWidgetIds: IntArray) {
    val pendingResult = goAsync()
    val appContext = context.applicationContext
    PixelClockWidget.launchInScope {
      try {
        val repo = ClockConfigRepository(appContext)
        for (id in appWidgetIds) {
          repo.removeWidgetConfig(id)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    PixelClockTickScheduler.scheduleNextMinuteTick(context.applicationContext)
  }

  override fun onDisabled(context: Context) {
    super.onDisabled(context)
    PixelClockTickScheduler.cancel(context.applicationContext)
  }

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    when (intent.action) {
      PixelClockTickScheduler.ACTION_CLOCK_TICK,
      Intent.ACTION_USER_PRESENT,
      Intent.ACTION_WALLPAPER_CHANGED,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      Intent.ACTION_DATE_CHANGED,
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_LOCKED_BOOT_COMPLETED,
      Intent.ACTION_MY_PACKAGE_REPLACED -> {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        PixelClockWidget.launchInScope {
          try {
            PixelClockWidget.refreshAllWidgets(appContext)
            PixelClockTickScheduler.scheduleNextMinuteTick(appContext)
          } finally {
            pendingResult.finish()
          }
        }
      }
    }
  }
}
