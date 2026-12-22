package de.chrgroth.familywall.domain.weather

import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class WeatherCache(
  private val ttl: Duration = DEFAULT_TTL,
  private val clock: Clock = Clock.systemUTC(),
) {
  private data class CacheEntry(
    val forecast: WeatherForecast,
    val expiresAt: Instant,
  )

  private val entries = ConcurrentHashMap<String, CacheEntry>()

  fun get(latitude: Double, longitude: Double): WeatherForecast? {
    val key = keyFor(latitude, longitude)
    val entry = entries[key] ?: return null
    val now = clock.instant()
    return if (now.isBefore(entry.expiresAt)) {
      entry.forecast
    } else {
      entries.remove(key, entry)
      null
    }
  }

  fun put(latitude: Double, longitude: Double, forecast: WeatherForecast) {
    val expiresAt = clock.instant().plus(ttl)
    entries[keyFor(latitude, longitude)] = CacheEntry(forecast, expiresAt)
  }

  fun clear() {
    entries.clear()
  }

  private fun keyFor(latitude: Double, longitude: Double): String =
    "%.3f,%.3f".format(Locale.ROOT, latitude, longitude)

  companion object {
    val DEFAULT_TTL: Duration = Duration.ofMinutes(15)
  }
}
