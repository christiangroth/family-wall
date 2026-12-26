package de.chrgroth.familywall.adapter.`in`.web.device

import de.chrgroth.familywall.adapter.`in`.web.CsrfTokenService
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.model.project.ProjectGoalId
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.device.DeviceTokenPort
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.restassured.RestAssured.given
import io.restassured.specification.RequestSpecification
import jakarta.inject.Inject
import jakarta.ws.rs.core.MediaType
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.endsWith
import org.hamcrest.CoreMatchers.not
import org.hamcrest.Matchers.containsStringIgnoringCase
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

/** Real authentication via the device cookie (no @TestSecurity): a device token may only read the wall view. */
@QuarkusTest
class DeviceTokenAccessTests {
  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var projectRepository: ProjectRepositoryPort

  @Inject
  lateinit var deviceTokens: DeviceTokenPort

  @Inject
  lateinit var csrfTokenService: CsrfTokenService

  private lateinit var owner: User
  private lateinit var project: Project
  private lateinit var token: String
  private lateinit var deviceId: String
  private val nonce = "device-access-test-nonce"

  // Each test gets its own client IP, so failed token checks never hit the shared login rate limit of other tests.
  private val ip = "10.13.${(0..255).random()}.${(1..254).random()}"

  @BeforeEach
  fun setUp() {
    owner = User(UserId(UUID.randomUUID().toString()), Username("device-owner-${UUID.randomUUID()}"), "hash", setOf(UserRole.USER), Instant.now())
      .also { userRepository.save(it) }
    project = Project(ProjectId(UUID.randomUUID().toString()), owner.id, null, "Wand", goals = listOf(ProjectGoal(ProjectGoalId("g1"), "Ziel", null)))
      .also { projectRepository.save(it) }
    val created = deviceTokens.create(owner.username.value, "Wand Küche").getOrNull()!!
    token = created.token
    deviceId = created.device.id
  }

  private fun device(): RequestSpecification = given().redirects().follow(false).header("X-Forwarded-For", ip).cookie("app-device", token)

  private fun deviceWithCsrf(): RequestSpecification =
    device().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", csrfTokenService.tokenForNonce(nonce)).contentType(MediaType.APPLICATION_JSON)

  @Test
  fun `device token can read the dashboard page in the read-only wall view`() {
    device().`when`().get("/ui/dashboard").then()
      .statusCode(200)
      .body(containsString("data-wall=\"true\""))
      .body(containsString("&quot;wand&quot;"))
      .body(not(containsString("&quot;pc-quer&quot;")))
      .body(not(containsString("name=\"csrf-token\"")))
      .body(not(containsString("data-testid=\"header-menu-button\"")))
  }

  @Test
  fun `device token can read the dashboard data of its owner`() {
    device().`when`().get("/api/dashboard").then().statusCode(200)
  }

  @Test
  fun `device token cannot change the focus`() {
    deviceWithCsrf().body("""{"text":"Neues Ziel"}""").`when`().post("/api/dashboard/focus/projects/${project.id.value}/goals").then()
      .statusCode(307)
    deviceWithCsrf().body("""{"done":true}""").`when`().put("/api/dashboard/focus/projects/${project.id.value}/goals/g1/status").then()
      .statusCode(307)
    deviceWithCsrf().body("""{"due":"2030-01-01"}""").`when`().put("/api/dashboard/focus/projects/${project.id.value}/goals/g1/due").then()
      .statusCode(307)

    val goals = projectRepository.findById(project.id)!!.goals
    assertThat(goals.map { it.text }).containsExactly("Ziel")
    assertThat(goals.single().dueDate).isNull()
  }

  @Test
  fun `device token cannot open settings or other pages`() {
    listOf("/ui/me", "/ui/me/devices", "/ui/me/connections", "/ui/me/planning", "/ui/profile", "/ui/admin/dashboard", "/api/dashboard/focus").forEach { path ->
      device().`when`().get(path).then().statusCode(307).header("Location", endsWith("/"))
    }
  }

  @Test
  fun `device token cannot manage devices or views`() {
    deviceWithCsrf().body("""{"name":"Noch eins"}""").`when`().post("/ui/me/devices/tokens").then().statusCode(307)
    deviceWithCsrf().`when`().delete("/ui/me/devices/tokens/$deviceId").then().statusCode(307)
    deviceWithCsrf().body("""{"widgets":[],"fontScalePercent":100}""").`when`().put("/ui/me/devices/views/wand").then().statusCode(307)

    assertThat(deviceTokens.list(owner.username.value).getOrNull()!!.map { it.id }).containsExactly(deviceId)
  }

  @Test
  fun `revoked device token is rejected and its cookie cleared`() {
    deviceTokens.revoke(owner.username.value, deviceId)

    device().`when`().get("/api/dashboard").then()
      .statusCode(307)
      .header("Location", endsWith("/"))
      .header("Set-Cookie", containsString("app-device=;"))
    device().`when`().get("/ui/dashboard").then().statusCode(307)
  }

  @Test
  fun `device token of a deactivated user is rejected`() {
    userRepository.save(owner.copy(active = false))

    device().`when`().get("/api/dashboard").then().statusCode(307)
  }

  @Test
  fun `invalid device tokens are rate limited like the login`() {
    repeat(10) {
      given().redirects().follow(false).header("X-Forwarded-For", ip).cookie("app-device", "x".repeat(43)).`when`().get("/api/dashboard").then().statusCode(307)
    }
    // the valid token is no longer even checked for this IP within the window
    device().`when`().get("/api/dashboard").then().statusCode(307)
  }

  @Test
  fun `activation sets the device cookie only for a valid token`() {
    given().`when`().get("/device").then().statusCode(200).header("Referrer-Policy", "no-referrer")

    given().header("X-Forwarded-For", ip).contentType(MediaType.APPLICATION_JSON).body("""{"token":"$token"}""")
      .`when`().post("/device/session").then()
      .statusCode(204)
      .header("Set-Cookie", containsString("app-device=$token"))
      .header("Set-Cookie", containsStringIgnoringCase("httponly"))

    given().header("X-Forwarded-For", ip).contentType(MediaType.APPLICATION_JSON).body("""{"token":"${token.reversed()}"}""")
      .`when`().post("/device/session").then()
      .statusCode(401)
      .header("Set-Cookie", not(containsString("app-device=")))
  }

  @Test
  fun `activation is rate limited per client IP`() {
    repeat(10) {
      given().header("X-Forwarded-For", ip).contentType(MediaType.APPLICATION_JSON).body("""{"token":"nope"}""").`when`().post("/device/session").then().statusCode(401)
    }
    given().header("X-Forwarded-For", ip).contentType(MediaType.APPLICATION_JSON).body("""{"token":"$token"}""").`when`().post("/device/session").then().statusCode(429)
  }

  @Test
  fun `a normal session is unaffected by a device cookie`() {
    // without a session the device cookie only opens the wall view; the login page stays the login page
    device().`when`().get("/").then().statusCode(200).body(containsString("action=\"/login\""))
  }
}
