package de.chrgroth.familywall.domain.model.planning

import de.chrgroth.familywall.domain.model.user.UserId
import java.time.DayOfWeek
import java.time.LocalTime

/** A typical working time on one weekday, [start] inclusive, [end] exclusive. */
data class WorkingTimeRange(val dayOfWeek: DayOfWeek, val start: LocalTime, val end: LocalTime)

/** A user's typical working hours: none, one or several time ranges per weekday. */
data class WorkingHours(val ownerId: UserId, val ranges: List<WorkingTimeRange> = emptyList()) {
  fun rangesOn(dayOfWeek: DayOfWeek): List<WorkingTimeRange> = ranges.filter { it.dayOfWeek == dayOfWeek }.sortedBy { it.start }
}
