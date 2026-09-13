package de.chrgroth.familywall.application.quarkus

import io.quarkus.test.junit.QuarkusIntegrationTest
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test

// ApiResult (the JSON body every mutation endpoint - admin/calendar/family/plan - responds with) is only ever
// returned wrapped in a generic `Response`, never as a resource method's declared return type. Quarkus's build-time
// Jackson reflection registration relies on statically inspecting method signatures, so it can't see ApiResult
// through that wrapping: without explicit @RegisterForReflection, native mode serializes it as an empty JSON object
// `{}` instead of throwing - the HTTP call itself succeeds (200 OK), but `ok`/`message` are silently missing from
// the body. This exercises /ui/families (blank input -> ApiResult(false, ...) and a valid name -> ApiResult(true,
// ...)) since it needs no pre-existing family/plan fixture, just an authenticated session.
@QuarkusIntegrationTest
class ApiResultCheckIT {

  @Test
  fun `creating a family with a blank name returns a populated ApiResult error body`() {
    given()
      .cookie(SessionCookieForge.COOKIE_NAME, SessionCookieForge.forgeSessionCookie())
      .formParam("name", "")
      .`when`()
      .put("/ui/families")
      .then()
      .statusCode(200)
      .contentType("application/json")
      .body("ok", equalTo(false))
      .body("message", not(equalTo(null)))
      .body("message", not(equalTo("")))
  }

  @Test
  fun `creating a family with a valid name returns a populated ApiResult success body`() {
    given()
      .cookie(SessionCookieForge.COOKIE_NAME, SessionCookieForge.forgeSessionCookie())
      .formParam("name", "ApiResultCheckIT Family")
      .`when`()
      .put("/ui/families")
      .then()
      .statusCode(200)
      .contentType("application/json")
      .body("ok", equalTo(true))
      .body("message", not(equalTo(null)))
      .body("message", not(equalTo("")))
  }
}
