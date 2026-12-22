package de.chrgroth.familywall.domain.weather

import de.chrgroth.familywall.domain.model.weather.CurrentWeather
import de.chrgroth.familywall.domain.model.weather.WeatherCondition
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class WeatherCacheTests {
  private class MutableClock(var current: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = this
    override fun instant(): Instant = current
  }

  private fun forecast(fetchedAt: Instant, location: WeatherLocation) = WeatherForecast(
    location = location,
    timezone = "Europe/Berlin",
    current = CurrentWeather(3.0, -1.0, 3, WeatherCondition.CLOUDY, "Bedeckt", 18.0, 20),
    today = null,
    hourly = emptyList(),
    days = emptyList(),
    summary = "Weiterhin bedeckt",
    fetchedAt = fetchedAt,
  )

  @Test
  fun `returns cached forecast until TTL expires`() {
    val start = Instant.parse("2026-12-22T10:00:00Z")
    val clock = MutableClock(start)
    val cache = WeatherCache(Duration.ofMinutes(15), clock)
    val location = WeatherLocation("München", 48.13743, 11.57549)
    val stored = forecast(start, location)

    cache.put(location.latitude, location.longitude, stored)

    clock.current = start.plus(Duration.ofMinutes(14).plusSeconds(59))
    assertThat(cache.get(48.13741, 11.57548)).isEqualTo(stored)

    clock.current = start.plus(Duration.ofMinutes(15))
    assertThat(cache.get(location.latitude, location.longitude)).isNull()
  }

  @Test
  fun `separates different locations`() {
    val clock = MutableClock(Instant.parse("2026-12-22T10:00:00Z"))
    val cache = WeatherCache(Duration.ofMinutes(15), clock)
    val munich = WeatherLocation("München", 48.137, 11.575)
    val berlin = WeatherLocation("Berlin", 52.520, 13.405)

    cache.put(munich.latitude, munich.longitude, forecast(clock.instant(), munich))

    assertThat(cache.get(berlin.latitude, berlin.longitude)).isNull()
    assertThat(cache.get(munich.latitude, munich.longitude)).isNotNull
  }
}
