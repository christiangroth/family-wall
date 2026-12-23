package de.chrgroth.familywall.adapter.out.scheduler

import arrow.core.right
import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.model.nextcloud.CalendarAssignment
import de.chrgroth.familywall.domain.model.nextcloud.CalendarRole
import de.chrgroth.familywall.domain.model.nextcloud.DiscoveredCalendar
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudConnection
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import de.chrgroth.familywall.domain.port.out.load.LoadSnapshotRepositoryPort
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectsPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.InjectMock
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Registers a Mockito `any` matcher for non-null Kotlin parameters (the matcher itself returns null). */
private fun anyConnection(): NextcloudConnection = any(NextcloudConnection::class.java) ?: NextcloudConnection(UserId(""), "", null, null, NextcloudStatus.DISCONNECTED)
private fun anyWindow(): FetchWindow = any(FetchWindow::class.java) ?: FetchWindow(Instant.EPOCH, Instant.EPOCH)
private fun anyKind(): CalendarObjectKind = any(CalendarObjectKind::class.java) ?: CalendarObjectKind.VEVENT

@QuarkusTest
class LoadHistoryJobTests {
  @InjectMock
  lateinit var users: UserRepositoryPort

  @InjectMock
  lateinit var connections: NextcloudRepositoryPort

  @InjectMock
  lateinit var calendars: CalendarObjectsPort

  @Inject
  lateinit var snapshots: LoadSnapshotRepositoryPort

  @Inject
  lateinit var job: LoadHistoryJob

  @Test
  fun `job fills the eight week history of connected users once and is idempotent`() {
    val owner = User(UserId(UUID.randomUUID().toString()), Username("load-${UUID.randomUUID()}"), "hash", setOf(UserRole.USER), Instant.EPOCH)
    val other = User(UserId(UUID.randomUUID().toString()), Username("other-${UUID.randomUUID()}"), "hash", setOf(UserRole.USER), Instant.EPOCH)
    val calendar = CalendarAssignment(DiscoveredCalendar("events", "Termine", null, setOf("VEVENT"), false, null, null), CalendarRole.EVENTS, false)
    val connection = NextcloudConnection(owner.id, "https://cloud", "alice", "cipher", NextcloudStatus.CONNECTED, calendars = listOf(calendar))
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val yesterday = today.minusDays(1)
    `when`(users.findAll()).thenReturn(listOf(owner, other))
    `when`(users.findByUsername(owner.username)).thenReturn(owner)
    `when`(connections.find(owner.id)).thenReturn(connection)
    `when`(connections.find(other.id)).thenReturn(null)
    `when`(calendars.fetch(anyConnection(), anyString(), anyKind(), anyWindow())).thenReturn(
      listOf(CalendarObject.Event(FetchedICalEvent("Termin", yesterday.atTime(9, 0).atZone(zone).toInstant(), yesterday.atTime(10, 0).atZone(zone).toInstant()))).right(),
    )

    job.fillLoadHistory()

    val stored = snapshots.find(owner.id, today.minusWeeks(8), yesterday)
    assertThat(stored).hasSize(56)
    assertThat(stored.last().date).isEqualTo(yesterday)
    assertThat(stored.last().events).isEqualTo(1)
    assertThat(snapshots.find(other.id, today.minusWeeks(8), yesterday)).isEmpty()

    job.fillLoadHistory()

    verify(calendars, times(1)).fetch(anyConnection(), eq("events") ?: "events", anyKind(), anyWindow())
    assertThat(snapshots.find(owner.id, today.minusWeeks(8), yesterday)).hasSize(56)
    snapshots.deleteAll(owner.id)
  }
}
