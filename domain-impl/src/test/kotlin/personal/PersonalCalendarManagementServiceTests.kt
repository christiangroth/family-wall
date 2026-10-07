package de.chrgroth.familywall.domain.personal

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.error.PersonalCalendarError
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.personal.PersonalConnectionTestResult
import de.chrgroth.familywall.domain.model.personal.StoredPassword
import de.chrgroth.familywall.domain.personal.FakeTokenEncryption.Companion.encryptedCredentials
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarConnectionInput
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarInput
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.port.out.calendar.ICalFetchPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.model.event.PersonalCalendarChanged
import de.chrgroth.familywall.domain.model.event.PersonalCalendarDeleted
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import jakarta.enterprise.event.Event
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

class PersonalCalendarManagementServiceTests {

  private val calendarRepository: PersonalCalendarRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val icalFetch: ICalFetchPort = mockk()
  private val personalCalendarChanged: Event<PersonalCalendarChanged> = mockk(relaxed = true)
  private val personalCalendarDeleted: Event<PersonalCalendarDeleted> = mockk(relaxed = true)
  private val service = PersonalCalendarManagementService(
    calendarRepository,
    userRepository,
    icalFetch,
    FakeTokenEncryption.credentialEncryption(),
    personalCalendarChanged,
    personalCalendarDeleted,
  )

  private fun user(username: String) = User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username(username),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  )

  private val owner = user("owner")
  private val stranger = user("stranger")

  init {
    every { userRepository.findByUsername(owner.username) } returns owner
    every { userRepository.findByUsername(stranger.username) } returns stranger
    every { userRepository.findByUsername(Username("ghost")) } returns null
  }

  private fun calendar(ownerId: UserId = owner.id, credentials: PersonalCalendarAuthCredentials? = encryptedCredentials("chris", "secret")) = PersonalCalendar(
    id = PersonalCalendarId(UUID.randomUUID().toString()),
    ownerId = ownerId,
    name = "Privat",
    icalUrl = "https://cloud.example/remote.php/dav/calendars/chris/privat?export",
    color = "#1db954",
    authCredentials = credentials,
  )

  private fun input(
    name: String = "Privat",
    icalUrl: String = "https://cloud.example/remote.php/dav/calendars/chris/privat?export",
    authUsername: String? = "chris",
    authPassword: String? = "secret",
  ) = PersonalCalendarInput(name = name, icalUrl = icalUrl, color = "#1db954", authUsername = authUsername, authPassword = authPassword)

  @Test
  fun `should list only calendars of the current user sorted by name`() {
    every { calendarRepository.findByOwnerId(owner.id) } returns listOf(calendar().copy(name = "Sport"), calendar().copy(name = "arbeit"))

    val result = service.listCalendars("owner")

    assertThat(result.getOrNull()?.map { it.name }).containsExactly("arbeit", "Sport")
  }

  @Test
  fun `should fail listing when user does not exist`() {
    assertThat(service.listCalendars("ghost")).isEqualTo(PersonalCalendarError.USER_NOT_FOUND.left())
  }

  @Test
  fun `should save calendar with owner, normalized url and encrypted credentials when adding`() {
    val saved = slot<PersonalCalendar>()
    justRun { calendarRepository.save(capture(saved)) }

    val result = service.addCalendar("owner", input(name = "  Privat  ", icalUrl = " webcal://cloud.example/privat.ics "))

    assertThat(result.isRight()).isTrue()
    assertThat(saved.captured.ownerId).isEqualTo(owner.id)
    assertThat(saved.captured.name).isEqualTo("Privat")
    assertThat(saved.captured.icalUrl).isEqualTo("https://cloud.example/privat.ics")
    assertThat(saved.captured.authCredentials).isEqualTo(encryptedCredentials("chris", "secret"))
  }

  @Test
  fun `should store no credentials when auth username is blank`() {
    val saved = slot<PersonalCalendar>()
    justRun { calendarRepository.save(capture(saved)) }

    service.addCalendar("owner", input(authUsername = " ", authPassword = "ignored"))

    assertThat(saved.captured.authCredentials).isNull()
  }

  @Test
  fun `should reject blank name and invalid url when adding`() {
    assertThat(service.addCalendar("owner", input(name = " "))).isEqualTo(PersonalCalendarError.BLANK_INPUT.left())
    assertThat(service.addCalendar("owner", input(icalUrl = "ftp://cloud.example/privat.ics"))).isEqualTo(PersonalCalendarError.INVALID_URL.left())

    verify(exactly = 0) { calendarRepository.save(any()) }
  }

  @Test
  fun `should reject color that is not a hex color`() {
    val result = service.addCalendar("owner", input().copy(color = "red;background-image:url(x)"))

    assertThat(result).isEqualTo(PersonalCalendarError.INVALID_COLOR.left())
  }

  @Test
  fun `should keep stored password when updating with blank password and unchanged username`() {
    val existing = calendar()
    every { calendarRepository.findById(existing.id) } returns existing
    val saved = slot<PersonalCalendar>()
    justRun { calendarRepository.save(capture(saved)) }

    service.updateCalendar("owner", existing.id.value, input(name = "Neu", authPassword = ""))

    assertThat(saved.captured.name).isEqualTo("Neu")
    assertThat(saved.captured.authCredentials).isEqualTo(encryptedCredentials("chris", "secret"))
    verify { personalCalendarChanged.fire(PersonalCalendarChanged(existing.id)) }
  }

  @Test
  fun `should not keep stored password when updating with a different auth username`() {
    val existing = calendar()
    every { calendarRepository.findById(existing.id) } returns existing
    val saved = slot<PersonalCalendar>()
    justRun { calendarRepository.save(capture(saved)) }

    service.updateCalendar("owner", existing.id.value, input(authUsername = "other", authPassword = ""))

    assertThat(saved.captured.authCredentials).isEqualTo(encryptedCredentials("other", ""))
  }

  @Test
  fun `should encrypt a not yet migrated plaintext password when updating with blank password`() {
    val existing = calendar(credentials = PersonalCalendarAuthCredentials("chris", StoredPassword.LegacyPlaintext("secret")))
    every { calendarRepository.findById(existing.id) } returns existing
    val saved = slot<PersonalCalendar>()
    justRun { calendarRepository.save(capture(saved)) }

    service.updateCalendar("owner", existing.id.value, input(authPassword = ""))

    assertThat(saved.captured.authCredentials).isEqualTo(encryptedCredentials("chris", "secret"))
  }

  @Test
  fun `should fail testing connection when the stored password cannot be decrypted`() {
    val existing = calendar(credentials = PersonalCalendarAuthCredentials("chris", StoredPassword.Encrypted("garbage")))
    every { calendarRepository.findById(existing.id) } returns existing

    val result = service.testConnection("owner", PersonalCalendarConnectionInput(existing.icalUrl, "chris", "", existing.id.value))

    assertThat(result.isLeft()).isTrue()
    verify(exactly = 0) { icalFetch.fetch(any(), any(), any(), any()) }
  }

  @Test
  fun `should use not yet migrated plaintext password when testing connection`() {
    val existing = calendar(credentials = PersonalCalendarAuthCredentials("chris", StoredPassword.LegacyPlaintext("secret")))
    every { calendarRepository.findById(existing.id) } returns existing
    every { icalFetch.fetch(existing.icalUrl, "chris", "secret") } returns emptyList<FetchedICalEvent>().right()

    val result = service.testConnection("owner", PersonalCalendarConnectionInput(existing.icalUrl, "chris", "", existing.id.value))

    assertThat(result.isRight()).isTrue()
  }

  @Test
  fun `should report calendar of another user as not found on update and delete`() {
    val foreign = calendar(ownerId = stranger.id)
    every { calendarRepository.findById(foreign.id) } returns foreign

    assertThat(service.updateCalendar("owner", foreign.id.value, input())).isEqualTo(PersonalCalendarError.CALENDAR_NOT_FOUND.left())
    assertThat(service.deleteCalendar("owner", foreign.id.value)).isEqualTo(PersonalCalendarError.CALENDAR_NOT_FOUND.left())

    verify(exactly = 0) { calendarRepository.save(any()) }
    verify(exactly = 0) { calendarRepository.delete(any()) }
  }

  @Test
  fun `should delete own calendar`() {
    val existing = calendar()
    every { calendarRepository.findById(existing.id) } returns existing
    justRun { calendarRepository.delete(existing.id) }

    val result = service.deleteCalendar("owner", existing.id.value)

    assertThat(result).isEqualTo(Unit.right())
    verify { calendarRepository.delete(existing.id) }
    verify { personalCalendarDeleted.fire(PersonalCalendarDeleted(existing.id)) }
  }

  @Test
  fun `should test connection with given credentials and summarize fetched events`() {
    val now = Instant.now()
    every { icalFetch.fetch("https://cloud.example/privat.ics", "chris", "secret") } returns listOf(
      FetchedICalEvent("Zahnarzt", now.plus(1, ChronoUnit.DAYS), now.plus(1, ChronoUnit.DAYS).plusSeconds(3600)),
      FetchedICalEvent("Urlaub", now.plus(30, ChronoUnit.DAYS), now.plus(31, ChronoUnit.DAYS), hasRecurrenceRule = true),
    ).right()

    val result = service.testConnection("owner", PersonalCalendarConnectionInput("webcal://cloud.example/privat.ics", "chris", "secret"))

    val summary = (result.getOrNull() as PersonalConnectionTestResult.Events).result
    assertThat(summary.totalEventCount).isEqualTo(2)
    assertThat(summary.upcomingEventCount).isEqualTo(1)
    assertThat(summary.recurringEventCount).isEqualTo(1)
  }

  @Test
  fun `should use stored password when testing connection of an existing calendar with blank password`() {
    val existing = calendar()
    every { calendarRepository.findById(existing.id) } returns existing
    every { icalFetch.fetch(existing.icalUrl, "chris", "secret") } returns emptyList<FetchedICalEvent>().right()

    val result = service.testConnection("owner", PersonalCalendarConnectionInput(existing.icalUrl, "chris", "", existing.id.value))

    assertThat((result.getOrNull() as PersonalConnectionTestResult.Events).result.totalEventCount).isEqualTo(0)
  }

  @Test
  fun `should store kind when adding a task list`() {
    val saved = slot<PersonalCalendar>()
    justRun { calendarRepository.save(capture(saved)) }

    service.addCalendar("owner", input().copy(kind = PersonalCalendarKind.TASKS))

    assertThat(saved.captured.kind).isEqualTo(PersonalCalendarKind.TASKS)
  }

  @Test
  fun `should keep kind when updating`() {
    val existing = calendar().copy(kind = PersonalCalendarKind.TASKS)
    every { calendarRepository.findById(existing.id) } returns existing
    val saved = slot<PersonalCalendar>()
    justRun { calendarRepository.save(capture(saved)) }

    service.updateCalendar("owner", existing.id.value, input().copy(kind = PersonalCalendarKind.EVENTS))

    assertThat(saved.captured.kind).isEqualTo(PersonalCalendarKind.TASKS)
  }

  @Test
  fun `should test task list connection and summarize open tasks`() {
    val due = Instant.now().plus(2, ChronoUnit.DAYS)
    every { icalFetch.fetchTasks("https://cloud.example/tasks", "chris", "secret") } returns listOf(
      FetchedICalTask("Steuern", start = null, due = due),
      FetchedICalTask("Müll", start = null, due = due, hasRecurrenceRule = true),
      FetchedICalTask("Müll", start = null, due = due.plus(7, ChronoUnit.DAYS), hasRecurrenceRule = true),
      FetchedICalTask("Keller", start = null, due = null),
    ).right()

    val result = service.testConnection("owner", PersonalCalendarConnectionInput("https://cloud.example/tasks", "chris", "secret", kind = PersonalCalendarKind.TASKS))

    val summary = (result.getOrNull() as PersonalConnectionTestResult.Tasks).result
    assertThat(summary.openTaskCount).isEqualTo(4)
    assertThat(summary.undatedTaskCount).isEqualTo(1)
    assertThat(summary.recurringTaskCount).isEqualTo(2)
    assertThat(summary.sampleTitles).containsExactly("Steuern", "Müll", "Keller")
  }

  @Test
  fun `should test connection with kind of the existing calendar`() {
    val existing = calendar().copy(kind = PersonalCalendarKind.TASKS)
    every { calendarRepository.findById(existing.id) } returns existing
    every { icalFetch.fetchTasks(existing.icalUrl, "chris", "secret") } returns emptyList<FetchedICalTask>().right()

    val result = service.testConnection("owner", PersonalCalendarConnectionInput(existing.icalUrl, "chris", "", existing.id.value))

    assertThat(result.getOrNull()).isInstanceOf(PersonalConnectionTestResult.Tasks::class.java)
    verify(exactly = 0) { icalFetch.fetch(any(), any(), any(), any()) }
  }

  @Test
  fun `should never use stored credentials of a foreign calendar when testing connection`() {
    val foreign = calendar(ownerId = stranger.id)
    every { calendarRepository.findById(foreign.id) } returns foreign

    val result = service.testConnection("owner", PersonalCalendarConnectionInput(foreign.icalUrl, "chris", "", foreign.id.value))

    assertThat(result).isEqualTo(PersonalCalendarError.CALENDAR_NOT_FOUND.left())
    verify(exactly = 0) { icalFetch.fetch(any(), any(), any(), any()) }
  }

  @Test
  fun `should pass fetch failure through when testing connection`() {
    every { icalFetch.fetch(any(), any(), any()) } returns CalendarError.FETCH_FAILED.left()

    val result = service.testConnection("owner", PersonalCalendarConnectionInput("https://cloud.example/privat.ics", null, null))

    assertThat(result).isEqualTo(CalendarError.FETCH_FAILED.left())
  }
}
