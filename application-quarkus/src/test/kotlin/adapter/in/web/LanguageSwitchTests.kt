package de.chrgroth.familywall.adapter.`in`.web

import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test

@QuarkusTest
@TestSecurity(user = "test-monitoring", roles = ["MONITORING"])
class LanguageSwitchMonitoringTests {

  @Test
  fun `default locale without a language cookie is german`() {
    given()
      .`when`()
      .get("/health")
      .then()
      .statusCode(200)
      .body(containsString("""<html lang="de">"""))
  }

  @Test
  fun `language toggle button is offered to monitoring users`() {
    given()
      .`when`()
      .get("/health")
      .then()
      .statusCode(200)
      .body(containsString("""data-testid="language-toggle-button""""))
  }

  @Test
  fun `xx pseudo-locale cookie is honored for monitoring users`() {
    given()
      .cookie("lang", "xx")
      .`when`()
      .get("/health")
      .then()
      .statusCode(200)
      .body(containsString("""<html lang="xx">"""))
  }
}

@QuarkusTest
@TestSecurity(user = "test-user", roles = ["USER"])
class LanguageSwitchUserTests {

  @Test
  fun `language toggle button is not offered to non-monitoring users`() {
    given()
      .`when`()
      .get("/ui/profile")
      .then()
      .statusCode(200)
      .body(not(containsString("""data-testid="language-toggle-button"""")))
  }

  @Test
  fun `xx pseudo-locale cookie is ignored for non-monitoring users`() {
    given()
      .cookie("lang", "xx")
      .`when`()
      .get("/ui/profile")
      .then()
      .statusCode(200)
      .body(containsString("""<html lang="de">"""))
      .body(not(containsString("""<html lang="xx">""")))
  }
}
