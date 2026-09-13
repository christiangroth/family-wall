package de.chrgroth.familywall.application.quarkus

import io.quarkus.test.junit.QuarkusIntegrationTest
import io.restassured.RestAssured.given
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.Test

// Renders the real /mongodb-viewer page against the packaged artifact for the "app_user" collection (the actual
// Mongo collection name - see UserDocument.kt's @MongoEntity(collection = "app_user")), which the bootstrap "admin"
// user (see AdminUsersCheckIT) makes non-empty by construction. This specifically exercises `field.fieldType.name`
// in mongodb-viewer.html - explicit `.name` navigation on the MongoViewerFieldType enum, which `.name` being
// inherited from java.lang.Enum (not declared on the enum class itself) makes unreachable to GraalVM's native-image
// reflection analysis unless covered by EnumTemplateExtensions (see #77).
@QuarkusIntegrationTest
class MongoViewerCheckIT {

  @Test
  fun `mongodb viewer renders the app_user collection with populated fields and documents`() {
    given()
      .cookie(SessionCookieForge.COOKIE_NAME, SessionCookieForge.forgeSessionCookie())
      .`when`()
      .get("/mongodb-viewer?collection=app_user")
      .then()
      .log().ifValidationFails()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString(SessionCookieForge.ADMIN_USERNAME))
  }
}
