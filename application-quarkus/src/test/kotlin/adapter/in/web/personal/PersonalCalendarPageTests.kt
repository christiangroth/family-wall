package de.chrgroth.familywall.adapter.`in`.web.personal

import com.mongodb.client.MongoClient
import com.mongodb.client.model.Filters
import com.sun.net.httpserver.HttpServer
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.personal.StoredPassword
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.bson.Document
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.Base64
import java.util.UUID

@QuarkusTest
@TestSecurity(user = "personal-calendar-owner")
class PersonalCalendarPageTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var calendarRepository: PersonalCalendarRepositoryPort

  @Inject
  lateinit var tokenEncryption: TokenEncryptionPort

  @Inject
  lateinit var mongoClient: MongoClient

  private var server: HttpServer? = null

  private fun ensureUser(username: String): User = userRepository.findByUsername(Username(username)) ?: User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username(username),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  ).also { userRepository.save(it) }

  private fun owner(): User = ensureUser("personal-calendar-owner").also { owner ->
    calendarRepository.findByOwnerId(owner.id).forEach { calendarRepository.delete(it.id) }
  }

  private fun calendar(ownerId: UserId, name: String = "Privat") = PersonalCalendar(
    id = PersonalCalendarId(UUID.randomUUID().toString()),
    ownerId = ownerId,
    name = name,
    icalUrl = "https://cloud.example/$name.ics",
    color = "#1db954",
    authCredentials = PersonalCalendarAuthCredentials("chris", StoredPassword.Encrypted(tokenEncryption.encrypt("top-secret-password").getOrNull()!!)),
  )

  private fun storedPassword(credentials: PersonalCalendarAuthCredentials?): String? =
    (credentials?.password as? StoredPassword.Encrypted)?.let { tokenEncryption.decrypt(it.ciphertext).getOrNull() }

  private fun rawDocument(id: PersonalCalendarId) =
    mongoClient.getDatabase("familywall").getCollection("personal_calendar").find(Filters.eq("_id", id.value)).first()!!

  // Serves the iCal feed only when the expected Basic auth header is sent, so tests can verify credentials are used.
  private fun startIcalServer(
    expectedUser: String,
    expectedPassword: String,
    content: String = "BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:Zahnarzt\nDTSTART:20260115T080000Z\nDTEND:20260115T090000Z\nEND:VEVENT\nEND:VCALENDAR",
  ): String {
    val expectedHeader = "Basic " + Base64.getEncoder().encodeToString("$expectedUser:$expectedPassword".toByteArray(StandardCharsets.UTF_8))
    val httpServer = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    httpServer.createContext("/calendar.ics") { exchange ->
      if (exchange.requestHeaders.getFirst("Authorization") != expectedHeader) {
        exchange.sendResponseHeaders(401, -1)
        exchange.close()
        return@createContext
      }
      val body = content.toByteArray(StandardCharsets.UTF_8)
      exchange.sendResponseHeaders(200, body.size.toLong())
      exchange.responseBody.use { it.write(body) }
    }
    httpServer.start()
    server = httpServer
    return "http://localhost:${httpServer.address.port}/calendar.ics"
  }

  @AfterEach
  fun stopServer() {
    server?.stop(0)
  }

  @Test
  fun `personal calendars page shows empty states and add buttons for calendars and task lists`() {
    owner()

    given()
      .`when`()
      .get("/ui/me/calendars")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="personal-calendars-add-button""""))
      .body(containsString("""data-testid="personal-calendars-empty""""))
      .body(containsString("""data-testid="personal-task-lists-add-button""""))
      .body(containsString("""data-testid="personal-task-lists-empty""""))
  }

  @Test
  fun `profile page no longer contains the personal settings card`() {
    owner()

    given()
      .`when`()
      .get("/ui/profile")
      .then()
      .statusCode(200)
      .body(not(containsString("""data-testid="personal-settings-heading"""")))
      .body(not(containsString("""href="/ui/me/calendars"""")))
  }

  @Test
  fun `page lists only own calendars and never renders stored passwords`() {
    val owner = owner()
    calendarRepository.save(calendar(owner.id, "Eigener"))
    calendarRepository.save(calendar(ensureUser("someone-else").id, "Fremder"))

    given()
      .`when`()
      .get("/ui/me/calendars")
      .then()
      .statusCode(200)
      .body(containsString("Eigener"))
      .body(not(containsString("Fremder")))
      .body(not(containsString("top-secret-password")))
  }

  @Test
  fun `add calendar stores it for the current user`() {
    val owner = owner()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Privat")
      .formParam("url", "webcal://cloud.example/privat.ics")
      .formParam("color", "#123456")
      .formParam("authUsername", "chris")
      .formParam("authPassword", "secret")
      .`when`()
      .put("/ui/me/calendars")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val calendars = calendarRepository.findByOwnerId(owner.id)
    assertThat(calendars).hasSize(1)
    assertThat(calendars.first().icalUrl).isEqualTo("https://cloud.example/privat.ics")
    assertThat(calendars.first().authCredentials?.username).isEqualTo("chris")
    assertThat(storedPassword(calendars.first().authCredentials)).isEqualTo("secret")
    val stored = rawDocument(calendars.first().id)
    assertThat(stored.toJson()).doesNotContain("\"secret\"")
    assertThat(stored.get("authCredentials", Document::class.java).containsKey("password")).isFalse()

    given()
      .`when`()
      .get("/ui/me/calendars/table")
      .then()
      .statusCode(200)
      .body(containsString("Privat"))
  }

  @Test
  fun `add calendar fails with blank name`() {
    owner()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "")
      .formParam("url", "https://cloud.example/privat.ics")
      .formParam("color", "#123456")
      .`when`()
      .put("/ui/me/calendars")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
  }

  @Test
  fun `update keeps stored password when password field is left blank`() {
    val owner = owner()
    val existing = calendar(owner.id)
    calendarRepository.save(existing)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Umbenannt")
      .formParam("url", existing.icalUrl)
      .formParam("color", existing.color)
      .formParam("authUsername", "chris")
      .formParam("authPassword", "")
      .`when`()
      .post("/ui/me/calendars/${existing.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = calendarRepository.findById(existing.id)
    assertThat(updated?.name).isEqualTo("Umbenannt")
    assertThat(storedPassword(updated?.authCredentials)).isEqualTo("top-secret-password")
    assertThat(rawDocument(existing.id).toJson()).doesNotContain("top-secret-password")
  }

  @Test
  fun `update and delete of a foreign calendar fail`() {
    owner()
    val foreign = calendar(ensureUser("someone-else").id, "Fremder")
    calendarRepository.save(foreign)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Gekapert")
      .formParam("url", foreign.icalUrl)
      .formParam("color", foreign.color)
      .`when`()
      .post("/ui/me/calendars/${foreign.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))

    given()
      .`when`()
      .delete("/ui/me/calendars/${foreign.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))

    assertThat(calendarRepository.findById(foreign.id)?.name).isEqualTo("Fremder")
  }

  @Test
  fun `delete removes own calendar`() {
    val owner = owner()
    val existing = calendar(owner.id)
    calendarRepository.save(existing)

    given()
      .`when`()
      .delete("/ui/me/calendars/${existing.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    assertThat(calendarRepository.findById(existing.id)).isNull()
  }

  @Test
  fun `connection test sends basic auth credentials`() {
    owner()
    val url = startIcalServer("chris", "secret")

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("url", url)
      .formParam("authUsername", "chris")
      .formParam("authPassword", "secret")
      .`when`()
      .post("/ui/me/calendars/test")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }

  @Test
  fun `connection test of an existing calendar uses its stored password`() {
    val owner = owner()
    val url = startIcalServer("chris", "top-secret-password")
    val existing = calendar(owner.id).copy(icalUrl = url)
    calendarRepository.save(existing)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("url", url)
      .formParam("authUsername", "chris")
      .formParam("authPassword", "")
      .formParam("calendarId", existing.id.value)
      .`when`()
      .post("/ui/me/calendars/test")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }

  @Test
  fun `connection test reports failure for wrong credentials`() {
    owner()
    val url = startIcalServer("chris", "secret")

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("url", url)
      .formParam("authUsername", "chris")
      .formParam("authPassword", "wrong")
      .`when`()
      .post("/ui/me/calendars/test")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
  }

  @Test
  fun `add task list stores kind and lists it in the task list section`() {
    val owner = owner()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Haushalt")
      .formParam("url", "https://cloud.example/haushalt?export")
      .formParam("color", "#123456")
      .formParam("kind", "TASKS")
      .`when`()
      .put("/ui/me/calendars")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    assertThat(calendarRepository.findByOwnerId(owner.id).single().kind).isEqualTo(PersonalCalendarKind.TASKS)

    given()
      .`when`()
      .get("/ui/me/calendars/table")
      .then()
      .statusCode(200)
      .body(containsString("Haushalt"))
      .body(containsString("""data-testid="personal-calendars-empty""""))
      .body(not(containsString("""data-testid="personal-task-lists-empty"""")))
  }

  @Test
  fun `connection test of a task list counts open tasks`() {
    owner()
    val url = startIcalServer(
      "chris",
      "secret",
      "BEGIN:VCALENDAR\nBEGIN:VTODO\nSUMMARY:Steuern\nDUE:20260131T170000Z\nEND:VTODO\nBEGIN:VTODO\nSUMMARY:Erledigt\nSTATUS:COMPLETED\nEND:VTODO\nEND:VCALENDAR",
    )

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("url", url)
      .formParam("authUsername", "chris")
      .formParam("authPassword", "secret")
      .formParam("kind", "TASKS")
      .`when`()
      .post("/ui/me/calendars/test")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
      .body(containsString("1 offene Aufgabe(n)"))
      .body(containsString("Steuern"))
  }
}
