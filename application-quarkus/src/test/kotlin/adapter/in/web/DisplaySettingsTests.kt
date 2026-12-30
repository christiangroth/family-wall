package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.domain.model.user.DashboardTab
import de.chrgroth.familywall.domain.model.user.DisplaySettings
import de.chrgroth.familywall.domain.model.user.FontSize
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.InjectMock
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import io.restassured.specification.RequestSpecification
import jakarta.inject.Inject
import jakarta.ws.rs.core.MediaType
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.endsWith
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.Instant

private val displayUser = User(UserId("display-user-id"), Username("display-user"), "hash", setOf(UserRole.USER), Instant.EPOCH)

@QuarkusTest
@TestSecurity(user = "display-user", roles = ["USER"])
class DisplaySettingsTests {

  @InjectMock
  lateinit var users: UserRepositoryPort

  @Inject
  lateinit var csrfTokenService: CsrfTokenService

  @BeforeEach
  fun setUp() {
    `when`(users.findByUsername(Username("display-user"))).thenReturn(displayUser)
  }

  private fun storedSettings(settings: DisplaySettings) {
    `when`(users.findByUsername(Username("display-user"))).thenReturn(displayUser.copy(displaySettings = settings))
  }

  private fun displayForm(): RequestSpecification {
    val nonce = "display-settings-test-nonce"
    return given()
      .redirects().follow(false)
      .cookie("_csrf-nonce", nonce)
      .contentType(MediaType.APPLICATION_FORM_URLENCODED)
      .formParam("_csrf", csrfTokenService.tokenForNonce(nonce))
  }

  @Test
  fun `profile page shows the display settings with the defaults checked`() {
    given().`when`().get("/ui/profile").then()
      .statusCode(200)
      .body(
        containsString("""data-testid="display-settings-heading""""),
        containsString("""action="/ui/profile/display""""),
        containsString("""value="heute" id="display-tab-heute" checked"""),
        containsString("""value="status" id="display-tab-status" checked"""),
        containsString("""<option value="normal" selected>Normal</option>"""),
        containsString("Sehr groß"),
      )
  }

  @Test
  fun `profile page reflects the stored display settings`() {
    storedSettings(DisplaySettings(setOf(DashboardTab.WEEK), FontSize.LARGE))

    given().`when`().get("/ui/profile").then()
      .statusCode(200)
      .body(
        containsString("""value="woche" id="display-tab-woche" checked"""),
        not(containsString("""value="heute" id="display-tab-heute" checked""")),
        containsString("""<option value="large" selected>Groß</option>"""),
        not(containsString("""<option value="normal" selected>""")),
      )
  }

  @Test
  fun `saving the display settings stores the chosen tabs and font size`() {
    displayForm()
      .formParam("tab", "heute")
      .formParam("tab", "fokus")
      .formParam("fontSize", "x-large")
      .`when`().post("/ui/profile/display")
      .then()
      .statusCode(303)
      .header("Location", endsWith("/ui/profile/success?msg=display-changed"))

    val saved = ArgumentCaptor.forClass(User::class.java)
    verify(users).save(saved.capture() ?: displayUser)
    assertThat(saved.value.displaySettings).isEqualTo(DisplaySettings(setOf(DashboardTab.TODAY, DashboardTab.FOCUS), FontSize.EXTRA_LARGE))
  }

  @Test
  fun `saving without any tab is rejected`() {
    displayForm()
      .formParam("fontSize", "normal")
      .`when`().post("/ui/profile/display")
      .then()
      .statusCode(303)
      .header("Location", endsWith("/ui/profile/error?error=PROFILE-006"))

    verify(users, never()).save(any(User::class.java) ?: displayUser)
  }

  @Test
  fun `saving an unknown font size or tab is rejected`() {
    displayForm()
      .formParam("tab", "heute")
      .formParam("fontSize", "huge")
      .`when`().post("/ui/profile/display")
      .then()
      .statusCode(303)
      .header("Location", endsWith("/ui/profile/error?error=PROFILE-007"))
    displayForm()
      .formParam("tab", "unknown")
      .formParam("fontSize", "normal")
      .`when`().post("/ui/profile/display")
      .then()
      .statusCode(303)
      .header("Location", endsWith("/ui/profile/error?error=PROFILE-007"))

    verify(users, never()).save(any(User::class.java) ?: displayUser)
  }

  @Test
  fun `saving without a valid csrf token is rejected`() {
    given()
      .redirects().follow(false)
      .contentType(MediaType.APPLICATION_FORM_URLENCODED)
      .formParam("tab", "heute")
      .formParam("fontSize", "normal")
      .`when`().post("/ui/profile/display")
      .then()
      .statusCode(303)
      .header("Location", endsWith("/ui/profile/error?error=csrf"))

    verify(users, never()).save(any(User::class.java) ?: displayUser)
  }

  @Test
  fun `error page explains a missing tab`() {
    given().`when`().get("/ui/profile/error?error=PROFILE-006").then()
      .statusCode(200)
      .body(containsString("Mindestens ein Tab muss sichtbar bleiben."))
  }

  @Test
  fun `dashboard gets all tabs and the normal font size by default`() {
    given().`when`().get("/ui/dashboard").then()
      .statusCode(200)
      .body(
        containsString("""<html lang="de" data-font-size="normal" data-boot data-loading>"""),
        containsString("""data-tabs="heute,woche,fokus,status""""),
      )
  }

  @Test
  fun `dashboard reflects the stored display settings`() {
    storedSettings(DisplaySettings(setOf(DashboardTab.STATUS, DashboardTab.WEEK), FontSize.SMALL))

    given().`when`().get("/ui/dashboard").then()
      .statusCode(200)
      .body(
        containsString("""<html lang="de" data-font-size="small" data-boot data-loading>"""),
        containsString("""data-tabs="woche,status""""),
      )
  }

  @Test
  fun `planning page uses the stored font size`() {
    storedSettings(DisplaySettings(setOf(DashboardTab.TODAY), FontSize.LARGE))

    given().`when`().get("/ui/me/planning").then()
      .statusCode(200)
      .body(containsString("""<html lang="de" data-font-size="large">"""))
  }
}
