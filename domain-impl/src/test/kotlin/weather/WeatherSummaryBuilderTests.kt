package de.chrgroth.familywall.domain.weather

import de.chrgroth.familywall.domain.model.weather.HourlyWeather
import de.chrgroth.familywall.domain.model.weather.WeatherCondition
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class WeatherSummaryBuilderTests {
  private fun hour(h: Int, condition: WeatherCondition, precipProb: Int? = 10) = HourlyWeather(
    time = LocalDateTime.of(2026, 12, 22, h, 0),
    temperatureCelsius = 3.0,
    weatherCode = 0,
    condition = condition,
    precipitationProbabilityPercent = precipProb,
  )

  @Test
  fun `returns null when no remaining hours are available`() {
    assertThat(WeatherSummaryBuilder.build(WeatherCondition.CLOUDY, emptyList())).isNull()
  }

  @Test
  fun `derives rain start time from remaining hours`() {
    val hours = listOf(
      hour(15, WeatherCondition.CLOUDY),
      hour(16, WeatherCondition.CLOUDY),
      hour(17, WeatherCondition.RAIN, precipProb = 80),
      hour(18, WeatherCondition.RAIN, precipProb = 90),
    )

    assertThat(WeatherSummaryBuilder.build(WeatherCondition.CLOUDY, hours)).isEqualTo("Regen ab 17 Uhr")
  }

  @Test
  fun `derives snow and storm start times`() {
    assertThat(
      WeatherSummaryBuilder.build(WeatherCondition.PARTLY, listOf(hour(13, WeatherCondition.PARTLY), hour(14, WeatherCondition.SNOW))),
    ).isEqualTo("Schnee ab 14 Uhr")

    assertThat(
      WeatherSummaryBuilder.build(WeatherCondition.CLOUDY, listOf(hour(18, WeatherCondition.STORM))),
    ).isEqualTo("Gewitter ab 18 Uhr")
  }

  @Test
  fun `derives end time when precipitation is currently ongoing`() {
    val hours = listOf(
      hour(13, WeatherCondition.RAIN, precipProb = 80),
      hour(14, WeatherCondition.RAIN, precipProb = 70),
      hour(15, WeatherCondition.CLOUDY, precipProb = 20),
    )

    assertThat(WeatherSummaryBuilder.build(WeatherCondition.RAIN, hours)).isEqualTo("Regen bis 15 Uhr")
  }

  @Test
  fun `reports ongoing precipitation when no dry hour remains`() {
    val hours = listOf(
      hour(20, WeatherCondition.SNOW, precipProb = 90),
      hour(21, WeatherCondition.SNOW, precipProb = 85),
    )

    assertThat(WeatherSummaryBuilder.build(WeatherCondition.SNOW, hours)).isEqualTo("Weiterhin Schnee")
  }

  @Test
  fun `reports possible precipitation when probability is high without rain code`() {
    val hours = listOf(
      hour(15, WeatherCondition.CLOUDY, precipProb = 30),
      hour(16, WeatherCondition.CLOUDY, precipProb = 65),
    )

    assertThat(WeatherSummaryBuilder.build(WeatherCondition.CLOUDY, hours)).isEqualTo("Niederschlag möglich ab 16 Uhr")
  }

  @Test
  fun `reports fog and dry conditions`() {
    assertThat(
      WeatherSummaryBuilder.build(WeatherCondition.CLOUDY, listOf(hour(19, WeatherCondition.FOG, precipProb = 10))),
    ).isEqualTo("Nebel ab 19 Uhr")

    assertThat(
      WeatherSummaryBuilder.build(WeatherCondition.SUN, listOf(hour(12, WeatherCondition.SUN, 0), hour(14, WeatherCondition.SUN, 0))),
    ).isEqualTo("Weiterhin klar")

    assertThat(
      WeatherSummaryBuilder.build(WeatherCondition.CLOUDY, listOf(hour(12, WeatherCondition.CLOUDY, 10), hour(14, WeatherCondition.CLOUDY, 10))),
    ).isEqualTo("Weiterhin bedeckt")

    assertThat(
      WeatherSummaryBuilder.build(WeatherCondition.CLOUDY, listOf(hour(12, WeatherCondition.PARTLY, 10), hour(14, WeatherCondition.SUN, 0))),
    ).isEqualTo("Bis abends trocken")
  }
}
