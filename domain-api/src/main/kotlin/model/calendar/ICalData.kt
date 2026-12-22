package de.chrgroth.familywall.domain.model.calendar

import java.time.Instant

data class FetchedICalEvent(
  val title: String,
  val start: Instant,
  val end: Instant,
  val hasRecurrenceRule: Boolean = false,
  val isAllDay: Boolean = false,
)

/** An open VTODO. Tasks without [due] and [start] are undated. */
data class FetchedICalTask(
  val title: String,
  val start: Instant?,
  val due: Instant?,
  val hasRecurrenceRule: Boolean = false,
  val isAllDay: Boolean = false,
)

data class FetchWindow(val from: Instant, val to: Instant)
