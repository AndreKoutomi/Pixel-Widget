package com.pixelclock.studio.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.pixelclock.studio.ui.studio.ClockStudioScreen
import com.pixelclock.studio.ui.studio.ClockStudioViewModel
import com.pixelclock.studio.ui.theme.PixelClockExpressiveTheme

class WidgetConfigActivity : ComponentActivity() {

  private val viewModel: ClockStudioViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
    enableEdgeToEdge()

    val appWidgetId = intent?.extras?.getInt(
      AppWidgetManager.EXTRA_APPWIDGET_ID,
      AppWidgetManager.INVALID_APPWIDGET_ID,
    ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
      setResult(RESULT_CANCELED)
      finish()
      return
    }

    setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
    viewModel.loadWidgetConfigForEditing(appWidgetId)

    setContent {
      PixelClockExpressiveTheme {
        ClockStudioScreen(
          viewModel = viewModel,
          configuringWidgetId = appWidgetId,
          onWidgetConfigured = {
            val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, resultValue)
            finish()
          },
        )
      }
    }
  }
}
