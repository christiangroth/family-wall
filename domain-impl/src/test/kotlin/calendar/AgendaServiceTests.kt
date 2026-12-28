package de.chrgroth.familywall.domain.calendar

import de.chrgroth.familywall.domain.nextcloud.calendarObjectsPortMock
import arrow.core.right
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.model.nextcloud.*
import de.chrgroth.familywall.domain.model.user.*
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import de.chrgroth.familywall.domain.port.out.nextcloud.*
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.*

class AgendaServiceTests {
  private val users = mockk<UserRepositoryPort>()
  private val connections = mockk<NextcloudRepositoryPort>()
  private val calendars = calendarObjectsPortMock()
  private val zone = ZoneId.of("UTC")
  private val owner = User(UserId("u1"), Username("alice"), "", emptySet(), Instant.EPOCH)
  private val today = LocalDate.now(zone)
  private val eventCalendar = assignment("events", CalendarRole.EVENTS)
  private val taskCalendar = assignment("tasks", CalendarRole.TODOS_OPTIONAL)
  private val hiddenCalendar = assignment("hidden", CalendarRole.HIDDEN)
  private val connection = NextcloudConnection(owner.id, "https://cloud", "alice", "cipher", NextcloudStatus.CONNECTED, calendars = listOf(eventCalendar, taskCalendar, hiddenCalendar))
  private val service = AgendaService(users, connections, calendars)

  private fun assignment(uri: String, role: CalendarRole, privateCalendar: Boolean = false) =
    CalendarAssignment(DiscoveredCalendar(uri, uri, "#fff", setOf("VEVENT", "VTODO"), false, null, null), role, privateCalendar)

  private fun prepare() {
    every { users.findByUsername(Username("alice")) } returns owner
    every { connections.find(owner.id) } returns connection
  }

  @Test
  fun `agenda filters calendars and groups due completed and overdue todos`() {
    prepare()
    val day = today.atTime(10, 0).atZone(zone).toInstant()
    val yesterday = today.minusDays(1).atTime(10, 0).atZone(zone).toInstant()
    every { calendars.fetch(connection, "events", CalendarObjectKind.VEVENT, any()) } returns listOf(
      CalendarObject.Event(FetchedICalEvent("Meet", day, day.plusSeconds(3600))),
      CalendarObject.Event(FetchedICalEvent("Sport", day, day.plusSeconds(3600), hasRecurrenceRule = true)),
    ).right()
    every { calendars.fetch(connection, "tasks", CalendarObjectKind.VTODO, any()) } returns listOf(
      CalendarObject.Task(FetchedICalTask("Due", null, day, true)),
      CalendarObject.Task(FetchedICalTask("Overdue", null, yesterday)),
      CalendarObject.Task(FetchedICalTask("Done", null, yesterday, completed = day)),
      CalendarObject.Task(FetchedICalTask("Undated", null, null)),
      // iOS: completed copy of a recurring reminder, completed last week but already carrying the next due date (today)
      CalendarObject.Task(FetchedICalTask("Routine done last week", null, day, completed = day.minus(Duration.ofDays(7)))),
    ).right()

    val result = service.getAgenda("alice", today, today).getOrNull()!!

    assertThat(result.days.single().events.map { it.title to it.recurring }).containsExactly("Meet" to false, "Sport" to true)
    val items = result.days.single().todoLists.single().todos
    assertThat(items.map { it.title }).containsExactly("Due", "Overdue", "Done")
    assertThat(items.map { it.overdue }).containsExactly(false, true, false)
    assertThat(items.map { it.doneOnThatDay }).containsExactly(false, false, true)
    assertThat(result.days.single().todoLists.single().optional).isTrue()
  }

  @Test
  fun `a multi-day all-day event ends with the day before its exclusive end date, also east of UTC`() {
    val previous = java.util.TimeZone.getDefault()
    java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
    try {
      prepare()
      val localToday = LocalDate.now(ZoneId.of("Europe/Berlin"))
      // DTSTART;VALUE=DATE two days ago, DTEND;VALUE=DATE tomorrow (exclusive): the last day is today
      val trip = FetchedICalEvent("Kurzurlaub", localToday.minusDays(2).atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), localToday.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), isAllDay = true)
      every { calendars.fetch(connection, "events", CalendarObjectKind.VEVENT, any()) } returns listOf(CalendarObject.Event(trip)).right()
      every { calendars.fetch(connection, "tasks", CalendarObjectKind.VTODO, any()) } returns emptyList<CalendarObject>().right()

      val days = service.getAgenda("alice", localToday, localToday.plusDays(1)).getOrNull()!!.days

      assertThat(days.map { day -> day.events.map { it.title } }).containsExactly(listOf("Kurzurlaub"), emptyList())
    } finally {
      java.util.TimeZone.setDefault(previous)
    }
  }

  @Test
  fun `private calendar and private class strip all item text in domain result`() {
    prepare()
    val at = today.atStartOfDay(zone).toInstant()
    val privateList = taskCalendar.copy(alwaysPrivate = true)
    every { connections.find(owner.id) } returns connection.copy(calendars = listOf(privateList))
    every { calendars.fetch(any(), "tasks", CalendarObjectKind.VTODO, any()) } returns listOf(
      CalendarObject.Task(FetchedICalTask("SECRET TITLE", at, at, description = "SECRET DESCRIPTION", url = "https://secret", isPrivate = true)),
    ).right()

    val result = service.getAgenda("alice", today, today).getOrNull()!!
    val todo = result.days.single().todoLists.single().todos.single()

    assertThat(todo.privateItem).isTrue()
    assertThat(listOf(todo.title, todo.description, todo.url)).containsOnlyNulls()
    assertThat(result.toString()).doesNotContain("SECRET")
  }

  @Test
  fun `agenda rejects dates outside the supported window`() {
    val result = service.getAgenda("alice", today.minusDays(1), today)

    assertThat(result.leftOrNull()).isEqualTo(NextcloudError.INVALID_AGENDA_RANGE)
  }
}
