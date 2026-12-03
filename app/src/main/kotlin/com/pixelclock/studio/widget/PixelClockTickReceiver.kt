package com.pixelclock.studio.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Non-exported internal receiver for minute clock ticks scheduled by [PixelClockTickScheduler].
 */
class PixelClockTickReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != PixelClockTickScheduler.ACTION_CLOCK_TICK) return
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
