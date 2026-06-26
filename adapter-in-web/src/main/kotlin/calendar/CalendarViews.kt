package de.chrgroth.familywall.adapter.`in`.web.calendar

import de.chrgroth.familywall.domain.model.calendar.CalendarConnectionTestResult
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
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

fun CalendarConnectionTestResult.toApiResult(): CalendarTestResult {
  if (totalEventCount == 0) {
    return CalendarTestResult(true, "Verbindung erfolgreich, aber der Kalender enthält keine Termine.")
  }

  val message = buildString {
    append("Verbindung erfolgreich: $totalEventCount Termin(e) gefunden, davon $upcomingEventCount in den nächsten 7 Tagen.")
    if (upcomingEventCount == 0) {
      append(" Im Dashboard wird daher aktuell nichts angezeigt.")
    }
    if (recurringEventCount > 0) {
      append(
        " Hinweis: $recurringEventCount Termin(e) stammen aus wiederkehrenden Serien (RRULE) und wurden bereits " +
          "inklusive anstehender Wiederholungen berücksichtigt.",
      )
    }
    if (sampleTitles.isNotEmpty()) {
      append(" Beispiele: ${sampleTitles.joinToString(", ")}.")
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
