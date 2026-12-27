package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.adapter.`in`.web.CsrfTokenService
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.nextcloud.CalendarAssignment
import de.chrgroth.familywall.domain.model.nextcloud.CalendarRole
import de.chrgroth.familywall.domain.model.nextcloud.DiscoveredCalendar
import de.chrgroth.familywall.domain.model.nextcloud.NewCalendarRole
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudStatus
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudConnectionView
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudConnectionPort
import de.chrgroth.familywall.domain.port.weather.WeatherConnectionPort
import io.quarkus.test.InjectMock
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.not
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`

@QuarkusTest
@TestSecurity(user = "test-user", roles = ["USER"])
class NextcloudConnectionPageTests {
  @InjectMock
  lateinit var nextcloud: NextcloudConnectionPort

  @InjectMock
  lateinit var weather: WeatherConnectionPort

  @Inject
  lateinit var csrfTokenService: CsrfTokenService

  private val nonce = "nextcloud-connect-test-nonce"

  @Test
  fun `connections page is available to an authenticated user`() {
    `when`(nextcloud.get("test-user")).thenReturn(null.right())
    `when`(weather.getLocation("test-user")).thenReturn(null.right())

    given().`when`().get("/ui/me/connections").then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(
        containsString("Nextcloud"),
        containsString("Verbinden"),
        containsString("Nicht verbunden"),
        containsString("Wetter"),
        containsString("Kein Ort gewählt"),
        containsString("""data-connect-failed-message="Nextcloud ist von der Family Wall aus nicht erreichbar."""),
        containsString("""data-invalid-url-message="Bitte die vollständige Adresse der Nextcloud angeben"""),
        containsString("""data-login-button="In Nextcloud anmelden""""),
        containsString("""data-pending-message="Bitte in Nextcloud anmelden. Diese Seite prüft die Verbindung…""""),
      )
  }

  @Test
  fun `failed connect reports the error code so the page can tell an invalid address from an unreachable server`() {
    `when`(nextcloud.begin("test-user", "grolf")).thenReturn(NextcloudError.INVALID_SERVER_URL.left())
    `when`(nextcloud.begin("test-user", "https://cloud.example.org")).thenReturn(NextcloudError.REMOTE_FAILURE.left())

    connect("grolf").statusCode(400).body("error", equalTo("NEXTCLOUD-002"))
    connect("https://cloud.example.org").statusCode(400).body("error", equalTo("NEXTCLOUD-005"))
  }

  @Test
  fun `pending connection resumes waiting for the Nextcloud login after a reload`() {
    `when`(nextcloud.get("test-user")).thenReturn(
      NextcloudConnectionView("https://cloud.example.org", null, NextcloudStatus.PENDING, emptyList(), NewCalendarRole.SHOW, "https://cloud.example.org/login/v2/flow/abc").right(),
    )
    `when`(weather.getLocation("test-user")).thenReturn(null.right())

    given().`when`().get("/ui/me/connections").then()
      .statusCode(200)
      .body(containsString("""data-resume-url="https://cloud.example.org/login/v2/flow/abc""""), containsString("Anmeldung ausstehend"))
  }

  @Test
  fun `connected account shows calendar discovery`() {
    `when`(nextcloud.get("test-user")).thenReturn(
      NextcloudConnectionView("https://cloud.example.org", "chris", NextcloudStatus.CONNECTED, emptyList(), NewCalendarRole.SHOW, null).right(),
    )
    `when`(weather.getLocation("test-user")).thenReturn(null.right())

    given().`when`().get("/ui/me/connections").then()
      .statusCode(200)
      .body(containsString("id=\"nc-discover\""), not(containsString("data-resume-url")), not(containsString("id=\"nc-connect\"")))
      .body(containsString("data-testid=\"nc-server-url\""), containsString(">https://cloud.example.org</a> · chris"))
  }

  @Test
  fun `calendars and TODO lists are listed in separate groups with their own choices`() {
    val events = DiscoveredCalendar("personal", "Persönlich", null, setOf("VEVENT"), false, null, null)
    val todos = events.copy(components = setOf("VTODO"))
    `when`(nextcloud.get("test-user")).thenReturn(
      NextcloudConnectionView(
        "https://cloud.example.org", "chris", NextcloudStatus.CONNECTED,
        listOf(CalendarAssignment(events, CalendarRole.EVENTS, true), CalendarAssignment(todos, CalendarRole.TODOS, true)), NewCalendarRole.SHOW, null,
      ).right(),
    )
    `when`(weather.getLocation("test-user")).thenReturn(null.right())

    val html = given().`when`().get("/ui/me/connections").then().statusCode(200).extract().asString()
    val calendars = html.substringAfter(">Kalender</h3>").substringBefore(">TODO-Listen</h3>")
    val lists = html.substringAfter(">TODO-Listen</h3>").substringBefore("</table>")

    assertThat(calendars).contains("""data-key="personal#VEVENT" data-role="EVENTS_PRIVATE"""", """value="EVENTS_PRIVATE"""", """value="BIRTHDAYS"""").doesNotContain("TODOS_OPTIONAL", "type=\"checkbox\"")
    assertThat(lists).contains("""data-key="personal#VTODO" data-role="TODOS_PRIVATE"""", """value="TODOS_PRIVATE"""", """value="TODOS_OPTIONAL"""").doesNotContain("BIRTHDAYS", "EVENTS_PRIVATE", "type=\"checkbox\"")
  }

  private fun connect(serverUrl: String) =
    given().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", csrfTokenService.tokenForNonce(nonce)).formParam("serverUrl", serverUrl)
      .`when`().post("/ui/me/connections/connect").then()
}
