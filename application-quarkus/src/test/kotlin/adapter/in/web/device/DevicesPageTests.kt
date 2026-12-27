package de.chrgroth.familywall.adapter.`in`.web.device

import de.chrgroth.familywall.adapter.`in`.web.CsrfTokenService
import de.chrgroth.familywall.domain.model.device.DashboardWidget
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.device.DeviceTokenPort
import de.chrgroth.familywall.domain.port.device.ViewPresetsPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import io.restassured.specification.RequestSpecification
import jakarta.inject.Inject
import jakarta.ws.rs.core.MediaType
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.endsWith
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.not
import org.hamcrest.CoreMatchers.startsWith
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

@QuarkusTest
@TestSecurity(user = "devices-owner", roles = ["USER"])
class DevicesPageTests {
  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var deviceTokens: DeviceTokenPort

  @Inject
  lateinit var viewPresets: ViewPresetsPort

  @Inject
  lateinit var csrfTokenService: CsrfTokenService

  private val nonce = "devices-page-test-nonce"

  @BeforeEach
  fun setUp() {
    userRepository.findByUsername(Username("devices-owner"))?.let { userRepository.delete(it.id) }
    userRepository.save(User(UserId(UUID.randomUUID().toString()), Username("devices-owner"), "hash", setOf(UserRole.USER), Instant.now()))
  }

  private fun withCsrf(): RequestSpecification =
    given().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", csrfTokenService.tokenForNonce(nonce)).contentType(MediaType.APPLICATION_JSON)

  @Test
  fun `settings page lists the views and devices`() {
    deviceTokens.create("devices-owner", "Wand Flur")

    given().`when`().get("/ui/me/devices").then()
      .statusCode(200)
      .body(containsString("data-testid=\"view-pc-quer\""))
      .body(containsString("data-testid=\"view-wand\""))
      .body(containsString("Wand Flur"))
  }

  @Test
  fun `views are saved, shown on the dashboard and reset`() {
    withCsrf().body("""{"widgets":["events","todos"],"fontScalePercent":120}""").`when`().put("/ui/me/devices/views/phone").then()
      .statusCode(200)
      .body("id", equalTo("phone"))
      .body("widgets", equalTo(listOf("events", "todos")))
      .body("fontScalePercent", equalTo(120))

    given().`when`().get("/ui/dashboard").then()
      .statusCode(200)
      .body(containsString("data-wall=\"false\""))
      .body(containsString("&quot;id&quot;:&quot;phone&quot;,&quot;widgets&quot;:[&quot;events&quot;,&quot;todos&quot;],&quot;fontScalePercent&quot;:120"))
      .body(containsString("name=\"csrf-token\""))

    withCsrf().`when`().delete("/ui/me/devices/views/phone").then().statusCode(200).body("fontScalePercent", equalTo(100))
    assertThat(viewPresets.getPresets("devices-owner").getOrNull()!!.first { it.id.key == "phone" }.widgets).hasSize(DashboardWidget.entries.size)
  }

  @Test
  fun `invalid views are rejected`() {
    withCsrf().body("""{"widgets":[],"fontScalePercent":500}""").`when`().put("/ui/me/devices/views/wand").then().statusCode(400)
    withCsrf().body("""{"widgets":["nope"],"fontScalePercent":100}""").`when`().put("/ui/me/devices/views/wand").then().statusCode(400)
    withCsrf().body("""{"widgets":[]}""").`when`().put("/ui/me/devices/views/wand").then().statusCode(400)
    withCsrf().body("""{"widgets":[],"fontScalePercent":100}""").`when`().put("/ui/me/devices/views/tv").then().statusCode(404)
  }

  @Test
  fun `changes need the CSRF header`() {
    given().contentType(MediaType.APPLICATION_JSON).body("""{"name":"Wand"}""").`when`().post("/ui/me/devices/tokens").then().statusCode(403)
    given().contentType(MediaType.APPLICATION_JSON).body("""{"widgets":[],"fontScalePercent":100}""").`when`().put("/ui/me/devices/views/wand").then().statusCode(403)
    given().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", "forged").contentType(MediaType.APPLICATION_JSON).body("""{"name":"Wand"}""")
      .`when`().post("/ui/me/devices/tokens").then().statusCode(403)
    assertThat(deviceTokens.list("devices-owner").getOrNull()).isEmpty()
  }

  @Test
  fun `device link is created once, listed without token and revoked`() {
    val link = withCsrf().body("""{"name":"Wand Küche"}""").`when`().post("/ui/me/devices/tokens").then()
      .statusCode(201)
      .header("Cache-Control", "no-store")
      .body("name", equalTo("Wand Küche"))
      .body("link", startsWith("/device#"))
      .extract().path<String>("link")
    val token = link.substringAfter('#')
    val id = deviceTokens.list("devices-owner").getOrNull()!!.single().id

    given().`when`().get("/ui/me/devices").then().statusCode(200).body(containsString("Wand Küche")).body(not(containsString(token)))
    assertThat(deviceTokens.authenticate(token)?.username).isEqualTo("devices-owner")

    withCsrf().`when`().delete("/ui/me/devices/tokens/$id").then().statusCode(204)
    assertThat(deviceTokens.authenticate(token)).isNull()
    withCsrf().`when`().delete("/ui/me/devices/tokens/$id").then().statusCode(404)
  }

  @Test
  fun `devices of other users cannot be revoked`() {
    val other = User(UserId(UUID.randomUUID().toString()), Username("devices-other-${UUID.randomUUID()}"), "hash", setOf(UserRole.USER), Instant.now())
      .also { userRepository.save(it) }
    val foreign = deviceTokens.create(other.username.value, "Fremd").getOrNull()!!

    withCsrf().`when`().delete("/ui/me/devices/tokens/${foreign.device.id}").then().statusCode(404)
    assertThat(deviceTokens.authenticate(foreign.token)).isNotNull()
  }

  @Test
  fun `former settings overview redirects to the dashboard`() {
    given().redirects().follow(false).`when`().get("/ui/me").then().statusCode(303).header("Location", endsWith("/ui/dashboard"))
  }
}
