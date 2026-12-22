package de.chrgroth.familywall.application.quarkus

import io.quarkus.test.junit.QuarkusIntegrationTest
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.Test

// Renders the reduced /health page against the packaged artifact, exercising HealthStats and CronjobStats Qute bindings.
@QuarkusIntegrationTest
class HealthPageCheckIT {

  @Test
  fun `health page renders successfully with essential status cards`() {
    given()
      .cookie(SessionCookieForge.COOKIE_NAME, SessionCookieForge.forgeSessionCookie())
      .`when`()
      .get("/health")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="health-overall-status""""))
      .body(containsString("""data-testid="health-version-info""""))
      .body(containsString("""data-testid="health-database-status""""))
      .body(containsString("""data-testid="health-starters-status""""))
  }
}
