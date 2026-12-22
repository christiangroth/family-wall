package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.right
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudConnectionPort
import de.chrgroth.familywall.domain.port.weather.WeatherConnectionPort
import io.quarkus.test.InjectMock
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`

@QuarkusTest
@TestSecurity(user = "test-user", roles = ["USER"])
class NextcloudConnectionPageTests {
  @InjectMock
  lateinit var nextcloud: NextcloudConnectionPort

  @InjectMock
  lateinit var weather: WeatherConnectionPort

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
        containsString("""data-connect-failed-message="Verbindung konnte nicht gestartet werden.""""),
        containsString("""data-pending-message="Bitte in Nextcloud anmelden. Diese Seite prüft die Verbindung…""""),
      )
  }
}
