package de.chrgroth.familywall.domain.model.calendar

import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.user.UserId
import java.time.Instant

@JvmInline
value class CalendarEventId(val value: String)

data class CalendarEvent(
  val id: CalendarEventId,
  val calendarId: CalendarId,
  val familyId: FamilyId,
  val title: String,
  val start: Instant,
  val end: Instant,
  val assignedMemberIds: List<UserId> = emptyList(),
)
