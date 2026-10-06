package de.chrgroth.familywall.domain.calendar

import de.chrgroth.familywall.domain.model.calendar.CalendarConnectionTestResult
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val UPCOMING_WINDOW_DAYS = 7L
private const val SAMPLE_TITLE_LIMIT = 5

fun List<FetchedICalEvent>.toConnectionTestResult(now: Instant = Instant.now()): CalendarConnectionTestResult {
  val upcomingWindowEnd = now.plus(UPCOMING_WINDOW_DAYS, ChronoUnit.DAYS)
  return CalendarConnectionTestResult(
    totalEventCount = size,
    upcomingEventCount = count { it.end.isAfter(now) && it.start.isBefore(upcomingWindowEnd) },
    recurringEventCount = count { it.hasRecurrenceRule },
    sampleTitles = sortedBy { it.start }.take(SAMPLE_TITLE_LIMIT).map { it.title },
  )
}
