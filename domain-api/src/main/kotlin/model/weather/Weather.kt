package de.chrgroth.familywall.domain.model.weather

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

enum class WeatherCondition {
  SUN,
  PARTLY,
  CLOUDY,
  FOG,
  RAIN,
  SNOW,
  STORM,
}

data class WeatherLocation(
  val name: String,
  val latitude: Double,
  val longitude: Double,
  val country: String? = null,
  val admin1: String? = null,
  val timezone: String? = null,
)

data class RawCurrentWeather(
  val temperatureCelsius: Double,
  val apparentTemperatureCelsius: Double,
  val weatherCode: Int,
  val windSpeedKmh: Double,
  val precipitationProbabilityPercent: Int?,
)

data class RawHourlyWeather(
  val time: LocalDateTime,
  val temperatureCelsius: Double,
  val weatherCode: Int,
  val precipitationProbabilityPercent: Int?,
)

data class RawDailyWeather(
  val date: LocalDate,
  val minTemperatureCelsius: Double,
  val maxTemperatureCelsius: Double,
  val weatherCode: Int,
  val sunrise: LocalDateTime?,
  val sunset: LocalDateTime?,
)

data class RawWeatherForecast(
  val timezone: String,
  val currentTime: LocalDateTime,
  val current: RawCurrentWeather,
  val hourly: List<RawHourlyWeather>,
  val daily: List<RawDailyWeather>,
)

data class CurrentWeather(
  val temperatureCelsius: Double,
  val apparentTemperatureCelsius: Double,
  val weatherCode: Int,
  val condition: WeatherCondition,
  val conditionText: String,
  val windSpeedKmh: Double,
  val precipitationProbabilityPercent: Int?,
)

data class HourlyWeather(
  val time: LocalDateTime,
  val temperatureCelsius: Double,
  val weatherCode: Int,
  val condition: WeatherCondition,
  val precipitationProbabilityPercent: Int?,
)

data class TodayWeather(
  val minTemperatureCelsius: Double,
  val maxTemperatureCelsius: Double,
  val sunrise: LocalDateTime?,
  val sunset: LocalDateTime?,
)

data class DailyWeather(
  val date: LocalDate,
  val minTemperatureCelsius: Double,
  val maxTemperatureCelsius: Double,
  val weatherCode: Int,
  val condition: WeatherCondition,
  val conditionText: String,
  val sunrise: LocalDateTime?,
  val sunset: LocalDateTime?,
)

data class WeatherForecast(
  val location: WeatherLocation,
  val timezone: String,
  val current: CurrentWeather,
  val today: TodayWeather?,
  val hourly: List<HourlyWeather>,
  val days: List<DailyWeather>,
  val summary: String?,
  val fetchedAt: Instant,
)
