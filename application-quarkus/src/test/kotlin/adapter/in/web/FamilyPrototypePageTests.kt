package de.chrgroth.familywall.adapter.`in`.web

import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.Test

@QuarkusTest
@TestSecurity(user = "test-user", roles = ["USER"])
class FamilyPrototypePageTests {

  @Test
  fun `family overview shows mock families`() {
    given()
      .`when`()
      .get("/ui/dashboard")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="family-card""""))
      .body(containsString("Familie Schmidt"))
  }

  @Test
  fun `family dashboard shows members and calendar events`() {
    given()
      .`when`()
      .get("/ui/schmidt-family/dashboard")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="family-name""""))
      .body(containsString("""data-testid="event-row""""))
  }

  @Test
  fun `family users page shows members table`() {
    given()
      .`when`()
      .get("/ui/schmidt-family/users")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="members-table""""))
  }

  @Test
  fun `family calendars page shows calendars table`() {
    given()
      .`when`()
      .get("/ui/schmidt-family/calendars")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="calendars-table""""))
  }
}
