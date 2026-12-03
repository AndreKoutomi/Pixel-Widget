package com.pixelclock.studio.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object WeatherRepository {

  private val json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
  }

  @Serializable
  private data class GeocodingResponse(
    val results: List<GeocodingEntry>? = null,
  )

  @Serializable
  private data class GeocodingEntry(
    val name: String = "",
    val admin1: String? = null,
    val country: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
  )

  @Serializable
  private data class ForecastResponse(
    val current: CurrentBlock? = null,
    val daily: DailyBlock? = null,
  )

  @Serializable
  private data class CurrentBlock(
    val temperature_2m: Double = 18.0,
    val apparent_temperature: Double? = null,
    val relative_humidity_2m: Int? = null,
    val wind_speed_10m: Double? = null,
    val weather_code: Int = 1,
    val is_day: Int = 1,
  )

  @Serializable
  private data class DailyBlock(
    val temperature_2m_max: List<Double>? = null,
    val temperature_2m_min: List<Double>? = null,
  )

  fun hasNetwork(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  fun hasLocationPermission(context: Context): Boolean {
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
    return coarse == PackageManager.PERMISSION_GRANTED || fine == PackageManager.PERMISSION_GRANTED
  }

  suspend fun searchCities(query: String): List<WeatherCityResult> = withContext(Dispatchers.IO) {
    val trimmed = query.trim()
    if (trimmed.length < 2) return@withContext emptyList()
    val encoded = URLEncoder.encode(trimmed, "UTF-8")
    val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=6&language=fr&format=json"
    val body = httpGet(url) ?: return@withContext emptyList()
    val parsed = runCatching { json.decodeFromString<GeocodingResponse>(body) }.getOrNull()
    parsed?.results.orEmpty().mapNotNull { entry ->
      if (entry.name.isBlank()) return@mapNotNull null
      WeatherCityResult(
        name = entry.name,
        admin1 = entry.admin1,
        country = entry.country,
        latitude = entry.latitude,
        longitude = entry.longitude,
      )
    }
  }

  suspend fun fetchWeatherForCoordinates(
    latitude: Double,
    longitude: Double,
    cityName: String,
    useDeviceLocation: Boolean,
  ): WeatherSnapshot? = withContext(Dispatchers.IO) {
    val latStr = String.format(Locale.US, "%.4f", latitude)
    val lonStr = String.format(Locale.US, "%.4f", longitude)
    val url =
      "https://api.open-meteo.com/v1/forecast?latitude=$latStr&longitude=$lonStr" +
        "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code,is_day" +
        "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
    val body = httpGet(url) ?: return@withContext null
    val parsed = runCatching { json.decodeFromString<ForecastResponse>(body) }.getOrNull() ?: return@withContext null
    val cur = parsed.current ?: return@withContext null
    val tempMax = parsed.daily?.temperature_2m_max?.firstOrNull() ?: (cur.temperature_2m + 3.0)
    val tempMin = parsed.daily?.temperature_2m_min?.firstOrNull() ?: (cur.temperature_2m - 4.0)

    WeatherSnapshot(
      cityName = cityName.ifBlank { "Ma position" },
      latitude = latitude,
      longitude = longitude,
      temperatureC = cur.temperature_2m,
      feelsLikeC = cur.apparent_temperature ?: cur.temperature_2m,
      tempMinC = tempMin,
      tempMaxC = tempMax,
      humidityPercent = cur.relative_humidity_2m ?: 55,
      windSpeedKmh = cur.wind_speed_10m ?: 10.0,
      wmoCode = cur.weather_code,
      isDay = cur.is_day == 1,
      updatedAtMillis = System.currentTimeMillis(),
      useDeviceLocation = useDeviceLocation,
    )
  }

  @SuppressLint("MissingPermission")
  suspend fun fetchWeatherByDeviceLocation(context: Context): WeatherSnapshot? = withContext(Dispatchers.IO) {
    if (!hasLocationPermission(context)) return@withContext null
    val lm = context.getSystemService(LocationManager::class.java) ?: return@withContext null
    val providers = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
      add(LocationManager.NETWORK_PROVIDER)
      add(LocationManager.PASSIVE_PROVIDER)
      add(LocationManager.GPS_PROVIDER)
    }
    var best: Location? = null
    for (provider in providers) {
      val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
      if (loc != null && (best == null || loc.time > best.time)) {
        best = loc
      }
    }
    val loc = best ?: return@withContext null
    val resolvedCity = resolveCityName(context, loc.latitude, loc.longitude) ?: "Position actuelle"
    fetchWeatherForCoordinates(
      latitude = loc.latitude,
      longitude = loc.longitude,
      cityName = resolvedCity,
      useDeviceLocation = true,
    )
  }

  suspend fun refreshSnapshot(
    context: Context,
    current: WeatherSnapshot,
    force: Boolean = false,
  ): WeatherSnapshot? {
    if (!force && !current.isStale()) return current
    if (!hasNetwork(context)) return null
    if (current.useDeviceLocation && hasLocationPermission(context)) {
      fetchWeatherByDeviceLocation(context)?.let { return it }
    }
    return fetchWeatherForCoordinates(
      latitude = current.latitude,
      longitude = current.longitude,
      cityName = current.cityName,
      useDeviceLocation = false,
    )
  }

  private suspend fun resolveCityName(context: Context, lat: Double, lon: Double): String? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.FRENCH)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      suspendCancellableCoroutine { cont ->
        runCatching {
          geocoder.getFromLocation(lat, lon, 1) { addresses ->
            val addr = addresses.firstOrNull()
            val name = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
            if (cont.isActive) cont.resume(name)
          }
        }.onFailure {
          if (cont.isActive) cont.resume(null)
        }
      }
    } else {
      runCatching {
        @Suppress("DEPRECATION")
        val list = geocoder.getFromLocation(lat, lon, 1)
        val addr = list?.firstOrNull()
        addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
      }.getOrNull()
    }
  }

  private fun httpGet(urlString: String): String? {
    return runCatching {
      val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 6500
        readTimeout = 6500
        setRequestProperty("User-Agent", "PixelClockStudio/1.0")
      }
      try {
        if (conn.responseCode in 200..299) {
          conn.inputStream.bufferedReader().use { it.readText() }
        } else {
          null
        }
      } finally {
        conn.disconnect()
      }
    }.getOrNull()
  }
}
