package de.chrgroth.familywall.domain.model.calendar

import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.user.UserId

@JvmInline
value class CalendarId(val value: String)

data class CalendarAuthCredentials(val username: String, val password: String)

data class CalendarFilterRule(val pattern: String, val memberId: UserId)

data class FamilyCalendar(
  val id: CalendarId,
  val familyId: FamilyId,
  val name: String,
  val icalUrl: String,
  val color: String,
  val authCredentials: CalendarAuthCredentials? = null,
  val filterRules: List<CalendarFilterRule> = emptyList(),
)
