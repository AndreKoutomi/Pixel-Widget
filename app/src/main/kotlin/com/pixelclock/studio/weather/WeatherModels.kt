package com.pixelclock.studio.weather

import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

@Serializable
enum class WeatherUnit(val symbol: String, val label: String) {
  CELSIUS("°C", "Celsius (°C)"),
  FAHRENHEIT("°F", "Fahrenheit (°F)"),
}

@Serializable
enum class WeatherCondition(val label: String) {
  CLEAR_DAY("Ensoleillé"),
  CLEAR_NIGHT("Nuit claire"),
  PARTLY_CLOUDY_DAY("Éclaircies"),
  PARTLY_CLOUDY_NIGHT("Nuit voilée"),
  CLOUDY("Nuageux"),
  FOG("Brouillard"),
  DRIZZLE("Bruine"),
  RAIN("Pluie"),
  HEAVY_RAIN("Forte pluie"),
  SNOW("Neige"),
  THUNDERSTORM("Orage");

  fun localizedLabel(locale: Locale): String = when (locale.language.lowercase()) {
    "en" -> when (this) {
      CLEAR_DAY -> "Sunny"
      CLEAR_NIGHT -> "Clear night"
      PARTLY_CLOUDY_DAY -> "Partly cloudy"
      PARTLY_CLOUDY_NIGHT -> "Partly cloudy"
      CLOUDY -> "Cloudy"
      FOG -> "Foggy"
      DRIZZLE -> "Drizzle"
      RAIN -> "Rain"
      HEAVY_RAIN -> "Heavy rain"
      SNOW -> "Snow"
      THUNDERSTORM -> "Thunderstorm"
    }
    "es" -> when (this) {
      CLEAR_DAY -> "Soleado"
      CLEAR_NIGHT -> "Noche despejada"
      PARTLY_CLOUDY_DAY -> "Parcialmente nublado"
      PARTLY_CLOUDY_NIGHT -> "Noche velada"
      CLOUDY -> "Nublado"
      FOG -> "Niebla"
      DRIZZLE -> "Llovizna"
      RAIN -> "Lluvia"
      HEAVY_RAIN -> "Lluvia fuerte"
      SNOW -> "Nieve"
      THUNDERSTORM -> "Tormenta"
    }
    "de" -> when (this) {
      CLEAR_DAY -> "Sonnig"
      CLEAR_NIGHT -> "Klare Nacht"
      PARTLY_CLOUDY_DAY -> "Heiter"
      PARTLY_CLOUDY_NIGHT -> "Leicht bewölkt"
      CLOUDY -> "Bewölkt"
      FOG -> "Nebel"
      DRIZZLE -> "Nieselregen"
      RAIN -> "Regen"
      HEAVY_RAIN -> "Starkregen"
      SNOW -> "Schnee"
      THUNDERSTORM -> "Gewitter"
    }
    else -> label
  }

  companion object {
    fun fromWmoCode(code: Int, isDay: Boolean): WeatherCondition = when (code) {
      0 -> if (isDay) CLEAR_DAY else CLEAR_NIGHT
      1, 2 -> if (isDay) PARTLY_CLOUDY_DAY else PARTLY_CLOUDY_NIGHT
      3 -> CLOUDY
      45, 48 -> FOG
      51, 53, 55, 56, 57 -> DRIZZLE
      61, 63, 80, 81 -> RAIN
      65, 66, 67, 82 -> HEAVY_RAIN
      71, 73, 75, 77, 85, 86 -> SNOW
      95, 96, 99 -> THUNDERSTORM
      else -> if (isDay) PARTLY_CLOUDY_DAY else PARTLY_CLOUDY_NIGHT
    }
  }
}

@Serializable
data class WeatherCityResult(
  val name: String,
  val admin1: String? = null,
  val country: String? = null,
  val latitude: Double,
  val longitude: Double,
) {
  val displaySubtitle: String
    get() = listOfNotNull(admin1?.takeIf { it.isNotBlank() && it != name }, country?.takeIf { it.isNotBlank() })
      .joinToString(", ")
}

@Serializable
data class WeatherSnapshot(
  val cityName: String = "Paris",
  val latitude: Double = 48.8566,
  val longitude: Double = 2.3522,
  val temperatureC: Double = 18.0,
  val feelsLikeC: Double = 17.0,
  val tempMinC: Double = 13.0,
  val tempMaxC: Double = 20.0,
  val humidityPercent: Int = 55,
  val windSpeedKmh: Double = 12.0,
  val wmoCode: Int = 1,
  val isDay: Boolean = true,
  val updatedAtMillis: Long = 0L,
  val useDeviceLocation: Boolean = false,
) {
  val condition: WeatherCondition
    get() = WeatherCondition.fromWmoCode(wmoCode, isDay)

  private fun convert(celsius: Double, unit: WeatherUnit): Int = when (unit) {
    WeatherUnit.CELSIUS -> celsius.roundToInt()
    WeatherUnit.FAHRENHEIT -> (celsius * 9.0 / 5.0 + 32.0).roundToInt()
  }

  fun formattedTemp(unit: WeatherUnit, withUnitLetter: Boolean = false): String {
    val value = convert(temperatureC, unit)
    return if (withUnitLetter) "$value${unit.symbol}" else "$value°"
  }

  fun formattedFeelsLike(unit: WeatherUnit): String = "${convert(feelsLikeC, unit)}°"

  fun formattedMinMax(unit: WeatherUnit): String =
    "${convert(tempMaxC, unit)}° / ${convert(tempMinC, unit)}°"

  fun isStale(nowMillis: Long = System.currentTimeMillis()): Boolean =
    updatedAtMillis <= 0L || (nowMillis - updatedAtMillis) > 25 * 60_000L
}
