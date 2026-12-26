package de.chrgroth.familywall.adapter.`in`.web

import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.Test

@QuarkusTest
@TestSecurity(user = "test-admin", roles = ["ADMIN"])
class AdminDashboardPageTests {

  @Test
  fun `admin dashboard shows user count tile`() {
    given()
      .`when`()
      .get("/ui/admin/dashboard")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="user-count-tile""""))
  }

  @Test
  fun `admin dashboard leads back to the dashboard`() {
    given().`when`().get("/ui/admin/dashboard").then()
      .statusCode(200)
      .body(containsString("""href="/ui/dashboard" class="shell-back" data-testid="back-link""""))
  }

  @Test
  fun `dashboard page offers the admin entry in the header menu to admins`() {
    given().`when`().get("/ui/dashboard").then().statusCode(200).body(containsString("data-testid=\"admin-link\""))
  }
}
