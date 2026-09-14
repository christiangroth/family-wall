package de.chrgroth.familywall.adapter.`in`.web.plan

import de.chrgroth.familywall.adapter.`in`.web.i18n.PlanMessages
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.plan.FreestylePlan
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvent
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEventId
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import java.time.Duration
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
  val topPercent: String,
  val heightPercent: String,
  val leftPercent: String,
  val widthPercent: String,
)

data class FreestylePlanDayView(val dayOfWeek: String, val label: String, val events: List<FreestylePlanEventView>)

data class FreestylePlanWeekView(val weekIndex: Int, val weekNumber: Int, val isFirstWeek: Boolean, val isLastWeek: Boolean, val days: List<FreestylePlanDayView>)

data class FreestylePlanDayOptionView(val value: String, val label: String)

data class FreestylePlanWeekOptionView(val value: Int, val label: String)

data class FreestylePlanHourMarkView(val label: String, val topPercent: String)

data class FreestylePlanEvaluationView(val id: String, val label: String, val matchType: String, val matchValue: String)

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
  val hourMarks: List<FreestylePlanHourMarkView>,
  val gridHeightPx: Int,
  val evaluations: List<FreestylePlanEvaluationView>,
)

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val germanLocale = Locale.GERMAN
private const val HOUR_HEIGHT_PX = 48

private data class EventPosition(val topPercent: Double, val heightPercent: Double, val leftPercent: Double, val widthPercent: Double)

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

private fun FreestylePlanEvent.toView(family: Family, userRepository: UserRepositoryPort, position: EventPosition): FreestylePlanEventView {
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
    topPercent = position.topPercent.toCssPercent(),
    heightPercent = position.heightPercent.toCssPercent(),
    leftPercent = position.leftPercent.toCssPercent(),
    widthPercent = position.widthPercent.toCssPercent(),
  )
}

fun FreestylePlan.toDetailView(family: Family, userRepository: UserRepositoryPort, messages: PlanMessages): FreestylePlanDetailView {
  val sortedWeekdays = weekdays.sortedBy { it.value }
  val totalMinutes = Duration.between(dailyStart, dailyEnd).toMinutes().coerceAtLeast(1)
  val weeks = (0 until weekCount).map { weekIndex ->
    val days = sortedWeekdays.map { day ->
      val dayEvents = events.filter { it.weekIndex == weekIndex && it.dayOfWeek == day }
      val positions = layoutDayEvents(dayEvents, dailyStart, totalMinutes)
      val dayEventViews = dayEvents
        .sortedBy { it.start }
        .map { it.toView(family, userRepository, positions.getValue(it.id)) }
      FreestylePlanDayView(dayOfWeek = day.name, label = day.getDisplayName(TextStyle.SHORT, germanLocale), events = dayEventViews)
    }
    FreestylePlanWeekView(weekIndex = weekIndex, weekNumber = weekIndex + 1, isFirstWeek = weekIndex == 0, isLastWeek = weekIndex == weekCount - 1, days = days)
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
    weekOptions = (0 until weekCount).map { FreestylePlanWeekOptionView(it, messages.planWeekLabel(it + 1)) },
    hourMarks = buildHourMarks(dailyStart, dailyEnd, totalMinutes),
    gridHeightPx = (totalMinutes * HOUR_HEIGHT_PX / MINUTES_PER_HOUR).toInt().coerceAtLeast(HOUR_HEIGHT_PX),
    evaluations = evaluations.map { FreestylePlanEvaluationView(id = it.id.value, label = it.label, matchType = it.matchType.name, matchValue = it.matchValue) },
  )
}

/**
 * Lays out same-day events into overlap-free columns (like a calendar day view): events that overlap
 * in time are placed side by side in separate columns, non-overlapping events reuse the same column.
 */
private fun layoutDayEvents(dayEvents: List<FreestylePlanEvent>, dailyStart: LocalTime, totalMinutes: Long): Map<FreestylePlanEventId, EventPosition> {
  val columnAssignments = assignOverlapColumns(dayEvents)
  return dayEvents.associate { event ->
    val startOffset = Duration.between(dailyStart, event.start).toMinutes().toDouble()
    val duration = Duration.between(event.start, event.end).toMinutes().toDouble()
    val (column, columnCount) = columnAssignments.getValue(event.id)
    val width = HUNDRED_PERCENT / columnCount
    event.id to EventPosition(
      topPercent = startOffset / totalMinutes * HUNDRED_PERCENT,
      heightPercent = duration / totalMinutes * HUNDRED_PERCENT,
      leftPercent = column * width,
      widthPercent = width,
    )
  }
}

private fun assignOverlapColumns(dayEvents: List<FreestylePlanEvent>): Map<FreestylePlanEventId, Pair<Int, Int>> {
  val sorted = dayEvents.sortedWith(compareBy({ it.start }, { it.end }))
  val result = mutableMapOf<FreestylePlanEventId, Pair<Int, Int>>()

  var cluster = mutableListOf<FreestylePlanEvent>()
  val columnEnds = mutableListOf<LocalTime>()
  val columnByEventId = mutableMapOf<FreestylePlanEventId, Int>()
  var clusterEnd: LocalTime? = null

  fun flushCluster() {
    if (cluster.isEmpty()) return
    val columnCount = columnEnds.size
    cluster.forEach { event -> result[event.id] = columnByEventId.getValue(event.id) to columnCount }
    cluster = mutableListOf()
    columnEnds.clear()
    columnByEventId.clear()
    clusterEnd = null
  }

  for (event in sorted) {
    if (clusterEnd != null && !event.start.isBefore(clusterEnd)) {
      flushCluster()
    }

    val freeColumn = columnEnds.indexOfFirst { columnEndTime -> !columnEndTime.isAfter(event.start) }
    if (freeColumn >= 0) {
      columnEnds[freeColumn] = event.end
      columnByEventId[event.id] = freeColumn
    } else {
      columnEnds.add(event.end)
      columnByEventId[event.id] = columnEnds.size - 1
    }

    cluster.add(event)
    val currentClusterEnd = clusterEnd
    clusterEnd = if (currentClusterEnd == null || event.end.isAfter(currentClusterEnd)) event.end else currentClusterEnd
  }
  flushCluster()

  return result
}

private fun buildHourMarks(dailyStart: LocalTime, dailyEnd: LocalTime, totalMinutes: Long): List<FreestylePlanHourMarkView> {
  val firstHour = if (dailyStart.minute == 0) dailyStart.hour else dailyStart.hour + 1
  return (firstHour..dailyEnd.hour)
    .map { hour -> LocalTime.of(hour, 0) }
    .filter { !it.isBefore(dailyStart) && !it.isAfter(dailyEnd) }
    .map { time ->
      val offset = Duration.between(dailyStart, time).toMinutes().toDouble()
      FreestylePlanHourMarkView(label = timeFormatter.format(time), topPercent = (offset / totalMinutes * HUNDRED_PERCENT).toCssPercent())
    }
}

private fun Double.toCssPercent(): String = String.format(Locale.ROOT, "%.2f", this)

fun parseTime(value: String?, fallback: LocalTime): LocalTime = value?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: fallback

private const val HUNDRED_PERCENT = 100.0
private const val MINUTES_PER_HOUR = 60
