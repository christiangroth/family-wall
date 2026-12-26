package de.chrgroth.familywall.adapter.`in`.web

import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import io.restassured.response.ValidatableResponse
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test

@QuarkusTest
class GearMenuTests {

  private fun profilePage(): ValidatableResponse = given().`when`().get("/ui/profile").then().statusCode(200)

  private fun testId(id: String) = containsString("""data-testid="$id"""")

  @Test
  @TestSecurity(user = "test-user-gear", roles = ["USER"])
  fun `shell page renders the gear menu with the personal entries for a user`() {
    profilePage().body(
      testId("header-menu-button"),
      containsString("""aria-haspopup="menu""""),
      testId("gear-menu"),
      testId("theme-toggle-button"),
      testId("profile-link"),
      testId("logout-link"),
      testId("planning-link"),
      testId("devices-link"),
      testId("connections-link"),
      testId("back-link"),
      containsString("/dashboard/gear-menu.js"),
      not(testId("admin-link")),
      not(testId("language-toggle-button")),
      not(testId("health-link")),
      not(testId("github-link")),
      not(testId("technical-menu")),
    )
  }

  @Test
  @TestSecurity(user = "test-user-gear", roles = ["ADMIN"])
  fun `shell page renders administration and technical entries in the gear menu for an admin`() {
    profilePage().body(
      testId("planning-link"),
      testId("admin-link"),
      testId("health-link"),
      testId("mongodb-atlas-link"),
      testId("docs-link"),
      testId("release-notes-link"),
      testId("version-link"),
      testId("github-link"),
      containsString("""role="separator""""),
      not(testId("language-toggle-button")),
    )
  }

  @Test
  @TestSecurity(user = "test-user-gear", roles = ["MONITORING"])
  fun `shell page renders language toggle and technical entries but no administration for monitoring`() {
    profilePage().body(
      testId("language-toggle-button"),
      testId("health-link"),
      testId("github-link"),
      not(testId("admin-link")),
    )
  }
}
