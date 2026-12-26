package de.chrgroth.familywall.domain.port.out.nextcloud

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudConnection

enum class CalendarObjectKind { VEVENT, VTODO }
sealed interface CalendarObject {
  data class Event(val value: FetchedICalEvent) : CalendarObject
  data class Task(val value: FetchedICalTask) : CalendarObject
}

/** One calendar (or TODO list) to load: its href, the component kind and the time window. */
data class FetchRequest(val calendarHref: String, val kind: CalendarObjectKind, val range: FetchWindow)

interface CalendarObjectsPort {
  /**
   * Loads all [requests] of one connection in one go, so the adapter can check the change tags together and load the calendars in parallel.
   * Fails as a whole (Left) when any of the calendars cannot be loaded; on success the map holds an entry for every request.
   */
  fun fetchAll(connection: NextcloudConnection, requests: List<FetchRequest>): Either<DomainError, Map<FetchRequest, List<CalendarObject>>>

  fun fetch(connection: NextcloudConnection, calendarHref: String, kind: CalendarObjectKind, range: FetchWindow): Either<DomainError, List<CalendarObject>> =
    FetchRequest(calendarHref, kind, range).let { request -> fetchAll(connection, listOf(request)).map { it.getValue(request) } }
}
