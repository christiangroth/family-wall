package de.chrgroth.familywall.adapter.`in`.web.calendar

import com.sun.net.httpserver.HttpServer
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.calendar.CalendarEventRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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
  lateinit var personalCalendarRepository: PersonalCalendarRepositoryPort

  @Inject
  lateinit var eventRepository: CalendarEventRepositoryPort

  @Inject
  lateinit var calendarSseAdapter: CalendarSseAdapter

  private lateinit var owner: User
  private lateinit var member: User
  private lateinit var family: Family
  private var server: HttpServer? = null

  private fun ensureUser(username: String): User = userRepository.findByUsername(Username(username)) ?: User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username(username),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  ).also { userRepository.save(it) }

  private fun setUp(): Family {
    owner = ensureUser("calendar-owner")
    member = ensureUser("calendar-member")
    family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(
        FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE),
        FamilyMember(userId = member.id, status = FamilyMemberStatus.ACTIVE),
      ),
    )
    familyRepository.save(family)
    return family
  }

  private fun personalCalendar(ownerId: UserId, icalUrl: String = "https://cloud.example/privat.ics", name: String = "Privat-${UUID.randomUUID()}") =
    PersonalCalendar(
      id = PersonalCalendarId(UUID.randomUUID().toString()),
      ownerId = ownerId,
      name = name,
      icalUrl = icalUrl,
      color = "#1db954",
    ).also { personalCalendarRepository.save(it) }

  private fun startIcalServer(vararg events: String): String {
    val httpServer = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    httpServer.createContext("/calendar.ics") { exchange ->
      val body = events.joinToString("\n").toByteArray(StandardCharsets.UTF_8)
      exchange.sendResponseHeaders(200, body.size.toLong())
      exchange.responseBody.use { it.write(body) }
    }
    httpServer.start()
    server = httpServer
    return "http://localhost:${httpServer.address.port}/calendar.ics"
  }

  private fun event(title: String, start: String = utcNowPlusHours(2), end: String = utcNowPlusHours(3)) =
    "BEGIN:VEVENT\nSUMMARY:$title\nDTSTART:$start\nDTEND:$end\nEND:VEVENT"

  private fun link(source: PersonalCalendar, includePatterns: String = "", excludePatterns: String = "") =
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("personalCalendarId", source.id.value)
      .formParam("includePatterns", includePatterns)
      .formParam("excludePatterns", excludePatterns)
      .`when`()
      .put("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)

  @AfterEach
  fun stopServer() {
    server?.stop(0)
  }

  @Test
  fun `calendars page offers own unlinked personal calendars for linking`() {
    setUp()
    val own = personalCalendar(owner.id, name = "Mein Privatkalender")
    personalCalendar(member.id, name = "Fremder Kalender")

    given()
      .`when`()
      .get("/ui/${family.id.value}/calendars")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="add-calendar-button""""))
      .body(containsString("""<option value="${own.id.value}""""))
      .body(not(containsString("Fremder Kalender")))
  }

  @Test
  fun `linking a personal calendar polls it and shows its events on the dashboard`() {
    setUp()
    val source = personalCalendar(owner.id, startIcalServer(event("Schule Lisa")), name = "Schule")

    link(source).body(containsString(""""ok":true"""))

    val calendars = calendarRepository.findByFamilyId(family.id)
    assertThat(calendars).hasSize(1)
    assertThat(calendars.first().personalCalendarId).isEqualTo(source.id)

    given()
      .`when`()
      .get("/ui/${family.id.value}/calendars/table")
      .then()
      .statusCode(200)
      .body(containsString("Schule"))
      .body(containsString("calendar-owner"))

    given()
      .`when`()
      .get("/ui/${family.id.value}/dashboard")
      .then()
      .statusCode(200)
      .body(containsString("Schule Lisa"))
  }

  @Test
  fun `visibility filters keep private events out of the family`() {
    setUp()
    val source = personalCalendar(owner.id, startIcalServer(event("Familie Ausflug"), event("Arzt privat"), event("Familie Geheim")))

    link(source, includePatterns = "Familie", excludePatterns = "Geheim").body(containsString(""""ok":true"""))

    val titles = eventRepository.findByFamilyId(family.id).map { it.title }
    assertThat(titles).containsExactly("Familie Ausflug")
  }

  @Test
  fun `linking a personal calendar of another member is not possible`() {
    setUp()
    val foreign = personalCalendar(member.id)

    link(foreign).body(containsString(""""ok":false"""))

    assertThat(calendarRepository.findByFamilyId(family.id)).isEmpty()
  }

  @Test
  fun `linking fails for an invalid pattern`() {
    setUp()
    val source = personalCalendar(owner.id)

    link(source, includePatterns = "([").body(containsString(""""ok":false"""))
  }

  @Test
  fun `update changes filter rule and re-polls events accordingly`() {
    setUp()
    val source = personalCalendar(owner.id, startIcalServer(event("Schule Lisa"), event("Sport Max")))
    link(source)
    val calendar = calendarRepository.findByFamilyId(family.id).single()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("colorOverride", "on")
      .formParam("color", "#ff0000")
      .formParam("filterPattern", "Schule")
      .formParam("filterMemberUsername", "calendar-member")
      .`when`()
      .post("/ui/${family.id.value}/calendars/${calendar.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = calendarRepository.findById(calendar.id)
    assertThat(updated?.color).isEqualTo("#ff0000")
    assertThat(updated?.filterRules).containsExactly(CalendarFilterRule("Schule", member.id))
    val assigned = eventRepository.findByFamilyId(family.id).filter { member.id in it.assignedMemberIds }.map { it.title }
    assertThat(assigned).containsExactly("Schule Lisa")
  }

  @Test
  fun `update fails for unknown filter member`() {
    setUp()
    val source = personalCalendar(owner.id)
    link(source)
    val calendar = calendarRepository.findByFamilyId(family.id).single()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("filterPattern", "Schule")
      .formParam("filterMemberUsername", "nobody-${UUID.randomUUID()}")
      .`when`()
      .post("/ui/${family.id.value}/calendars/${calendar.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
  }

  @Test
  fun `update fails for calendar of another family`() {
    setUp()
    val otherCalendar = FamilyCalendar(CalendarId(UUID.randomUUID().toString()), FamilyId(UUID.randomUUID().toString()), personalCalendar(owner.id).id)
    calendarRepository.save(otherCalendar)

    given()
      .contentType("application/x-www-form-urlencoded")
      .`when`()
      .post("/ui/${family.id.value}/calendars/${otherCalendar.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
  }

  @Test
  fun `only the owner of the personal calendar can remove it from the family`() {
    setUp()
    val membersSource = personalCalendar(member.id)
    val membersCalendar = FamilyCalendar(CalendarId(UUID.randomUUID().toString()), family.id, membersSource.id)
    calendarRepository.save(membersCalendar)
    val ownSource = personalCalendar(owner.id, startIcalServer(event("Schule Lisa")))
    link(ownSource)
    val ownCalendar = calendarRepository.findByFamilyId(family.id).single { it.personalCalendarId == ownSource.id }

    given()
      .`when`()
      .get("/ui/${family.id.value}/calendars/table")
      .then()
      .body(containsString("""data-bs-target="#deleteCalendarModal" data-calendar-id="${ownCalendar.id.value}""""))
      .body(not(containsString("""data-bs-target="#deleteCalendarModal" data-calendar-id="${membersCalendar.id.value}"""")))

    given().`when`().delete("/ui/${family.id.value}/calendars/${membersCalendar.id.value}").then().body(containsString(""""ok":false"""))
    given().`when`().delete("/ui/${family.id.value}/calendars/${ownCalendar.id.value}").then().body(containsString(""""ok":true"""))

    assertThat(calendarRepository.findByFamilyId(family.id).map { it.id }).containsExactly(membersCalendar.id)
    assertThat(eventRepository.findByFamilyId(family.id)).isEmpty()
    assertThat(personalCalendarRepository.findById(ownSource.id)).isNotNull()
  }

  @Test
  fun `deleting the personal calendar removes it from all families`() {
    setUp()
    val source = personalCalendar(owner.id, startIcalServer(event("Schule Lisa")))
    link(source)

    given().`when`().delete("/ui/me/calendars/${source.id.value}").then().body(containsString(""""ok":true"""))

    assertThat(calendarRepository.findByFamilyId(family.id)).isEmpty()
    assertThat(eventRepository.findByFamilyId(family.id)).isEmpty()
  }

  @Test
  fun `dashboard events fragment endpoint returns the events list html`() {
    setUp()
    link(personalCalendar(owner.id, startIcalServer(event("Schule Lisa"))))

    given()
      .`when`()
      .get("/ui/${family.id.value}/dashboard/events")
      .then()
      .statusCode(200)
      .body(containsString("Schule Lisa"))
  }

  @Test
  fun `linking a calendar pushes a live update to the family dashboard SSE stream`() {
    setUp()
    val received = mutableListOf<String>()
    val latch = CountDownLatch(1)
    val subscription = calendarSseAdapter.stream(family.id).subscribe().with({ event -> received.add(event); latch.countDown() })

    link(personalCalendar(owner.id, startIcalServer(event("Schule Lisa", "20260115T080000Z", "20260115T090000Z"))))

    assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue()
    assertThat(received).contains(EVENTS_CHANGED)
    subscription.cancel()
  }

  private fun utcNowPlusHours(hours: Long): String {
    val instant = Instant.now().plusSeconds(hours * 3600)
    return java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
      .withZone(java.time.ZoneOffset.UTC)
      .format(instant)
  }
}
