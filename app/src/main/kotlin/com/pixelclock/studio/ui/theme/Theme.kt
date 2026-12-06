package com.pixelclock.studio.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pixelclock.studio.model.MonetColorGroup

data class LockClockColors(
  val primary: Color,
  val secondary: Color,
  val accent: Color,
)

fun resolveLockClockColors(
  context: Context,
  monetGroup: MonetColorGroup = MonetColorGroup.TONAL_SPOT,
  wallpaperAnalysis: WallpaperZoneAnalysis? = null,
  systemMonet: SystemMonetPalette? = null,
  highContrastLightBackdrop: Boolean = false,
): LockClockColors {
  val analysis = wallpaperAnalysis ?: WallpaperAdaptiveColorEngine.analyzeWidgetZone(context)
  val monet = systemMonet ?: WallpaperAdaptiveColorEngine.readSystemMonetPalette(context)
  return WallpaperAdaptiveColorEngine.resolveMonetGroupColors(
    context = context,
    group = monetGroup,
    analysis = analysis,
    monet = monet,
    highContrastLightBackdrop = highContrastLightBackdrop,
  )
}

/**
 * Automatically inherits Android's active system font via [FontFamily.Default],
 * with bold weights applied to all app titles.
 */
val PixelExpressiveTypography = Typography(
  displayLarge = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Black,
    fontSize = 64.sp,
    lineHeight = 68.sp,
    letterSpacing = (-2.0).sp,
  ),
  headlineLarge = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Bold,
    fontSize = 28.sp,
    lineHeight = 34.sp,
    letterSpacing = (-0.5).sp,
  ),
  headlineSmall = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Bold,
    fontSize = 22.sp,
    lineHeight = 28.sp,
  ),
  titleLarge = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Bold,
    fontSize = 18.sp,
    lineHeight = 24.sp,
  ),
  titleMedium = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Bold,
    fontSize = 16.sp,
    lineHeight = 22.sp,
  ),
  titleSmall = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Bold,
    fontSize = 14.sp,
    lineHeight = 20.sp,
  ),
  bodyMedium = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
  ),
  bodySmall = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 16.sp,
  ),
  labelLarge = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 20.sp,
  ),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PixelClockExpressiveTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val colorScheme: ColorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
  } else {
    if (darkTheme) darkColorScheme() else lightColorScheme()
  }

  MaterialExpressiveTheme(
    colorScheme = colorScheme,
    motionScheme = MotionScheme.expressive(),
    typography = PixelExpressiveTypography,
    content = content,
  )
}
