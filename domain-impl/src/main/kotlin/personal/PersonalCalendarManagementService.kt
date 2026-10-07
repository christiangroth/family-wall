package de.chrgroth.familywall.domain.personal

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.calendar.ICalUrls
import de.chrgroth.familywall.domain.calendar.toConnectionTestResult
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.PersonalCalendarError
import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.event.PersonalCalendarChanged
import de.chrgroth.familywall.domain.model.event.PersonalCalendarDeleted
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.personal.PersonalConnectionTestResult
import de.chrgroth.familywall.domain.model.personal.TaskListConnectionTestResult
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarConnectionInput
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarInput
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarManagementPort
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.port.out.calendar.ICalFetchPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Event
import mu.KLogging
import java.util.UUID

@ApplicationScoped
@Suppress("Unused")
class PersonalCalendarManagementService(
  private val calendarRepository: PersonalCalendarRepositoryPort,
  private val userRepository: UserRepositoryPort,
  private val icalFetch: ICalFetchPort,
  private val credentialEncryption: CalendarCredentialEncryption,
  private val personalCalendarChanged: Event<PersonalCalendarChanged>,
  private val personalCalendarDeleted: Event<PersonalCalendarDeleted>,
) : PersonalCalendarManagementPort {

  override fun listCalendars(username: String): Either<DomainError, List<PersonalCalendar>> {
    val user = findUser(username) ?: return PersonalCalendarError.USER_NOT_FOUND.left()
    return calendarRepository.findByOwnerId(user.id).sortedBy { it.name.lowercase() }.right()
  }

  override fun addCalendar(username: String, input: PersonalCalendarInput): Either<DomainError, PersonalCalendar> {
    val user = findUser(username) ?: return PersonalCalendarError.USER_NOT_FOUND.left()
    val normalizedUrl = validate(input).getOrElse { return it.left() }

    val calendar = PersonalCalendar(
      id = PersonalCalendarId(UUID.randomUUID().toString()),
      ownerId = user.id,
      name = input.name.trim(),
      icalUrl = normalizedUrl,
      color = input.color,
      authCredentials = storedCredentials(input.authUsername, input.authPassword, existing = null).getOrElse { return it.left() },
      kind = input.kind,
    )
    calendarRepository.save(calendar)
    logger.info { "Personal calendar created: ${calendar.id.value} by $username" }
    return calendar.right()
  }

  override fun updateCalendar(username: String, calendarId: String, input: PersonalCalendarInput): Either<DomainError, PersonalCalendar> {
    val user = findUser(username) ?: return PersonalCalendarError.USER_NOT_FOUND.left()
    val existing = findOwnedCalendar(user, calendarId) ?: return PersonalCalendarError.CALENDAR_NOT_FOUND.left()
    val normalizedUrl = validate(input).getOrElse { return it.left() }

    val updated = existing.copy(
      name = input.name.trim(),
      icalUrl = normalizedUrl,
      color = input.color,
      authCredentials = storedCredentials(input.authUsername, input.authPassword, existing.authCredentials).getOrElse { return it.left() },
    )
    calendarRepository.save(updated)
    logger.info { "Personal calendar updated: ${updated.id.value} by $username" }
    personalCalendarChanged.fire(PersonalCalendarChanged(updated.id))
    return updated.right()
  }

  override fun deleteCalendar(username: String, calendarId: String): Either<DomainError, Unit> {
    val user = findUser(username) ?: return PersonalCalendarError.USER_NOT_FOUND.left()
    val existing = findOwnedCalendar(user, calendarId) ?: return PersonalCalendarError.CALENDAR_NOT_FOUND.left()

    calendarRepository.delete(existing.id)
    logger.info { "Personal calendar deleted: $calendarId by $username" }
    personalCalendarDeleted.fire(PersonalCalendarDeleted(existing.id))
    return Unit.right()
  }

  override fun testConnection(username: String, input: PersonalCalendarConnectionInput): Either<DomainError, PersonalConnectionTestResult> {
    val user = findUser(username) ?: return PersonalCalendarError.USER_NOT_FOUND.left()
    val existing = input.calendarId?.let { calendarId -> findOwnedCalendar(user, calendarId) ?: return PersonalCalendarError.CALENDAR_NOT_FOUND.left() }
    val normalizedUrl = ICalUrls.normalize(input.icalUrl)
    if (normalizedUrl.isBlank()) {
      return PersonalCalendarError.BLANK_INPUT.left()
    }
    if (!ICalUrls.isHttp(normalizedUrl)) {
      return PersonalCalendarError.INVALID_URL.left()
    }

    val credentials = connectionCredentials(input.authUsername, input.authPassword, existing?.authCredentials).getOrElse { return it.left() }
    val kind = existing?.kind ?: input.kind
    val result = when (kind) {
      PersonalCalendarKind.EVENTS -> icalFetch.fetch(normalizedUrl, credentials?.username, credentials?.password)
        .map { PersonalConnectionTestResult.Events(it.toConnectionTestResult()) }
      PersonalCalendarKind.TASKS -> icalFetch.fetchTasks(normalizedUrl, credentials?.username, credentials?.password)
        .map { PersonalConnectionTestResult.Tasks(it.toTaskListConnectionTestResult()) }
    }
    return result.onLeft { error -> logger.warn { "Testing personal ${kind.name} connection failed for $normalizedUrl: ${error.code}" } }
  }

  private fun List<FetchedICalTask>.toTaskListConnectionTestResult() = TaskListConnectionTestResult(
    openTaskCount = size,
    undatedTaskCount = count { it.due == null && it.start == null },
    recurringTaskCount = count { it.hasRecurrenceRule },
    sampleTitles = map { it.title }.distinct().take(SAMPLE_TITLE_LIMIT),
  )

  // Returns the normalized URL; the color is checked strictly because it ends up in an inline style attribute.
  private fun validate(input: PersonalCalendarInput): Either<DomainError, String> {
    val normalizedUrl = ICalUrls.normalize(input.icalUrl)
    if (input.name.isBlank() || normalizedUrl.isBlank()) {
      return PersonalCalendarError.BLANK_INPUT.left()
    }
    if (!ICalUrls.isHttp(normalizedUrl)) {
      return PersonalCalendarError.INVALID_URL.left()
    }
    if (!HEX_COLOR.matches(input.color)) {
      return PersonalCalendarError.INVALID_COLOR.left()
    }
    return normalizedUrl.right()
  }

  // A blank password with an unchanged username keeps the stored password, so it never has to round-trip through the browser.
  private fun storedCredentials(
    authUsername: String?,
    authPassword: String?,
    existing: PersonalCalendarAuthCredentials?,
  ): Either<DomainError, PersonalCalendarAuthCredentials?> {
    val username = authUsername?.trim().orEmpty()
    if (username.isBlank()) {
      return null.right()
    }
    val password = authPassword.orEmpty()
    if (password.isEmpty() && existing?.username == username) {
      return credentialEncryption.ensureEncrypted(existing)
    }
    return credentialEncryption.encrypt(CalendarAuthCredentials(username, password))
  }

  // Same rules as for storing, but the password is only needed in plain text for the fetch itself and is never persisted here.
  private fun connectionCredentials(
    authUsername: String?,
    authPassword: String?,
    existing: PersonalCalendarAuthCredentials?,
  ): Either<DomainError, CalendarAuthCredentials?> {
    val username = authUsername?.trim().orEmpty()
    if (username.isBlank()) {
      return null.right()
    }
    val password = authPassword.orEmpty()
    if (password.isEmpty() && existing?.username == username) {
      return credentialEncryption.decrypt(existing)
    }
    return CalendarAuthCredentials(username, password).right()
  }

  // Calendars of other users are reported as not found, so their existence is not disclosed.
  private fun findOwnedCalendar(user: User, calendarId: String): PersonalCalendar? =
    calendarRepository.findById(PersonalCalendarId(calendarId))?.takeIf { it.ownerId == user.id }

  private fun findUser(username: String): User? = userRepository.findByUsername(Username(username))

  companion object : KLogging() {
    private val HEX_COLOR = Regex("^#[0-9a-fA-F]{6}$")
    private const val SAMPLE_TITLE_LIMIT = 5
  }
}
