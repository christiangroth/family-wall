package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudConnectionPort
import de.chrgroth.familywall.domain.port.weather.WeatherConnectionPort
import io.quarkus.test.InjectMock
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.equalTo
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`

@QuarkusTest
@TestSecurity(user = "test-user", roles = ["USER"])
class WeatherConnectionPageTests {
  @InjectMock
  lateinit var nextcloud: NextcloudConnectionPort

  @InjectMock
  lateinit var weather: WeatherConnectionPort

  private val munich = WeatherLocation("München", 48.13743, 11.57549, "Deutschland", "Bayern", "Europe/Berlin")

  @Test
  fun `connections page renders saved weather location`() {
    `when`(nextcloud.get("test-user")).thenReturn(null.right())
    `when`(weather.getLocation("test-user")).thenReturn(munich.right())

    given().`when`().get("/ui/me/connections").then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(
        containsString("Wetter"),
        containsString("München, Bayern, Deutschland"),
        containsString("48.13743, 11.57549"),
        containsString("Ort entfernen"),
      )
  }

  @Test
  fun `search endpoint returns locations from weather port`() {
    `when`(weather.searchLocations("München")).thenReturn(listOf(munich).right())

    given().queryParam("q", "München").`when`().get("/ui/me/connections/weather/search").then()
      .statusCode(200)
      .body("[0].name", equalTo("München"))
      .body("[0].country", equalTo("Deutschland"))
      .body("[0].admin1", equalTo("Bayern"))
  }

  @Test
  fun `search endpoint maps invalid query to 400`() {
    `when`(weather.searchLocations("a")).thenReturn(WeatherError.INVALID_QUERY.left())

    given().queryParam("q", "a").`when`().get("/ui/me/connections/weather/search").then()
      .statusCode(400)
  }

  @Test
  fun `save location endpoint stores valid location and rejects invalid coordinates`() {
    `when`(weather.saveLocation("test-user", munich)).thenReturn(munich.right())

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "München")
      .formParam("latitude", "48.13743")
      .formParam("longitude", "11.57549")
      .formParam("country", "Deutschland")
      .formParam("admin1", "Bayern")
      .formParam("timezone", "Europe/Berlin")
      .`when`()
      .post("/ui/me/connections/weather/location")
      .then()
      .statusCode(200)
      .body("name", equalTo("München"))

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "München")
      .formParam("latitude", "not-a-number")
      .formParam("longitude", "11.57549")
      .`when`()
      .post("/ui/me/connections/weather/location")
      .then()
      .statusCode(400)
  }

  @Test
  fun `clear location endpoint returns 204`() {
    `when`(weather.clearLocation("test-user")).thenReturn(Unit.right())

    given().`when`().post("/ui/me/connections/weather/clear").then()
      .statusCode(204)
  }
}
