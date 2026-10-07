package de.chrgroth.familywall.adapter.`in`.web.personal

import com.sun.net.httpserver.HttpServer
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.WorkingHours
import de.chrgroth.familywall.domain.model.planning.WorkingTimeRange
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.planning.PlanningRhythmRepositoryPort
import de.chrgroth.familywall.domain.port.out.planning.WorkingHoursRepositoryPort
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
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

@QuarkusTest
@TestSecurity(user = "stage-calendar-owner")
class StageCalendarPageTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var rhythmRepository: PlanningRhythmRepositoryPort

  @Inject
  lateinit var personalCalendarRepository: PersonalCalendarRepositoryPort

  @Inject
  lateinit var workingHoursRepository: WorkingHoursRepositoryPort

  private var server: HttpServer? = null

  private fun freshOwner(): User {
    userRepository.findByUsername(Username("stage-calendar-owner"))?.let { userRepository.delete(it.id) }
    return User(UserId(UUID.randomUUID().toString()), Username("stage-calendar-owner"), "hash", setOf(UserRole.USER), Instant.now())
      .also { userRepository.save(it) }
  }

  private fun startServer(vararg feeds: Pair<String, String>): String {
    val httpServer = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    feeds.forEach { (path, content) ->
      httpServer.createContext(path) { exchange ->
        val body = content.toByteArray(StandardCharsets.UTF_8)
        exchange.sendResponseHeaders(200, body.size.toLong())
        exchange.responseBody.use { it.write(body) }
      }
    }
    httpServer.start()
    server = httpServer
    return "http://localhost:${httpServer.address.port}"
  }

  @AfterEach
  fun stopServer() {
    server?.stop(0)
  }

  private fun source(owner: User, name: String, url: String, kind: PersonalCalendarKind = PersonalCalendarKind.EVENTS) =
    PersonalCalendar(PersonalCalendarId(UUID.randomUUID().toString()), owner.id, name, url, "#123456", kind = kind).also { personalCalendarRepository.save(it) }

  @Test
  fun `stage calendar shows recurring events, due tasks, undated tasks, working hours and unreachable sources`() {
    val owner = freshOwner()
    // 7 day stages starting today, so the next stage starts in a week
    val rhythm = PlanningRhythm(owner.id, PlanningRhythmUnit.DAYS, 7, anchorDate = LocalDate.now()).also { rhythmRepository.save(it) }
    val next = rhythm.stageAfter(rhythm.stageContaining(LocalDate.now()))
    val date = DateTimeFormatter.BASIC_ISO_DATE
    val baseUrl = startServer(
      "/events.ics" to "BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:Bandprobe\nDTSTART;VALUE=DATE:${LocalDate.now().minusDays(14).format(date)}\n" +
        "RRULE:FREQ=DAILY\nEND:VEVENT\nEND:VCALENDAR",
      "/tasks.ics" to "BEGIN:VCALENDAR\nBEGIN:VTODO\nSUMMARY:Steuern abgeben\nDUE;VALUE=DATE:${next.start.plusDays(2).format(date)}\nEND:VTODO\n" +
        "BEGIN:VTODO\nSUMMARY:Keller aufräumen\nEND:VTODO\nEND:VCALENDAR",
    )
    source(owner, "Privat", "$baseUrl/events.ics")
    source(owner, "Haushalt", "$baseUrl/tasks.ics", PersonalCalendarKind.TASKS)
    source(owner, "Kaputt", "$baseUrl/missing.ics")
    workingHoursRepository.save(WorkingHours(owner.id, DayOfWeek.entries.map { WorkingTimeRange(it, LocalTime.of(8, 0), LocalTime.of(16, 0)) }))

    given().`when`().get("/ui/me/stages/calendar?start=${next.start}").then()
      .statusCode(200)
      .body(containsString("""data-testid="stage-calendar""""))
      .body(containsString("Bandprobe"))
      .body(containsString("Steuern abgeben"))
      .body(containsString("Keller aufräumen"))
      .body(containsString("Arbeitszeit"))
      .body(containsString("08:00–16:00"))
      .body(containsString("""data-testid="stage-calendar-failed-sources""""))
      .body(containsString("Kaputt"))
      .body(containsString("""data-layout="weeks""""))
  }

  @Test
  fun `stage calendar of a week rhythm is a week grid headed by the weekdays from the stage's start day`() {
    val owner = freshOwner()
    val today = LocalDate.now()
    val rhythm = PlanningRhythm(owner.id, PlanningRhythmUnit.WEEKS, 2, anchorDate = today, startDay = today.dayOfWeek).also { rhythmRepository.save(it) }
    val current = rhythm.stageContaining(today)

    val body = given().`when`().get("/ui/me/stages/calendar?start=${current.start}").then()
      .statusCode(200)
      .body(containsString("""data-layout="weeks""""))
      .extract().asString()

    val weekdays = Regex("""data-testid="stage-calendar-weekday">([^<]+)<""").findAll(body).map { it.groupValues[1] }.toList()
    assertThat(weekdays).hasSize(7).startsWith(today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.GERMAN))
    assertThat(Regex("""data-testid="stage-calendar-day"""").findAll(body).count()).isEqualTo(14)
  }

  @Test
  fun `stage calendar of a day rhythm other than seven days is an auto-wrapping tile grid`() {
    val owner = freshOwner()
    val rhythm = PlanningRhythm(owner.id, PlanningRhythmUnit.DAYS, 10, anchorDate = LocalDate.now()).also { rhythmRepository.save(it) }
    val current = rhythm.stageContaining(LocalDate.now())

    given().`when`().get("/ui/me/stages/calendar?start=${current.start}").then()
      .statusCode(200)
      .body(containsString("""data-layout="tiles""""))
      .body(not(containsString("""data-testid="stage-calendar-weekday"""")))
  }

  @Test
  fun `stage calendar rejects stages other than current and next`() {
    val owner = freshOwner()
    rhythmRepository.save(PlanningRhythm(owner.id, PlanningRhythmUnit.DAYS, 7, anchorDate = LocalDate.now()))

    given().`when`().get("/ui/me/stages/calendar?start=${LocalDate.now().minusDays(7)}").then()
      .statusCode(200)
      .body(containsString("""data-testid="stage-calendar-error""""))
      .body(not(containsString("""data-testid="stage-calendar-day"""")))
  }

  @Test
  fun `stages page contains the calendar section`() {
    val owner = freshOwner()
    rhythmRepository.save(PlanningRhythm(owner.id, PlanningRhythmUnit.WEEKS, 2, anchorDate = LocalDate.now()))

    given().`when`().get("/ui/me/stages").then()
      .statusCode(200)
      .body(containsString("""id="stage-calendar-card""""))
      .body(containsString("""data-testid="stage-calendar-reload-button""""))
  }
}
