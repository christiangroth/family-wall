package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.GrafanaError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.birthday.Birthday
import de.chrgroth.familywall.domain.model.grafana.SystemStatus
import de.chrgroth.familywall.domain.model.grafana.SystemStatusView
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.model.weather.CurrentWeather
import de.chrgroth.familywall.domain.model.weather.WeatherCondition
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.`in`.birthday.BirthdaysPort
import de.chrgroth.familywall.domain.port.`in`.calendar.AgendaPort
import de.chrgroth.familywall.domain.port.grafana.GetSystemStatusForUserPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.weather.WeatherQueryPort
import io.quarkus.test.InjectMock
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.hasItem
import org.hamcrest.CoreMatchers.nullValue
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import java.time.Instant
import java.time.LocalDate

private fun anyLocalDate(): LocalDate = any(LocalDate::class.java) ?: LocalDate.MIN

/** `/api/dashboard` with weather, Grafana system status and Nextcloud birthdays coming from mocked ports. */
@QuarkusTest
@TestSecurity(user = "widget-user", roles = ["USER"])
class DashboardWidgetsApiTests {
  @InjectMock
  lateinit var users: UserRepositoryPort

  @InjectMock
  lateinit var weather: WeatherQueryPort

  @InjectMock
  lateinit var agenda: AgendaPort

  @InjectMock
  lateinit var systemStatus: GetSystemStatusForUserPort

  @InjectMock
  lateinit var birthdays: BirthdaysPort

  private val user = User(UserId("widget-user-id"), Username("widget-user"), "hash", setOf(UserRole.USER), Instant.EPOCH)

  @BeforeEach
  fun setUp() {
    `when`(users.findByUsername(Username("widget-user"))).thenReturn(user)
    `when`(weather.getWeather("widget-user")).thenReturn(WeatherError.LOCATION_NOT_CONFIGURED.left())
    `when`(agenda.getAgenda(anyString(), anyLocalDate(), anyLocalDate())).thenReturn(NextcloudError.NOT_CONNECTED.left())
    `when`(systemStatus.getSystemStatus("widget-user")).thenReturn(GrafanaError.NOT_CONNECTED.left())
    `when`(birthdays.getBirthdays("widget-user")).thenReturn(NextcloudError.NOT_CONNECTED.left())
  }

  @Test
  fun `api delivers the real systems, birthdays and weather when everything is connected`() {
    val today = LocalDate.now()
    `when`(systemStatus.getSystemStatus("widget-user")).thenReturn(
      listOf(
        SystemStatusView("Family Wall", SystemStatus.OK, "99,98%", "Verfügbarkeit", "p95 120 ms"),
        SystemStatusView("Server", SystemStatus.WARN, "84%", "Disk", "RAM 40 %"),
        SystemStatusView("Backup", SystemStatus.UNKNOWN, "–", "letzter Lauf", "keine Daten"),
      ).right(),
    )
    `when`(birthdays.getBirthdays("widget-user")).thenReturn(
      listOf(Birthday("Oma", today.plusDays(2), 2, 80), Birthday("Tom", today.plusDays(20), 20, null)).right(),
    )
    `when`(weather.getWeather("widget-user")).thenReturn(
      WeatherForecast(
        WeatherLocation("München", 48.1, 11.6), "Europe/Berlin", CurrentWeather(3.0, -1.0, 3, WeatherCondition.CLOUDY, "Bedeckt", 18.0, 20),
        null, emptyList(), emptyList(), null, Instant.now(),
      ).right(),
    )

    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("systemsUnavailable", equalTo(false))
      .body("systems.name", equalTo(listOf("Family Wall", "Server", "Backup")))
      .body("systems.status", equalTo(listOf("ok", "warn", "warn")))
      .body("systems[1].metric", equalTo("84%"))
      .body("systems[1].label", equalTo("Disk"))
      .body("systems[1].detail", equalTo("RAM 40 %"))
      .body("birthdays.name", equalTo(listOf("Oma", "Tom")))
      .body("birthdays[0].inDays", equalTo(2))
      .body("birthdays[0].age", equalTo(80))
      .body("birthdays[1].age", nullValue())
      .body("weather.location", equalTo("München"))
  }

  @Test
  fun `page carries the texts for unavailable systems and missing birthdays`() {
    given().`when`().get("/ui/dashboard").then()
      .statusCode(200)
      .body(
        containsString("data-systems-unavailable=\"Status gerade nicht abrufbar\""),
        containsString("data-birthdays-none=\"Keine Geburtstage in den nächsten 4 Wochen.\""),
      )
  }

  @Test
  fun `api keeps the sample tiles without connections`() {
    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("systemsUnavailable", equalTo(false))
      .body("systems.status", hasItem("warn"))
      .body("birthdays[0].inDays", equalTo(5))
      .body("weather.location", equalTo("Zuhause (Beispiel)"))
  }

  @Test
  fun `api renders the rest of the dashboard when Grafana and the birthdays fail`() {
    `when`(systemStatus.getSystemStatus("widget-user")).thenReturn(GrafanaError.REMOTE_FAILURE.left())
    `when`(birthdays.getBirthdays("widget-user")).thenThrow(IllegalStateException("boom"))

    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("systemsUnavailable", equalTo(true))
      .body("systems", hasSize<Any>(0))
      .body("birthdays", hasSize<Any>(0))
      .body("load.days", hasSize<Any>(29))
      .body("weather.location", equalTo("Zuhause (Beispiel)"))
  }
}
