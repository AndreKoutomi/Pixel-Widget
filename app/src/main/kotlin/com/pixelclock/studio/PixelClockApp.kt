package com.pixelclock.studio

import android.app.Application
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.pixelclock.studio.widget.PixelClockTickScheduler
import com.pixelclock.studio.widget.PixelClockWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PixelClockApp : Application() {

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private val liveTimeReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      appScope.launch {
        PixelClockWidget.refreshAllWidgets(context)
        PixelClockTickScheduler.scheduleNextMinuteTick(context)
      }
    }
  }

  private val wallpaperColorsListener = WallpaperManager.OnColorsChangedListener { _, which ->
    if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
      appScope.launch {
        PixelClockWidget.refreshAllWidgets(this@PixelClockApp)
      }
    }
  }

  override fun onCreate() {
    super.onCreate()
    runCatching { java.io.File(filesDir, "real_home_capture.png").delete() }
    runCatching { java.io.File(filesDir, "wp_diag.txt").delete() }
    val filter = IntentFilter().apply {
      addAction(Intent.ACTION_TIME_TICK)
      addAction(Intent.ACTION_SCREEN_ON)
      addAction(Intent.ACTION_TIME_CHANGED)
      addAction(Intent.ACTION_TIMEZONE_CHANGED)
      addAction(Intent.ACTION_WALLPAPER_CHANGED)
    }
    ContextCompat.registerReceiver(
      this,
      liveTimeReceiver,
      filter,
      ContextCompat.RECEIVER_EXPORTED,
    )
    runCatching {
      WallpaperManager.getInstance(this)
        .addOnColorsChangedListener(wallpaperColorsListener, Handler(Looper.getMainLooper()))
    }
    PixelClockTickScheduler.scheduleNextMinuteTick(this)
  }
}
