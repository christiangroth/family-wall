package de.chrgroth.familywall.adapter.`in`.web.calendar

import com.sun.net.httpserver.HttpServer
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarEventId
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.calendar.CalendarEventRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private fun testUser(username: String) = User(
  id = UserId(UUID.randomUUID().toString()),
  username = Username(username),
  passwordHash = "hash",
  roles = setOf(UserRole.USER),
  createdAt = Instant.now(),
)

@QuarkusTest
@TestSecurity(user = "calendar-owner")
class CalendarPageTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var familyRepository: FamilyRepositoryPort

  @Inject
  lateinit var calendarRepository: FamilyCalendarRepositoryPort

  @Inject
  lateinit var eventRepository: CalendarEventRepositoryPort

  @Inject
  lateinit var calendarSseAdapter: CalendarSseAdapter

  private lateinit var owner: User
  private lateinit var family: Family
  private var server: HttpServer? = null

  private fun setUp(): Family {
    owner = userRepository.findByUsername(Username("calendar-owner")) ?: testUser("calendar-owner").also { userRepository.save(it) }
    val newFamily = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(newFamily)
    family = newFamily
    return newFamily
  }

  private fun startIcalServer(ical: String): String {
    val httpServer = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    httpServer.createContext("/calendar.ics") { exchange ->
      val body = ical.toByteArray(StandardCharsets.UTF_8)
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
  fun `calendars page is available and shows add button`() {
    setUp()

    given()
      .`when`()
      .get("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="add-calendar-button""""))
  }

  @Test
  fun `add calendar succeeds, polls events and appears in list`() {
    setUp()
    val icalUrl = startIcalServer(
      "BEGIN:VEVENT\nSUMMARY:Schule Lisa\nDTSTART:20260115T080000Z\nDTEND:20260115T090000Z\nEND:VEVENT",
    )

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Schule")
      .formParam("url", icalUrl)
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val calendars = calendarRepository.findByFamilyId(family.id)
    assertThat(calendars).hasSize(1)
    assertThat(calendars.first().name).isEqualTo("Schule")

    given()
      .`when`()
      .get("/ui/${family.id.value}/calendars/table")
      .then()
      .statusCode(200)
      .body(containsString("Schule"))
  }

  @Test
  fun `add calendar fails with blank name`() {
    setUp()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "")
      .formParam("url", "https://example.com/calendar.ics")
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
      .body(containsString("Bitte Name und URL ausfüllen."))
  }

  @Test
  fun `add calendar fails with invalid url`() {
    setUp()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Schule")
      .formParam("url", "not-a-url")
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
      .body(containsString("http://"))
  }

  @Test
  fun `add calendar fails for unknown filter member`() {
    setUp()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Schule")
      .formParam("url", "https://example.com/calendar.ics")
      .formParam("color", "#1db954")
      .formParam("filterPattern", "Schule.*")
      .formParam("filterMemberUsername", "no-such-user")
      .`when`()
      .put("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
      .body(containsString("Familienmitglied"))
  }

  @Test
  fun `update calendar changes name and filter rule and re-polls events accordingly`() {
    setUp()
    val icalUrl = startIcalServer(
      "BEGIN:VEVENT\nSUMMARY:Schule Lisa\nDTSTART:" + utcNowPlusHours(2) + "\nDTEND:" + utcNowPlusHours(3) + "\nEND:VEVENT",
    )
    val calendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Schule",
      icalUrl = icalUrl,
      color = "#1db954",
    )
    calendarRepository.save(calendar)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Schule Lisa")
      .formParam("url", calendar.icalUrl)
      .formParam("color", "#ff0000")
      .formParam("filterPattern", "Schule.*")
      .formParam("filterMemberUsername", owner.username.value)
      .`when`()
      .post("/ui/${family.id.value}/calendars/${calendar.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = calendarRepository.findById(calendar.id)!!
    assertThat(updated.name).isEqualTo("Schule Lisa")
    assertThat(updated.color).isEqualTo("#ff0000")
    assertThat(updated.filterRules).containsExactly(CalendarFilterRule("Schule.*", owner.id))

    val events = eventRepository.findByFamilyId(family.id)
    assertThat(events).hasSize(1)
    assertThat(events.first().assignedMemberIds).containsExactly(owner.id)
  }

  @Test
  fun `update calendar fails for calendar of another family`() {
    setUp()
    val otherOwner = testUser("other-calendar-owner-${UUID.randomUUID()}")
    userRepository.save(otherOwner)
    val otherFamily = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Other-Family-${UUID.randomUUID()}",
      ownerId = otherOwner.id,
      members = listOf(FamilyMember(userId = otherOwner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(otherFamily)
    val otherCalendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = otherFamily.id,
      name = "Arbeit",
      icalUrl = "https://example.com/calendar.ics",
      color = "#0000ff",
    )
    calendarRepository.save(otherCalendar)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Hijacked")
      .formParam("url", otherCalendar.icalUrl)
      .formParam("color", "#000000")
      .`when`()
      .post("/ui/${family.id.value}/calendars/${otherCalendar.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
      .body(containsString("Kalender nicht gefunden."))
  }

  @Test
  fun `delete calendar removes it from the family and removes its events`() {
    setUp()
    val calendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Schule",
      icalUrl = "https://example.com/calendar.ics",
      color = "#1db954",
    )
    calendarRepository.save(calendar)
    eventRepository.replaceEventsForCalendar(
      calendar.id,
      listOf(
        CalendarEvent(
          id = CalendarEventId(UUID.randomUUID().toString()),
          calendarId = calendar.id,
          familyId = family.id,
          title = "Schule Lisa",
          start = Instant.now(),
          end = Instant.now().plusSeconds(3600),
          assignedMemberIds = emptyList(),
        ),
      ),
    )

    given()
      .`when`()
      .delete("/ui/${family.id.value}/calendars/${calendar.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    assertThat(calendarRepository.findById(calendar.id)).isNull()
    assertThat(eventRepository.findByFamilyId(family.id)).isEmpty()
  }

  @Test
  fun `dashboard shows polled events within the next 7 days`() {
    setUp()
    val icalUrl = startIcalServer(
      "BEGIN:VEVENT\nSUMMARY:Schule Lisa\nDTSTART:" + utcNowPlusHours(2) + "\nDTEND:" + utcNowPlusHours(3) + "\nEND:VEVENT",
    )
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Schule")
      .formParam("url", icalUrl)
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    given()
      .`when`()
      .get("/ui/${family.id.value}/dashboard")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("Schule Lisa"))
  }

  @Test
  fun `dashboard events fragment endpoint returns the events list html`() {
    setUp()
    val icalUrl = startIcalServer(
      "BEGIN:VEVENT\nSUMMARY:Schule Lisa\nDTSTART:" + utcNowPlusHours(2) + "\nDTEND:" + utcNowPlusHours(3) + "\nEND:VEVENT",
    )
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Schule")
      .formParam("url", icalUrl)
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)

    given()
      .`when`()
      .get("/ui/${family.id.value}/dashboard/events")
      .then()
      .statusCode(200)
      .body(containsString("Schule Lisa"))
  }

  @Test
  fun `adding a calendar pushes a live update to the family dashboard SSE stream`() {
    setUp()
    val received = mutableListOf<String>()
    val latch = CountDownLatch(1)
    val subscription = calendarSseAdapter.stream(family.id).subscribe().with({ event -> received.add(event); latch.countDown() })
    val icalUrl = startIcalServer(
      "BEGIN:VEVENT\nSUMMARY:Schule Lisa\nDTSTART:20260115T080000Z\nDTEND:20260115T090000Z\nEND:VEVENT",
    )

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Schule")
      .formParam("url", icalUrl)
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)

    assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue()
    assertThat(received).containsExactly(EVENTS_CHANGED)
    subscription.cancel()
  }

  @Test
  fun `test connection reports event counts without persisting a calendar`() {
    setUp()
    val icalUrl = startIcalServer(
      "BEGIN:VEVENT\nSUMMARY:Schule Lisa\nDTSTART:" + utcNowPlusHours(2) + "\nDTEND:" + utcNowPlusHours(3) + "\nEND:VEVENT",
    )

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("url", icalUrl)
      .`when`()
      .post("/ui/${family.id.value}/calendars/test")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
      .body(containsString("1 Termin"))
      .body(containsString("Schule Lisa"))

    assertThat(calendarRepository.findByFamilyId(family.id)).isEmpty()
    assertThat(eventRepository.findByFamilyId(family.id)).isEmpty()
  }

  @Test
  fun `test connection reports a clear error when the feed cannot be reached`() {
    setUp()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("url", "http://localhost:1/calendar.ics")
      .`when`()
      .post("/ui/${family.id.value}/calendars/test")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
      .body(containsString("Der Kalender konnte nicht abgerufen werden."))
  }

  @Test
  fun `test connection warns when a calendar only contains events outside the upcoming window`() {
    setUp()
    val icalUrl = startIcalServer(
      "BEGIN:VEVENT\nSUMMARY:Wöchentliches Treffen\nDTSTART:20200101T080000Z\nDTEND:20200101T090000Z\nRRULE:FREQ=WEEKLY;UNTIL=20200301T080000Z\nEND:VEVENT",
    )

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("url", icalUrl)
      .`when`()
      .post("/ui/${family.id.value}/calendars/test")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
      .body(containsString("wird daher aktuell nichts angezeigt"))
      .body(containsString("wiederkehrend"))
  }

  private fun utcNowPlusHours(hours: Long): String {
    val instant = Instant.now().plusSeconds(hours * 3600)
    return java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
      .withZone(java.time.ZoneOffset.UTC)
      .format(instant)
  }
}
