package de.chrgroth.familywall.domain.load

import de.chrgroth.familywall.domain.nextcloud.calendarObjectsPortMock
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import de.chrgroth.familywall.domain.model.load.LoadSnapshot
import de.chrgroth.familywall.domain.model.nextcloud.CalendarAssignment
import de.chrgroth.familywall.domain.model.nextcloud.CalendarRole
import de.chrgroth.familywall.domain.model.nextcloud.DiscoveredCalendar
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudConnection
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import de.chrgroth.familywall.domain.port.out.load.LoadHistoryTriggerPort
import de.chrgroth.familywall.domain.port.out.load.LoadSnapshotRepositoryPort
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectsPort
import de.chrgroth.familywall.domain.port.out.notification.LoadHistoryFailure
import de.chrgroth.familywall.domain.port.out.notification.LoadHistoryRun
import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class LoadServiceTests {
  private val users = mockk<UserRepositoryPort>()
  private val connections = mockk<NextcloudRepositoryPort>()
  private val calendars = calendarObjectsPortMock()
  private val snapshots = mockk<LoadSnapshotRepositoryPort>()
  private val trigger = mockk<LoadHistoryTriggerPort>()
  private val notifications = mockk<NotificationPort>()
  private val zone = ZoneId.of("Europe/Berlin")
  private val today = LocalDate.of(2026, 12, 23)
  private val clock = Clock.fixed(today.atTime(10, 0).atZone(zone).toInstant(), zone)
  private val owner = User(UserId("u1"), Username("alice"), "", emptySet(), Instant.EPOCH)
  private val connection = NextcloudConnection(
    owner.id, "https://cloud", "alice", "cipher", NextcloudStatus.CONNECTED,
    calendars = listOf(assignment("events", CalendarRole.EVENTS), assignment("todos", CalendarRole.TODOS), assignment("fun", CalendarRole.TODOS_OPTIONAL), assignment("hidden", CalendarRole.HIDDEN)),
  )
  private val service = LoadService(users, connections, calendars, snapshots, trigger, UnitWeightCountingStrategy(), notifications, clock)

  private fun assignment(uri: String, role: CalendarRole) = CalendarAssignment(DiscoveredCalendar(uri, uri, null, setOf("VEVENT", "VTODO"), false, null, null), role, false)
  private fun at(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant()

  init {
    every { users.findByUsername(Username("alice")) } returns owner
    every { users.findByUsername(Username("bob")) } returns null
    every { connections.find(owner.id) } returns connection
    every { trigger.requestFill(any()) } just runs
    every { snapshots.saveAll(any()) } just runs
    every { notifications.notifyLoadHistoryFailed(any(), any()) } just runs
    every { calendars.fetch(connection, "events", CalendarObjectKind.VEVENT, any()) } returns listOf(
      CalendarObject.Event(FetchedICalEvent("Meeting", at(today, 9), at(today, 10))),
      CalendarObject.Event(FetchedICalEvent("Ganztägig", at(today, 0), at(today.plusDays(1), 0), isAllDay = true)),
    ).right()
    every { calendars.fetch(connection, "todos", CalendarObjectKind.VTODO, any()) } returns listOf(
      CalendarObject.Task(FetchedICalTask("Due", null, at(today, 18))),
      CalendarObject.Task(FetchedICalTask("Tomorrow", null, at(today.plusDays(1), 18))),
    ).right()
  }

  private fun snapshotsOf(totalByDate: Map<LocalDate, Int>) = totalByDate.map { (date, total) -> LoadSnapshot(owner.id, date, total, 0) }

  @Test
  fun `counts events and due todos of non-optional lists and attaches the weekday baseline`() {
    // Wednesdays of the last 8 weeks with totals 1..8, one Tuesday with 20.
    val history = snapshotsOf((1..8).associate { today.minusWeeks(it.toLong()) to it } + mapOf(today.minusDays(1) to 20))
    every { snapshots.find(owner.id, today.minusWeeks(8), today.minusDays(1)) } returns history

    val result = service.getLoad("alice", today, today.plusDays(7)).getOrNull()!!

    assertThat(result).hasSize(8)
    assertThat(result.first().let { it.events to it.todos }).isEqualTo(1 to 1)
    assertThat(result[1].let { it.events to it.todos }).isEqualTo(0 to 1)
    assertThat(result.first().baseline).isEqualTo(DashboardBaseline(5, 3, 6))
    assertThat(result.last().baseline).isEqualTo(DashboardBaseline(5, 3, 6))
    assertThat(result[6].baseline).isEqualTo(DashboardBaseline(20, 20, 20))
    assertThat(result[1].baseline).isNull()
    verify(exactly = 0) { calendars.fetch(any(), "fun", any(), any()) }
    verify(exactly = 0) { calendars.fetch(any(), "hidden", any(), any()) }
    verify(exactly = 0) { trigger.requestFill(any()) }
  }

  @Test
  fun `fetches the dashboard range in the same window as the agenda`() {
    every { snapshots.find(any(), any(), any()) } returns snapshotsOf(mapOf(today.minusDays(1) to 1))
    val window = slot<FetchWindow>()
    every { calendars.fetch(connection, "events", CalendarObjectKind.VEVENT, capture(window)) } returns emptyList<CalendarObject>().right()

    service.getLoad("alice", today, today.plusDays(28))

    assertThat(window.captured).isEqualTo(FetchWindow(today.atStartOfDay(zone).toInstant(), today.plusDays(29).atStartOfDay(zone).toInstant()))
  }

  @Test
  fun `without any history the load comes without baseline and the history fill is requested`() {
    every { snapshots.find(any(), any(), any()) } returns emptyList()

    val result = service.getLoad("alice", today, today).getOrNull()!!

    assertThat(result.single().baseline).isNull()
    assertThat(result.single().events + result.single().todos).isEqualTo(2)
    verify { trigger.requestFill("alice") }
  }

  @Test
  fun `rejects unknown users, missing or pending connections, invalid ranges and passes fetch errors`() {
    assertThat(service.getLoad("bob", today, today)).isEqualTo(NextcloudError.USER_NOT_FOUND.left())
    assertThat(service.getLoad("alice", today, today.minusDays(1))).isEqualTo(NextcloudError.INVALID_AGENDA_RANGE.left())

    every { connections.find(owner.id) } returns connection.copy(status = NextcloudStatus.PENDING)
    assertThat(service.getLoad("alice", today, today)).isEqualTo(NextcloudError.NOT_CONNECTED.left())
    every { connections.find(owner.id) } returns null
    assertThat(service.getLoad("alice", today, today)).isEqualTo(NextcloudError.NOT_CONNECTED.left())

    every { connections.find(owner.id) } returns connection
    every { calendars.fetch(connection, "todos", CalendarObjectKind.VTODO, any()) } returns NextcloudError.REMOTE_FAILURE.left()
    assertThat(service.getLoad("alice", today, today)).isEqualTo(NextcloudError.REMOTE_FAILURE.left())
  }

  @Test
  fun `history fill on first connection stores all 56 past days in one fetch`() {
    every { snapshots.find(owner.id, today.minusWeeks(8), today.minusDays(1)) } returns emptyList()
    every { calendars.fetch(connection, "events", CalendarObjectKind.VEVENT, any()) } returns listOf(
      CalendarObject.Event(FetchedICalEvent("Past", at(today.minusDays(10), 9), at(today.minusDays(10), 10))),
    ).right()
    every { calendars.fetch(connection, "todos", CalendarObjectKind.VTODO, any()) } returns listOf(
      CalendarObject.Task(FetchedICalTask("Done long ago", null, at(today.minusDays(56), 9), completed = at(today.minusDays(56), 10))),
    ).right()
    val saved = slot<List<LoadSnapshot>>()
    every { snapshots.saveAll(capture(saved)) } just runs

    assertThat(service.fillHistory("alice")).isEqualTo(56.right())

    assertThat(saved.captured.map { it.date }).isEqualTo((56 downTo 1).map { today.minusDays(it.toLong()) })
    assertThat(saved.captured).allMatch { it.ownerId == owner.id }
    assertThat(saved.captured.single { it.date == today.minusDays(10) }.events).isEqualTo(1)
    assertThat(saved.captured.single { it.date == today.minusDays(56) }.todos).isEqualTo(1)
    verify(exactly = 1) {
      calendars.fetch(connection, "events", CalendarObjectKind.VEVENT, FetchWindow(today.minusDays(56).atStartOfDay(zone).toInstant(), today.atStartOfDay(zone).toInstant()))
    }
  }

  @Test
  fun `nightly fill only adds missing days and never overwrites existing snapshots`() {
    val existing = (2..56).map { LoadSnapshot(owner.id, today.minusDays(it.toLong()), 9, 9) }
    every { snapshots.find(owner.id, today.minusWeeks(8), today.minusDays(1)) } returns existing
    val saved = slot<List<LoadSnapshot>>()
    every { snapshots.saveAll(capture(saved)) } just runs

    assertThat(service.fillHistory("alice")).isEqualTo(1.right())
    assertThat(saved.captured.map { it.date }).containsExactly(today.minusDays(1))
  }

  @Test
  fun `complete history needs no fetch`() {
    every { snapshots.find(owner.id, any(), any()) } returns (1..56).map { LoadSnapshot(owner.id, today.minusDays(it.toLong()), 1, 1) }

    assertThat(service.fillHistory("alice")).isEqualTo(0.right())
    verify(exactly = 0) { calendars.fetch(any(), any(), any(), any()) }
    verify(exactly = 0) { snapshots.saveAll(any()) }
  }

  @Test
  fun `fill for all handles connected users only and does not notify without failures`() {
    val bob = User(UserId("u2"), Username("bob2"), "", emptySet(), Instant.EPOCH)
    val carol = User(UserId("u3"), Username("carol"), "", emptySet(), Instant.EPOCH)
    every { users.findAll() } returns listOf(owner, bob, carol)
    every { users.findByUsername(Username("bob2")) } returns bob
    every { connections.find(bob.id) } returns connection.copy(ownerId = bob.id, status = NextcloudStatus.PENDING)
    every { connections.find(carol.id) } returns null
    every { snapshots.find(owner.id, any(), any()) } returns (2..56).map { LoadSnapshot(owner.id, today.minusDays(it.toLong()), 1, 1) }

    assertThat(service.fillHistoryForAll()).isEqualTo(1)
    verify(exactly = 0) { notifications.notifyLoadHistoryFailed(any(), any()) }
  }

  @Test
  fun `fill for all keeps processing after failing users and sends one summary`() {
    val dave = User(UserId("u4"), Username("dave"), "", emptySet(), Instant.EPOCH)
    val daveConnection = connection.copy(ownerId = dave.id, calendars = listOf(assignment("dave-events", CalendarRole.EVENTS)))
    val erin = User(UserId("u5"), Username("erin"), "", emptySet(), Instant.EPOCH)
    val erinConnection = connection.copy(ownerId = erin.id, calendars = listOf(assignment("erin-events", CalendarRole.EVENTS)))
    every { users.findAll() } returns listOf(dave, erin, owner)
    every { users.findByUsername(Username("dave")) } returns dave
    every { users.findByUsername(Username("erin")) } returns erin
    every { connections.find(dave.id) } returns daveConnection
    every { connections.find(erin.id) } returns erinConnection
    every { snapshots.find(any(), any(), any()) } returns emptyList()
    every { snapshots.find(owner.id, any(), any()) } returns (2..56).map { LoadSnapshot(owner.id, today.minusDays(it.toLong()), 1, 1) }
    every { calendars.fetch(daveConnection, "dave-events", any(), any()) } throws IllegalStateException("boom")
    every { calendars.fetch(erinConnection, "erin-events", any(), any()) } returns NextcloudError.NOT_CONNECTED.left()

    assertThat(service.fillHistoryForAll()).isEqualTo(1)

    verify(exactly = 1) {
      notifications.notifyLoadHistoryFailed(
        LoadHistoryRun.NIGHTLY,
        listOf(LoadHistoryFailure("u4", "IllegalStateException: boom"), LoadHistoryFailure("u5", NextcloudError.NOT_CONNECTED.code)),
      )
    }
  }

  @Test
  fun `bootstrap reports a failure once and does not throw`() {
    every { snapshots.find(owner.id, any(), any()) } returns emptyList()
    every { calendars.fetch(connection, "events", any(), any()) } throws IllegalStateException("boom")

    assertThat(service.bootstrapHistory("alice")).isEqualTo(0)

    verify(exactly = 1) { notifications.notifyLoadHistoryFailed(LoadHistoryRun.BOOTSTRAP, listOf(LoadHistoryFailure("u1", "IllegalStateException: boom"))) }
  }

  @Test
  fun `successful bootstrap does not notify`() {
    every { snapshots.find(owner.id, any(), any()) } returns emptyList()

    assertThat(service.bootstrapHistory("alice")).isEqualTo(56)

    verify(exactly = 0) { notifications.notifyLoadHistoryFailed(any(), any()) }
  }
}
