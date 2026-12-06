package com.pixelclock.studio

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.pixelclock.studio.model.AppLocaleHelper
import com.pixelclock.studio.ui.studio.ClockStudioScreen
import com.pixelclock.studio.ui.studio.ClockStudioViewModel
import com.pixelclock.studio.ui.theme.PixelClockExpressiveTheme

class MainActivity : ComponentActivity() {

  private val viewModel: ClockStudioViewModel by viewModels()

  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocaleHelper.wrapContext(newBase))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
    enableEdgeToEdge()
    setContent {
      PixelClockExpressiveTheme {
        ClockStudioScreen(viewModel = viewModel)
      }
    }
  }
}
