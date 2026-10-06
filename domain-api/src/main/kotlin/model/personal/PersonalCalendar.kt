package de.chrgroth.familywall.domain.model.personal

import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.user.UserId

@JvmInline
value class PersonalCalendarId(val value: String)

/**
 * A calendar a user links once as a personal setting, independent of any family. Credentials belong to the owner
 * and are never exposed to other users.
 */
data class PersonalCalendar(
  val id: PersonalCalendarId,
  val ownerId: UserId,
  val name: String,
  val icalUrl: String,
  val color: String,
  val authCredentials: CalendarAuthCredentials? = null,
)
