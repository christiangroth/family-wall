package de.chrgroth.familywall.domain.dashboard

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.GrafanaError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.birthday.Birthday
import de.chrgroth.familywall.domain.model.dashboard.DashboardBirthday
import de.chrgroth.familywall.domain.model.dashboard.DashboardSystem
import de.chrgroth.familywall.domain.model.dashboard.DashboardSystemStatus
import de.chrgroth.familywall.domain.model.grafana.SystemStatus
import de.chrgroth.familywall.domain.model.grafana.SystemStatusView
import de.chrgroth.familywall.domain.model.weather.CurrentWeather
import de.chrgroth.familywall.domain.model.weather.WeatherCondition
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.`in`.birthday.BirthdaysPort
import de.chrgroth.familywall.domain.port.grafana.GetSystemStatusForUserPort
import de.chrgroth.familywall.domain.port.weather.WeatherQueryPort
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

class DashboardWidgetsTests {
  private val weather: WeatherQueryPort = mockk()
  private val systemStatus: GetSystemStatusForUserPort = mockk()
  private val birthdays: BirthdaysPort = mockk()
  private val widgets = DashboardWidgets(weather, systemStatus, birthdays)

  private val sampleSystems = listOf(DashboardSystem("Beispiel", DashboardSystemStatus.OK, "99,9%", "Verfügbarkeit", "30 Tage"))
  private val sampleBirthdays = listOf(DashboardBirthday(LocalDate.of(2026, 12, 24), "Beispiel", 40))
  private fun forecast(place: String) = WeatherForecast(
    WeatherLocation(place, 0.0, 0.0), "Europe/Berlin", CurrentWeather(3.0, -1.0, 3, WeatherCondition.CLOUDY, "Bedeckt", 18.0, 20),
    null, emptyList(), emptyList(), null, Instant.EPOCH,
  )

  @Test
  fun `maps every system status to the dashboard status, unknown becomes a hint`() {
    every { systemStatus.getSystemStatus("alice") } returns listOf(
      SystemStatusView("App", SystemStatus.OK, "99,98%", "Verfügbarkeit", "p95 120 ms"),
      SystemStatusView("Server", SystemStatus.WARN, "84%", "Disk", "RAM 40 %"),
      SystemStatusView("Proxy", SystemStatus.DOWN, "0%", "Verfügbarkeit", "up meldet nicht erreichbar"),
      SystemStatusView("Backup", SystemStatus.UNKNOWN, "–", "letzter Lauf", "keine Daten"),
    ).right()

    val result = widgets.systems("alice", sampleSystems)

    assertThat(result.unavailable).isFalse()
    assertThat(result.systems).containsExactly(
      DashboardSystem("App", DashboardSystemStatus.OK, "99,98%", "Verfügbarkeit", "p95 120 ms"),
      DashboardSystem("Server", DashboardSystemStatus.WARN, "84%", "Disk", "RAM 40 %"),
      DashboardSystem("Proxy", DashboardSystemStatus.DOWN, "0%", "Verfügbarkeit", "up meldet nicht erreichbar"),
      DashboardSystem("Backup", DashboardSystemStatus.WARN, "–", "letzter Lauf", "keine Daten"),
    )
  }

  @Test
  fun `uses the sample systems while Grafana is not connected`() {
    every { systemStatus.getSystemStatus("alice") } returns GrafanaError.NOT_CONNECTED.left()

    assertThat(widgets.systems("alice", sampleSystems)).isEqualTo(DashboardSystems(sampleSystems))
  }

  @Test
  fun `connected Grafana without visible systems shows no systems instead of the sample`() {
    every { systemStatus.getSystemStatus("alice") } returns emptyList<SystemStatusView>().right()

    assertThat(widgets.systems("alice", sampleSystems)).isEqualTo(DashboardSystems(emptyList()))
  }

  @Test
  fun `a failing Grafana marks the systems as unavailable, never the sample`() {
    every { systemStatus.getSystemStatus("alice") } returns GrafanaError.REMOTE_FAILURE.left()

    assertThat(widgets.systems("alice", sampleSystems)).isEqualTo(DashboardSystems(emptyList(), unavailable = true))
  }

  @Test
  fun `an exception from Grafana marks the systems as unavailable`() {
    every { systemStatus.getSystemStatus("alice") } throws IllegalStateException("boom")

    assertThat(widgets.systems("alice", sampleSystems)).isEqualTo(DashboardSystems(emptyList(), unavailable = true))
  }

  @Test
  fun `maps the real birthdays, keeping an unknown age`() {
    val date = LocalDate.of(2026, 12, 25)
    every { birthdays.getBirthdays("alice") } returns listOf(Birthday("Oma", date, 2, 80), Birthday("Tom", date, 2, null)).right()

    assertThat(widgets.birthdays("alice", sampleBirthdays)).containsExactly(DashboardBirthday(date, "Oma", 80), DashboardBirthday(date, "Tom", null))
  }

  @Test
  fun `uses the sample birthdays while Nextcloud is not connected`() {
    every { birthdays.getBirthdays("alice") } returns NextcloudError.NOT_CONNECTED.left()

    assertThat(widgets.birthdays("alice", sampleBirthdays)).isEqualTo(sampleBirthdays)
  }

  @Test
  fun `failing birthdays show none instead of the sample`() {
    every { birthdays.getBirthdays("alice") } returns NextcloudError.REMOTE_FAILURE.left()
    assertThat(widgets.birthdays("alice", sampleBirthdays)).isEmpty()

    every { birthdays.getBirthdays("alice") } throws IllegalStateException("boom")
    assertThat(widgets.birthdays("alice", sampleBirthdays)).isEmpty()
  }

  @Test
  fun `uses the weather of the configured location`() {
    val real = forecast("München")
    every { weather.getWeather("alice") } returns real.right()

    assertThat(widgets.weather("alice", forecast("Beispiel"))).isEqualTo(real)
  }

  @Test
  fun `uses the sample weather without a configured location`() {
    val sample = forecast("Beispiel")
    every { weather.getWeather("alice") } returns WeatherError.LOCATION_NOT_CONFIGURED.left()

    assertThat(widgets.weather("alice", sample)).isEqualTo(sample)
  }

  @Test
  fun `failing weather shows none instead of the sample`() {
    every { weather.getWeather("alice") } returns WeatherError.REMOTE_FAILURE.left()
    assertThat(widgets.weather("alice", forecast("Beispiel"))).isNull()

    every { weather.getWeather("alice") } throws IllegalStateException("boom")
    assertThat(widgets.weather("alice", forecast("Beispiel"))).isNull()
  }
}
