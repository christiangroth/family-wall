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
  fun `a calendar with events and TODOs is assigned once per component`() {
    val personal = DiscoveredCalendar("personal", "Persönlich", null, setOf("VEVENT", "VTODO"), false, "tag", "sync")
    val connection = NextcloudConnection(owner.id, "https://cloud.example", "alice", "cipher", NextcloudStatus.CONNECTED)
    every { repository.find(owner.id) } returns connection
    every { encryption.decrypt("cipher") } returns "app-secret".right()
    every { client.discover("https://cloud.example", "alice", "app-secret") } returns listOf(personal).right()

    val result = service.discover("alice").getOrNull()!!

    assertThat(result.calendars.map { it.calendar.uri }).containsExactly("personal", "personal")
    assertThat(result.calendars.map { it.calendar.splitComponent to it.role }).containsExactly("VEVENT" to CalendarRole.EVENTS, "VTODO" to CalendarRole.TODOS)

    every { repository.find(owner.id) } returns saved.captured
    val todos = service.setRole("alice", "personal#VTODO", CalendarRole.TODOS_OPTIONAL, true).getOrNull()!!

    assertThat(todos.calendars.map { it.role }).containsExactly(CalendarRole.EVENTS, CalendarRole.TODOS_OPTIONAL)
    assertThat(todos.calendars.map { it.alwaysPrivate }).containsExactly(false, true)
  }

  @Test
  fun `completed login looks up the calendars right away`() {
    val pending = NextcloudConnection(owner.id, "https://cloud.example", null, null, NextcloudStatus.PENDING, "poll-token", "https://cloud.example/login/v2/poll")
    val work = DiscoveredCalendar("work", "Work", null, setOf("VEVENT"), false, null, null)
    every { repository.find(owner.id) } answers { if (saved.isCaptured) saved.captured else pending }
    every { client.poll("https://cloud.example/login/v2/poll", "poll-token") } returns NextcloudPollResult.Authorized("alice", "app-secret").right()
    every { encryption.encrypt("app-secret") } returns "cipher".right()
    every { encryption.decrypt("cipher") } returns "app-secret".right()
    every { client.discover("https://cloud.example", "alice", "app-secret") } returns listOf(work).right()

    val result = service.poll("alice").getOrNull()!!

    assertThat(result.status).isEqualTo(NextcloudStatus.CONNECTED)
    assertThat(result.calendars.map { it.calendar.uri }).containsExactly("work")
  }

  @Test
  fun `polling an already connected account reports the connection instead of failing`() {
    every { repository.find(owner.id) } returns NextcloudConnection(owner.id, "https://cloud.example", "alice", "cipher", NextcloudStatus.CONNECTED)

    val result = service.poll("alice")

    assertThat(result.getOrNull()?.status).isEqualTo(NextcloudStatus.CONNECTED)
    verify(exactly = 0) { client.poll(any(), any()) }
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
