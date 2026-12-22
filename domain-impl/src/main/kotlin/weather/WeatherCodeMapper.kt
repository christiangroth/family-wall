package de.chrgroth.familywall.domain.weather

import de.chrgroth.familywall.domain.model.weather.WeatherCondition

data class MappedWeatherCondition(
  val condition: WeatherCondition,
  val text: String,
)

object WeatherCodeMapper {
  fun map(code: Int): MappedWeatherCondition = when (code) {
    0 -> MappedWeatherCondition(WeatherCondition.SUN, "Klar")
    1 -> MappedWeatherCondition(WeatherCondition.PARTLY, "Überwiegend klar")
    2 -> MappedWeatherCondition(WeatherCondition.PARTLY, "Teilweise bewölkt")
    3 -> MappedWeatherCondition(WeatherCondition.CLOUDY, "Bedeckt")
    45 -> MappedWeatherCondition(WeatherCondition.FOG, "Nebel")
    48 -> MappedWeatherCondition(WeatherCondition.FOG, "Raureifnebel")
    51, 53, 55 -> MappedWeatherCondition(WeatherCondition.RAIN, "Nieselregen")
    56, 57 -> MappedWeatherCondition(WeatherCondition.RAIN, "Gefrierender Nieselregen")
    61 -> MappedWeatherCondition(WeatherCondition.RAIN, "Leichter Regen")
    63 -> MappedWeatherCondition(WeatherCondition.RAIN, "Regen")
    65 -> MappedWeatherCondition(WeatherCondition.RAIN, "Starker Regen")
    66, 67 -> MappedWeatherCondition(WeatherCondition.RAIN, "Gefrierender Regen")
    71 -> MappedWeatherCondition(WeatherCondition.SNOW, "Leichter Schneefall")
    73 -> MappedWeatherCondition(WeatherCondition.SNOW, "Schneefall")
    75 -> MappedWeatherCondition(WeatherCondition.SNOW, "Starker Schneefall")
    77 -> MappedWeatherCondition(WeatherCondition.SNOW, "Schneegriesel")
    80, 81, 82 -> MappedWeatherCondition(WeatherCondition.RAIN, "Regenschauer")
    85, 86 -> MappedWeatherCondition(WeatherCondition.SNOW, "Schneeschauer")
    95 -> MappedWeatherCondition(WeatherCondition.STORM, "Gewitter")
    96, 99 -> MappedWeatherCondition(WeatherCondition.STORM, "Gewitter mit Hagel")
    else -> MappedWeatherCondition(WeatherCondition.CLOUDY, "Unbekannt")
  }
}
