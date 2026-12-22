package de.chrgroth.familywall.domain.port.out.calendar

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import java.time.Instant

data class FetchedICalEvent(
  val title: String,
  val start: Instant,
  val end: Instant,
  val hasRecurrenceRule: Boolean = false,
  val isAllDay: Boolean = false,
)

/** An open (not completed/cancelled) VTODO. Tasks without [due] and [start] are undated. */
data class FetchedICalTask(
  val title: String,
  val start: Instant?,
  val due: Instant?,
  val hasRecurrenceRule: Boolean = false,
  val isAllDay: Boolean = false,
)

/**
 * The period recurring entries are expanded for ([from] and [to] both inclusive). Without a window, series are expanded
 * from now for a short default period (enough for personal calendar views).
 */
data class FetchWindow(val from: Instant, val to: Instant)

interface ICalFetchPort {
  fun fetch(url: String, authUsername: String?, authPassword: String?, window: FetchWindow? = null): Either<DomainError, List<FetchedICalEvent>>
  fun fetchTasks(url: String, authUsername: String?, authPassword: String?, window: FetchWindow? = null): Either<DomainError, List<FetchedICalTask>>
}
