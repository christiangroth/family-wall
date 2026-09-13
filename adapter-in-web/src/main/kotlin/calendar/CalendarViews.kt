package de.chrgroth.familywall.adapter.`in`.web.calendar

import de.chrgroth.familywall.adapter.`in`.web.i18n.CalendarMessages
import de.chrgroth.familywall.domain.model.calendar.CalendarConnectionTestResult
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.runtime.annotations.RegisterForReflection
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class CalendarView(
  val id: String,
  val name: String,
  val color: String,
  val url: String,
  val filterRule: String,
  val filterPattern: String,
  val filterMemberUsername: String,
)

data class EventView(val title: String, val dayOffset: Int, val time: String, val color: String, val emojis: List<String>, val mine: Boolean)

// See ApiResult in AdminUserManagementResource.kt for why this needs explicit registration in native mode.
@RegisterForReflection
data class CalendarTestResult(val ok: Boolean, val message: String)

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun FamilyCalendar.toView(userRepository: UserRepositoryPort): CalendarView {
  val rule = filterRules.firstOrNull()
  val memberUsername = rule?.let { userRepository.findById(it.memberId)?.username?.value ?: "?" }.orEmpty()
  val filterDisplay = rule?.let { "${it.pattern} → $memberUsername" } ?: "–"
  return CalendarView(
    id = id.value,
    name = name,
    color = color,
    url = icalUrl,
    filterRule = filterDisplay,
    filterPattern = rule?.pattern.orEmpty(),
    filterMemberUsername = memberUsername,
  )
}

fun CalendarConnectionTestResult.toApiResult(messages: CalendarMessages): CalendarTestResult {
  if (totalEventCount == 0) {
    return CalendarTestResult(true, messages.calendarTestResultNoEventsMessage())
  }

  val message = buildString {
    append(messages.calendarTestResultSuccessMessage(totalEventCount, upcomingEventCount))
    if (upcomingEventCount == 0) {
      append(" ").append(messages.calendarTestResultNoUpcomingEventsNote())
    }
    if (recurringEventCount > 0) {
      append(" ").append(messages.calendarTestResultRecurringEventsNote(recurringEventCount))
    }
    if (sampleTitles.isNotEmpty()) {
      append(" ").append(messages.calendarTestResultSampleTitlesNote(sampleTitles.joinToString(", ")))
    }
  }
  return CalendarTestResult(true, message)
}

fun CalendarEvent.dayOffset(zoneId: ZoneId = ZoneId.systemDefault()): Int =
  ChronoUnit.DAYS.between(LocalDate.now(zoneId), start.atZone(zoneId).toLocalDate()).toInt()

fun CalendarEvent.toView(family: Family, calendarColor: String, currentUserId: UserId, zoneId: ZoneId = ZoneId.systemDefault()): EventView {
  val emojis = assignedMemberIds.mapNotNull { memberId -> family.members.find { it.userId == memberId }?.emoji }
  return EventView(
    title = title,
    dayOffset = dayOffset(zoneId).coerceAtLeast(0),
    time = timeFormatter.format(start.atZone(zoneId)),
    color = calendarColor,
    emojis = emojis,
    mine = currentUserId in assignedMemberIds,
  )
}
