package com.pixelclock.studio.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object PixelClockTickScheduler {

  const val ACTION_CLOCK_TICK = "com.pixelclock.studio.ACTION_CLOCK_TICK"
  private const val REQUEST_CODE = 42017

  fun scheduleNextMinuteTick(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val now = System.currentTimeMillis()
    val nextMinute = ((now / 60_000L) + 1L) * 60_000L + 50L

    val pendingIntent = buildPendingIntent(context)
    try {
      if (alarmManager.canScheduleExactAlarms()) {
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, nextMinute, pendingIntent)
      } else {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, nextMinute, pendingIntent)
      }
    } catch (_: SecurityException) {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, nextMinute, pendingIntent)
    }
  }

  fun cancel(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    alarmManager.cancel(buildPendingIntent(context))
  }

  private fun buildPendingIntent(context: Context): PendingIntent {
    val intent = Intent(context, PixelClockWidgetReceiver::class.java).apply {
      action = ACTION_CLOCK_TICK
    }
    return PendingIntent.getBroadcast(
      context,
      REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
