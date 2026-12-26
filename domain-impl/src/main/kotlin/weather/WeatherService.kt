package de.chrgroth.familywall.domain.weather

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.model.weather.CurrentWeather
import de.chrgroth.familywall.domain.model.weather.DailyWeather
import de.chrgroth.familywall.domain.model.weather.HourlyWeather
import de.chrgroth.familywall.domain.model.weather.RawWeatherForecast
import de.chrgroth.familywall.domain.model.weather.TodayWeather
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.weather.WeatherClientPort
import de.chrgroth.familywall.domain.port.weather.WeatherConnectionPort
import de.chrgroth.familywall.domain.port.weather.WeatherLocationRepositoryPort
import de.chrgroth.familywall.domain.port.weather.WeatherQueryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import java.time.Clock

@ApplicationScoped
class WeatherService @Inject constructor(
  private val users: UserRepositoryPort,
  private val repository: WeatherLocationRepositoryPort,
  private val client: WeatherClientPort,
) : WeatherConnectionPort, WeatherQueryPort {
  private var clock: Clock = Clock.systemUTC()
  private var cache: WeatherCache = WeatherCache(WeatherCache.DEFAULT_TTL, clock)

  internal constructor(
    users: UserRepositoryPort,
    repository: WeatherLocationRepositoryPort,
    client: WeatherClientPort,
    clock: Clock,
  ) : this(users, repository, client) {
    this.clock = clock
    this.cache = WeatherCache(WeatherCache.DEFAULT_TTL, clock)
  }

  override fun getLocation(username: String): Either<DomainError, WeatherLocation?> =
    withUser(username) { user -> repository.find(user.id).right() }

  override fun searchLocations(query: String): Either<DomainError, List<WeatherLocation>> {
    val normalized = query.trim()
    if (normalized.length < MIN_QUERY_LENGTH || normalized.length > MAX_QUERY_LENGTH) {
      return WeatherError.INVALID_QUERY.left()
    }
    return client.searchLocations(normalized)
  }

  override fun saveLocation(username: String, location: WeatherLocation): Either<DomainError, WeatherLocation> =
    withUser(username) { user ->
      val cleanedName = location.name.trim()
      val validName = cleanedName.isNotEmpty() && cleanedName.length <= MAX_NAME_LENGTH
      val validLat = location.latitude.isFinite() && location.latitude in -90.0..90.0
      val validLon = location.longitude.isFinite() && location.longitude in -180.0..180.0
      if (!validName || !validLat || !validLon) {
        return@withUser WeatherError.INVALID_LOCATION.left()
      }
      val cleaned = WeatherLocation(
        name = cleanedName,
        latitude = location.latitude,
        longitude = location.longitude,
        country = location.country?.trim()?.takeIf(String::isNotEmpty),
        admin1 = location.admin1?.trim()?.takeIf(String::isNotEmpty),
        timezone = location.timezone?.trim()?.takeIf(String::isNotEmpty),
      )
      repository.save(user.id, cleaned)
      cleaned.right()
    }

  override fun clearLocation(username: String): Either<DomainError, Unit> =
    withUser(username) { user ->
      repository.delete(user.id)
      Unit.right()
    }

  override fun getWeather(username: String): Either<DomainError, WeatherForecast> =
    withUser(username) { user ->
      val location = repository.find(user.id) ?: return@withUser WeatherError.LOCATION_NOT_CONFIGURED.left()
      val cached = cache.get(location.latitude, location.longitude)
      if (cached != null) {
        return@withUser cached.copy(location = location).right()
      }
      client.fetchForecast(location.latitude, location.longitude).map { raw ->
        val forecast = toForecast(location, raw)
        cache.put(location.latitude, location.longitude, forecast)
        forecast
      }
    }

  private fun toForecast(location: WeatherLocation, raw: RawWeatherForecast): WeatherForecast {
    val mappedCurrent = WeatherCodeMapper.map(raw.current.weatherCode)
    val current = CurrentWeather(
      temperatureCelsius = raw.current.temperatureCelsius,
      apparentTemperatureCelsius = raw.current.apparentTemperatureCelsius,
      weatherCode = raw.current.weatherCode,
      condition = mappedCurrent.condition,
      conditionText = mappedCurrent.text,
      windSpeedKmh = raw.current.windSpeedKmh,
      precipitationProbabilityPercent = raw.current.precipitationProbabilityPercent,
    )

    val todayDate = raw.currentTime.toLocalDate()
    val hourly = raw.hourly
      // the next hours run on into tomorrow, so a late evening still shows a full row
      .filter { it.time.isAfter(raw.currentTime) && !it.time.isAfter(raw.currentTime.plusHours(HOURLY_LOOKAHEAD_HOURS)) }
      .sortedBy { it.time }
      .map { entry ->
        HourlyWeather(
          time = entry.time,
          temperatureCelsius = entry.temperatureCelsius,
          weatherCode = entry.weatherCode,
          condition = WeatherCodeMapper.map(entry.weatherCode).condition,
          precipitationProbabilityPercent = entry.precipitationProbabilityPercent,
        )
      }

    val todayRaw = raw.daily.firstOrNull { it.date == todayDate } ?: raw.daily.firstOrNull()
    val today = todayRaw?.let {
      TodayWeather(
        minTemperatureCelsius = it.minTemperatureCelsius,
        maxTemperatureCelsius = it.maxTemperatureCelsius,
        sunrise = it.sunrise,
        sunset = it.sunset,
      )
    }

    val days = raw.daily
      .filter { it.date.isAfter(todayDate) }
      .sortedBy { it.date }
      .take(FORECAST_DAYS)
      .map { entry ->
        val mapped = WeatherCodeMapper.map(entry.weatherCode)
        DailyWeather(
          date = entry.date,
          minTemperatureCelsius = entry.minTemperatureCelsius,
          maxTemperatureCelsius = entry.maxTemperatureCelsius,
          weatherCode = entry.weatherCode,
          condition = mapped.condition,
          conditionText = mapped.text,
          sunrise = entry.sunrise,
          sunset = entry.sunset,
        )
      }

    // the summary ("kein Regen" …) describes the rest of today only
    val summary = WeatherSummaryBuilder.build(current.condition, hourly.filter { it.time.toLocalDate() == todayDate })

    return WeatherForecast(
      location = location,
      timezone = raw.timezone,
      current = current,
      today = today,
      hourly = hourly,
      days = days,
      summary = summary,
      fetchedAt = clock.instant(),
    )
  }

  private fun <T> withUser(username: String, action: (User) -> Either<DomainError, T>): Either<DomainError, T> =
    users.findByUsername(Username(username))?.let(action) ?: WeatherError.USER_NOT_FOUND.left()

  companion object {
    private const val MIN_QUERY_LENGTH = 2
    private const val MAX_QUERY_LENGTH = 100
    private const val MAX_NAME_LENGTH = 200
    private const val FORECAST_DAYS = 3
    private const val HOURLY_LOOKAHEAD_HOURS = 24L
  }
}
