package de.chrgroth.familywall.domain.model.personal

import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.calendar.CalendarConnectionTestResult
import de.chrgroth.familywall.domain.model.user.UserId

@JvmInline
value class PersonalCalendarId(val value: String)

/** What a personal iCal source delivers: appointments (VEVENT) or a task list (VTODO, e.g. Nextcloud Tasks). */
enum class PersonalCalendarKind {
  EVENTS,
  TASKS,
}

/**
 * A calendar or task list a user links once as a personal setting, independent of any family. Credentials belong to the owner
 * and are never exposed to other users.
 */
data class PersonalCalendar(
  val id: PersonalCalendarId,
  val ownerId: UserId,
  val name: String,
  val icalUrl: String,
  val color: String,
  val authCredentials: PersonalCalendarAuthCredentials? = null,
  val kind: PersonalCalendarKind = PersonalCalendarKind.EVENTS,
)

/**
 * Basic-auth credentials of a [PersonalCalendar] as they are stored: the password is kept encrypted and is only decrypted into
 * [CalendarAuthCredentials] right before a calendar is fetched.
 */
data class PersonalCalendarAuthCredentials(val username: String, val password: StoredPassword)

sealed interface StoredPassword {
  data class Encrypted(val ciphertext: String) : StoredPassword

  /** Written before passwords were encrypted; converted once by the credential encryption migration. */
  data class LegacyPlaintext(val plaintext: String) : StoredPassword {
    override fun toString(): String = "LegacyPlaintext(***)"
  }
}

data class TaskListConnectionTestResult(
  val openTaskCount: Int,
  val undatedTaskCount: Int,
  val recurringTaskCount: Int,
  val sampleTitles: List<String>,
)

sealed interface PersonalConnectionTestResult {
  data class Events(val result: CalendarConnectionTestResult) : PersonalConnectionTestResult
  data class Tasks(val result: TaskListConnectionTestResult) : PersonalConnectionTestResult
}
