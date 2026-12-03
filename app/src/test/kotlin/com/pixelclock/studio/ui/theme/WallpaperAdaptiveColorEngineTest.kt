package com.pixelclock.studio.ui.theme

import com.pixelclock.studio.model.ClockWidgetConfig
import com.pixelclock.studio.model.CuratedClockPresets
import com.pixelclock.studio.model.MonetColorGroup
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperAdaptiveColorEngineTest {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
  }

  @Test
  fun curatedPresets_haveEightUniqueIdsAndValidScales() {
    val items = CuratedClockPresets.items
    assertEquals(8, items.size)
    assertEquals(8, items.map { it.config.id }.distinct().size)
    items.forEach { entry ->
      assertTrue(entry.title.isNotBlank())
      assertTrue(entry.config.sizeScale in 0.5f..2.0f)
    }
  }

  @Test
  fun clockWidgetConfig_jsonRoundTripPreservesAllFields() {
    val original = CuratedClockPresets.items.first().config
    val encoded = json.encodeToString(original)
    val decoded = json.decodeFromString<ClockWidgetConfig>(encoded)
    assertEquals(original, decoded)
  }

  @Test
  fun monetColorGroups_coverAllExpectedThemes() {
    val names = MonetColorGroup.entries.map { it.name }.toSet()
    assertTrue(names.contains("TONAL_SPOT"))
    assertTrue(names.contains("EXPRESSIVE"))
    assertTrue(names.contains("VIBRANT"))
    assertTrue(names.contains("HIGH_CONTRAST"))
    assertEquals(8, MonetColorGroup.entries.size)
  }
}
