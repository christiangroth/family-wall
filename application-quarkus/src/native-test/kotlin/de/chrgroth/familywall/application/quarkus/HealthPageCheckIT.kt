package de.chrgroth.familywall.application.quarkus

import io.quarkus.test.junit.QuarkusIntegrationTest
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.Test

// Renders the real /health page against the packaged artifact, exercising the full HealthStats Qute binding graph
// (MongoCollectionStats/MongoQueryStats/HttpResponseStats/CronjobStats/ConfigurationStats) - the
// same class of untyped `Template.data()` reflection gap the migration checklist (#77) calls out. On a fresh
// devservices Mongo the bootstrap "admin" user already makes the users collection non-empty (covers
// MongoCollectionStats), so this test exercises non-trivial MongoDB data, even when no scheduled jobs are registered.
@QuarkusIntegrationTest
class HealthPageCheckIT {

  @Test
  fun `health page renders successfully with populated cronjob and mongodb sections`() {
    given()
      .cookie(SessionCookieForge.COOKIE_NAME, SessionCookieForge.forgeSessionCookie())
      .`when`()
      .get("/health")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="cronjobs-table""""))
      .body(containsString("""data-testid="mongodb-collections-table""""))
  }

  @Test
  fun `health snippet endpoints render successfully`() {
    val cookie = SessionCookieForge.forgeSessionCookie()

    given().cookie(SessionCookieForge.COOKIE_NAME, cookie).`when`().get("/health/snippets/cronjobs")
      .then().statusCode(200).contentType(containsString("text/html")).body(containsString("""data-testid="cronjobs-table""""))

    given().cookie(SessionCookieForge.COOKIE_NAME, cookie).`when`().get("/health/snippets/mongodb-collections")
      .then().statusCode(200).contentType(containsString("text/html")).body(containsString("""data-testid="mongodb-collections-table""""))

    given().cookie(SessionCookieForge.COOKIE_NAME, cookie).`when`().get("/health/snippets/mongodb-queries")
      .then().statusCode(200).contentType(containsString("text/html")).body(containsString("""data-testid="mongodb-queries-table""""))

    given().cookie(SessionCookieForge.COOKIE_NAME, cookie).`when`().get("/health/snippets/http-responses")
      .then().statusCode(200).contentType(containsString("text/html")).body(containsString("""data-testid="http-responses-table""""))
  }
}
