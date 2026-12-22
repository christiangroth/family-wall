package de.chrgroth.familywall.domain.weather

import de.chrgroth.familywall.domain.model.weather.HourlyWeather
import de.chrgroth.familywall.domain.model.weather.WeatherCondition

object WeatherSummaryBuilder {
  private const val HIGH_PRECIPITATION_PROBABILITY = 60

  fun build(currentCondition: WeatherCondition, remainingHours: List<HourlyWeather>): String? {
    if (remainingHours.isEmpty()) return null

    if (currentCondition.isPrecipitation()) {
      val label = currentCondition.precipitationLabel()
      val dryHour = remainingHours.firstOrNull { !it.condition.isPrecipitation() }
      return if (dryHour != null) {
        "$label bis ${dryHour.time.hour} Uhr"
      } else {
        "Weiterhin $label"
      }
    }

    val nextPrecipitation = remainingHours.firstOrNull { it.condition.isPrecipitation() }
    if (nextPrecipitation != null) {
      return "${nextPrecipitation.condition.precipitationLabel()} ab ${nextPrecipitation.time.hour} Uhr"
    }

    val likelyPrecipitation = remainingHours.firstOrNull {
      (it.precipitationProbabilityPercent ?: 0) >= HIGH_PRECIPITATION_PROBABILITY
    }
    if (likelyPrecipitation != null) {
      return "Niederschlag möglich ab ${likelyPrecipitation.time.hour} Uhr"
    }

    if (currentCondition != WeatherCondition.FOG) {
      val fogHour = remainingHours.firstOrNull { it.condition == WeatherCondition.FOG }
      if (fogHour != null) {
        return "Nebel ab ${fogHour.time.hour} Uhr"
      }
    }

    return when {
      currentCondition == WeatherCondition.SUN && remainingHours.all { it.condition == WeatherCondition.SUN } -> "Weiterhin klar"
      currentCondition == WeatherCondition.CLOUDY && remainingHours.all { it.condition == WeatherCondition.CLOUDY } -> "Weiterhin bedeckt"
      else -> "Bis abends trocken"
    }
  }

  private fun WeatherCondition.isPrecipitation(): Boolean =
    this == WeatherCondition.RAIN || this == WeatherCondition.SNOW || this == WeatherCondition.STORM

  private fun WeatherCondition.precipitationLabel(): String = when (this) {
    WeatherCondition.STORM -> "Gewitter"
    WeatherCondition.SNOW -> "Schnee"
    else -> "Regen"
  }
}
