package de.chrgroth.familywall.domain.port.out.calendar

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import java.time.Instant

data class FetchedICalEvent(val title: String, val start: Instant, val end: Instant, val hasRecurrenceRule: Boolean = false)

interface ICalFetchPort {
  fun fetch(url: String, authUsername: String?, authPassword: String?): Either<DomainError, List<FetchedICalEvent>>
}
