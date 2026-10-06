package de.chrgroth.familywall.domain.model.calendar

import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.user.UserId

@JvmInline
value class CalendarId(val value: String)

data class CalendarAuthCredentials(val username: String, val password: String)

/** Assigns the [memberId] to every event whose title matches [pattern]. */
data class CalendarFilterRule(val pattern: String, val memberId: UserId)

enum class CalendarVisibilityMode {
  INCLUDE,
  EXCLUDE,
}

/** Decides whether an event of the personal calendar flows into the family at all, by matching [pattern] against the title. */
data class CalendarVisibilityFilter(val pattern: String, val mode: CalendarVisibilityMode)

/**
 * A family's reference to a [PersonalCalendar] of one of its members. The personal calendar provides name, URL and
 * credentials; the reference decides which events are visible in the family ([visibilityFilters]) and to which
 * members they are assigned ([filterRules]). [color] overrides the personal calendar's color when set.
 */
data class FamilyCalendar(
  val id: CalendarId,
  val familyId: FamilyId,
  val personalCalendarId: PersonalCalendarId,
  val color: String? = null,
  val visibilityFilters: List<CalendarVisibilityFilter> = emptyList(),
  val filterRules: List<CalendarFilterRule> = emptyList(),
)

/** A [FamilyCalendar] joined with the [PersonalCalendar] it references, as shown to family members. */
data class FamilyCalendarOverview(
  val calendar: FamilyCalendar,
  val name: String,
  val ownerId: UserId,
  val color: String,
)

/** A family calendar in the pre-reference shape, read once by the migration to personal calendar references. */
data class LegacyFamilyCalendar(
  val id: CalendarId,
  val familyId: FamilyId,
  val name: String,
  val icalUrl: String,
  val color: String,
  val authCredentials: CalendarAuthCredentials?,
  val filterRules: List<CalendarFilterRule>,
)
