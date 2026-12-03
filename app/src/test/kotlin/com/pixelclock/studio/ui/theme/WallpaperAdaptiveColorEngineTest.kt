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

  @Test
  fun sanitized_clampsExtremeAndNonFiniteValues() {
    val unsafe = ClockWidgetConfig(
      id = "   ",
      name = "A".repeat(120),
      sizeScale = 999f,
      dateScale = -10f,
      dateGapScale = Float.NaN,
      digitSpacing = Float.POSITIVE_INFINITY,
      clockOpacity = -1f,
      backgroundOpacity = 5f,
      shadowIntensity = 0f,
    )
    val safe = unsafe.sanitized()
    assertEquals("default", safe.id)
    assertEquals(64, safe.name.length)
    assertEquals(1.8f, safe.sizeScale)
    assertEquals(0.55f, safe.dateScale)
    assertEquals(0.25f, safe.dateGapScale)
    assertEquals(1.0f, safe.digitSpacing)
    assertEquals(0.15f, safe.clockOpacity)
    assertEquals(1.0f, safe.backgroundOpacity)
    assertEquals(0.1f, safe.shadowIntensity)
  }
}
