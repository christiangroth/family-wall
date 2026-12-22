package de.chrgroth.familywall.adapter.`in`.web

import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test

@QuarkusTest
@TestSecurity(user = "test-user-a", roles = ["ADMIN"])
class HealthPageTests {

  @Test
  fun `health page is available and displays essential status cards`() {
    given()
      .`when`()
      .get("/health")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("Systemstatus"))
      .body(containsString("""data-testid="health-overall-status""""))
      .body(containsString("""data-testid="health-version-info""""))
      .body(containsString("""data-testid="health-database-status""""))
      .body(containsString("""data-testid="health-starters-status""""))
  }

  @Test
  fun `health page displays cronjobs section and omits removed monitoring sections`() {
    given()
      .`when`()
      .get("/health")
      .then()
      .statusCode(200)
      .body(containsString("""id="health-section""""))
      .body(containsString("Cronjobs"))
      .body(not(containsString("""id="snippet-mongodb-collections"""")))
      .body(not(containsString("""id="snippet-mongodb-queries"""")))
      .body(not(containsString("""id="snippet-http-responses"""")))
      .body(not(containsString("/health/events")))
  }

  @Test
  fun `health page contains expected technical menu links without removed pages`() {
    given()
      .`when`()
      .get("/health")
      .then()
      .statusCode(200)
      .body(containsString("""data-testid="health-link""""))
      .body(containsString("""data-testid="grafana-logs-link""""))
      .body(containsString("https://grafana.example.org/d/q-family-wall-logs/quarkus-logs"))
      .body(containsString("""data-testid="grafana-overview-link""""))
      .body(containsString("https://grafana.example.org/d/q-family-wall-overview/overview"))
      .body(containsString("""data-testid="grafana-technical-overview-link""""))
      .body(containsString("https://grafana.example.org/d/q-family-wall-technical/technical-overview"))
      .body(containsString("""data-testid="mongodb-atlas-link""""))
      .body(containsString("https://cloud.mongodb.com"))
      .body(not(containsString("""data-testid="config-link"""")))
      .body(not(containsString("""data-testid="logs-ui-link"""")))
      .body(not(containsString("""data-testid="mongodb-viewer-link"""")))
  }

  @Test
  @TestSecurity(user = "monitoring-user", roles = ["MONITORING"])
  fun `monitoring role can access health page`() {
    given()
      .`when`()
      .get("/health")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
  }

  @Test
  fun `removed monitoring endpoints return 404`() {
    listOf(
      "/config",
      "/logs",
      "/mongodb-viewer",
      "/health/events",
      "/health/snippets/cronjobs",
      "/health/snippets/mongodb-collections",
      "/health/snippets/mongodb-queries",
      "/health/snippets/http-responses",
    ).forEach { path ->
      given()
        .`when`()
        .get(path)
        .then()
        .statusCode(404)
    }
  }
}
