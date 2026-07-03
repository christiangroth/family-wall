package de.chrgroth.familywall.adapter.`in`.web.plan

import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.plan.FreestylePlan
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvent
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class FreestylePlanListView(
  val id: String,
  val name: String,
  val weekCount: Int,
  val weekdayLabels: String,
  val timeRange: String,
  val dailyStart: String,
  val dailyEnd: String,
  val weekdaysCsv: String,
)

data class FreestylePlanEventView(
  val id: String,
  val weekIndex: Int,
  val dayOfWeek: String,
  val start: String,
  val end: String,
  val title: String,
  val color: String,
  val memberEmojis: List<String>,
  val memberUsernamesCsv: String,
)

data class FreestylePlanDayView(val dayOfWeek: String, val label: String, val events: List<FreestylePlanEventView>)

data class FreestylePlanWeekView(val weekIndex: Int, val weekNumber: Int, val days: List<FreestylePlanDayView>)

data class FreestylePlanDayOptionView(val value: String, val label: String)

data class FreestylePlanWeekOptionView(val value: Int, val label: String)

data class FreestylePlanDetailView(
  val id: String,
  val name: String,
  val weekCount: Int,
  val dailyStart: String,
  val dailyEnd: String,
  val weekdays: List<String>,
  val weeks: List<FreestylePlanWeekView>,
  val dayOptions: List<FreestylePlanDayOptionView>,
  val weekOptions: List<FreestylePlanWeekOptionView>,
)

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val germanLocale = Locale.GERMAN

fun FreestylePlan.toListView(): FreestylePlanListView = FreestylePlanListView(
  id = id.value,
  name = name,
  weekCount = weekCount,
  weekdayLabels = weekdays.sortedBy { it.value }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, germanLocale) },
  timeRange = "${timeFormatter.format(dailyStart)} – ${timeFormatter.format(dailyEnd)}",
  dailyStart = timeFormatter.format(dailyStart),
  dailyEnd = timeFormatter.format(dailyEnd),
  weekdaysCsv = weekdays.joinToString(",") { it.name },
)

fun FreestylePlanEvent.toView(family: Family, userRepository: UserRepositoryPort): FreestylePlanEventView {
  val assignedMembers = memberIds.mapNotNull { memberId -> family.members.find { it.userId == memberId } }
  val usernames = memberIds.mapNotNull { userRepository.findById(it)?.username?.value }
  return FreestylePlanEventView(
    id = id.value,
    weekIndex = weekIndex,
    dayOfWeek = dayOfWeek.name,
    start = timeFormatter.format(start),
    end = timeFormatter.format(end),
    title = title,
    color = color,
    memberEmojis = assignedMembers.mapNotNull { it.emoji },
    memberUsernamesCsv = usernames.joinToString(","),
  )
}

fun FreestylePlan.toDetailView(family: Family, userRepository: UserRepositoryPort): FreestylePlanDetailView {
  val sortedWeekdays = weekdays.sortedBy { it.value }
  val weeks = (0 until weekCount).map { weekIndex ->
    val days = sortedWeekdays.map { day ->
      val dayEvents = events
        .filter { it.weekIndex == weekIndex && it.dayOfWeek == day }
        .sortedBy { it.start }
        .map { it.toView(family, userRepository) }
      FreestylePlanDayView(dayOfWeek = day.name, label = day.getDisplayName(TextStyle.SHORT, germanLocale), events = dayEvents)
    }
    FreestylePlanWeekView(weekIndex = weekIndex, weekNumber = weekIndex + 1, days = days)
  }
  return FreestylePlanDetailView(
    id = id.value,
    name = name,
    weekCount = weekCount,
    dailyStart = timeFormatter.format(dailyStart),
    dailyEnd = timeFormatter.format(dailyEnd),
    weekdays = sortedWeekdays.map { it.name },
    weeks = weeks,
    dayOptions = sortedWeekdays.map { FreestylePlanDayOptionView(it.name, it.getDisplayName(TextStyle.SHORT, germanLocale)) },
    weekOptions = (0 until weekCount).map { FreestylePlanWeekOptionView(it, "Woche ${it + 1}") },
  )
}

fun parseTime(value: String?, fallback: LocalTime): LocalTime = value?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: fallback
