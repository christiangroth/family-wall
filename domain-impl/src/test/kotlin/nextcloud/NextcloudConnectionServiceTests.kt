package de.chrgroth.familywall.domain.nextcloud

import arrow.core.right
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.nextcloud.*
import de.chrgroth.familywall.domain.model.user.*
import de.chrgroth.familywall.domain.port.nextcloud.*
import de.chrgroth.familywall.domain.port.out.load.LoadSnapshotRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class NextcloudConnectionServiceTests {
  private val users: UserRepositoryPort = mockk()
  private val repository: NextcloudRepositoryPort = mockk()
  private val client: NextcloudClientPort = mockk()
  private val encryption: TokenEncryptionPort = mockk()
  private val loadSnapshots: LoadSnapshotRepositoryPort = mockk()
  private val owner = User(UserId("owner-id"), Username("alice"), "hash", setOf(UserRole.USER), Instant.EPOCH)
  private val saved = slot<NextcloudConnection>()
  private val service = NextcloudConnectionService(users, repository, client, encryption, loadSnapshots)

  init {
    every { users.findByUsername(owner.username) } returns owner
    justRun { repository.save(capture(saved)) }
  }

  @Test
  fun `discovery assigns defaults and preserves user role and privacy choices`() {
    val old = DiscoveredCalendar("work", "Old Work", null, setOf("VEVENT"), false, "old", "sync")
    val connection = NextcloudConnection(owner.id, "https://cloud.example", "alice", "cipher", NextcloudStatus.CONNECTED, calendars = listOf(CalendarAssignment(old, CalendarRole.HIDDEN, true)))
    val work = old.copy(name = "Work", ctag = "new")
    val todos = DiscoveredCalendar("todo", "Tasks", null, setOf("VTODO"), true, "todo-tag", "todo-sync")
    val birthday = DiscoveredCalendar("contact_birthdays", "Birthdays", null, setOf("VEVENT"), false, null, null)
    every { repository.find(owner.id) } returns connection
    every { encryption.decrypt("cipher") } returns "app-secret".right()
    every { client.discover("https://cloud.example", "alice", "app-secret") } returns listOf(work, todos, birthday).right()

    val result = service.discover("alice").getOrNull()!!

    assertThat(result.calendars.map { it.role }).containsExactly(CalendarRole.HIDDEN, CalendarRole.TODOS, CalendarRole.BIRTHDAYS)
    assertThat(result.calendars.first().alwaysPrivate).isTrue()
    assertThat(result.calendars.first().calendar.name).isEqualTo("Work")
    assertThat(saved.captured.encryptedAppPassword).isEqualTo("cipher")
  }

  @Test
  fun `unknown calendar cannot be updated`() {
    every { repository.find(owner.id) } returns NextcloudConnection(owner.id, "https://cloud.example", "alice", "cipher", NextcloudStatus.CONNECTED)

    val result = service.setRole("alice", "foreign-id", CalendarRole.EVENTS, false)

    assertThat(result.leftOrNull()).isEqualTo(NextcloudError.CALENDAR_NOT_FOUND)
  }

  @Test
  fun `disconnect removes the connection and the load history of the user, also when repeated`() {
    justRun { repository.delete(owner.id) }
    justRun { loadSnapshots.deleteAll(owner.id) }

    assertThat(service.disconnect("alice").isRight()).isTrue()
    assertThat(service.disconnect("alice").isRight()).isTrue()

    verify(exactly = 2) { repository.delete(owner.id) }
    verify(exactly = 2) { loadSnapshots.deleteAll(owner.id) }
  }

  @Test
  fun `disconnect of an unknown user deletes nothing`() {
    every { users.findByUsername(Username("bob")) } returns null

    assertThat(service.disconnect("bob").isLeft()).isTrue()

    verify(exactly = 0) { loadSnapshots.deleteAll(any()) }
  }
}
