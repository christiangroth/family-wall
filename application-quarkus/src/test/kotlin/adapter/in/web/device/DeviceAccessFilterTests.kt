package de.chrgroth.familywall.adapter.`in`.web.device

import de.chrgroth.familywall.adapter.`in`.web.CsrfTokenService
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.SecurityAttribute
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import jakarta.ws.rs.core.MediaType
import org.junit.jupiter.api.Test

/** Defense in depth: even if a device identity reached other endpoints, the DeviceAccessFilter refuses everything but the wall view. */
@QuarkusTest
@TestSecurity(user = "device-filter-user", attributes = [SecurityAttribute(key = "device-id", value = "device-1")])
class DeviceAccessFilterTests {
  @Inject
  lateinit var csrfTokenService: CsrfTokenService

  @Test
  fun `device identity is refused for writes, settings and other pages`() {
    val nonce = "device-filter-test-nonce"
    given().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", csrfTokenService.tokenForNonce(nonce)).contentType(MediaType.APPLICATION_JSON)
      .body("""{"text":"x"}""").`when`().post("/api/dashboard/focus/projects/p1/goals").then().statusCode(403)
    given().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", csrfTokenService.tokenForNonce(nonce)).contentType(MediaType.APPLICATION_JSON)
      .body("""{"name":"x"}""").`when`().post("/ui/me/devices/tokens").then().statusCode(403)
    listOf("/ui/me", "/ui/me/devices", "/ui/me/connections", "/ui/profile", "/api/dashboard/focus").forEach { path ->
      given().redirects().follow(false).`when`().get(path).then().statusCode(403)
    }
  }

  @Test
  fun `device identity may read the wall view`() {
    given().`when`().get("/ui/dashboard").then().statusCode(200)
  }
}
