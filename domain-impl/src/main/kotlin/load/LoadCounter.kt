package de.chrgroth.familywall.domain.load

import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.model.load.LoadItem
import java.time.LocalDate
import java.time.ZoneId

/** Weighted load counts of one day, split into events and TODOs. */
data class DayCount(val events: Int, val todos: Int)

/**
 * Counting rules of the load: a timed event counts on every day it overlaps (all-day events never count), a TODO counts on the day it is due
 * (`DUE`, or `DTSTART` without `DUE`), whether done or not. TODOs without both dates never count. Only pass TODOs of non-optional lists.
 */
class LoadCounter(private val strategy: LoadCountingStrategy, private val zone: ZoneId) {
  fun count(from: LocalDate, to: LocalDate, events: List<FetchedICalEvent>, todos: List<FetchedICalTask>): Map<LocalDate, DayCount> {
    val timedEvents = events.filterNot(FetchedICalEvent::isAllDay)
    val dueTodos = todos.mapNotNull { task -> (task.due ?: task.start)?.let { due -> due.atZone(zone).toLocalDate() to LoadItem.Todo(due) } }.groupBy({ it.first }, { it.second })
    return generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.associateWith { date ->
      val dayStart = date.atStartOfDay(zone).toInstant()
      val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
      val eventWeight = timedEvents.filter { it.start < dayEnd && it.end > dayStart }.sumOf { strategy.weight(LoadItem.Event(it.start, it.end)) }
      val todoWeight = dueTodos[date].orEmpty().sumOf(strategy::weight)
      DayCount(eventWeight, todoWeight)
    }
  }
}
