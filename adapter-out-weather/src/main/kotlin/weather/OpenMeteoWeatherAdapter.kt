package de.chrgroth.familywall.adapter.out.weather

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.weather.RawCurrentWeather
import de.chrgroth.familywall.domain.model.weather.RawDailyWeather
import de.chrgroth.familywall.domain.model.weather.RawHourlyWeather
import de.chrgroth.familywall.domain.model.weather.RawWeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.weather.WeatherClientPort
import jakarta.enterprise.context.ApplicationScoped
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mu.KLogging
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

@Serializable
internal data class GeocodingResponseDto(
  val results: List<GeocodingResultDto>? = null,
)

@Serializable
internal data class GeocodingResultDto(
  val name: String,
  val latitude: Double,
  val longitude: Double,
  val country: String? = null,
  val admin1: String? = null,
  val timezone: String? = null,
)

@Serializable
internal data class ForecastResponseDto(
  val timezone: String = "UTC",
  val current: ForecastCurrentDto,
  val hourly: ForecastHourlyDto = ForecastHourlyDto(),
  val daily: ForecastDailyDto = ForecastDailyDto(),
)

@Serializable
internal data class ForecastCurrentDto(
  val time: String,
  @SerialName("temperature_2m") val temperature2m: Double,
  @SerialName("apparent_temperature") val apparentTemperature: Double,
  @SerialName("weather_code") val weatherCode: Int,
  @SerialName("wind_speed_10m") val windSpeed10m: Double,
  @SerialName("precipitation_probability") val precipitationProbability: Int? = null,
)

@Serializable
internal data class ForecastHourlyDto(
  val time: List<String> = emptyList(),
  @SerialName("temperature_2m") val temperature2m: List<Double> = emptyList(),
  @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
  @SerialName("precipitation_probability") val precipitationProbability: List<Int?> = emptyList(),
)

@Serializable
internal data class ForecastDailyDto(
  val time: List<String> = emptyList(),
  @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
  @SerialName("temperature_2m_max") val temperature2mMax: List<Double> = emptyList(),
  @SerialName("temperature_2m_min") val temperature2mMin: List<Double> = emptyList(),
  val sunrise: List<String?> = emptyList(),
  val sunset: List<String?> = emptyList(),
)

@ApplicationScoped
@Suppress("TooGenericExceptionCaught")
class OpenMeteoWeatherAdapter(
  @param:ConfigProperty(name = "weather.open-meteo.geocoding-base-url", defaultValue = DEFAULT_GEOCODING_BASE_URL)
  private val geocodingBaseUrl: String,
  @param:ConfigProperty(name = "weather.open-meteo.forecast-base-url", defaultValue = DEFAULT_FORECAST_BASE_URL)
  private val forecastBaseUrl: String,
) : WeatherClientPort {
  private val http = HttpClient.newBuilder()
    .connectTimeout(REQUEST_TIMEOUT)
    .followRedirects(HttpClient.Redirect.NORMAL)
    .build()

  override fun searchLocations(query: String): Either<DomainError, List<WeatherLocation>> {
    val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8)
    val base = geocodingBaseUrl.trimEnd('/')
    val url = "$base/v1/search?name=$encoded&count=$MAX_SEARCH_RESULTS&language=de&format=json"
    return executeGet(url).mapCatchingOrLeft { body -> parseGeocodingResponse(body) }
  }

  override fun fetchForecast(latitude: Double, longitude: Double): Either<DomainError, RawWeatherForecast> {
    val base = forecastBaseUrl.trimEnd('/')
    val lat = "%.5f".format(Locale.ROOT, latitude)
    val lon = "%.5f".format(Locale.ROOT, longitude)
    val url = "$base/v1/forecast?latitude=$lat&longitude=$lon" +
      "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,precipitation_probability" +
      "&hourly=temperature_2m,weather_code,precipitation_probability" +
      "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset" +
      "&timezone=auto&forecast_days=$FORECAST_DAYS"
    return executeGet(url).mapCatchingOrLeft { body -> parseForecastResponse(body) }
  }

  private fun executeGet(url: String): Either<DomainError, String> = try {
    val request = HttpRequest.newBuilder(URI(url))
      .timeout(REQUEST_TIMEOUT)
      .header("User-Agent", "family-wall")
      .GET()
      .build()
    val response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
    if (response.statusCode() !in 200..299) {
      logger.warn { "Open-Meteo request failed with status ${response.statusCode()} for $url" }
      WeatherError.REMOTE_FAILURE.left()
    } else {
      response.body().right()
    }
  } catch (ex: Exception) {
    logger.warn(ex) { "Open-Meteo request failed for $url" }
    WeatherError.REMOTE_FAILURE.left()
  }

  private inline fun <T> Either<DomainError, String>.mapCatchingOrLeft(transform: (String) -> T): Either<DomainError, T> =
    when (this) {
      is Either.Left -> this
      is Either.Right -> try {
        transform(value).right()
      } catch (ex: Exception) {
        logger.warn(ex) { "Failed to parse Open-Meteo response" }
        WeatherError.REMOTE_FAILURE.left()
      }
    }

  internal fun parseGeocodingResponse(body: String): List<WeatherLocation> {
    val dto = json.decodeFromString<GeocodingResponseDto>(body)
    return dto.results.orEmpty().map { result ->
      WeatherLocation(
        name = result.name,
        latitude = result.latitude,
        longitude = result.longitude,
        country = result.country,
        admin1 = result.admin1,
        timezone = result.timezone,
      )
    }
  }

  internal fun parseForecastResponse(body: String): RawWeatherForecast {
    val dto = json.decodeFromString<ForecastResponseDto>(body)
    val current = RawCurrentWeather(
      temperatureCelsius = dto.current.temperature2m,
      apparentTemperatureCelsius = dto.current.apparentTemperature,
      weatherCode = dto.current.weatherCode,
      windSpeedKmh = dto.current.windSpeed10m,
      precipitationProbabilityPercent = dto.current.precipitationProbability,
    )

    val hourlyCount = minOf(dto.hourly.time.size, dto.hourly.temperature2m.size, dto.hourly.weatherCode.size)
    val hourly = (0 until hourlyCount).map { index ->
      RawHourlyWeather(
        time = LocalDateTime.parse(dto.hourly.time[index]),
        temperatureCelsius = dto.hourly.temperature2m[index],
        weatherCode = dto.hourly.weatherCode[index],
        precipitationProbabilityPercent = dto.hourly.precipitationProbability.getOrNull(index),
      )
    }

    val dailyCount = minOf(
      dto.daily.time.size,
      dto.daily.weatherCode.size,
      dto.daily.temperature2mMin.size,
      dto.daily.temperature2mMax.size,
    )
    val daily = (0 until dailyCount).map { index ->
      RawDailyWeather(
        date = LocalDate.parse(dto.daily.time[index]),
        minTemperatureCelsius = dto.daily.temperature2mMin[index],
        maxTemperatureCelsius = dto.daily.temperature2mMax[index],
        weatherCode = dto.daily.weatherCode[index],
        sunrise = dto.daily.sunrise.getOrNull(index)?.takeIf(String::isNotBlank)?.let(LocalDateTime::parse),
        sunset = dto.daily.sunset.getOrNull(index)?.takeIf(String::isNotBlank)?.let(LocalDateTime::parse),
      )
    }

    return RawWeatherForecast(
      timezone = dto.timezone,
      currentTime = LocalDateTime.parse(dto.current.time),
      current = current,
      hourly = hourly,
      daily = daily,
    )
  }

  companion object : KLogging() {
    const val DEFAULT_GEOCODING_BASE_URL = "https://geocoding-api.open-meteo.com"
    const val DEFAULT_FORECAST_BASE_URL = "https://api.open-meteo.com"
    private const val MAX_SEARCH_RESULTS = 10
    private const val FORECAST_DAYS = 4
    private val REQUEST_TIMEOUT: Duration = Duration.ofSeconds(10)
    private val json = Json { ignoreUnknownKeys = true }
  }
}
