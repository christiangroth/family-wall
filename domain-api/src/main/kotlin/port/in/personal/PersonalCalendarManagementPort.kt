package de.chrgroth.familywall.domain.port.`in`.personal

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.personal.PersonalConnectionTestResult

/**
 * A blank [authPassword] together with an unchanged [authUsername] keeps the stored password on update, so the
 * password never has to be sent back to the browser. [kind] is only used when adding; it cannot change afterwards.
 */
data class PersonalCalendarInput(
  val name: String,
  val icalUrl: String,
  val color: String,
  val authUsername: String?,
  val authPassword: String?,
  val kind: PersonalCalendarKind = PersonalCalendarKind.EVENTS,
)

/** [calendarId] is set when testing the connection of an existing calendar, so its stored password can be used. */
data class PersonalCalendarConnectionInput(
  val icalUrl: String,
  val authUsername: String?,
  val authPassword: String?,
  val calendarId: String? = null,
  val kind: PersonalCalendarKind = PersonalCalendarKind.EVENTS,
)

interface PersonalCalendarManagementPort {
  fun listCalendars(username: String): Either<DomainError, List<PersonalCalendar>>
  fun addCalendar(username: String, input: PersonalCalendarInput): Either<DomainError, PersonalCalendar>
  fun updateCalendar(username: String, calendarId: String, input: PersonalCalendarInput): Either<DomainError, PersonalCalendar>
  fun deleteCalendar(username: String, calendarId: String): Either<DomainError, Unit>
  fun testConnection(username: String, input: PersonalCalendarConnectionInput): Either<DomainError, PersonalConnectionTestResult>
}
