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

interface CalendarObjectsPort {
  fun fetch(connection: NextcloudConnection, calendarHref: String, kind: CalendarObjectKind, range: FetchWindow): Either<DomainError, List<CalendarObject>>
}
