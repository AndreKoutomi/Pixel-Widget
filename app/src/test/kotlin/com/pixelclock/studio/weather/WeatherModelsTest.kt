package com.pixelclock.studio.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherModelsTest {

  @Test
  fun fromWmoCode_mapsDayAndNightConditions() {
    assertEquals(WeatherCondition.CLEAR_DAY, WeatherCondition.fromWmoCode(0, isDay = true))
    assertEquals(WeatherCondition.CLEAR_NIGHT, WeatherCondition.fromWmoCode(0, isDay = false))
    assertEquals(WeatherCondition.PARTLY_CLOUDY_DAY, WeatherCondition.fromWmoCode(2, isDay = true))
    assertEquals(WeatherCondition.PARTLY_CLOUDY_NIGHT, WeatherCondition.fromWmoCode(2, isDay = false))
    assertEquals(WeatherCondition.RAIN, WeatherCondition.fromWmoCode(63, isDay = true))
    assertEquals(WeatherCondition.SNOW, WeatherCondition.fromWmoCode(73, isDay = true))
    assertEquals(WeatherCondition.THUNDERSTORM, WeatherCondition.fromWmoCode(95, isDay = true))
  }

  @Test
  fun formattedTemp_convertsCelsiusAndFahrenheit() {
    val snapshot = WeatherSnapshot(temperatureC = 25.0)
    assertEquals("25°", snapshot.formattedTemp(WeatherUnit.CELSIUS))
    assertEquals("25°C", snapshot.formattedTemp(WeatherUnit.CELSIUS, withUnitLetter = true))
    assertEquals("77°", snapshot.formattedTemp(WeatherUnit.FAHRENHEIT))
    assertEquals("77°F", snapshot.formattedTemp(WeatherUnit.FAHRENHEIT, withUnitLetter = true))
  }

  @Test
  fun isStale_respectsThirtyMinuteWindow() {
    val now = 1_000_000_000L
    val fresh = WeatherSnapshot(updatedAtMillis = now - 5 * 60_000L)
    val stale = WeatherSnapshot(updatedAtMillis = now - 45 * 60_000L)
    assertFalse(fresh.isStale(now))
    assertTrue(stale.isStale(now))
  }
}
