package de.chrgroth.familywall.adapter.`in`.web

import io.quarkus.test.junit.QuarkusTest
import io.restassured.RestAssured.given
import jakarta.ws.rs.core.MediaType
import org.eclipse.microprofile.config.ConfigProvider
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.startsWith
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test

@QuarkusTest
class LoginPageTests {

  @Test
  fun `login page is available and displays login button`() {
    given()
      .`when`()
      .get("/")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="login-button""""))
  }

  @Test
  fun `login page displays username and password fields`() {
    given()
      .`when`()
      .get("/")
      .then()
      .statusCode(200)
      .body(containsString("""name="username""""))
      .body(containsString("""name="password""""))
      .body(containsString("""action="/login""""))
  }

  @Test
  fun `login page displays configured application title`() {
    val appName = ConfigProvider.getConfig().getValue("quarkus.application.name", String::class.java)

    given()
      .`when`()
      .get("/")
      .then()
      .statusCode(200)
      .body(containsString(appName))
  }

  @Test
  fun `login page header shows neither brand nor version`() {
    given()
      .`when`()
      .get("/")
      .then()
      .statusCode(200)
      .body(not(containsString("""class="app-version""")))
      .body(not(containsString("""class="shell-brand""")))
  }

  @Test
  fun `login page does not display health indicator icons`() {
    given()
      .`when`()
      .get("/")
      .then()
      .statusCode(200)
      .body(not(containsString("""id="navbar-health-indicators"""")))
      .body(not(containsString("""data-testid="navbar-playback-icon"""")))
  }

  @Test
  fun `login page does not create navbar sse connection`() {
    given()
      .`when`()
      .get("/")
      .then()
      .statusCode(200)
      .body(not(containsString("updateNavbarPlaybackStatus")))
  }
}

@QuarkusTest
class LoginRedirectTests {

  @Test
  fun `login with blank username redirects to login page with error using see other`() {
    given()
      .redirects().follow(false)
      .contentType(MediaType.APPLICATION_FORM_URLENCODED)
      .formParam("username", "")
      .formParam("password", "secret")
      .`when`()
      .post("/login")
      .then()
      .statusCode(303)
      .header("Location", containsString("/?error="))
  }

  @Test
  fun `login with blank password redirects to login page with error using see other`() {
    given()
      .redirects().follow(false)
      .contentType(MediaType.APPLICATION_FORM_URLENCODED)
      .formParam("username", "admin")
      .formParam("password", "")
      .`when`()
      .post("/login")
      .then()
      .statusCode(303)
      .header("Location", containsString("/?error="))
  }

  @Test
  fun `redirect after login keeps the https scheme set by the reverse proxy`() {
    given()
      .redirects().follow(false)
      .header("X-Forwarded-Proto", "https")
      .header("X-Forwarded-Host", "app.example")
      .contentType(MediaType.APPLICATION_FORM_URLENCODED)
      .formParam("username", "unknown-user")
      .formParam("password", "wrong-password")
      .`when`()
      .post("/login")
      .then()
      .statusCode(303)
      .header("Location", startsWith("https://app.example/"))
  }

  @Test
  fun `login with invalid credentials redirects to login page with error using see other`() {
    given()
      .redirects().follow(false)
      .contentType(MediaType.APPLICATION_FORM_URLENCODED)
      .formParam("username", "unknown-user")
      .formParam("password", "wrong-password")
      .`when`()
      .post("/login")
      .then()
      .statusCode(303)
      .header("Location", containsString("/?error="))
  }
}
