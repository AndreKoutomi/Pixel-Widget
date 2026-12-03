package com.pixelclock.studio.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pixelclock.studio.model.ClockWidgetConfig
import com.pixelclock.studio.model.DefaultClockPresets
import com.pixelclock.studio.weather.WeatherSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.clockDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "pixel_clock_studio_prefs"
)

class ClockConfigRepository(private val context: Context) {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
  }

  private val savedPresetsKey = stringPreferencesKey("saved_presets_json")
  private val pendingPinConfigKey = stringPreferencesKey("pending_pin_config_json")
  private val weatherSnapshotKey = stringPreferencesKey("weather_snapshot_json")
  private val onboardingDoneKey = booleanPreferencesKey("onboarding_done")

  private val prettyJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
    prettyPrint = true
  }

  private fun widgetKey(appWidgetId: Int) = stringPreferencesKey("widget_config_$appWidgetId")

  val weatherSnapshotFlow: Flow<WeatherSnapshot> = context.clockDataStore.data.map { prefs ->
    val raw = prefs[weatherSnapshotKey]
    if (raw.isNullOrBlank()) {
      WeatherSnapshot()
    } else {
      runCatching { json.decodeFromString<WeatherSnapshot>(raw) }
        .getOrDefault(WeatherSnapshot())
    }
  }

  suspend fun getWeatherSnapshot(): WeatherSnapshot {
    val prefs = context.clockDataStore.data.first()
    val raw = prefs[weatherSnapshotKey]
    return raw?.let { runCatching { json.decodeFromString<WeatherSnapshot>(it) }.getOrNull() }
      ?: WeatherSnapshot()
  }

  suspend fun saveWeatherSnapshot(snapshot: WeatherSnapshot) {
    context.clockDataStore.edit { prefs ->
      prefs[weatherSnapshotKey] = json.encodeToString(snapshot)
    }
  }

  val savedPresetsFlow: Flow<List<ClockWidgetConfig>> = context.clockDataStore.data.map { prefs ->
    val raw = prefs[savedPresetsKey]
    if (raw.isNullOrBlank()) {
      DefaultClockPresets.presets
    } else {
      runCatching { json.decodeFromString<List<ClockWidgetConfig>>(raw) }
        .getOrDefault(DefaultClockPresets.presets)
    }
  }

  suspend fun savePreset(config: ClockWidgetConfig) {
    context.clockDataStore.edit { prefs ->
      val current = prefs[savedPresetsKey]?.let {
        runCatching { json.decodeFromString<List<ClockWidgetConfig>>(it) }.getOrNull()
      } ?: DefaultClockPresets.presets

      val updated = current.toMutableList().apply {
        val index = indexOfFirst { it.id == config.id }
        if (index >= 0) {
          this[index] = config
        } else {
          add(0, config)
        }
      }
      prefs[savedPresetsKey] = json.encodeToString(updated)
    }
  }

  suspend fun deletePreset(presetId: String) {
    context.clockDataStore.edit { prefs ->
      val current = prefs[savedPresetsKey]?.let {
        runCatching { json.decodeFromString<List<ClockWidgetConfig>>(it) }.getOrNull()
      } ?: DefaultClockPresets.presets
      val updated = current.filterNot { it.id == presetId }
      if (updated.isNotEmpty()) {
        prefs[savedPresetsKey] = json.encodeToString(updated)
      }
    }
  }

  suspend fun savePendingPinConfig(config: ClockWidgetConfig) {
    context.clockDataStore.edit { prefs ->
      prefs[pendingPinConfigKey] = json.encodeToString(config)
    }
  }

  suspend fun getPendingPinConfig(): ClockWidgetConfig {
    val prefs = context.clockDataStore.data.first()
    val raw = prefs[pendingPinConfigKey]
    return raw?.let { runCatching { json.decodeFromString<ClockWidgetConfig>(it) }.getOrNull() }
      ?: DefaultClockPresets.presets.first()
  }

  suspend fun saveWidgetConfig(appWidgetId: Int, config: ClockWidgetConfig) {
    context.clockDataStore.edit { prefs ->
      val encoded = json.encodeToString(config)
      prefs[widgetKey(appWidgetId)] = encoded
      prefs[pendingPinConfigKey] = encoded
    }
  }

  suspend fun saveAllWidgetConfigs(appWidgetIds: IntArray, config: ClockWidgetConfig) {
    context.clockDataStore.edit { prefs ->
      val encoded = json.encodeToString(config)
      prefs[pendingPinConfigKey] = encoded
      for (id in appWidgetIds) {
        prefs[widgetKey(id)] = encoded
      }
    }
  }

  suspend fun getWidgetConfig(appWidgetId: Int): ClockWidgetConfig {
    val prefs = context.clockDataStore.data.first()
    val raw = prefs[widgetKey(appWidgetId)]
    if (raw != null) {
      runCatching { json.decodeFromString<ClockWidgetConfig>(raw) }.getOrNull()?.let { return it }
    }
    val pending = getPendingPinConfig()
    if (appWidgetId > 0) {
      saveWidgetConfig(appWidgetId, pending)
    }
    return pending
  }

  suspend fun removeWidgetConfig(appWidgetId: Int) {
    context.clockDataStore.edit { prefs ->
      prefs.remove(widgetKey(appWidgetId))
    }
  }

  suspend fun isOnboardingDone(): Boolean {
    val prefs = context.clockDataStore.data.first()
    return prefs[onboardingDoneKey] == true
  }

  suspend fun setOnboardingDone(done: Boolean) {
    context.clockDataStore.edit { prefs ->
      prefs[onboardingDoneKey] = done
    }
  }

  fun exportConfigJson(config: ClockWidgetConfig): String {
    return prettyJson.encodeToString(config)
  }

  fun importConfigJson(raw: String): Result<ClockWidgetConfig> {
    return runCatching {
      require(raw.length <= 64 * 1024) { "Fichier JSON trop volumineux" }
      json.decodeFromString<ClockWidgetConfig>(raw.trim()).sanitized()
    }
  }
}
