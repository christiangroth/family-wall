package de.chrgroth.familywall.domain.weather

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.model.weather.RawCurrentWeather
import de.chrgroth.familywall.domain.model.weather.RawDailyWeather
import de.chrgroth.familywall.domain.model.weather.RawHourlyWeather
import de.chrgroth.familywall.domain.model.weather.RawWeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherCondition
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.weather.WeatherClientPort
import de.chrgroth.familywall.domain.port.weather.WeatherLocationRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class WeatherServiceTests {
  private class MutableClock(var current: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = this
    override fun instant(): Instant = current
  }

  private val users: UserRepositoryPort = mockk()
  private val repository: WeatherLocationRepositoryPort = mockk()
  private val client: WeatherClientPort = mockk()
  private val clock = MutableClock(Instant.parse("2026-12-22T09:40:00Z"))
  private val owner = User(UserId("owner-id"), Username("alice"), "hash", setOf(UserRole.USER), Instant.EPOCH)
  private val munich = WeatherLocation("München", 48.13743, 11.57549, "Deutschland", "Bayern", "Europe/Berlin")
  private val service = WeatherService(users, repository, client, clock)

  init {
    every { users.findByUsername(owner.username) } returns owner
  }

  private fun sampleRawForecast() = RawWeatherForecast(
    timezone = "Europe/Berlin",
    currentTime = LocalDateTime.of(2026, 12, 22, 10, 40),
    current = RawCurrentWeather(
      temperatureCelsius = 3.2,
      apparentTemperatureCelsius = -0.8,
      weatherCode = 3,
      windSpeedKmh = 18.4,
      precipitationProbabilityPercent = 20,
    ),
    hourly = listOf(
      RawHourlyWeather(LocalDateTime.of(2026, 12, 22, 9, 0), 1.5, 3, 10),
      RawHourlyWeather(LocalDateTime.of(2026, 12, 22, 10, 0), 2.5, 3, 15),
      RawHourlyWeather(LocalDateTime.of(2026, 12, 22, 11, 0), 3.0, 3, 20),
      RawHourlyWeather(LocalDateTime.of(2026, 12, 22, 17, 0), 2.0, 61, 80),
      RawHourlyWeather(LocalDateTime.of(2026, 12, 23, 8, 0), 0.0, 0, 0),
    ),
    daily = listOf(
      RawDailyWeather(
        date = LocalDate.of(2026, 12, 22),
        minTemperatureCelsius = 0.0,
        maxTemperatureCelsius = 5.0,
        weatherCode = 61,
        sunrise = LocalDateTime.of(2026, 12, 22, 8, 3),
        sunset = LocalDateTime.of(2026, 12, 22, 16, 20),
      ),
      RawDailyWeather(LocalDate.of(2026, 12, 23), -1.0, 4.0, 0, null, null),
      RawDailyWeather(LocalDate.of(2026, 12, 24), -2.0, 2.0, 71, null, null),
      RawDailyWeather(LocalDate.of(2026, 12, 25), -3.0, 1.0, 2, null, null),
      RawDailyWeather(LocalDate.of(2026, 12, 26), -4.0, 0.0, 3, null, null),
    ),
  )

  @Test
  fun `getWeather maps current, remaining today hourly, today sun times, 3 days and summary`() {
    every { repository.find(owner.id) } returns munich
    every { client.fetchForecast(munich.latitude, munich.longitude) } returns sampleRawForecast().right()

    val forecast = service.getWeather("alice").getOrNull()!!

    assertThat(forecast.location).isEqualTo(munich)
    assertThat(forecast.current.condition).isEqualTo(WeatherCondition.CLOUDY)
    assertThat(forecast.current.conditionText).isEqualTo("Bedeckt")
    assertThat(forecast.today?.minTemperatureCelsius).isEqualTo(0.0)
    assertThat(forecast.today?.maxTemperatureCelsius).isEqualTo(5.0)
    assertThat(forecast.today?.sunrise).isEqualTo(LocalDateTime.of(2026, 12, 22, 8, 3))
    assertThat(forecast.today?.sunset).isEqualTo(LocalDateTime.of(2026, 12, 22, 16, 20))
    assertThat(forecast.hourly.map { it.time.hour }).containsExactly(11, 17)
    assertThat(forecast.days.map { it.date }).containsExactly(
      LocalDate.of(2026, 12, 23),
      LocalDate.of(2026, 12, 24),
      LocalDate.of(2026, 12, 25),
    )
    assertThat(forecast.days.map { it.condition }).containsExactly(
      WeatherCondition.SUN,
      WeatherCondition.SNOW,
      WeatherCondition.PARTLY,
    )
    assertThat(forecast.summary).isEqualTo("Regen ab 17 Uhr")
  }

  @Test
  fun `getWeather caches forecast per location for 15 minutes`() {
    every { repository.find(owner.id) } returns munich
    every { client.fetchForecast(munich.latitude, munich.longitude) } returns sampleRawForecast().right()

    val first = service.getWeather("alice").getOrNull()!!
    clock.current = clock.current.plus(Duration.ofMinutes(10))
    val second = service.getWeather("alice").getOrNull()!!
    clock.current = clock.current.plus(Duration.ofMinutes(6))
    val third = service.getWeather("alice").getOrNull()!!

    verify(exactly = 2) { client.fetchForecast(munich.latitude, munich.longitude) }
    assertThat(second.fetchedAt).isEqualTo(first.fetchedAt)
    assertThat(third.fetchedAt).isAfter(first.fetchedAt)
  }

  @Test
  fun `getWeather returns error when location is not configured or user is unknown`() {
    every { repository.find(owner.id) } returns null
    every { users.findByUsername(Username("ghost")) } returns null

    assertThat(service.getWeather("alice").leftOrNull()).isEqualTo(WeatherError.LOCATION_NOT_CONFIGURED)
    assertThat(service.getWeather("ghost").leftOrNull()).isEqualTo(WeatherError.USER_NOT_FOUND)
  }

  @Test
  fun `searchLocations validates query length and trims input`() {
    every { client.searchLocations("München") } returns listOf(munich).right()

    assertThat(service.searchLocations(" ").leftOrNull()).isEqualTo(WeatherError.INVALID_QUERY)
    assertThat(service.searchLocations("M").leftOrNull()).isEqualTo(WeatherError.INVALID_QUERY)
    assertThat(service.searchLocations("  München  ").getOrNull()).containsExactly(munich)
  }

  @Test
  fun `searchLocations propagates remote failure`() {
    every { client.searchLocations("München") } returns WeatherError.REMOTE_FAILURE.left()

    assertThat(service.searchLocations("München").leftOrNull()).isEqualTo(WeatherError.REMOTE_FAILURE)
  }

  @Test
  fun `saveLocation validates bounds and persists trimmed location`() {
    val savedSlot = slot<WeatherLocation>()
    justRun { repository.save(owner.id, capture(savedSlot)) }

    assertThat(service.saveLocation("alice", munich.copy(name = "  ")).leftOrNull()).isEqualTo(WeatherError.INVALID_LOCATION)
    assertThat(service.saveLocation("alice", munich.copy(latitude = 91.0)).leftOrNull()).isEqualTo(WeatherError.INVALID_LOCATION)
    assertThat(service.saveLocation("alice", munich.copy(longitude = -181.0)).leftOrNull()).isEqualTo(WeatherError.INVALID_LOCATION)
    assertThat(service.saveLocation("alice", munich.copy(latitude = Double.NaN)).leftOrNull()).isEqualTo(WeatherError.INVALID_LOCATION)

    val saved = service.saveLocation("alice", munich.copy(name = " München ", admin1 = " ")).getOrNull()!!
    assertThat(saved.name).isEqualTo("München")
    assertThat(saved.admin1).isNull()
    assertThat(savedSlot.captured).isEqualTo(saved)
  }
}
