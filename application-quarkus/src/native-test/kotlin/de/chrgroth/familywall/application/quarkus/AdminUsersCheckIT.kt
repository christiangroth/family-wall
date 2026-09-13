package de.chrgroth.familywall.application.quarkus

import io.quarkus.test.junit.QuarkusIntegrationTest
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.Test

// Renders the real /ui/admin/users page against the packaged artifact, exercising the User/UserRole Qute bindings -
// the exact class of untyped `Template.data()` reflection gap the migration checklist (#77) calls out. The bootstrap
// "admin" user (created by AdminUserInitializerStarter on every fresh startup) makes the bound `users` list
// non-empty by construction, so this test renders real populated data rather than just an empty/fresh state.
@QuarkusIntegrationTest
class AdminUsersCheckIT {

  @Test
  fun `admin users page renders the bootstrap admin user`() {
    given()
      .cookie(SessionCookieForge.COOKIE_NAME, SessionCookieForge.forgeSessionCookie())
      .`when`()
      .get("/ui/admin/users")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="users-table""""))
      .body(containsString(SessionCookieForge.ADMIN_USERNAME))
      .body(containsString("ADMIN"))
  }

  @Test
  fun `admin users table fragment renders successfully`() {
    given()
      .cookie(SessionCookieForge.COOKIE_NAME, SessionCookieForge.forgeSessionCookie())
      .`when`()
      .get("/ui/admin/users/table")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="users-table""""))
      .body(containsString(SessionCookieForge.ADMIN_USERNAME))
  }
}
