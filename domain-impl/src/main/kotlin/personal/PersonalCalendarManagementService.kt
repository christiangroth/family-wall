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
import de.chrgroth.familywall.domain.model.calendar.CalendarConnectionTestResult
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarConnectionInput
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarInput
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarManagementPort
import de.chrgroth.familywall.domain.port.out.calendar.ICalFetchPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.util.UUID

@ApplicationScoped
@Suppress("Unused")
class PersonalCalendarManagementService(
  private val calendarRepository: PersonalCalendarRepositoryPort,
  private val userRepository: UserRepositoryPort,
  private val icalFetch: ICalFetchPort,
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
      authCredentials = authCredentials(input.authUsername, input.authPassword, existing = null),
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
      authCredentials = authCredentials(input.authUsername, input.authPassword, existing.authCredentials),
    )
    calendarRepository.save(updated)
    logger.info { "Personal calendar updated: ${updated.id.value} by $username" }
    return updated.right()
  }

  override fun deleteCalendar(username: String, calendarId: String): Either<DomainError, Unit> {
    val user = findUser(username) ?: return PersonalCalendarError.USER_NOT_FOUND.left()
    val existing = findOwnedCalendar(user, calendarId) ?: return PersonalCalendarError.CALENDAR_NOT_FOUND.left()

    calendarRepository.delete(existing.id)
    logger.info { "Personal calendar deleted: $calendarId by $username" }
    return Unit.right()
  }

  override fun testConnection(username: String, input: PersonalCalendarConnectionInput): Either<DomainError, CalendarConnectionTestResult> {
    val user = findUser(username) ?: return PersonalCalendarError.USER_NOT_FOUND.left()
    val existingCredentials = input.calendarId?.let { calendarId ->
      val existing = findOwnedCalendar(user, calendarId) ?: return PersonalCalendarError.CALENDAR_NOT_FOUND.left()
      existing.authCredentials
    }
    val normalizedUrl = ICalUrls.normalize(input.icalUrl)
    if (normalizedUrl.isBlank()) {
      return PersonalCalendarError.BLANK_INPUT.left()
    }
    if (!ICalUrls.isHttp(normalizedUrl)) {
      return PersonalCalendarError.INVALID_URL.left()
    }

    val credentials = authCredentials(input.authUsername, input.authPassword, existingCredentials)
    val fetched = icalFetch.fetch(normalizedUrl, credentials?.username, credentials?.password).getOrElse { error ->
      logger.warn { "Testing personal calendar connection failed for $normalizedUrl: ${error.code}" }
      return error.left()
    }
    return fetched.toConnectionTestResult().right()
  }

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
  private fun authCredentials(authUsername: String?, authPassword: String?, existing: CalendarAuthCredentials?): CalendarAuthCredentials? {
    val username = authUsername?.trim().orEmpty()
    if (username.isBlank()) {
      return null
    }
    val password = authPassword.orEmpty()
    if (password.isEmpty() && existing?.username == username) {
      return existing
    }
    return CalendarAuthCredentials(username, password)
  }

  // Calendars of other users are reported as not found, so their existence is not disclosed.
  private fun findOwnedCalendar(user: User, calendarId: String): PersonalCalendar? =
    calendarRepository.findById(PersonalCalendarId(calendarId))?.takeIf { it.ownerId == user.id }

  private fun findUser(username: String): User? = userRepository.findByUsername(Username(username))

  companion object : KLogging() {
    private val HEX_COLOR = Regex("^#[0-9a-fA-F]{6}$")
  }
}
