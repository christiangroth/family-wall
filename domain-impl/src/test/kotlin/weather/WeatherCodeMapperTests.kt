package de.chrgroth.familywall.domain.weather

import de.chrgroth.familywall.domain.model.weather.WeatherCondition
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class WeatherCodeMapperTests {
  @Test
  fun `maps representative WMO codes to condition enum and German labels`() {
    assertThat(WeatherCodeMapper.map(0)).isEqualTo(MappedWeatherCondition(WeatherCondition.SUN, "Klar"))
    assertThat(WeatherCodeMapper.map(1)).isEqualTo(MappedWeatherCondition(WeatherCondition.PARTLY, "Überwiegend klar"))
    assertThat(WeatherCodeMapper.map(2)).isEqualTo(MappedWeatherCondition(WeatherCondition.PARTLY, "Teilweise bewölkt"))
    assertThat(WeatherCodeMapper.map(3)).isEqualTo(MappedWeatherCondition(WeatherCondition.CLOUDY, "Bedeckt"))
    assertThat(WeatherCodeMapper.map(45)).isEqualTo(MappedWeatherCondition(WeatherCondition.FOG, "Nebel"))
    assertThat(WeatherCodeMapper.map(48)).isEqualTo(MappedWeatherCondition(WeatherCondition.FOG, "Raureifnebel"))
    assertThat(WeatherCodeMapper.map(53)).isEqualTo(MappedWeatherCondition(WeatherCondition.RAIN, "Nieselregen"))
    assertThat(WeatherCodeMapper.map(61)).isEqualTo(MappedWeatherCondition(WeatherCondition.RAIN, "Leichter Regen"))
    assertThat(WeatherCodeMapper.map(63)).isEqualTo(MappedWeatherCondition(WeatherCondition.RAIN, "Regen"))
    assertThat(WeatherCodeMapper.map(65)).isEqualTo(MappedWeatherCondition(WeatherCondition.RAIN, "Starker Regen"))
    assertThat(WeatherCodeMapper.map(80)).isEqualTo(MappedWeatherCondition(WeatherCondition.RAIN, "Regenschauer"))
    assertThat(WeatherCodeMapper.map(71)).isEqualTo(MappedWeatherCondition(WeatherCondition.SNOW, "Leichter Schneefall"))
    assertThat(WeatherCodeMapper.map(75)).isEqualTo(MappedWeatherCondition(WeatherCondition.SNOW, "Starker Schneefall"))
    assertThat(WeatherCodeMapper.map(85)).isEqualTo(MappedWeatherCondition(WeatherCondition.SNOW, "Schneeschauer"))
    assertThat(WeatherCodeMapper.map(95)).isEqualTo(MappedWeatherCondition(WeatherCondition.STORM, "Gewitter"))
    assertThat(WeatherCodeMapper.map(99)).isEqualTo(MappedWeatherCondition(WeatherCondition.STORM, "Gewitter mit Hagel"))
  }

  @Test
  fun `falls back gracefully for unknown WMO codes`() {
    assertThat(WeatherCodeMapper.map(999)).isEqualTo(MappedWeatherCondition(WeatherCondition.CLOUDY, "Unbekannt"))
  }
}
