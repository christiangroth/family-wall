package de.chrgroth.familywall.domain.model.calendar

import java.time.Instant

data class FetchedICalEvent(
  val title: String,
  val start: Instant,
  val end: Instant,
  val hasRecurrenceRule: Boolean = false,
  val isAllDay: Boolean = false,
  val description: String? = null,
  val location: String? = null,
  val url: String? = null,
  val isPrivate: Boolean = false,
  /** Non-standard `X-` properties of the VEVENT, keyed by upper-case property name. */
  val customProperties: Map<String, String> = emptyMap(),
)

/** An open VTODO. Tasks without [due] and [start] are undated. */
data class FetchedICalTask(
  val title: String,
  val start: Instant?,
  val due: Instant?,
  val hasRecurrenceRule: Boolean = false,
  val isAllDay: Boolean = false,
  val description: String? = null,
  val url: String? = null,
  val isPrivate: Boolean = false,
  val completed: Instant? = null,
)

data class FetchWindow(val from: Instant, val to: Instant)
