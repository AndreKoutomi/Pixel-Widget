package com.pixelclock.studio.ui.studio

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pixelclock.studio.R
import com.pixelclock.studio.model.AppLanguage
import com.pixelclock.studio.model.AppLocaleHelper
import com.pixelclock.studio.model.ClockAlignment
import com.pixelclock.studio.model.ClockBackgroundStyle
import com.pixelclock.studio.model.ClockColonStyle
import com.pixelclock.studio.model.ClockDateFormat
import com.pixelclock.studio.model.ClockFont
import com.pixelclock.studio.model.ClockOrientation
import com.pixelclock.studio.model.ClockStyle
import com.pixelclock.studio.model.ClockWeight
import com.pixelclock.studio.model.ClockWidgetConfig
import com.pixelclock.studio.model.CuratedClockPresets
import com.pixelclock.studio.model.CuratedPresetEntry
import com.pixelclock.studio.model.FontGroup
import com.pixelclock.studio.model.MonetColorGroup
import com.pixelclock.studio.model.WidgetTapAction
import com.pixelclock.studio.ui.components.ClockWidgetPreview
import com.pixelclock.studio.ui.components.rememberCurrentDateTime
import com.pixelclock.studio.ui.theme.MonetAdaptiveSwatch
import com.pixelclock.studio.ui.theme.SystemMonetPalette
import com.pixelclock.studio.ui.theme.WallpaperAdaptiveColorEngine
import com.pixelclock.studio.ui.theme.WallpaperZoneAnalysis
import com.pixelclock.studio.weather.PixelWeatherAnimatedIcon
import com.pixelclock.studio.weather.WeatherCityResult
import com.pixelclock.studio.weather.WeatherRepository
import com.pixelclock.studio.weather.WeatherSnapshot
import com.pixelclock.studio.weather.WeatherUnit
import com.pixelclock.studio.widget.PixelClockCanvasRenderer
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class GroupPosition { SINGLE, TOP, MIDDLE, BOTTOM }

private fun expressiveGroupShape(position: GroupPosition): Shape = when (position) {
  GroupPosition.SINGLE -> RoundedCornerShape(24.dp)
  GroupPosition.TOP -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
  GroupPosition.MIDDLE -> RoundedCornerShape(4.dp)
  GroupPosition.BOTTOM -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
}

@Composable
private fun TablerIcon(
  @DrawableRes resId: Int,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  size: Dp = 20.dp,
  tint: Color = MaterialTheme.colorScheme.onSurface,
) {
  Icon(
    painter = painterResource(id = resId),
    contentDescription = contentDescription,
    modifier = modifier.size(size),
    tint = tint,
  )
}

@Composable
fun ClockStudioScreen(
  viewModel: ClockStudioViewModel,
  configuringWidgetId: Int? = null,
  onWidgetConfigured: () -> Unit = {},
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val now = rememberCurrentDateTime()

  val isOnHub = uiState.currentSection == StudioSection.HUB
  val fallbackAnalysis = remember(context) {
    WallpaperAdaptiveColorEngine.analyzeWidgetZone(context)
  }
  val fallbackMonet = remember(context) {
    WallpaperAdaptiveColorEngine.readSystemMonetPalette(context)
  }
  val wallpaperAnalysis = uiState.wallpaperAnalysis ?: fallbackAnalysis
  val systemMonet = uiState.systemMonet ?: fallbackMonet
  val realWallpaperBmp = rememberRealWallpaperBitmap(context, wallpaperAnalysis)
  val monetSwatches = remember(
    wallpaperAnalysis,
    systemMonet,
    uiState.currentConfig.highContrastLightBackdrop,
  ) {
    WallpaperAdaptiveColorEngine.buildAdaptiveMonetGroups(
      context = context,
      analysis = wallpaperAnalysis,
      monet = systemMonet,
      highContrastLightBackdrop = uiState.currentConfig.highContrastLightBackdrop,
    )
  }

  val mediaPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    Manifest.permission.READ_MEDIA_IMAGES
  } else {
    Manifest.permission.READ_EXTERNAL_STORAGE
  }
  val mediaPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      viewModel.refreshSystemMonet(showToast = false)
    }
  }

  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
      ContextCompat.checkSelfPermission(context, mediaPerm) != PackageManager.PERMISSION_GRANTED
    ) {
      mediaPermLauncher.launch(mediaPerm)
    }
  }

  BackHandler(enabled = !isOnHub) {
    viewModel.navigateBack()
  }

  LifecycleResumeEffect(configuringWidgetId) {
    viewModel.syncPlacedWidgets(configuringWidgetId)
    onPauseOrDispose {}
  }

  LaunchedEffect(uiState.statusMessage) {
    uiState.statusMessage?.let { message ->
      snackbarHostState.showSnackbar(message)
      viewModel.clearStatusMessage()
    }
  }

  val onApplyAction: () -> Unit = {
    if (!uiState.isSaving) {
      if (configuringWidgetId != null) {
        viewModel.applyConfigToWidget(configuringWidgetId, onWidgetConfigured)
      } else {
        viewModel.applyOrPinWidget()
      }
    }
  }

  Box(
    modifier = Modifier.fillMaxSize(),
  ) {
    val isAboutOrLegal = uiState.currentSection in setOf(
      StudioSection.UPDATES,
      StudioSection.ABOUT,
      StudioSection.LEGAL_TERMS,
      StudioSection.LEGAL_PRIVACY,
      StudioSection.LEGAL_LICENSES,
    )
    val sectionTransition = updateTransition(
      targetState = uiState.currentSection,
      label = "expressiveSectionNav",
    )
    val isSettledOnHub =
      sectionTransition.currentState == StudioSection.HUB &&
        sectionTransition.targetState == StudioSection.HUB

    Scaffold(
      containerColor = if (isSettledOnHub) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = {
        Android17ExpressiveTopBar(
          title = if (isOnHub && configuringWidgetId != null) {
            "Configurer l'horloge"
          } else {
            uiState.currentSection.title
          },
          showBackButton = !isOnHub,
          onBackClick = viewModel::navigateBack,
          showAddWidgetAction = isOnHub && configuringWidgetId == null,
          onAddWidgetClick = viewModel::pinNewWidget,
          showApplyAction = !isOnHub && !isAboutOrLegal,
          applySuccessTick = uiState.applySuccessTick,
          onApplyClick = onApplyAction,
        )
      },
    ) { innerPadding ->
      sectionTransition.AnimatedContent(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        transitionSpec = {
          val slideSpec = spring<IntOffset>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
          )
          val fadeSpec = spring<Float>(stiffness = Spring.StiffnessMedium)
          if (targetState == StudioSection.HUB) {
            (fadeIn(fadeSpec) + slideInHorizontally(slideSpec) { -it / 5 } + scaleIn(initialScale = 0.96f)) togetherWith
              (fadeOut(fadeSpec) + slideOutHorizontally(slideSpec) { it / 5 } + scaleOut(targetScale = 0.96f))
          } else {
            (fadeIn(fadeSpec) + slideInHorizontally(slideSpec) { it / 5 } + scaleIn(initialScale = 0.96f)) togetherWith
              (fadeOut(fadeSpec) + slideOutHorizontally(slideSpec) { -it / 5 } + scaleOut(targetScale = 0.96f))
          }
        },
      ) { section ->
        if (section == StudioSection.HUB) {
          Android17SettingsHub(
            config = uiState.currentConfig,
            wallpaperAnalysis = wallpaperAnalysis,
            realWallpaperBmp = realWallpaperBmp,
            monetSwatches = monetSwatches,
            weather = uiState.weather,
            activeWidgetIds = uiState.activeWidgetIds,
            selectedWidgetId = uiState.selectedWidgetId,
            widgetWidthDp = uiState.widgetWidthDp,
            widgetHeightDp = uiState.widgetHeightDp,
            showWidgetSelector = configuringWidgetId == null && uiState.activeWidgetIds.size > 1,
            hasUnsavedChanges = uiState.hasUnsavedChanges,
            isSaving = uiState.isSaving,
            availableUpdate = uiState.availableUpdate,
            now = now,
            onSelectWidget = viewModel::selectActiveWidget,
            onApplyClick = onApplyAction,
            onOpenSection = viewModel::openSection,
          )
        } else {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .navigationBarsPadding()
              .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (!isAboutOrLegal) {
              LiveWidgetPreviewBanner(
                config = uiState.currentConfig,
                wallpaperAnalysis = wallpaperAnalysis,
                weather = uiState.weather,
                widgetWidthDp = uiState.widgetWidthDp,
                widgetHeightDp = uiState.widgetHeightDp,
                now = now,
              )
            }

            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            ) {
              when (section) {
                StudioSection.PRESETS -> PresetsGallerySheet(
                  currentConfig = uiState.currentConfig,
                  wallpaperAnalysis = wallpaperAnalysis,
                  weather = uiState.weather,
                  now = now,
                  onSelectPreset = viewModel::applyCuratedPreset,
                )

                StudioSection.STYLE -> StyleGridSheet(
                  selectedStyle = uiState.currentConfig.style,
                  weather = uiState.weather,
                  now = now,
                  onSelectStyle = viewModel::updateStyle,
                )

                StudioSection.FONT -> FontGridSheet(
                  config = uiState.currentConfig,
                  selectedGroup = uiState.selectedFontGroup,
                  fontTarget = uiState.fontTarget,
                  now = now,
                  onSelectTarget = viewModel::selectFontTarget,
                  onSelectGroup = viewModel::selectFontGroup,
                  onSelectFont = viewModel::updateFont,
                  onSelectDateFont = viewModel::updateDateFont,
                  onFontWeightAxisChange = viewModel::updateFontWeightAxis,
                  onDateFontWeightAxisChange = viewModel::updateDateFontWeightAxis,
                )

                StudioSection.COLOR -> MonetAdaptiveColorSheet(
                  config = uiState.currentConfig,
                  wallpaperAnalysis = wallpaperAnalysis,
                  systemMonet = systemMonet,
                  monetSwatches = monetSwatches,
                  hasPlacedWidget = uiState.activeWidgetIds.isNotEmpty(),
                  onSelectMonetGroup = viewModel::selectMonetGroup,
                  onRefreshMonet = viewModel::refreshSystemMonet,
                  onHighContrastLightBackdrop = viewModel::updateHighContrastLightBackdrop,
                  onClockOpacity = viewModel::updateClockOpacity,
                )

                StudioSection.LAYOUT -> LayoutAndSizeSheet(
                  config = uiState.currentConfig,
                  weather = uiState.weather,
                  now = now,
                  onSizeScale = viewModel::updateSizeScale,
                  onDateScale = viewModel::updateDateScale,
                  onDateGapScale = viewModel::updateDateGapScale,
                  onDigitSpacing = viewModel::updateDigitSpacing,
                  onShowDate = viewModel::updateShowDate,
                  onDateFormat = viewModel::updateDateFormat,
                  onOpenDateFont = viewModel::openDateFontPicker,
                  onOrientationChange = viewModel::updateOrientation,
                  onAlignmentChange = viewModel::updateAlignment,
                  onColonStyleChange = viewModel::updateColonStyle,
                  onOpenWeather = { viewModel.openSection(StudioSection.WEATHER) },
                )

                StudioSection.WEATHER -> WeatherConfigSheet(
                  config = uiState.currentConfig,
                  weather = uiState.weather,
                  cityResults = uiState.citySearchResults,
                  isWeatherLoading = uiState.isWeatherLoading,
                  isSearchingCities = uiState.isSearchingCities,
                  onShowWeather = viewModel::updateShowWeather,
                  onShowWeatherCity = viewModel::updateShowWeatherCity,
                  onWeatherIconShadow = viewModel::updateWeatherIconShadow,
                  onWeatherUnit = viewModel::updateWeatherUnit,
                  onRefreshWeather = { viewModel.refreshLiveWeather(force = true, showToast = true) },
                  onSearchCities = viewModel::searchWeatherCities,
                  onSelectCity = viewModel::selectWeatherCity,
                  onUseDeviceLocation = viewModel::refreshWeatherFromDeviceLocation,
                )

                StudioSection.OPTIONS -> SystemOptionsSheet(
                  config = uiState.currentConfig,
                  appLanguage = uiState.appLanguage,
                  onAppLanguageChange = viewModel::updateAppLanguage,
                  onUse24Hour = viewModel::updateUse24Hour,
                  onShowSeconds = viewModel::updateShowSeconds,
                  onDropShadow = viewModel::updateDropShadow,
                  onShadowIntensity = viewModel::updateShadowIntensity,
                  onTapActionChange = viewModel::updateTapAction,
                  onExportJson = viewModel::exportCurrentConfigJson,
                  onImportJson = viewModel::importConfigJson,
                )

                StudioSection.UPDATES -> UpdatesSheet(
                  availableUpdate = uiState.availableUpdate,
                  isCheckingUpdate = uiState.isCheckingUpdate,
                  isDownloadingUpdate = uiState.isDownloadingUpdate,
                  downloadProgress = uiState.downloadProgress,
                  updateStatusText = uiState.updateStatusText,
                  onCheckUpdate = { viewModel.checkForAppUpdate(silent = false) },
                  onDownloadUpdate = viewModel::downloadAndInstallUpdate,
                )

                StudioSection.ABOUT -> AboutAndLegalSheet(
                  onOpenSection = viewModel::openSection,
                )

                StudioSection.LEGAL_TERMS,
                StudioSection.LEGAL_PRIVACY,
                StudioSection.LEGAL_LICENSES -> LegalDocumentSheet(
                  section = section,
                )

                StudioSection.HUB -> Unit
              }
            }
          }
        }
      }
    }

    if (uiState.showOnboarding && configuringWidgetId == null) {
      OnboardingOverlay(
        onPlaceWidget = viewModel::pinNewWidget,
        onDismiss = viewModel::dismissOnboarding,
      )
    }
  }
}

@Composable
private fun Android17ExpressiveTopBar(
  title: String,
  showBackButton: Boolean,
  onBackClick: () -> Unit,
  showAddWidgetAction: Boolean,
  onAddWidgetClick: () -> Unit,
  showApplyAction: Boolean,
  applySuccessTick: Long,
  onApplyClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surfaceContainer)
      .statusBarsPadding()
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    AnimatedVisibility(
      visible = showBackButton,
      enter = fadeIn() + scaleIn(initialScale = 0.8f),
      exit = fadeOut() + scaleOut(targetScale = 0.8f),
    ) {
      val (backInteraction, backScale) = rememberExpressiveInteractionSource(0.90f)
      Surface(
        onClick = onBackClick,
        interactionSource = backInteraction,
        modifier = Modifier
          .size(40.dp)
          .graphicsLayer { scaleX = backScale; scaleY = backScale },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
      ) {
        Box(contentAlignment = Alignment.Center) {
          TablerIcon(
            resId = R.drawable.ic_tabler_arrow_left,
            contentDescription = "Retour",
            size = 20.dp,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
      }
    }

    Text(
      text = title,
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )

    AnimatedVisibility(
      visible = showAddWidgetAction,
      enter = fadeIn() + scaleIn(initialScale = 0.8f),
      exit = fadeOut() + scaleOut(targetScale = 0.8f),
    ) {
      val (addInteraction, addScale) = rememberExpressiveInteractionSource(0.90f)
      Surface(
        onClick = onAddWidgetClick,
        interactionSource = addInteraction,
        modifier = Modifier
          .size(40.dp)
          .graphicsLayer { scaleX = addScale; scaleY = addScale },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
      ) {
        Box(contentAlignment = Alignment.Center) {
          TablerIcon(
            resId = R.drawable.ic_tabler_plus,
            contentDescription = "Ajouter un widget",
            size = 20.dp,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
      }
    }

    AnimatedVisibility(
      visible = showApplyAction,
      enter = fadeIn() + scaleIn(initialScale = 0.85f),
      exit = fadeOut() + scaleOut(targetScale = 0.85f),
    ) {
      var showApplySuccess by remember { mutableStateOf(false) }
      LaunchedEffect(applySuccessTick) {
        if (applySuccessTick > 0L) {
          showApplySuccess = true
          delay(1600L)
          showApplySuccess = false
        }
      }
      LaunchedEffect(showApplyAction) {
        if (!showApplyAction) {
          showApplySuccess = false
        }
      }

      val (applyInteraction, applyScale) = rememberExpressiveInteractionSource(0.93f)
      val successPopScale by animateFloatAsState(
        targetValue = if (showApplySuccess) 1.05f else 1f,
        animationSpec = spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMediumLow,
        ),
        label = "applySuccessScale",
      )
      val applyContainerColor by animateColorAsState(
        targetValue = if (showApplySuccess) {
          MaterialTheme.colorScheme.tertiaryContainer
        } else {
          MaterialTheme.colorScheme.primary
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "applyContainerColor",
      )
      val applyContentColor by animateColorAsState(
        targetValue = if (showApplySuccess) {
          MaterialTheme.colorScheme.onTertiaryContainer
        } else {
          MaterialTheme.colorScheme.onPrimary
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "applyContentColor",
      )

      Button(
        onClick = onApplyClick,
        interactionSource = applyInteraction,
        modifier = Modifier
          .graphicsLayer {
            val s = applyScale * successPopScale
            scaleX = s
            scaleY = s
          }
          .animateContentSize(
            animationSpec = spring(
              dampingRatio = Spring.DampingRatioMediumBouncy,
              stiffness = Spring.StiffnessMediumLow,
            ),
          ),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = applyContainerColor,
          contentColor = applyContentColor,
        ),
      ) {
        AnimatedContent(
          targetState = showApplySuccess,
          transitionSpec = {
            (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
              scaleIn(
                initialScale = 0.85f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
              )) togetherWith
              (fadeOut(spring(stiffness = Spring.StiffnessHigh)) + scaleOut(targetScale = 0.85f))
          },
          label = "applyButtonContent",
        ) { applied ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            TablerIcon(
              resId = R.drawable.ic_tabler_check,
              contentDescription = null,
              size = 16.dp,
              tint = applyContentColor,
            )
            Text(
              text = stringResource(if (applied) R.string.hub_apply_success else R.string.hub_apply),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = applyContentColor,
            )
          }
        }
      }
    }
  }
}

/**
 * Main Android 17 Material 3 Expressive Hub screen.
 */
@Composable
private fun Android17SettingsHub(
  config: ClockWidgetConfig,
  wallpaperAnalysis: WallpaperZoneAnalysis,
  realWallpaperBmp: Bitmap?,
  monetSwatches: List<MonetAdaptiveSwatch>,
  weather: WeatherSnapshot,
  activeWidgetIds: List<Int>,
  selectedWidgetId: Int?,
  widgetWidthDp: Int?,
  widgetHeightDp: Int?,
  showWidgetSelector: Boolean,
  hasUnsavedChanges: Boolean,
  isSaving: Boolean,
  availableUpdate: com.pixelclock.studio.update.GitHubReleaseInfo?,
  now: ZonedDateTime,
  onSelectWidget: (Int?) -> Unit,
  onApplyClick: () -> Unit,
  onOpenSection: (StudioSection) -> Unit,
) {
  val hasVisibleDate = (config.showDate && (
    config.style == ClockStyle.PIXEL_CLASSIC ||
      config.style == ClockStyle.PIXEL_TALL ||
      config.style == ClockStyle.PIXEL_SLIM ||
      config.style == ClockStyle.PIXEL_INLINE
    )) || config.style.hasBuiltInWeather

  val activeSwatch = remember(monetSwatches, config.monetGroup) {
    monetSwatches.firstOrNull { it.group == config.monetGroup } ?: monetSwatches.firstOrNull()
  }

  val scrollState = rememberScrollState()
  LaunchedEffect(Unit) {
    scrollState.scrollTo(0)
  }
  val scrollProgress = (scrollState.value / 110f).coerceIn(0f, 1f)
  val surfaceContainer = MaterialTheme.colorScheme.surfaceContainer

  Box(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(scrollState),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(surfaceContainer)
          .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (showWidgetSelector) {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 12.dp),
          ) {
            items(activeWidgetIds.size) { index ->
              val id = activeWidgetIds[index]
              FilterChip(
                selected = selectedWidgetId == id,
                onClick = { onSelectWidget(id) },
                leadingIcon = {
                  TablerIcon(
                    resId = R.drawable.ic_tabler_clock_hour_4,
                    contentDescription = null,
                    size = 16.dp,
                    tint = if (selectedWidgetId == id) {
                      MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    },
                  )
                },
                label = { Text("Widget ${index + 1}", fontWeight = FontWeight.SemiBold) },
              )
            }
            item {
              FilterChip(
                selected = selectedWidgetId == null,
                onClick = { onSelectWidget(null) },
                label = { Text("Tous (${activeWidgetIds.size})", fontWeight = FontWeight.SemiBold) },
              )
            }
          }
        } else {
          Spacer(Modifier.height(4.dp))
        }
      }

      // Real active system wallpaper preview with synchronous live widget overlay
      ActiveWallpaperPhonePreview(
        config = config,
        wallpaperAnalysis = wallpaperAnalysis,
        realWallpaperBmp = realWallpaperBmp,
        weather = weather,
        widgetWidthDp = widgetWidthDp,
        widgetHeightDp = widgetHeightDp,
        now = now,
        surfaceContainer = surfaceContainer,
        scrollProgress = scrollProgress,
      )

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(surfaceContainer)
          .navigationBarsPadding()
          .padding(horizontal = 16.dp)
          .padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Spacer(Modifier.height(10.dp))

    // Centered Expressive floating pill button with spring transitions
    val pillBg by animateColorAsState(
      targetValue = if (hasUnsavedChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "pillBg",
    )
    val pillContent by animateColorAsState(
      targetValue = if (hasUnsavedChanges) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "pillContent",
    )
    val pillElevation by animateDpAsState(
      targetValue = if (hasUnsavedChanges) 4.dp else 1.dp,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "pillElevation",
    )
    val pillLabel = when {
      isSaving -> stringResource(R.string.hub_saving)
      activeWidgetIds.isEmpty() -> stringResource(R.string.hub_add_to_screen)
      hasUnsavedChanges -> stringResource(R.string.hub_save_changes)
      else -> stringResource(R.string.hub_applied)
    }
    val (pillInteraction, pillScale) = rememberExpressiveInteractionSource(0.94f)

    Surface(
      onClick = onApplyClick,
      interactionSource = pillInteraction,
      modifier = Modifier
        .graphicsLayer { scaleX = pillScale; scaleY = pillScale }
        .animateContentSize(
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
        ),
      shape = CircleShape,
      color = pillBg,
      shadowElevation = pillElevation,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TablerIcon(
          resId = if (activeWidgetIds.isEmpty()) R.drawable.ic_tabler_plus else R.drawable.ic_tabler_check,
          contentDescription = null,
          size = 18.dp,
          tint = if (hasUnsavedChanges) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
        )
        AnimatedContent(
          targetState = pillLabel,
          transitionSpec = {
            (fadeIn() + scaleIn(initialScale = 0.94f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.94f))
          },
          label = "pillLabelAnim",
        ) { label ->
          Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = pillContent,
          )
        }
      }
    }

    Spacer(Modifier.height(12.dp))

    // Android 17 Expressive segmented grouped list with Tabler icons & bold titles
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      // 0. Préréglages prêts à l'emploi
      ExpressiveSettingsRow(
        title = stringResource(R.string.menu_presets_title),
        subtitle = stringResource(R.string.menu_presets_subtitle),
        leadingIconRes = R.drawable.ic_tabler_sparkles,
        position = GroupPosition.TOP,
        onClick = { onOpenSection(StudioSection.PRESETS) },
        trailing = {
          ExpressivePreviewTile {
            TablerIcon(
              resId = R.drawable.ic_tabler_sparkles,
              contentDescription = null,
              size = 22.dp,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        },
      )

      // 1. Style d'horloge
      ExpressiveSettingsRow(
        title = stringResource(R.string.menu_style_title),
        subtitle = if (config.style.isAnalog) {
          config.style.label
        } else {
          "${config.style.label} • ${config.orientation.label}"
        },
        leadingIconRes = R.drawable.ic_tabler_clock_hour_4,
        position = GroupPosition.MIDDLE,
        onClick = { onOpenSection(StudioSection.STYLE) },
        trailing = {
          ExpressivePreviewTile {
            val lightTileAnalysis = remember {
              WallpaperZoneAnalysis(
                backdropColor = 0xFFEAE3F5.toInt(),
                secondaryBackdropColor = 0xFFEAE3F5.toInt(),
                tertiaryBackdropColor = 0xFFD9CEE8.toInt(),
                averageLuminance = 0.80,
                contrastComplexity = 0.0,
                prefersDarkForeground = true,
                isExactPixelSample = false,
              )
            }
            ClockWidgetPreview(
              config = config.copy(
                monetGroup = MonetColorGroup.MONOCHROME,
                dropShadow = false,
                sizeScale = 1.50f,
                showDate = false,
                backgroundStyle = ClockBackgroundStyle.NONE,
              ),
              size = 38.dp,
              now = now,
              wallpaperAnalysis = lightTileAnalysis,
            )
          }
        },
      )

      // 2. Police et graisse
      ExpressiveSettingsRow(
        title = stringResource(R.string.menu_fonts_title),
        subtitle = if (config.dateFont != null) {
          "Heure : ${config.font.label} • Date : ${config.dateFont.label}"
        } else {
          "${config.font.label} • ${config.weight.label}"
        },
        leadingIconRes = R.drawable.ic_tabler_typography,
        position = GroupPosition.MIDDLE,
        onClick = { onOpenSection(StudioSection.FONT) },
        trailing = {
          ExpressivePreviewTile {
            val fontFamily = remember(config.font.fontRes) {
              FontFamily(Font(config.font.fontRes))
            }
            Text(
              text = "Aa",
              fontFamily = fontFamily,
              fontSize = 20.sp,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        },
      )

      // 3. Couleurs Monet (with live 3-slice Monet circle!)
      ExpressiveSettingsRow(
        title = stringResource(R.string.menu_colors_title),
        subtitle = buildString {
          append(config.monetGroup.label)
          append(" • Système adaptatif")
          if (config.highContrastLightBackdrop) {
            append(" • Contraste élevé")
          }
        },
        leadingIconRes = R.drawable.ic_tabler_palette,
        position = GroupPosition.MIDDLE,
        onClick = { onOpenSection(StudioSection.COLOR) },
        trailing = {
          ExpressivePreviewTile {
            if (activeSwatch != null) {
              MonetTriSliceCircle(
                topColor = activeSwatch.swatchTop,
                bottomLeftColor = activeSwatch.swatchBottomLeft,
                bottomRightColor = activeSwatch.swatchBottomRight,
                modifier = Modifier.size(30.dp),
              )
            } else {
              TablerIcon(
                resId = R.drawable.ic_tabler_color_swatch,
                contentDescription = null,
                size = 22.dp,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        },
      )

      // 4. Disposition et taille
      ExpressiveSettingsRow(
        title = stringResource(R.string.menu_layout_title),
        subtitle = buildString {
          append("Horloge ${(config.sizeScale * 100).roundToInt()} %")
          if (hasVisibleDate) {
            append(" • Date ${(config.dateScale * 100).roundToInt()} % • Écart ${(config.dateGapScale * 100).roundToInt()} %")
          }
        },
        leadingIconRes = R.drawable.ic_tabler_layout_grid,
        position = GroupPosition.MIDDLE,
        onClick = { onOpenSection(StudioSection.LAYOUT) },
        trailing = {
          ExpressivePreviewTile {
            TablerIcon(
              resId = R.drawable.ic_tabler_dimensions,
              contentDescription = null,
              size = 22.dp,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        },
      )

      // 5. Météo en direct
      ExpressiveSettingsRow(
        title = stringResource(R.string.menu_weather_title),
        subtitle = buildString {
          append(weather.formattedTemp(config.weatherUnit, withUnitLetter = true))
          append(" • ")
          append(weather.condition.label)
          append(" • ")
          append(weather.cityName)
          if (!config.hasEffectiveWeather) {
            append(" • Désactivée")
          }
        },
        leadingIconRes = R.drawable.ic_tabler_cloud,
        position = GroupPosition.MIDDLE,
        onClick = { onOpenSection(StudioSection.WEATHER) },
        trailing = {
          ExpressivePreviewTile {
            PixelWeatherAnimatedIcon(
              condition = weather.condition,
              size = 30.dp,
              animated = true,
            )
          }
        },
      )

      // 6. Options et système
      ExpressiveSettingsRow(
        title = stringResource(R.string.menu_options_title),
        subtitle = "Clic : ${config.tapAction.label} • ${if (config.use24Hour) "24 h" else "12 h"}",
        leadingIconRes = R.drawable.ic_tabler_adjustments_horizontal,
        position = GroupPosition.MIDDLE,
        onClick = { onOpenSection(StudioSection.OPTIONS) },
        trailing = {
          ExpressivePreviewTile {
            TablerIcon(
              resId = R.drawable.ic_tabler_hand_click,
              contentDescription = null,
              size = 22.dp,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        },
      )

      // 7. Mises à jour (menu dédié)
      val context = LocalContext.current
      val (versionName, versionCode) = remember(context) { resolveAppVersionInfo(context) }
      ExpressiveSettingsRow(
        title = stringResource(R.string.menu_updates_title),
        subtitle = if (availableUpdate != null) {
          "Nouvelle version v${availableUpdate.versionName} disponible"
        } else {
          "Version $versionName • GitHub Releases"
        },
        leadingIconRes = R.drawable.ic_tabler_download,
        position = GroupPosition.MIDDLE,
        onClick = { onOpenSection(StudioSection.UPDATES) },
        trailing = {
          ExpressivePreviewTile {
            TablerIcon(
              resId = R.drawable.ic_tabler_download,
              contentDescription = null,
              size = 22.dp,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        },
      )

      // 8. À propos et mentions légales
      ExpressiveSettingsRow(
        title = stringResource(R.string.menu_about_title),
        subtitle = "Pixel Widget • André Koutomi • Licences",
        leadingIconRes = R.drawable.ic_tabler_info_circle,
        position = GroupPosition.BOTTOM,
        onClick = { onOpenSection(StudioSection.ABOUT) },
        trailing = {
          ExpressivePreviewTile {
            TablerIcon(
              resId = R.drawable.ic_tabler_info_circle,
              contentDescription = null,
              size = 22.dp,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        },
      )
      }
    }
    }

    if (scrollProgress > 0.01f) {
      Box(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .height(30.dp)
          .background(
            Brush.verticalGradient(
              0f to surfaceContainer.copy(alpha = 0.96f * scrollProgress),
              0.55f to surfaceContainer.copy(alpha = 0.65f * scrollProgress),
              1f to Color.Transparent,
            )
          ),
      )
    }
  }
}

@Composable
private fun rememberRealWallpaperBitmap(
  context: Context,
  refreshKey: Any?,
): Bitmap? {
  return remember(context, refreshKey) {
    runCatching {
      val wm = WallpaperManager.getInstance(context.applicationContext)
      val drawable = wm.peekDrawable() ?: wm.drawable ?: return@runCatching null
      val srcW = drawable.intrinsicWidth.takeIf { it > 0 } ?: 1080
      val srcH = drawable.intrinsicHeight.takeIf { it > 0 } ?: 1920
      val maxDim = 1440f
      val scale = minOf(maxDim / srcW.toFloat(), maxDim / srcH.toFloat(), 1f)
      val w = (srcW * scale).roundToInt().coerceAtLeast(240)
      val h = (srcH * scale).roundToInt().coerceAtLeast(240)
      drawable.toBitmap(w, h, Bitmap.Config.ARGB_8888)
    }.getOrNull()
  }
}

@Composable
private fun ActiveWallpaperPhonePreview(
  config: ClockWidgetConfig,
  wallpaperAnalysis: WallpaperZoneAnalysis,
  realWallpaperBmp: Bitmap?,
  weather: WeatherSnapshot,
  widgetWidthDp: Int?,
  widgetHeightDp: Int?,
  now: ZonedDateTime,
  surfaceContainer: Color,
  scrollProgress: Float,
) {
  val context = LocalContext.current
  val dm = context.resources.displayMetrics
  val screenWdp = (dm.widthPixels / dm.density).coerceAtLeast(320f)
  val screenHdp = (dm.heightPixels / dm.density).coerceAtLeast(640f)
  val screenRatio = remember(dm.widthPixels, dm.heightPixels) {
    (dm.widthPixels.toFloat() / dm.heightPixels.toFloat().coerceAtLeast(1f)).coerceIn(0.42f, 0.72f)
  }
  val relW = if (widgetWidthDp != null) {
    (widgetWidthDp / screenWdp).coerceIn(0.36f, 0.92f)
  } else {
    0.88f
  }
  val relH = if (widgetHeightDp != null) {
    (widgetHeightDp / screenHdp).coerceIn(0.24f, 0.56f)
  } else {
    0.28f
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(surfaceContainer)
        .padding(bottom = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        TablerIcon(
          resId = R.drawable.ic_tabler_device_mobile,
          contentDescription = null,
          size = 15.dp,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "Écran d'accueil",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    val previewHeight = (screenHdp * 0.42f).coerceIn(300f, 440f).dp

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .drawBehind {
          val frameH = size.height
          val frameW = (frameH * screenRatio).coerceAtMost(size.width)
          val left = (size.width - frameW) / 2f
          val cornerPx = 32.dp.toPx()
          val outerPath = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(0f, 0f, size.width, size.height))
            addRoundRect(
              RoundRect(
                left = left,
                top = 0f,
                right = left + frameW,
                bottom = frameH,
                cornerRadius = CornerRadius(cornerPx, cornerPx),
              )
            )
          }
          drawPath(outerPath, color = surfaceContainer)
        },
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier = Modifier
          .height(previewHeight)
          .aspectRatio(screenRatio)
          .clip(RoundedCornerShape(32.dp))
          .border(
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(32.dp),
          ),
      ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val frameW = maxWidth
          val frameH = maxHeight

          if (realWallpaperBmp != null) {
            Image(
              bitmap = realWallpaperBmp.asImageBitmap(),
              contentDescription = "Fond d'écran actif",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }

          val slotW = frameW * relW
          val slotH = frameH * relH
          Box(
            modifier = Modifier
              .offset(x = frameW * ((1f - relW) / 2f), y = frameH * 0.08f)
              .size(width = slotW, height = slotH),
            contentAlignment = Alignment.Center,
          ) {
            ClockWidgetPreview(
              config = config,
              width = slotW,
              height = slotH,
              now = now,
              wallpaperAnalysis = wallpaperAnalysis,
              weather = weather,
            )
          }

          if (scrollProgress > 0.01f) {
            Box(
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.38f)
                .blur((10f * scrollProgress).dp)
                .background(
                  Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.32f to surfaceContainer.copy(alpha = 0.40f * scrollProgress),
                    0.68f to surfaceContainer.copy(alpha = 0.82f * scrollProgress),
                    1f to surfaceContainer.copy(alpha = 0.96f * scrollProgress),
                  )
                ),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun rememberExpressiveInteractionSource(
  pressedScale: Float = 0.965f,
): Pair<MutableInteractionSource, Float> {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed) pressedScale else 1f,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioMediumBouncy,
      stiffness = Spring.StiffnessMediumLow,
    ),
    label = "expressivePressScale",
  )
  return interactionSource to scale
}

@Composable
private fun ExpressiveSettingsRow(
  title: String,
  subtitle: String,
  @DrawableRes leadingIconRes: Int,
  position: GroupPosition,
  onClick: () -> Unit,
  trailing: @Composable () -> Unit,
) {
  val (interactionSource, pressScale) = rememberExpressiveInteractionSource(0.975f)
  Surface(
    onClick = onClick,
    interactionSource = interactionSource,
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer { scaleX = pressScale; scaleY = pressScale },
    shape = expressiveGroupShape(position),
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TablerIcon(
        resId = leadingIconRes,
        contentDescription = null,
        size = 21.dp,
        tint = MaterialTheme.colorScheme.primary,
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      trailing()
    }
  }
}

@Composable
private fun ExpressivePreviewTile(
  content: @Composable () -> Unit,
) {
  Box(
    modifier = Modifier
      .size(44.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)),
    contentAlignment = Alignment.Center,
  ) {
    content()
  }
}

@Composable
private fun CardTitleWithIcon(
  @DrawableRes iconRes: Int,
  title: String,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    TablerIcon(
      resId = iconRes,
      contentDescription = null,
      size = 19.dp,
      tint = MaterialTheme.colorScheme.primary,
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun MonetTriSliceCircle(
  topColor: Color,
  bottomLeftColor: Color,
  bottomRightColor: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier.clip(CircleShape)) {
    drawArc(color = topColor, startAngle = 180f, sweepAngle = 180f, useCenter = true)
    drawArc(color = bottomLeftColor, startAngle = 90f, sweepAngle = 90f, useCenter = true)
    drawArc(color = bottomRightColor, startAngle = 0f, sweepAngle = 90f, useCenter = true)
  }
}

/**
 * Compact live WYSIWYG widget preview shown at the top of sub-pages,
 * backed by the exact upper zone of the real active wallpaper.
 */
@Composable
private fun LiveWidgetPreviewBanner(
  config: ClockWidgetConfig,
  wallpaperAnalysis: WallpaperZoneAnalysis,
  weather: WeatherSnapshot,
  widgetWidthDp: Int?,
  widgetHeightDp: Int?,
  now: ZonedDateTime,
) {
  val context = LocalContext.current
  val realWallpaperBmp = rememberRealWallpaperBitmap(context, wallpaperAnalysis)
  val upperWidgetZoneBmp = remember(realWallpaperBmp, context) {
    realWallpaperBmp?.let { bmp ->
      val dm = context.resources.displayMetrics
      val screenAspect = (dm.widthPixels.toFloat() / dm.heightPixels.toFloat().coerceAtLeast(1f)).coerceIn(0.4f, 0.7f)
      val bw = bmp.width
      val bh = bmp.height
      val viewW = (bh * screenAspect).roundToInt().coerceIn(2, bw)
      val left = ((bw - viewW) / 2).coerceIn(0, (bw - viewW).coerceAtLeast(0))
      val top = (bh * 0.06f).roundToInt().coerceIn(0, (bh - 2).coerceAtLeast(0))
      val cropH = (bh * 0.36f).roundToInt().coerceIn(2, (bh - top).coerceAtLeast(2))
      runCatching { Bitmap.createBitmap(bmp, left, top, viewW, cropH) }.getOrNull() ?: bmp
    }
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(204.dp)
      .clip(RoundedCornerShape(28.dp))
      .border(
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(28.dp),
      ),
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      if (upperWidgetZoneBmp != null) {
        Image(
          bitmap = upperWidgetZoneBmp.asImageBitmap(),
          contentDescription = "Zone active du fond d'écran",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        // Zero-permission fallback: punch through Offscreen Scaffold to real FLAG_SHOW_WALLPAPER layer.
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawRect(
            color = Color.Transparent,
            blendMode = BlendMode.Clear,
          )
        }
      }

      val maxBannerW = maxWidth * 0.94f
      val maxBannerH = maxHeight * 0.92f
      val (previewW, previewH) = if (widgetWidthDp != null && widgetHeightDp != null) {
        val widgetAspect = (widgetWidthDp.toFloat() / widgetHeightDp.toFloat().coerceAtLeast(1f)).coerceIn(0.35f, 3.2f)
        val bannerAspect = maxBannerW.value / maxBannerH.value.coerceAtLeast(1f)
        if (widgetAspect < bannerAspect) {
          (maxBannerH * widgetAspect) to maxBannerH
        } else {
          maxBannerW to (maxBannerW / widgetAspect)
        }
      } else {
        maxBannerW to maxBannerH
      }

      ClockWidgetPreview(
        config = config,
        width = previewW,
        height = previewH,
        now = now,
        wallpaperAnalysis = wallpaperAnalysis,
        weather = weather,
      )
    }
  }
}

/**
 * Sub-page 1: Style d'horloge (3x3 Expressive grid).
 */
@Composable
private fun StyleGridSheet(
  selectedStyle: ClockStyle,
  weather: WeatherSnapshot,
  now: ZonedDateTime,
  onSelectStyle: (ClockStyle) -> Unit,
) {
  val selectedThumbAnalysis = remember {
    WallpaperZoneAnalysis(
      backdropColor = 0xFF151722.toInt(),
      secondaryBackdropColor = 0xFF151722.toInt(),
      tertiaryBackdropColor = 0xFF151722.toInt(),
      averageLuminance = 0.04,
      contrastComplexity = 0.0,
      prefersDarkForeground = false,
      isExactPixelSample = false,
    )
  }
  val thumbBgColor = MaterialTheme.colorScheme.surfaceContainer
  val thumbBgArgb = thumbBgColor.toArgb()
  val isThumbBgDark = androidx.core.graphics.ColorUtils.calculateLuminance(thumbBgArgb) < 0.45
  val unselectedThumbAnalysis = remember(thumbBgArgb, isThumbBgDark) {
    WallpaperZoneAnalysis(
      backdropColor = thumbBgArgb,
      secondaryBackdropColor = thumbBgArgb,
      tertiaryBackdropColor = thumbBgArgb,
      averageLuminance = if (isThumbBgDark) 0.08 else 0.85,
      contrastComplexity = 0.0,
      prefersDarkForeground = !isThumbBgDark,
      isExactPixelSample = false,
    )
  }

  LazyVerticalGrid(
    columns = GridCells.Fixed(3),
    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    items(ClockStyle.entries, key = { it.name }) { style ->
      val selected = style == selectedStyle
      val previewConfig = remember(style) {
        ClockWidgetConfig(
          style = style,
          font = style.defaultFont,
          monetGroup = if (style == ClockStyle.COLOR_OS || style == ClockStyle.HYPER_OS || style.hasBuiltInWeather) {
            MonetColorGroup.EXPRESSIVE
          } else {
            MonetColorGroup.MONOCHROME
          },
          weight = style.defaultWeight,
          showDate = style == ClockStyle.COLOR_OS || style == ClockStyle.HYPER_OS || style.hasBuiltInWeather,
          showSeconds = false,
          dropShadow = false,
          sizeScale = 1.35f,
          orientation = style.defaultOrientation,
          showWeather = style.hasBuiltInWeather || style == ClockStyle.COLOR_OS || style == ClockStyle.HYPER_OS,
        )
      }

      val (styleInteraction, styleScale) = rememberExpressiveInteractionSource(0.94f)
      val tileBg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "styleTileBg",
      )
      Surface(
        onClick = { onSelectStyle(style) },
        interactionSource = styleInteraction,
        modifier = Modifier.graphicsLayer { scaleX = styleScale; scaleY = styleScale },
        shape = RoundedCornerShape(24.dp),
        color = tileBg,
        border = if (selected) {
          BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
          null
        },
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
        ) {
          Box(
            modifier = Modifier
              .size(72.dp)
              .clip(RoundedCornerShape(18.dp))
              .background(
                if (selected) {
                  Brush.linearGradient(listOf(Color(0xFF151722), Color(0xFF151722)))
                } else {
                  val c = MaterialTheme.colorScheme.surfaceContainer
                  Brush.linearGradient(listOf(c, c))
                }
              ),
            contentAlignment = Alignment.Center,
          ) {
            ClockWidgetPreview(
              config = previewConfig,
              size = 62.dp,
              now = now,
              wallpaperAnalysis = if (selected) selectedThumbAnalysis else unselectedThumbAnalysis,
              weather = weather,
            )
          }
          Text(
            text = style.shortLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (selected) {
              MaterialTheme.colorScheme.onPrimaryContainer
            } else {
              MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

/**
 * Sub-page 2: Police et graisse (66 fonts for Clock AND independently for Date).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalTextApi::class)
@Composable
private fun FontGridSheet(
  config: ClockWidgetConfig,
  selectedGroup: FontGroup,
  fontTarget: FontTarget,
  now: ZonedDateTime,
  onSelectTarget: (FontTarget) -> Unit,
  onSelectGroup: (FontGroup) -> Unit,
  onSelectFont: (ClockFont) -> Unit,
  onSelectDateFont: (ClockFont?) -> Unit,
  onFontWeightAxisChange: (Int) -> Unit,
  onDateFontWeightAxisChange: (Int) -> Unit,
) {
  val filteredFonts = remember(selectedGroup) {
    if (selectedGroup == FontGroup.ALL) {
      ClockFont.entries
    } else {
      ClockFont.entries.filter { it.group == selectedGroup }
    }
  }
  val isEditingDate = fontTarget == FontTarget.DATE
  val sampleText = remember(now.minute, now.dayOfYear, config.use24Hour, config.dateFormat, isEditingDate) {
    if (isEditingDate) {
      now.format(DateTimeFormatter.ofPattern(config.dateFormat.pattern, Locale.FRENCH))
        .replaceFirstChar { it.uppercase(Locale.FRENCH) }
    } else {
      now.format(DateTimeFormatter.ofPattern(if (config.use24Hour) "HH:mm" else "hh:mm"))
    }
  }
  val activeSelectedFont = if (isEditingDate) config.effectiveDateFont else config.font

  Column(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SingleChoiceSegmentedButtonRow(
      modifier = Modifier.fillMaxWidth(),
    ) {
      FontTarget.entries.forEachIndexed { index, target ->
        SegmentedButton(
          selected = fontTarget == target,
          onClick = { onSelectTarget(target) },
          shape = SegmentedButtonDefaults.itemShape(index = index, count = FontTarget.entries.size),
          icon = {
            TablerIcon(
              resId = if (target == FontTarget.CLOCK) R.drawable.ic_tabler_clock_hour_4 else R.drawable.ic_tabler_calendar_event,
              contentDescription = null,
              size = 16.dp,
              tint = if (fontTarget == target) {
                MaterialTheme.colorScheme.onSecondaryContainer
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
          },
        ) {
          Text(target.label, fontWeight = FontWeight.Bold)
        }
      }
    }

    if (isEditingDate) {
      Surface(
        onClick = { onSelectDateFont(null) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (config.dateFont == null) {
          MaterialTheme.colorScheme.secondaryContainer
        } else {
          MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = if (config.dateFont == null) {
          BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
          null
        },
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Identique à la police de l'heure (${config.font.label})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (config.dateFont == null) {
              MaterialTheme.colorScheme.onSecondaryContainer
            } else {
              MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (config.dateFont == null) {
            TablerIcon(
              resId = R.drawable.ic_tabler_check,
              contentDescription = null,
              size = 18.dp,
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(FontGroup.entries, key = { it.name }) { group ->
        FilterChip(
          selected = selectedGroup == group,
          onClick = { onSelectGroup(group) },
          label = { Text(group.label, fontWeight = FontWeight.SemiBold) },
        )
      }
    }

    val activeWeightAxis = if (isEditingDate) {
      config.effectiveDateWeightAxis
    } else {
      config.effectiveWeightAxis
    }

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CardTitleWithIcon(
            iconRes = R.drawable.ic_tabler_typography,
            title = if (isEditingDate) "Graisse de la date" else "Graisse de la police",
          )
          Text(
            text = "$activeWeightAxis • ${ClockWeight.labelForAxis(activeWeightAxis)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
          )
        }
        Slider(
          value = activeWeightAxis.toFloat(),
          onValueChange = { raw ->
            val snapped = ((raw / 10f).roundToInt() * 10).coerceIn(100, 900)
            if (isEditingDate) {
              onDateFontWeightAxisChange(snapped)
            } else {
              onFontWeightAxisChange(snapped)
            }
          },
          valueRange = 100f..900f,
        )
      }
    }

    LazyVerticalGrid(
      columns = GridCells.Fixed(2),
      contentPadding = PaddingValues(bottom = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f),
    ) {
      items(filteredFonts, key = { it.name }) { font ->
        val selected = font == activeSelectedFont && (!isEditingDate || config.dateFont != null)
        val previewAxis = ((activeWeightAxis + 25) / 50) * 50
        val fontFamily = remember(font.fontRes, font.isVariableWeight, previewAxis) {
          if (font.isVariableWeight) {
            FontFamily(
              Font(
                resId = font.fontRes,
                weight = FontWeight(previewAxis.coerceIn(100, 900)),
                variationSettings = FontVariation.Settings(
                  FontVariation.weight(previewAxis.coerceIn(100, 900)),
                ),
              )
            )
          } else {
            FontFamily(Font(font.fontRes))
          }
        }
        Surface(
          onClick = {
            if (isEditingDate) {
              onSelectDateFont(font)
            } else {
              onSelectFont(font)
            }
          },
          shape = RoundedCornerShape(22.dp),
          color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
          },
          border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
          } else {
            null
          },
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = sampleText,
              fontFamily = fontFamily,
              fontSize = if (isEditingDate) 16.sp else 24.sp,
              fontWeight = FontWeight(activeWeightAxis.coerceIn(100, 900)),
              color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
              } else {
                MaterialTheme.colorScheme.onSurface
              },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = font.label,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
              } else {
                MaterialTheme.colorScheme.onSurface
              },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = font.category,
              style = MaterialTheme.typography.bodySmall,
              color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

/**
 * Sub-page 3: Advanced Android System Monet Adaptive Color Engine.
 * Reads live system Monet tonalities from the active wallpaper at time t,
 * offers 8 adaptive Monet color groups, and applies any chosen group immediately
 * to the active widget (or queues it for adding to the home screen).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonetAdaptiveColorSheet(
  config: ClockWidgetConfig,
  wallpaperAnalysis: WallpaperZoneAnalysis,
  systemMonet: SystemMonetPalette,
  monetSwatches: List<MonetAdaptiveSwatch>,
  hasPlacedWidget: Boolean,
  onSelectMonetGroup: (MonetColorGroup) -> Unit,
  onRefreshMonet: () -> Unit,
  onHighContrastLightBackdrop: (Boolean) -> Unit,
  onClockOpacity: (Float) -> Unit,
) {
  val monetBands = remember(systemMonet) {
    listOf(
      "Accent 1" to Color(systemMonet.a1Mid),
      "Accent 2" to Color(systemMonet.a2Mid),
      "Accent 3" to Color(systemMonet.a3Mid),
      "Neutre 1" to Color(systemMonet.n1Mid),
      "Neutre 2" to Color(systemMonet.n2Mid),
    )
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Live System Monet Extraction Card
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(28.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              TablerIcon(
                resId = R.drawable.ic_tabler_sparkles,
                contentDescription = null,
                size = 19.dp,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "Moteur Monet du système",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Text(
              text = if (hasPlacedWidget) {
                "Sélectionnez un groupe pour l'appliquer instantanément au widget actif"
              } else {
                "Groupes extraits du fond d'écran actif, prêts pour votre widget"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Surface(
            onClick = onRefreshMonet,
            modifier = Modifier.size(38.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Box(contentAlignment = Alignment.Center) {
              TablerIcon(
                resId = R.drawable.ic_tabler_refresh,
                contentDescription = "Actualiser les couleurs Monet",
                size = 18.dp,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }

        // Live 5-band Android System Monet Tonal Strip
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          monetBands.forEach { (label, bandColor) ->
            Column(
              modifier = Modifier.weight(1f),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(14.dp)
                  .clip(CircleShape)
                  .background(bandColor)
                  .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), CircleShape)
              )
              Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        // 2-column grid of all 8 Adaptive System Monet Groups
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          monetSwatches.chunked(2).forEach { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              rowItems.forEach { swatch ->
                val selected = config.monetGroup == swatch.group
                Surface(
                  onClick = { onSelectMonetGroup(swatch.group) },
                  modifier = Modifier.weight(1f),
                  shape = RoundedCornerShape(22.dp),
                  color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                  } else {
                    MaterialTheme.colorScheme.surfaceContainer
                  },
                  border = if (selected) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                  } else {
                    null
                  },
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.Start,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        MonetTriSliceCircle(
                          topColor = swatch.swatchTop,
                          bottomLeftColor = swatch.swatchBottomLeft,
                          bottomRightColor = swatch.swatchBottomRight,
                          modifier = Modifier
                            .size(40.dp)
                            .border(
                              width = if (selected) 2.dp else 1.dp,
                              color = if (selected) {
                                MaterialTheme.colorScheme.primary
                              } else {
                                MaterialTheme.colorScheme.outlineVariant
                              },
                              shape = CircleShape,
                            ),
                        )
                        if (selected) {
                          Box(
                            modifier = Modifier
                              .size(18.dp)
                              .clip(CircleShape)
                              .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                          ) {
                            TablerIcon(
                              resId = R.drawable.ic_tabler_check,
                              contentDescription = null,
                              size = 12.dp,
                              tint = MaterialTheme.colorScheme.onPrimary,
                            )
                          }
                        }
                      }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(
                        text = swatch.group.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) {
                          MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                          MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = swatch.group.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                          MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        } else {
                          MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
              if (rowItems.size == 1) {
                Spacer(Modifier.weight(1f))
              }
            }
          }
        }
      }
    }

    // 2. High-contrast light-backdrop toggle & clock opacity
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      ExpressiveSwitchCard(
        title = "Contraste élevé (fond clair)",
        subtitle = "Renforce les teintes Monet pour une lisibilité maximale sur les fonds d'écran clairs",
        iconRes = R.drawable.ic_tabler_contrast_2,
        checked = config.highContrastLightBackdrop,
        onCheckedChange = onHighContrastLightBackdrop,
        position = GroupPosition.TOP,
      )

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = expressiveGroupShape(GroupPosition.BOTTOM),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CardTitleWithIcon(
              iconRes = R.drawable.ic_tabler_droplet_half_2,
              title = "Opacité de l'horloge",
            )
            Text(
              text = "${(config.clockOpacity.coerceIn(0.35f, 1.0f) * 100).roundToInt()} %",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.Bold,
            )
          }
          Slider(
            value = config.clockOpacity.coerceIn(0.35f, 1.0f),
            onValueChange = onClockOpacity,
            valueRange = 0.35f..1.0f,
          )
        }
      }
    }
  }
}

/**
 * Sub-page 4: Disposition et taille.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LayoutAndSizeSheet(
  config: ClockWidgetConfig,
  weather: WeatherSnapshot,
  now: ZonedDateTime,
  onSizeScale: (Float) -> Unit,
  onDateScale: (Float) -> Unit,
  onDateGapScale: (Float) -> Unit,
  onDigitSpacing: (Float) -> Unit,
  onShowDate: (Boolean) -> Unit,
  onDateFormat: (ClockDateFormat) -> Unit,
  onOpenDateFont: () -> Unit,
  onOrientationChange: (ClockOrientation) -> Unit,
  onAlignmentChange: (ClockAlignment) -> Unit,
  onColonStyleChange: (ClockColonStyle) -> Unit,
  onOpenWeather: () -> Unit,
) {
  val supportsDateToggle = config.style == ClockStyle.PIXEL_CLASSIC ||
    config.style == ClockStyle.PIXEL_TALL ||
    config.style == ClockStyle.PIXEL_SLIM ||
    config.style == ClockStyle.PIXEL_INLINE

  val hasVisibleDate = (config.showDate && supportsDateToggle) || config.style.hasBuiltInWeather
  val showsColon = !config.style.isAnalog && (
    config.orientation == ClockOrientation.HORIZONTAL || config.style.hasBuiltInWeather
    )

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      if (!config.style.isAnalog) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = expressiveGroupShape(GroupPosition.TOP),
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CardTitleWithIcon(
              iconRes = if (config.orientation == ClockOrientation.HORIZONTAL) {
                R.drawable.ic_tabler_arrows_horizontal
              } else {
                R.drawable.ic_tabler_arrows_vertical
              },
              title = "Orientation",
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              ClockOrientation.entries.forEachIndexed { index, option ->
                SegmentedButton(
                  selected = config.orientation == option,
                  onClick = { onOrientationChange(option) },
                  shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = ClockOrientation.entries.size,
                  ),
                  icon = {
                    TablerIcon(
                      resId = if (option == ClockOrientation.HORIZONTAL) {
                        R.drawable.ic_tabler_arrows_horizontal
                      } else {
                        R.drawable.ic_tabler_arrows_vertical
                      },
                      contentDescription = null,
                      size = 16.dp,
                      tint = if (config.orientation == option) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      },
                    )
                  },
                ) {
                  Text(option.label, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }

        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = expressiveGroupShape(GroupPosition.MIDDLE),
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CardTitleWithIcon(
              iconRes = when (config.alignment) {
                ClockAlignment.START -> R.drawable.ic_tabler_align_left
                ClockAlignment.CENTER -> R.drawable.ic_tabler_align_center
                ClockAlignment.END -> R.drawable.ic_tabler_align_right
              },
              title = "Alignement horizontal",
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              ClockAlignment.entries.forEachIndexed { index, align ->
                SegmentedButton(
                  selected = config.alignment == align,
                  onClick = { onAlignmentChange(align) },
                  shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = ClockAlignment.entries.size,
                  ),
                  icon = {
                    TablerIcon(
                      resId = when (align) {
                        ClockAlignment.START -> R.drawable.ic_tabler_align_left
                        ClockAlignment.CENTER -> R.drawable.ic_tabler_align_center
                        ClockAlignment.END -> R.drawable.ic_tabler_align_right
                      },
                      contentDescription = null,
                      size = 15.dp,
                      tint = if (config.alignment == align) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      },
                    )
                  },
                ) {
                  Text(align.label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
              }
            }
          }
        }
      }

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = expressiveGroupShape(
          if (config.style.isAnalog) GroupPosition.SINGLE else GroupPosition.MIDDLE
        ),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CardTitleWithIcon(
              iconRes = R.drawable.ic_tabler_dimensions,
              title = "Taille de l'horloge",
            )
            val clampedScale = config.sizeScale.coerceIn(
              PixelClockCanvasRenderer.MIN_CLOCK_SCALE,
              PixelClockCanvasRenderer.MAX_CLOCK_SCALE,
            )
            Text(
              text = "${(clampedScale * 100).roundToInt()} %",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.Bold,
            )
          }
          Slider(
            value = config.sizeScale.coerceIn(
              PixelClockCanvasRenderer.MIN_CLOCK_SCALE,
              PixelClockCanvasRenderer.MAX_CLOCK_SCALE,
            ),
            onValueChange = onSizeScale,
            valueRange = PixelClockCanvasRenderer.MIN_CLOCK_SCALE..PixelClockCanvasRenderer.MAX_CLOCK_SCALE,
          )
        }
      }

      if (!config.style.isAnalog) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = expressiveGroupShape(if (showsColon) GroupPosition.MIDDLE else GroupPosition.BOTTOM),
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CardTitleWithIcon(
                iconRes = R.drawable.ic_tabler_letter_spacing,
                title = "Espacement des chiffres",
              )
              Text(
                text = "${(config.digitSpacing.coerceIn(0.70f, 1.40f) * 100).roundToInt()} %",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
              )
            }
            Slider(
              value = config.digitSpacing.coerceIn(0.70f, 1.40f),
              onValueChange = onDigitSpacing,
              valueRange = 0.70f..1.40f,
            )
          }
        }
      }

      if (showsColon) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = expressiveGroupShape(GroupPosition.BOTTOM),
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CardTitleWithIcon(
              iconRes = R.drawable.ic_tabler_clock_hour_4,
              title = "Séparateur d'heure",
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              ClockColonStyle.entries.forEachIndexed { index, colon ->
                SegmentedButton(
                  selected = config.colonStyle == colon,
                  onClick = { onColonStyleChange(colon) },
                  shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = ClockColonStyle.entries.size,
                  ),
                ) {
                  Text(colon.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }
        }
      }
    }

    if (supportsDateToggle || hasVisibleDate || config.style.hasBuiltInWeather) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (supportsDateToggle) {
          ExpressiveSwitchCard(
            title = "Afficher la date",
            subtitle = "Affiche le jour et la date sous l'horloge",
            iconRes = R.drawable.ic_tabler_calendar_event,
            checked = config.showDate,
            onCheckedChange = onShowDate,
            position = if (hasVisibleDate) GroupPosition.TOP else GroupPosition.SINGLE,
          )
        }

        if (hasVisibleDate) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = expressiveGroupShape(if (supportsDateToggle) GroupPosition.MIDDLE else GroupPosition.TOP),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              CardTitleWithIcon(
                iconRes = R.drawable.ic_tabler_calendar_event,
                title = "Format de la date",
              )
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ClockDateFormat.entries, key = { it.name }) { fmt ->
                  val previewSample = remember(now.dayOfYear, fmt) {
                    now.format(DateTimeFormatter.ofPattern(fmt.pattern, Locale.FRENCH))
                      .replaceFirstChar { it.uppercase(Locale.FRENCH) }
                  }
                  FilterChip(
                    selected = config.dateFormat == fmt,
                    onClick = { onDateFormat(fmt) },
                    label = { Text(previewSample, fontWeight = FontWeight.SemiBold) },
                  )
                }
              }
            }
          }

          Surface(
            onClick = onOpenDateFont,
            modifier = Modifier.fillMaxWidth(),
            shape = expressiveGroupShape(GroupPosition.MIDDLE),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                CardTitleWithIcon(
                  iconRes = R.drawable.ic_tabler_typography,
                  title = "Police de la date",
                )
                Spacer(Modifier.height(2.dp))
                Text(
                  text = config.dateFont?.label ?: "Identique à l'horloge (${config.font.label})",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                ExpressivePreviewTile {
                  val dateFontFamily = remember(config.effectiveDateFont.fontRes) {
                    FontFamily(Font(config.effectiveDateFont.fontRes))
                  }
                  Text(
                    text = "Aa",
                    fontFamily = dateFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
                TablerIcon(
                  resId = R.drawable.ic_tabler_chevron_right,
                  contentDescription = null,
                  size = 18.dp,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          val showWeatherLink = config.style.hasBuiltInWeather || config.showWeather

          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = expressiveGroupShape(GroupPosition.MIDDLE),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                CardTitleWithIcon(
                  iconRes = R.drawable.ic_tabler_dimensions,
                  title = "Taille de la date",
                )
                Text(
                  text = "${(config.dateScale.coerceIn(0.60f, 1.80f) * 100).roundToInt()} %",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.Bold,
                )
              }
              Slider(
                value = config.dateScale.coerceIn(0.60f, 1.80f),
                onValueChange = onDateScale,
                valueRange = 0.60f..1.80f,
              )
            }
          }

          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = expressiveGroupShape(
              if (showWeatherLink) GroupPosition.MIDDLE else GroupPosition.BOTTOM
            ),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                CardTitleWithIcon(
                  iconRes = R.drawable.ic_tabler_arrows_vertical,
                  title = "Écart date et heure",
                )
                val clampedGap = config.dateGapScale.coerceIn(
                  PixelClockCanvasRenderer.MIN_DATE_GAP_SCALE,
                  PixelClockCanvasRenderer.MAX_DATE_GAP_SCALE,
                )
                Text(
                  text = "${(clampedGap * 100).roundToInt()} %",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.Bold,
                )
              }
              Slider(
                value = config.dateGapScale.coerceIn(
                  PixelClockCanvasRenderer.MIN_DATE_GAP_SCALE,
                  PixelClockCanvasRenderer.MAX_DATE_GAP_SCALE,
                ),
                onValueChange = onDateGapScale,
                valueRange = PixelClockCanvasRenderer.MIN_DATE_GAP_SCALE..PixelClockCanvasRenderer.MAX_DATE_GAP_SCALE,
              )
            }
          }
        }

        if (config.style.hasBuiltInWeather || config.showWeather) {
          Surface(
            onClick = onOpenWeather,
            modifier = Modifier.fillMaxWidth(),
            shape = expressiveGroupShape(
              if (hasVisibleDate || supportsDateToggle) GroupPosition.BOTTOM else GroupPosition.SINGLE
            ),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                CardTitleWithIcon(
                  iconRes = R.drawable.ic_tabler_cloud,
                  title = "Météo en direct",
                )
                Spacer(Modifier.height(2.dp))
                Text(
                  text = "${weather.formattedTemp(config.weatherUnit, withUnitLetter = true)} • ${weather.condition.label} • ${weather.cityName}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                ExpressivePreviewTile {
                  PixelWeatherAnimatedIcon(
                    condition = weather.condition,
                    size = 30.dp,
                    animated = true,
                  )
                }
                TablerIcon(
                  resId = R.drawable.ic_tabler_chevron_right,
                  contentDescription = null,
                  size = 18.dp,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Sub-page 5: Météo en direct (Android 17 Pixel Weather animated icons + Open-Meteo).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeatherConfigSheet(
  config: ClockWidgetConfig,
  weather: WeatherSnapshot,
  cityResults: List<WeatherCityResult>,
  isWeatherLoading: Boolean,
  isSearchingCities: Boolean,
  onShowWeather: (Boolean) -> Unit,
  onShowWeatherCity: (Boolean) -> Unit,
  onWeatherIconShadow: (Boolean) -> Unit,
  onWeatherUnit: (WeatherUnit) -> Unit,
  onRefreshWeather: () -> Unit,
  onSearchCities: (String) -> Unit,
  onSelectCity: (WeatherCityResult) -> Unit,
  onUseDeviceLocation: () -> Unit,
) {
  val context = LocalContext.current
  var searchQuery by remember { mutableStateOf("") }
  val locationPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      onUseDeviceLocation()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Hero Live Weather Card with 60fps Google Pixel Weather animated icon
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          PixelWeatherAnimatedIcon(
            condition = weather.condition,
            size = 64.dp,
            animated = true,
            withShadow = config.weatherIconShadow,
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = weather.formattedTemp(config.weatherUnit, withUnitLetter = true),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = weather.formattedMinMax(config.weatherUnit),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
              )
            }
            Text(
              text = weather.condition.label,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              TablerIcon(
                resId = R.drawable.ic_tabler_map_pin,
                contentDescription = null,
                size = 14.dp,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = weather.cityName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
          Surface(
            onClick = { if (!isWeatherLoading) onRefreshWeather() },
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (isWeatherLoading) {
                CircularProgressIndicator(
                  modifier = Modifier.size(20.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              } else {
                TablerIcon(
                  resId = R.drawable.ic_tabler_refresh,
                  contentDescription = "Actualiser la météo",
                  size = 20.dp,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          WeatherMetricChip(
            iconRes = R.drawable.ic_tabler_sun,
            label = "Ressenti",
            value = weather.formattedFeelsLike(config.weatherUnit),
          )
          WeatherMetricChip(
            iconRes = R.drawable.ic_tabler_droplet,
            label = "Humidité",
            value = "${weather.humidityPercent} %",
          )
          WeatherMetricChip(
            iconRes = R.drawable.ic_tabler_wind,
            label = "Vent",
            value = "${weather.windSpeedKmh.roundToInt()} km/h",
          )
        }
      }
    }

    // Weather Display Toggles
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      val lockedByStyle = config.style.hasBuiltInWeather
      ExpressiveSwitchCard(
        title = "Afficher sur l'horloge",
        subtitle = if (lockedByStyle) {
          "Toujours visible sur ce style météo"
        } else {
          "Ajoute l'icône animée et la température sur le widget"
        },
        iconRes = R.drawable.ic_tabler_cloud,
        checked = config.hasEffectiveWeather,
        onCheckedChange = { checked ->
          if (!lockedByStyle) {
            onShowWeather(checked)
          }
        },
        position = GroupPosition.TOP,
      )

      if (config.style != ClockStyle.PIXEL_WEATHER) {
        ExpressiveSwitchCard(
          title = "Afficher la ville",
          subtitle = "Ajoute « ${weather.cityName} » à côté de la température",
          iconRes = R.drawable.ic_tabler_map_pin,
          checked = config.showWeatherCity,
          onCheckedChange = onShowWeatherCity,
          position = GroupPosition.MIDDLE,
        )
      }

      ExpressiveSwitchCard(
        title = "Ombre des icônes météo",
        subtitle = "Ajoute une ombre portée sous l'icône météo",
        iconRes = R.drawable.ic_tabler_shadow,
        checked = config.weatherIconShadow,
        onCheckedChange = onWeatherIconShadow,
        position = GroupPosition.MIDDLE,
      )

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = expressiveGroupShape(GroupPosition.BOTTOM),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CardTitleWithIcon(
            iconRes = R.drawable.ic_tabler_adjustments_horizontal,
            title = "Unité de température",
          )
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            WeatherUnit.entries.forEachIndexed { index, unit ->
              SegmentedButton(
                selected = config.weatherUnit == unit,
                onClick = { onWeatherUnit(unit) },
                shape = SegmentedButtonDefaults.itemShape(
                  index = index,
                  count = WeatherUnit.entries.size,
                ),
              ) {
                Text(unit.label, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }
    }

    // City & Location Selection
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CardTitleWithIcon(
            iconRes = R.drawable.ic_tabler_map_pin,
            title = "Localisation météo",
          )
          FilledTonalButton(
            onClick = {
              if (WeatherRepository.hasLocationPermission(context)) {
                onUseDeviceLocation()
              } else {
                locationPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
              }
            },
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
          ) {
            TablerIcon(
              resId = R.drawable.ic_tabler_map_pin,
              contentDescription = null,
              size = 15.dp,
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.width(6.dp))
            Text("Ma position", fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }

        OutlinedTextField(
          value = searchQuery,
          onValueChange = {
            searchQuery = it
            onSearchCities(it)
          },
          leadingIcon = {
            TablerIcon(
              resId = R.drawable.ic_tabler_search,
              contentDescription = null,
              size = 18.dp,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          placeholder = { Text("Rechercher une ville (ex. Paris, Lyon, Bruxelles)") },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        if (isSearchingCities) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
              text = "Recherche en cours…",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        if (cityResults.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            cityResults.forEach { city ->
              Surface(
                onClick = {
                  onSelectCity(city)
                  searchQuery = ""
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = city.name,
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (city.displaySubtitle.isNotEmpty()) {
                      Text(
                        text = city.displaySubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  TablerIcon(
                    resId = R.drawable.ic_tabler_chevron_right,
                    contentDescription = null,
                    size = 16.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WeatherMetricChip(
  @DrawableRes iconRes: Int,
  label: String,
  value: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    TablerIcon(
      resId = iconRes,
      contentDescription = null,
      size = 16.dp,
      tint = MaterialTheme.colorScheme.primary,
    )
    Column {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

/**
 * Sub-page 5: Options et système.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SystemOptionsSheet(
  config: ClockWidgetConfig,
  appLanguage: AppLanguage,
  onAppLanguageChange: (AppLanguage) -> Unit,
  onUse24Hour: (Boolean) -> Unit,
  onShowSeconds: (Boolean) -> Unit,
  onDropShadow: (Boolean) -> Unit,
  onShadowIntensity: (Float) -> Unit,
  onTapActionChange: (WidgetTapAction) -> Unit,
  onExportJson: () -> String,
  onImportJson: (String) -> Boolean,
) {
  val context = LocalContext.current
  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri ->
    if (uri != null) {
      runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(onExportJson().toByteArray(Charsets.UTF_8))
        }
      }
    }
  }
  val importLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      val content = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
      }.getOrNull()
      if (!content.isNullOrBlank()) {
        onImportJson(content)
      }
    }
  }
  val powerManager = remember(context) {
    context.getSystemService(Context.POWER_SERVICE) as PowerManager
  }
  val alarmManager = remember(context) {
    context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  }
  var ignoringBatteryOpt by remember {
    mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
  }
  var canExactAlarms by remember {
    mutableStateOf(alarmManager.canScheduleExactAlarms())
  }

  LifecycleResumeEffect(Unit) {
    ignoringBatteryOpt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
    canExactAlarms = alarmManager.canScheduleExactAlarms()
    onPauseOrDispose {}
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // App language selector (Android 13+ LocaleManager + API 31-32 fallback)
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = expressiveGroupShape(GroupPosition.SINGLE),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      val uiLocale = remember(context, appLanguage) { AppLocaleHelper.resolveLocale(context) }
      Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CardTitleWithIcon(
          iconRes = R.drawable.ic_tabler_typography,
          title = stringResource(R.string.lang_section_title),
        )
        Text(
          text = stringResource(R.string.lang_section_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(AppLanguage.entries, key = { it.name }) { lang ->
            val selected = appLanguage == lang
            FilterChip(
              selected = selected,
              onClick = {
                if (appLanguage != lang) {
                  onAppLanguageChange(lang)
                  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    (context as? Activity)?.recreate()
                  }
                }
              },
              label = {
                Text(
                  text = lang.displayLabel(uiLocale),
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
              },
            )
          }
        }
      }
    }

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = expressiveGroupShape(GroupPosition.SINGLE),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CardTitleWithIcon(
          iconRes = R.drawable.ic_tabler_hand_click,
          title = "Action au clic sur le widget",
        )
        Text(
          text = when (config.tapAction) {
            WidgetTapAction.SYSTEM_CLOCK -> "Ouvre l'application Horloge native d'Android"
            WidgetTapAction.OPEN_STUDIO -> "Ouvre l'éditeur de personnalisation du widget"
            WidgetTapAction.NONE -> "Désactive l'action lors d'un appui sur le widget"
          },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          WidgetTapAction.entries.forEachIndexed { index, action ->
            SegmentedButton(
              selected = config.tapAction == action,
              onClick = { onTapActionChange(action) },
              shape = SegmentedButtonDefaults.itemShape(
                index = index,
                count = WidgetTapAction.entries.size,
              ),
            ) {
              Text(action.label, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      ExpressiveSwitchCard(
        title = "Ombre portée",
        subtitle = "Améliore la lisibilité sur les fonds chargés",
        iconRes = R.drawable.ic_tabler_shadow,
        checked = config.dropShadow,
        onCheckedChange = onDropShadow,
        position = GroupPosition.TOP,
      )

      if (config.dropShadow) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = expressiveGroupShape(GroupPosition.MIDDLE),
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CardTitleWithIcon(
                iconRes = R.drawable.ic_tabler_contrast_2,
                title = "Intensité de l'ombre",
              )
              Text(
                text = "${(config.shadowIntensity.coerceIn(0.10f, 1.0f) * 100).roundToInt()} %",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
              )
            }
            Slider(
              value = config.shadowIntensity.coerceIn(0.10f, 1.0f),
              onValueChange = onShadowIntensity,
              valueRange = 0.10f..1.0f,
            )
          }
        }
      }

      if (!config.style.isAnalog) {
        ExpressiveSwitchCard(
          title = "Format 24 heures",
          subtitle = "Affiche 14:30 au lieu de 02:30",
          iconRes = R.drawable.ic_tabler_clock_24,
          checked = config.use24Hour,
          onCheckedChange = onUse24Hour,
          position = GroupPosition.BOTTOM,
        )
      } else {
        ExpressiveSwitchCard(
          title = "Indicateur des secondes",
          subtitle = "Point orbital sur le pourtour du cadran",
          iconRes = R.drawable.ic_tabler_clock_hour_4,
          checked = config.showSeconds,
          onCheckedChange = onShowSeconds,
          position = GroupPosition.BOTTOM,
        )
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = expressiveGroupShape(if (canExactAlarms) GroupPosition.SINGLE else GroupPosition.TOP),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            CardTitleWithIcon(
              iconRes = R.drawable.ic_tabler_battery_charging_2,
              title = "Batterie sans restriction",
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = if (ignoringBatteryOpt) {
                "Actif • Actualisation fiable en arrière-plan"
              } else {
                "Recommandé pour éviter l'arrêt du widget"
              },
              style = MaterialTheme.typography.bodyMedium,
              color = if (ignoringBatteryOpt) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
          }
          if (ignoringBatteryOpt) {
            TablerIcon(
              resId = R.drawable.ic_tabler_check,
              contentDescription = "Actif",
              size = 20.dp,
              tint = MaterialTheme.colorScheme.primary,
            )
          } else {
            FilledTonalButton(
              onClick = {
                val intent = Intent(
                  Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                  Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
              },
              shape = CircleShape,
            ) {
              Text("Autoriser", maxLines = 1, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      if (!canExactAlarms) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = expressiveGroupShape(GroupPosition.BOTTOM),
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              CardTitleWithIcon(
                iconRes = R.drawable.ic_tabler_bell_ringing,
                title = "Alarmes exactes",
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = "Nécessaire pour actualiser l'heure chaque minute",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            FilledTonalButton(
              onClick = {
                val intent = Intent(
                  Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                  Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
              },
              shape = CircleShape,
            ) {
              Text("Autoriser", maxLines = 1, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    // Backup & Share JSON Card
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        CardTitleWithIcon(
          iconRes = R.drawable.ic_tabler_file_text,
          title = stringResource(R.string.backup_title),
        )
        Text(
          text = stringResource(R.string.backup_desc),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilledTonalButton(
            onClick = { exportLauncher.launch("pixel-widget-preset.json") },
            modifier = Modifier.weight(1f),
          ) {
            Text(stringResource(R.string.backup_export), fontWeight = FontWeight.Bold)
          }
          FilledTonalButton(
            onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
            modifier = Modifier.weight(1f),
          ) {
            Text(stringResource(R.string.backup_import), fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
private fun ExpressiveSwitchCard(
  title: String,
  subtitle: String,
  @DrawableRes iconRes: Int,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  position: GroupPosition,
) {
  val (switchInteraction, switchScale) = rememberExpressiveInteractionSource(0.975f)
  Surface(
    onClick = { onCheckedChange(!checked) },
    interactionSource = switchInteraction,
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer { scaleX = switchScale; scaleY = switchScale },
    shape = expressiveGroupShape(position),
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        CardTitleWithIcon(iconRes = iconRes, title = title)
        Spacer(Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
  }
}

private fun resolveAppVersionInfo(context: Context): Pair<String, Long> {
  return runCatching {
    val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.PackageInfoFlags.of(0),
      )
    } else {
      @Suppress("DEPRECATION")
      context.packageManager.getPackageInfo(context.packageName, 0)
    }
    val name = pkgInfo.versionName ?: "1.0"
    val code = pkgInfo.longVersionCode
    name to code
  }.getOrElse { "1.0" to 1L }
}

@Composable
private fun UpdatesSheet(
  availableUpdate: com.pixelclock.studio.update.GitHubReleaseInfo?,
  isCheckingUpdate: Boolean,
  isDownloadingUpdate: Boolean,
  downloadProgress: Float,
  updateStatusText: String?,
  onCheckUpdate: () -> Unit,
  onDownloadUpdate: () -> Unit,
) {
  val context = LocalContext.current
  val (versionName, versionCode) = remember(context) { resolveAppVersionInfo(context) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CardTitleWithIcon(
          iconRes = R.drawable.ic_tabler_refresh,
          title = "Version installée",
        )
        TechnicalInfoRow(label = "Version actuelle", value = "v$versionName (build $versionCode)")
        TechnicalInfoRow(label = "Canal", value = "GitHub Releases")
        TechnicalInfoRow(label = "Dépôt", value = "AndreKoutomi/Pixel-Widget")
      }
    }

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = if (availableUpdate != null) {
        MaterialTheme.colorScheme.primaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
      },
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        CardTitleWithIcon(
          iconRes = R.drawable.ic_tabler_download,
          title = if (availableUpdate != null) {
            "Mise à jour disponible • v${availableUpdate.versionName}"
          } else {
            "Mises à jour GitHub"
          },
        )
        Text(
          text = when {
            availableUpdate != null && availableUpdate.releaseNotes.isNotBlank() ->
              availableUpdate.releaseNotes
            availableUpdate != null ->
              "Une nouvelle version (${availableUpdate.tagName}) est disponible sur GitHub."
            updateStatusText != null -> updateStatusText
            else -> "Vérifiez si une nouvelle version de Pixel Widget est publiée sur GitHub Releases."
          },
          style = MaterialTheme.typography.bodyMedium,
          color = if (availableUpdate != null) {
            MaterialTheme.colorScheme.onPrimaryContainer
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        )

        if (isDownloadingUpdate) {
          LinearProgressIndicator(
            progress = { downloadProgress },
            modifier = Modifier.fillMaxWidth(),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (availableUpdate != null) {
            Button(
              onClick = onDownloadUpdate,
              enabled = !isDownloadingUpdate,
              modifier = Modifier.weight(1f),
            ) {
              Text(
                text = if (isDownloadingUpdate) {
                  "Téléchargement ${(downloadProgress * 100).toInt()}%"
                } else {
                  "Télécharger et installer"
                },
                fontWeight = FontWeight.Bold,
              )
            }
          }
          FilledTonalButton(
            onClick = onCheckUpdate,
            enabled = !isCheckingUpdate && !isDownloadingUpdate,
            modifier = if (availableUpdate == null) Modifier.fillMaxWidth() else Modifier,
          ) {
            if (isCheckingUpdate) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              Spacer(Modifier.width(8.dp))
            }
            Text(
              text = if (isCheckingUpdate) "Vérification…" else "Vérifier les mises à jour",
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }

    Surface(
      onClick = {
        val releasesIntent = Intent(
          Intent.ACTION_VIEW,
          Uri.parse("${com.pixelclock.studio.update.GitHubUpdater.REPO_URL}/releases"),
        )
        runCatching { context.startActivity(releasesIntent) }
      },
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Voir toutes les releases sur GitHub",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
        TablerIcon(
          resId = R.drawable.ic_tabler_chevron_right,
          contentDescription = null,
          size = 18.dp,
          tint = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
private fun AboutAndLegalSheet(
  onOpenSection: (StudioSection) -> Unit,
) {
  val context = LocalContext.current
  val (versionName, versionCode) = remember(context) { resolveAppVersionInfo(context) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(26.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_launcher_logo_fg),
          contentDescription = "Logo Pixel Widget",
          modifier = Modifier
            .size(72.dp)
            .clip(RoundedCornerShape(20.dp)),
          contentScale = ContentScale.Crop,
        )
        Text(
          text = "Pixel Widget",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
          Text(
            text = "Version $versionName (build $versionCode)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }
        Text(
          text = "Widgets d'horloge Material Expressive open-source synchronisés avec votre fond d'écran système, les couleurs Monet et la météo en direct.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilledTonalButton(
            onClick = {
              val repoIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(com.pixelclock.studio.update.GitHubUpdater.REPO_URL),
              )
              runCatching { context.startActivity(repoIntent) }
            },
            modifier = Modifier.weight(1f),
          ) {
            Text("Code source", fontWeight = FontWeight.Bold)
          }
          FilledTonalButton(
            onClick = {
              val issueIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("${com.pixelclock.studio.update.GitHubUpdater.REPO_URL}/issues/new"),
              )
              runCatching { context.startActivity(issueIntent) }
            },
            modifier = Modifier.weight(1f),
          ) {
            Text("Signaler un bug", fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // Developer Info Card
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CardTitleWithIcon(
          iconRes = R.drawable.ic_tabler_mail,
          title = "Développeur",
        )
        TechnicalInfoRow(label = "Nom", value = "André Koutomi")
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:andre.koutomi98@gmail.com")
              }
              runCatching { context.startActivity(emailIntent) }
            },
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Email",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "andre.koutomi98@gmail.com",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              val repoIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://github.com/AndreKoutomi"),
              )
              runCatching { context.startActivity(repoIntent) }
            },
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "GitHub",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "@AndreKoutomi",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }

    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      ExpressiveSettingsRow(
        title = "Mentions légales & conditions",
        subtitle = "Éditeur, objet du service et responsabilité",
        leadingIconRes = R.drawable.ic_tabler_file_text,
        position = GroupPosition.TOP,
        onClick = { onOpenSection(StudioSection.LEGAL_TERMS) },
        trailing = {},
      )
      ExpressiveSettingsRow(
        title = "Politique de confidentialité",
        subtitle = "Données locales, localisation météo et vie privée",
        leadingIconRes = R.drawable.ic_tabler_shield_check,
        position = GroupPosition.MIDDLE,
        onClick = { onOpenSection(StudioSection.LEGAL_PRIVACY) },
        trailing = {},
      )
      ExpressiveSettingsRow(
        title = "Licences open source",
        subtitle = "AndroidX, Compose, Tabler Icons, AnimateIcons / Lucide, Google Fonts, Open-Meteo",
        leadingIconRes = R.drawable.ic_tabler_license,
        position = GroupPosition.BOTTOM,
        onClick = { onOpenSection(StudioSection.LEGAL_LICENSES) },
        trailing = {},
      )
    }

    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CardTitleWithIcon(
          iconRes = R.drawable.ic_tabler_device_mobile,
          title = "Informations techniques",
        )
        TechnicalInfoRow(label = "Application", value = "Pixel Widget")
        TechnicalInfoRow(label = "Identifiant", value = context.packageName)
        TechnicalInfoRow(label = "Version", value = "$versionName ($versionCode)")
        TechnicalInfoRow(
          label = "Système",
          value = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        )
        TechnicalInfoRow(label = "Données météo", value = "Open-Meteo API")
      }
    }
  }
}

@Composable
private fun TechnicalInfoRow(
  label: String,
  value: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun LegalDocumentSheet(
  section: StudioSection,
) {
  val blocks = when (section) {
    StudioSection.LEGAL_TERMS -> listOf(
      "Éditeur de l'application" to
        "Pixel Widget est développé et édité par André Koutomi (andre.koutomi98@gmail.com). Application indépendante dédiée à la personnalisation de widgets d'horloge Material Expressive pour Android, non affiliée à Google LLC.",
      "Objet et utilisation" to
        "Pixel Widget permet de configurer et d'afficher des widgets d'horloge, de date et de météo sur l'écran d'accueil de votre appareil. L'utilisateur reste responsable de l'usage conforme de l'application sur son appareil.",
      "Propriété intellectuelle" to
        "Le nom Pixel Widget, l'interface, les mises en page de widgets et les composants visuels propres à l'application sont protégés. Les polices, icônes tierces et bibliothèques restent la propriété de leurs auteurs respectifs.",
      "Données météorologiques & disponibilité" to
        "Les prévisions et conditions météo affichées proviennent du service tiers Open-Meteo et sont fournies à titre indicatif, sans garantie d'exactitude absolue ni de disponibilité continue.",
    )

    StudioSection.LEGAL_PRIVACY -> listOf(
      "Traitement local sur l'appareil" to
        "Vos préférences de widgets (styles, polices, couleurs Monet extraites du fond d'écran, format d'heure, espacements) sont enregistrées exclusivement en local sur votre appareil via SharedPreferences.",
      "Localisation et météo" to
        "Si vous activez la météo en direct, seule la ville sélectionnée ou, avec votre autorisation explicite, les coordonnées approximatives de l'appareil sont envoyées à l'API Open-Meteo pour récupérer la température et la condition météo.",
      "Aucune collecte publicitaire" to
        "Pixel Widget ne contient aucun SDK publicitaire, aucun traceur analytique tiers et ne vend, ne loue ni ne partage vos données personnelles.",
      "Vos droits" to
        "Vous pouvez à tout moment révoquer la permission de localisation dans les paramètres système Android ou réinitialiser vos données en désinstallant l'application ou en effaçant son stockage.",
    )

    else -> listOf(
      "Jetpack Compose, AndroidX & Material 3" to
        "Copyright The Android Open Source Project — Distribué sous licence Apache License 2.0.",
      "Kotlin & Kotlinx Coroutines" to
        "Copyright JetBrains s.r.o. et contributeurs — Distribué sous licence Apache License 2.0.",
      "Tabler Icons" to
        "Copyright Paweł Kuna / Tabler Icons — Distribué sous licence MIT.",
      "AnimateIcons & Lucide" to
        "Icônes météo animées Lucide issues de AnimateIcons (animateicons.in) — Distribué sous licence MIT.",
      "Google Fonts" to
        "Polices typographiques embarquées et téléchargeables — Distribuées sous licences SIL Open Font License 1.1 et Apache License 2.0.",
      "Open-Meteo Weather API" to
        "Données météorologiques fournies par Open-Meteo (open-meteo.com) — Attribution CC BY 4.0.",
    )
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    blocks.forEachIndexed { index, (heading, body) ->
      val position = when {
        blocks.size == 1 -> GroupPosition.SINGLE
        index == 0 -> GroupPosition.TOP
        index == blocks.lastIndex -> GroupPosition.BOTTOM
        else -> GroupPosition.MIDDLE
      }
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = expressiveGroupShape(position),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = heading,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun PresetsGallerySheet(
  currentConfig: ClockWidgetConfig,
  wallpaperAnalysis: WallpaperZoneAnalysis,
  weather: WeatherSnapshot,
  now: ZonedDateTime,
  onSelectPreset: (ClockWidgetConfig) -> Unit,
) {
  val items = remember { CuratedClockPresets.items }
  LazyVerticalGrid(
    columns = GridCells.Fixed(2),
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(items) { entry ->
      val selected = currentConfig.style == entry.config.style &&
        currentConfig.font == entry.config.font &&
        currentConfig.monetGroup == entry.config.monetGroup
      val (presetInteraction, presetScale) = rememberExpressiveInteractionSource(0.94f)
      val cardBg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "presetCardBg",
      )
      Surface(
        onClick = { onSelectPreset(entry.config) },
        interactionSource = presetInteraction,
        modifier = Modifier.graphicsLayer { scaleX = presetScale; scaleY = presetScale },
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        border = if (selected) {
          BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
          null
        },
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(92.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
          ) {
            ClockWidgetPreview(
              config = entry.config,
              width = 148.dp,
              height = 84.dp,
              now = now,
              wallpaperAnalysis = wallpaperAnalysis,
              weather = weather,
            )
          }
          Text(
            text = entry.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = entry.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) {
              MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
          )
        }
      }
    }
  }
}

@Composable
private fun OnboardingOverlay(
  onPlaceWidget: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val powerManager = remember(context) {
    context.getSystemService(Context.POWER_SERVICE) as PowerManager
  }
  val alarmManager = remember(context) {
    context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  }
  var ignoringBatteryOpt by remember {
    mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
  }
  var canExactAlarms by remember {
    mutableStateOf(alarmManager.canScheduleExactAlarms())
  }

  LifecycleResumeEffect(Unit) {
    ignoringBatteryOpt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
    canExactAlarms = alarmManager.canScheduleExactAlarms()
    onPauseOrDispose {}
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.56f))
      .clickable(enabled = false) {},
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp),
      shape = RoundedCornerShape(30.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      tonalElevation = 6.dp,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_launcher_logo_fg),
            contentDescription = null,
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp)),
          )
          Column {
            Text(
              text = stringResource(R.string.onboarding_title),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = stringResource(R.string.onboarding_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Step 1: Place widget
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = stringResource(R.string.onboarding_step1_title),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = stringResource(R.string.onboarding_step1_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
              onClick = onPlaceWidget,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(stringResource(R.string.onboarding_step1_action), fontWeight = FontWeight.Bold)
            }
          }
        }

        // Step 2: Exact alarms + Battery
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = stringResource(R.string.onboarding_step2_title),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = stringResource(R.string.onboarding_step2_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilledTonalButton(
                onClick = {
                  if (!canExactAlarms) {
                    val intent = Intent(
                      Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                      Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                  }
                },
                enabled = !canExactAlarms,
                modifier = Modifier.weight(1f),
              ) {
                Text(
                  text = stringResource(
                    if (canExactAlarms) R.string.onboarding_alarm_ok else R.string.onboarding_alarm_fix
                  ),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  fontWeight = FontWeight.Bold,
                )
              }
              FilledTonalButton(
                onClick = {
                  if (!ignoringBatteryOpt) {
                    val intent = Intent(
                      Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                      Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                  }
                },
                enabled = !ignoringBatteryOpt,
                modifier = Modifier.weight(1f),
              ) {
                Text(
                  text = stringResource(
                    if (ignoringBatteryOpt) R.string.onboarding_battery_ok else R.string.onboarding_battery_fix
                  ),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          FilledTonalButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f),
          ) {
            Text(stringResource(R.string.onboarding_skip), fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = onDismiss,
            modifier = Modifier.weight(1f),
          ) {
            Text(stringResource(R.string.onboarding_done), fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
