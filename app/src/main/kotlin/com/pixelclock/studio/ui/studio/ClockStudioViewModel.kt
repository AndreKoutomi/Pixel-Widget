package com.pixelclock.studio.ui.studio

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pixelclock.studio.data.ClockConfigRepository
import com.pixelclock.studio.model.AppLanguage
import com.pixelclock.studio.model.AppLocaleHelper
import com.pixelclock.studio.model.ClockAlignment
import com.pixelclock.studio.model.ClockBackgroundStyle
import com.pixelclock.studio.model.ClockColonStyle
import com.pixelclock.studio.model.ClockDateFormat
import com.pixelclock.studio.model.ClockFont
import com.pixelclock.studio.model.ClockOrientation
import com.pixelclock.studio.model.ClockPalette
import com.pixelclock.studio.model.ClockStyle
import com.pixelclock.studio.model.ClockWeight
import com.pixelclock.studio.model.ClockWidgetConfig
import com.pixelclock.studio.model.DefaultClockPresets
import com.pixelclock.studio.model.FontGroup
import com.pixelclock.studio.model.MonetColorGroup
import com.pixelclock.studio.model.WidgetTapAction
import com.pixelclock.studio.ui.theme.MonetAdaptiveSwatch
import com.pixelclock.studio.ui.theme.SystemMonetPalette
import com.pixelclock.studio.ui.theme.WallpaperAdaptiveColorEngine
import com.pixelclock.studio.ui.theme.WallpaperZoneAnalysis
import com.pixelclock.studio.update.GitHubReleaseInfo
import com.pixelclock.studio.update.GitHubUpdater
import com.pixelclock.studio.update.UpdateCheckResult
import com.pixelclock.studio.weather.WeatherCityResult
import com.pixelclock.studio.weather.WeatherRepository
import com.pixelclock.studio.weather.WeatherSnapshot
import com.pixelclock.studio.weather.WeatherUnit
import com.pixelclock.studio.widget.PixelClockCanvasRenderer
import com.pixelclock.studio.widget.PixelClockTickScheduler
import com.pixelclock.studio.widget.PixelClockWidget
import com.pixelclock.studio.widget.PixelClockWidgetReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class StudioSection(val title: String) {
  HUB("Pixel Widget"),
  PRESETS("Préréglages"),
  STYLE("Style d'horloge"),
  FONT("Police et graisse"),
  COLOR("Couleurs Monet"),
  LAYOUT("Disposition et taille"),
  WEATHER("Météo en direct"),
  OPTIONS("Options et système"),
  UPDATES("Mises à jour"),
  ABOUT("À propos"),
  LEGAL_TERMS("Mentions & conditions"),
  LEGAL_PRIVACY("Confidentialité"),
  LEGAL_LICENSES("Licences open source"),
}

enum class FontTarget(val label: String) {
  CLOCK("Heure"),
  DATE("Date"),
}

data class ClockStudioUiState(
  val currentConfig: ClockWidgetConfig = DefaultClockPresets.presets.first(),
  val savedConfig: ClockWidgetConfig = DefaultClockPresets.presets.first(),
  val activeWidgetIds: List<Int> = emptyList(),
  val selectedWidgetId: Int? = null,
  val widgetWidthDp: Int? = null,
  val widgetHeightDp: Int? = null,
  val currentSection: StudioSection = StudioSection.HUB,
  val selectedFontGroup: FontGroup = FontGroup.ALL,
  val fontTarget: FontTarget = FontTarget.CLOCK,
  val wallpaperAnalysis: WallpaperZoneAnalysis? = null,
  val systemMonet: SystemMonetPalette? = null,
  val monetSwatches: List<MonetAdaptiveSwatch> = emptyList(),
  val weather: WeatherSnapshot = WeatherSnapshot(),
  val citySearchResults: List<WeatherCityResult> = emptyList(),
  val isWeatherLoading: Boolean = false,
  val isSearchingCities: Boolean = false,
  val isSaving: Boolean = false,
  val applySuccessTick: Long = 0L,
  val availableUpdate: GitHubReleaseInfo? = null,
  val isCheckingUpdate: Boolean = false,
  val isDownloadingUpdate: Boolean = false,
  val downloadProgress: Float = 0f,
  val updateStatusText: String? = null,
  val showOnboarding: Boolean = false,
  val appLanguage: AppLanguage = AppLanguage.SYSTEM,
  val statusMessage: String? = null,
) {
  val hasUnsavedChanges: Boolean get() = currentConfig != savedConfig
}

class ClockStudioViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = ClockConfigRepository(application.applicationContext)

  private val _uiState = MutableStateFlow(ClockStudioUiState())
  val uiState: StateFlow<ClockStudioUiState> = _uiState.asStateFlow()

  private var initializedFromWidget = false
  private var liveSyncJob: Job? = null
  private var citySearchJob: Job? = null

  init {
    _uiState.update { it.copy(appLanguage = AppLocaleHelper.getSavedLanguage(application.applicationContext)) }
    loadInitialSavedConfig()
    loadAndRefreshWeather()
    checkForAppUpdate(silent = true)
    viewModelScope.launch {
      val done = repository.isOnboardingDone()
      if (!done) {
        _uiState.update { it.copy(showOnboarding = true) }
      }
    }
  }

  fun dismissOnboarding() {
    _uiState.update { it.copy(showOnboarding = false) }
    viewModelScope.launch {
      repository.setOnboardingDone(true)
    }
  }

  fun applyCuratedPreset(preset: ClockWidgetConfig) {
    mutateAndSyncLive { current ->
      preset.copy(
        id = current.id,
        weatherUnit = current.weatherUnit,
        cityLabel = current.cityLabel,
      )
    }
  }

  fun exportCurrentConfigJson(): String {
    return repository.exportConfigJson(_uiState.value.currentConfig)
  }

  fun importConfigJson(rawJson: String): Boolean {
    val parsed = repository.importConfigJson(rawJson)
    return parsed.fold(
      onSuccess = { imported ->
        mutateAndSyncLive(
          statusMessageOnPlaced = "Configuration importée et appliquée",
        ) { current ->
          imported.copy(id = current.id)
        }
        true
      },
      onFailure = {
        _uiState.update { it.copy(statusMessage = "JSON invalide : impossible d'importer") }
        false
      },
    )
  }

  private fun currentVersionName(): String {
    val context = getApplication<Application>().applicationContext
    return runCatching {
      val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
      }
      info.versionName ?: "1.0"
    }.getOrDefault("1.0")
  }

  fun checkForAppUpdate(silent: Boolean = false) {
    if (_uiState.value.isCheckingUpdate) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isCheckingUpdate = true,
          updateStatusText = if (silent) it.updateStatusText else "Recherche de mise à jour sur GitHub…",
        )
      }
      val currentVersion = currentVersionName()
      when (val result = GitHubUpdater.checkForUpdate(currentVersion)) {
        is UpdateCheckResult.UpdateAvailable -> {
          _uiState.update {
            it.copy(
              isCheckingUpdate = false,
              availableUpdate = result.release,
              updateStatusText = "Nouvelle version v${result.release.versionName} disponible",
            )
          }
        }
        is UpdateCheckResult.UpToDate -> {
          _uiState.update {
            it.copy(
              isCheckingUpdate = false,
              availableUpdate = null,
              updateStatusText = if (silent) null else "Vous utilisez déjà la dernière version (v$currentVersion)",
            )
          }
        }
        is UpdateCheckResult.Error -> {
          _uiState.update {
            it.copy(
              isCheckingUpdate = false,
              updateStatusText = if (silent) null else result.message,
            )
          }
        }
      }
    }
  }

  fun downloadAndInstallUpdate() {
    val release = _uiState.value.availableUpdate ?: return
    val apkUrl = release.apkDownloadUrl
    val context = getApplication<Application>().applicationContext
    if (apkUrl.isNullOrBlank()) {
      val browserIntent = android.content.Intent(
        android.content.Intent.ACTION_VIEW,
        android.net.Uri.parse(release.htmlUrl),
      ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
      runCatching { context.startActivity(browserIntent) }
      return
    }
    if (_uiState.value.isDownloadingUpdate) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isDownloadingUpdate = true,
          downloadProgress = 0f,
          updateStatusText = "Téléchargement de v${release.versionName}…",
        )
      }
      val result = GitHubUpdater.downloadApk(context, apkUrl) { progress ->
        _uiState.update { it.copy(downloadProgress = progress) }
      }
      result.onSuccess { apkFile ->
        val launched = GitHubUpdater.launchApkInstaller(context, apkFile)
        _uiState.update {
          it.copy(
            isDownloadingUpdate = false,
            downloadProgress = if (launched) 1f else 0f,
            updateStatusText = if (launched) {
              "Téléchargement terminé, installation…"
            } else {
              "Signature de l'APK invalide : mise à jour annulée"
            },
          )
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isDownloadingUpdate = false,
            updateStatusText = err.localizedMessage ?: "Échec du téléchargement",
          )
        }
      }
    }
  }

  private fun getPlacedWidgetIds(): IntArray {
    val context = getApplication<Application>().applicationContext
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, PixelClockWidgetReceiver::class.java)
    return appWidgetManager.getAppWidgetIds(provider)
  }

  private data class MonetSnapshot(
    val analysis: WallpaperZoneAnalysis,
    val monet: SystemMonetPalette,
    val swatches: List<MonetAdaptiveSwatch>,
    val widgetWidthDp: Int?,
    val widgetHeightDp: Int?,
  )

  private suspend fun analyzeWallpaperForWidget(widgetId: Int?): MonetSnapshot =
    withContext(Dispatchers.Default) {
      val context = getApplication<Application>().applicationContext
      val (wDp, hDp) = if (widgetId != null) {
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        PixelClockWidget.resolveWidgetSizeDp(context, options)
      } else {
        null to null
      }
      val analysis = if (wDp != null && hDp != null) {
        WallpaperAdaptiveColorEngine.analyzeWidgetZone(context, wDp, hDp)
      } else {
        WallpaperAdaptiveColorEngine.analyzeWidgetZone(context)
      }
      val monet = WallpaperAdaptiveColorEngine.readSystemMonetPalette(context)
      val swatches = WallpaperAdaptiveColorEngine.buildAdaptiveMonetGroups(
        context = context,
        analysis = analysis,
        monet = monet,
        highContrastLightBackdrop = _uiState.value.currentConfig.highContrastLightBackdrop,
      )
      MonetSnapshot(analysis, monet, swatches, wDp, hDp)
    }

  private fun loadInitialSavedConfig() {
    viewModelScope.launch {
      val placedIds = getPlacedWidgetIds().toList()
      val targetId = placedIds.firstOrNull()
      val snapshot = analyzeWallpaperForWidget(targetId)
      if (initializedFromWidget) {
        _uiState.update {
          it.copy(
            activeWidgetIds = placedIds,
            widgetWidthDp = snapshot.widgetWidthDp,
            widgetHeightDp = snapshot.widgetHeightDp,
            wallpaperAnalysis = snapshot.analysis,
            systemMonet = snapshot.monet,
            monetSwatches = snapshot.swatches,
          )
        }
        return@launch
      }
      val config = if (targetId != null) {
        repository.getWidgetConfig(targetId)
      } else {
        repository.getPendingPinConfig()
      }
      _uiState.update {
        it.copy(
          currentConfig = config,
          savedConfig = config,
          activeWidgetIds = placedIds,
          selectedWidgetId = targetId,
          widgetWidthDp = snapshot.widgetWidthDp,
          widgetHeightDp = snapshot.widgetHeightDp,
          wallpaperAnalysis = snapshot.analysis,
          systemMonet = snapshot.monet,
          monetSwatches = snapshot.swatches,
        )
      }
    }
  }

  fun syncPlacedWidgets(configuringWidgetId: Int?) {
    viewModelScope.launch {
      val placedIds = getPlacedWidgetIds().toList()
      val currentSelection = _uiState.value.selectedWidgetId
      val validSelection = when {
        configuringWidgetId != null -> configuringWidgetId
        currentSelection != null && currentSelection in placedIds -> currentSelection
        currentSelection == null && placedIds.size == 1 -> placedIds.first()
        else -> placedIds.firstOrNull()
      }
      val snapshot = analyzeWallpaperForWidget(validSelection)
      _uiState.update { state ->
        state.copy(
          activeWidgetIds = placedIds,
          selectedWidgetId = validSelection,
          widgetWidthDp = snapshot.widgetWidthDp,
          widgetHeightDp = snapshot.widgetHeightDp,
          wallpaperAnalysis = snapshot.analysis,
          systemMonet = snapshot.monet,
          monetSwatches = snapshot.swatches,
        )
      }
    }
  }

  fun refreshSystemMonet(showToast: Boolean = true) {
    viewModelScope.launch {
      val context = getApplication<Application>().applicationContext
      val state = _uiState.value
      val snapshot = analyzeWallpaperForWidget(state.selectedWidgetId ?: state.activeWidgetIds.firstOrNull())
      _uiState.update {
        it.copy(
          widgetWidthDp = snapshot.widgetWidthDp,
          widgetHeightDp = snapshot.widgetHeightDp,
          wallpaperAnalysis = snapshot.analysis,
          systemMonet = snapshot.monet,
          monetSwatches = snapshot.swatches,
          statusMessage = if (showToast) "Palette Monet synchronisée avec le fond d'écran actif" else it.statusMessage,
        )
      }
      PixelClockWidget.refreshAllWidgets(context)
    }
  }

  fun selectActiveWidget(appWidgetId: Int?) {
    viewModelScope.launch {
      val placedIds = getPlacedWidgetIds().toList()
      val config = if (appWidgetId != null && appWidgetId in placedIds) {
        repository.getWidgetConfig(appWidgetId)
      } else if (placedIds.isNotEmpty()) {
        repository.getWidgetConfig(placedIds.first())
      } else {
        repository.getPendingPinConfig()
      }
      val snapshot = analyzeWallpaperForWidget(appWidgetId ?: placedIds.firstOrNull())
      _uiState.update {
        it.copy(
          currentConfig = config,
          savedConfig = config,
          activeWidgetIds = placedIds,
          selectedWidgetId = appWidgetId,
          widgetWidthDp = snapshot.widgetWidthDp,
          widgetHeightDp = snapshot.widgetHeightDp,
          wallpaperAnalysis = snapshot.analysis,
          systemMonet = snapshot.monet,
          monetSwatches = snapshot.swatches,
        )
      }
    }
  }

  fun loadWidgetConfigForEditing(appWidgetId: Int) {
    initializedFromWidget = true
    viewModelScope.launch {
      val placedIds = getPlacedWidgetIds().toList()
      val config = repository.getWidgetConfig(appWidgetId)
      val snapshot = analyzeWallpaperForWidget(appWidgetId)
      _uiState.update {
        it.copy(
          currentConfig = config,
          savedConfig = config,
          activeWidgetIds = placedIds,
          selectedWidgetId = appWidgetId,
          widgetWidthDp = snapshot.widgetWidthDp,
          widgetHeightDp = snapshot.widgetHeightDp,
          wallpaperAnalysis = snapshot.analysis,
          systemMonet = snapshot.monet,
          monetSwatches = snapshot.swatches,
        )
      }
    }
  }

  fun openSection(section: StudioSection) {
    _uiState.update {
      it.copy(
        currentSection = section,
        fontTarget = if (section == StudioSection.FONT) FontTarget.CLOCK else it.fontTarget,
      )
    }
  }

  fun openDateFontPicker() {
    _uiState.update {
      it.copy(
        currentSection = StudioSection.FONT,
        fontTarget = FontTarget.DATE,
      )
    }
  }

  fun selectFontTarget(target: FontTarget) {
    _uiState.update { it.copy(fontTarget = target) }
  }

  fun navigateBack() {
    _uiState.update { state ->
      val next = when (state.currentSection) {
        StudioSection.LEGAL_TERMS,
        StudioSection.LEGAL_PRIVACY,
        StudioSection.LEGAL_LICENSES -> StudioSection.ABOUT
        else -> StudioSection.HUB
      }
      state.copy(currentSection = next)
    }
  }

  fun selectFontGroup(group: FontGroup) {
    _uiState.update { it.copy(selectedFontGroup = group) }
  }

  private fun mutateAndSyncLive(
    debounceMs: Long = 0L,
    statusMessageOnPlaced: String? = null,
    transform: (ClockWidgetConfig) -> ClockWidgetConfig,
  ) {
    val updated = transform(_uiState.value.currentConfig)
    _uiState.update { it.copy(currentConfig = updated) }

    liveSyncJob?.cancel()
    liveSyncJob = viewModelScope.launch {
      if (debounceMs > 0L) delay(debounceMs)
      val context = getApplication<Application>().applicationContext
      val existingIds = getPlacedWidgetIds()
      withContext(NonCancellable) {
        if (existingIds.isEmpty()) {
          repository.savePendingPinConfig(updated)
        } else {
          val targetId = _uiState.value.selectedWidgetId?.takeIf { it in existingIds }
          if (targetId != null) {
            repository.saveWidgetConfig(targetId, updated)
            PixelClockWidget.refreshWidget(context, targetId)
          } else {
            repository.saveAllWidgetConfigs(existingIds, updated)
            PixelClockWidget.refreshAllWidgets(context)
          }
          PixelClockTickScheduler.scheduleNextMinuteTick(context)
        }
      }
      _uiState.update { state ->
        state.copy(
          savedConfig = if (state.currentConfig == updated) updated else state.savedConfig,
          activeWidgetIds = existingIds.toList(),
          statusMessage = if (statusMessageOnPlaced != null && existingIds.isNotEmpty()) {
            statusMessageOnPlaced
          } else {
            state.statusMessage
          },
        )
      }
    }
  }

  fun updateStyle(style: ClockStyle) {
    mutateAndSyncLive { cfg ->
      cfg.copy(
        style = style,
        font = style.defaultFont,
        weight = style.defaultWeight,
        fontWeightAxis = style.defaultWeight.wghtAxis,
        showDate = style.defaultShowDate,
        orientation = style.defaultOrientation,
        showWeather = if (style.hasBuiltInWeather) true else cfg.showWeather,
        backgroundStyle = if (style.hasBuiltInWeather) ClockBackgroundStyle.NONE else cfg.backgroundStyle,
      )
    }
  }

  fun updateFont(font: ClockFont) {
    mutateAndSyncLive { it.copy(font = font) }
  }

  fun updateDateFont(font: ClockFont?) {
    mutateAndSyncLive { it.copy(dateFont = font) }
  }

  fun selectMonetGroup(group: MonetColorGroup) {
    mutateAndSyncLive {
      it.copy(monetGroup = group, palette = ClockPalette.DYNAMIC_PIXEL)
    }
  }

  fun updateOrientation(orientation: ClockOrientation) {
    mutateAndSyncLive { it.copy(orientation = orientation) }
  }

  fun updateClockOpacity(opacity: Float) {
    mutateAndSyncLive(debounceMs = 90L) {
      it.copy(clockOpacity = opacity.coerceIn(0.35f, 1.0f))
    }
  }

  fun updateHighContrastLightBackdrop(enabled: Boolean) {
    val context = getApplication<Application>().applicationContext
    mutateAndSyncLive {
      it.copy(highContrastLightBackdrop = enabled)
    }
    val state = _uiState.value
    val analysis = state.wallpaperAnalysis
    val monet = state.systemMonet
    if (analysis != null && monet != null) {
      val updatedSwatches = WallpaperAdaptiveColorEngine.buildAdaptiveMonetGroups(
        context = context,
        analysis = analysis,
        monet = monet,
        highContrastLightBackdrop = enabled,
      )
      _uiState.update { it.copy(monetSwatches = updatedSwatches) }
    }
  }

  fun updateShadowIntensity(intensity: Float) {
    mutateAndSyncLive(debounceMs = 90L) {
      it.copy(shadowIntensity = intensity.coerceIn(0.10f, 1.0f))
    }
  }

  fun updateDigitSpacing(spacing: Float) {
    mutateAndSyncLive(debounceMs = 90L) {
      it.copy(digitSpacing = spacing.coerceIn(0.70f, 1.40f))
    }
  }

  fun updateDateFormat(format: ClockDateFormat) {
    mutateAndSyncLive { it.copy(dateFormat = format) }
  }

  fun updateBackgroundStyle(style: ClockBackgroundStyle) {
    mutateAndSyncLive { it.copy(backgroundStyle = style) }
  }

  fun updateBackgroundOpacity(opacity: Float) {
    mutateAndSyncLive(debounceMs = 90L) {
      it.copy(backgroundOpacity = opacity.coerceIn(0.10f, 0.85f))
    }
  }

  fun updateAlignment(alignment: ClockAlignment) {
    mutateAndSyncLive { it.copy(alignment = alignment) }
  }

  fun updateColonStyle(colonStyle: ClockColonStyle) {
    mutateAndSyncLive { it.copy(colonStyle = colonStyle) }
  }

  fun updateTapAction(tapAction: WidgetTapAction) {
    mutateAndSyncLive { it.copy(tapAction = tapAction) }
  }

  fun updateAppLanguage(language: AppLanguage) {
    val context = getApplication<Application>().applicationContext
    AppLocaleHelper.setAppLanguage(context, language)
    _uiState.update { it.copy(appLanguage = language) }
    viewModelScope.launch {
      PixelClockWidget.refreshAllWidgets(context)
    }
  }

  fun updateWeight(weight: ClockWeight) {
    mutateAndSyncLive { it.copy(weight = weight, fontWeightAxis = weight.wghtAxis) }
  }

  fun updateFontWeightAxis(axis: Int) {
    val clamped = axis.coerceIn(100, 900)
    mutateAndSyncLive(debounceMs = 60L) {
      it.copy(
        fontWeightAxis = clamped,
        weight = ClockWeight.fromAxis(clamped),
      )
    }
  }

  fun updateDateFontWeightAxis(axis: Int) {
    val clamped = axis.coerceIn(100, 900)
    mutateAndSyncLive(debounceMs = 60L) {
      it.copy(dateFontWeightAxis = clamped)
    }
  }

  fun updateUse24Hour(use24Hour: Boolean) {
    mutateAndSyncLive { it.copy(use24Hour = use24Hour) }
  }

  fun updateShowDate(showDate: Boolean) {
    mutateAndSyncLive { it.copy(showDate = showDate) }
  }

  fun updateShowSeconds(showSeconds: Boolean) {
    mutateAndSyncLive { it.copy(showSeconds = showSeconds) }
  }

  fun updateDropShadow(dropShadow: Boolean) {
    mutateAndSyncLive { it.copy(dropShadow = dropShadow) }
  }

  fun updateSizeScale(scale: Float) {
    mutateAndSyncLive(debounceMs = 90L) {
      it.copy(
        sizeScale = scale.coerceIn(
          PixelClockCanvasRenderer.MIN_CLOCK_SCALE,
          PixelClockCanvasRenderer.MAX_CLOCK_SCALE,
        ),
      )
    }
  }

  fun updateDateScale(scale: Float) {
    mutateAndSyncLive(debounceMs = 90L) {
      it.copy(dateScale = scale.coerceIn(0.60f, 1.80f))
    }
  }

  fun updateDateGapScale(scale: Float) {
    mutateAndSyncLive(debounceMs = 90L) {
      it.copy(
        dateGapScale = scale.coerceIn(
          PixelClockCanvasRenderer.MIN_DATE_GAP_SCALE,
          PixelClockCanvasRenderer.MAX_DATE_GAP_SCALE,
        ),
      )
    }
  }

  fun updateShowWeather(show: Boolean) {
    mutateAndSyncLive { it.copy(showWeather = show) }
    if (show && _uiState.value.weather.isStale()) {
      refreshLiveWeather(force = true, showToast = false)
    }
  }

  fun updateWeatherUnit(unit: WeatherUnit) {
    mutateAndSyncLive { it.copy(weatherUnit = unit) }
  }

  fun updateWeatherIconShadow(enabled: Boolean) {
    mutateAndSyncLive { it.copy(weatherIconShadow = enabled) }
  }

  fun updateShowWeatherCity(showCity: Boolean) {
    mutateAndSyncLive { it.copy(showWeatherCity = showCity) }
  }

  private fun loadAndRefreshWeather() {
    viewModelScope.launch {
      val context = getApplication<Application>().applicationContext
      val cached = repository.getWeatherSnapshot()
      _uiState.update { it.copy(weather = cached) }
      if (cached.isStale()) {
        val fresh = WeatherRepository.refreshSnapshot(context, cached, force = false)
        if (fresh != null && fresh != cached) {
          repository.saveWeatherSnapshot(fresh)
          _uiState.update { it.copy(weather = fresh) }
          PixelClockWidget.refreshAllWidgets(context)
        }
      }
    }
  }

  fun refreshLiveWeather(force: Boolean = true, showToast: Boolean = true) {
    viewModelScope.launch {
      val context = getApplication<Application>().applicationContext
      _uiState.update { it.copy(isWeatherLoading = true) }
      val current = _uiState.value.weather
      val fresh = WeatherRepository.refreshSnapshot(context, current, force = force)
      if (fresh != null) {
        repository.saveWeatherSnapshot(fresh)
        PixelClockWidget.refreshAllWidgets(context)
        _uiState.update {
          it.copy(
            weather = fresh,
            isWeatherLoading = false,
            statusMessage = if (showToast) {
              "Météo actualisée (${fresh.cityName} : ${fresh.formattedTemp(it.currentConfig.weatherUnit, withUnitLetter = true)})"
            } else {
              it.statusMessage
            },
          )
        }
      } else {
        _uiState.update {
          it.copy(
            isWeatherLoading = false,
            statusMessage = if (showToast) "Impossible de joindre le service météo pour le moment" else it.statusMessage,
          )
        }
      }
    }
  }

  fun searchWeatherCities(query: String) {
    citySearchJob?.cancel()
    if (query.trim().length < 2) {
      _uiState.update { it.copy(citySearchResults = emptyList(), isSearchingCities = false) }
      return
    }
    citySearchJob = viewModelScope.launch {
      _uiState.update { it.copy(isSearchingCities = true) }
      delay(280L)
      val results = WeatherRepository.searchCities(query)
      _uiState.update { it.copy(citySearchResults = results, isSearchingCities = false) }
    }
  }

  fun selectWeatherCity(city: WeatherCityResult) {
    viewModelScope.launch {
      val context = getApplication<Application>().applicationContext
      _uiState.update { it.copy(isWeatherLoading = true, citySearchResults = emptyList()) }
      val fresh = WeatherRepository.fetchWeatherForCoordinates(
        latitude = city.latitude,
        longitude = city.longitude,
        cityName = city.name,
        useDeviceLocation = false,
      )
      if (fresh != null) {
        repository.saveWeatherSnapshot(fresh)
        PixelClockWidget.refreshAllWidgets(context)
        _uiState.update {
          it.copy(
            weather = fresh,
            isWeatherLoading = false,
            statusMessage = "Ville définie : ${fresh.cityName} (${fresh.formattedTemp(it.currentConfig.weatherUnit, withUnitLetter = true)})",
          )
        }
      } else {
        _uiState.update {
          it.copy(
            isWeatherLoading = false,
            statusMessage = "Météo indisponible pour ${city.name}",
          )
        }
      }
    }
  }

  fun refreshWeatherFromDeviceLocation() {
    viewModelScope.launch {
      val context = getApplication<Application>().applicationContext
      _uiState.update { it.copy(isWeatherLoading = true) }
      val fresh = WeatherRepository.fetchWeatherByDeviceLocation(context)
      if (fresh != null) {
        repository.saveWeatherSnapshot(fresh)
        PixelClockWidget.refreshAllWidgets(context)
        _uiState.update {
          it.copy(
            weather = fresh,
            isWeatherLoading = false,
            citySearchResults = emptyList(),
            statusMessage = "Météo locale : ${fresh.cityName} (${fresh.formattedTemp(it.currentConfig.weatherUnit, withUnitLetter = true)})",
          )
        }
      } else {
        _uiState.update {
          it.copy(
            isWeatherLoading = false,
            statusMessage = "Position indisponible — recherchez votre ville ci-dessous",
          )
        }
      }
    }
  }

  fun updateCityLabel(city: String) {
    mutateAndSyncLive(debounceMs = 150L) { it.copy(cityLabel = city) }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  /**
   * Reliable atomic save & refresh flow:
   * - Updates the selected placed widget (or all widgets when "Tous" is chosen).
   * - Persists atomically under NonCancellable so navigating away never drops writes.
   * - If no widget is placed yet, saves the config and opens the launcher pin dialog.
   */
  fun applyOrPinWidget() {
    viewModelScope.launch {
      _uiState.update { it.copy(isSaving = true) }
      val context = getApplication<Application>().applicationContext
      val state = _uiState.value
      val config = state.currentConfig
      val existingIds = getPlacedWidgetIds()

      try {
        if (existingIds.isEmpty()) {
          withContext(NonCancellable) {
            repository.savePendingPinConfig(config)
          }
          _uiState.update {
            it.copy(
              savedConfig = config,
              activeWidgetIds = emptyList(),
              isSaving = false,
            )
          }
          pinNewWidgetInternal()
        } else {
          val targetId = state.selectedWidgetId?.takeIf { it in existingIds }
          withContext(NonCancellable) {
            if (targetId != null) {
              repository.saveWidgetConfig(targetId, config)
              PixelClockWidget.refreshWidget(context, targetId)
            } else {
              repository.saveAllWidgetConfigs(existingIds, config)
              PixelClockWidget.refreshAllWidgets(context)
            }
            PixelClockTickScheduler.scheduleNextMinuteTick(context)
          }
          _uiState.update {
            it.copy(
              savedConfig = config,
              activeWidgetIds = existingIds.toList(),
              isSaving = false,
              applySuccessTick = it.applySuccessTick + 1L,
            )
          }
        }
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            isSaving = false,
            statusMessage = "Erreur lors de l'enregistrement : ${t.localizedMessage ?: "réessayez"}",
          )
        }
      }
    }
  }

  fun pinNewWidget() {
    viewModelScope.launch {
      val config = _uiState.value.currentConfig
      withContext(NonCancellable) {
        repository.savePendingPinConfig(config)
      }
      _uiState.update { it.copy(savedConfig = config) }
      pinNewWidgetInternal()
    }
  }

  private fun pinNewWidgetInternal() {
    val context = getApplication<Application>().applicationContext
    PixelClockTickScheduler.scheduleNextMinuteTick(context)
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, PixelClockWidgetReceiver::class.java)

    if (appWidgetManager.isRequestPinAppWidgetSupported) {
      appWidgetManager.requestPinAppWidget(provider, null, null)
    } else {
      _uiState.update {
        it.copy(statusMessage = "Appui long sur l'écran d'accueil → Widgets → Pixel Widget")
      }
    }
  }

  fun applyConfigToWidget(appWidgetId: Int, onApplied: () -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(isSaving = true) }
      val context = getApplication<Application>().applicationContext
      val config = _uiState.value.currentConfig
      withContext(NonCancellable) {
        repository.saveWidgetConfig(appWidgetId, config)
        PixelClockWidget.refreshWidget(context, appWidgetId)
        PixelClockTickScheduler.scheduleNextMinuteTick(context)
      }
      _uiState.update { it.copy(savedConfig = config, isSaving = false) }
      onApplied()
    }
  }
}
