package de.chrgroth.familywall.domain.port.`in`.planning

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.planning.WorkingHours
import de.chrgroth.familywall.domain.model.planning.WorkingTimeRange

interface WorkingHoursPort {

  /** Empty working hours when the user has not set any yet. */
  fun getWorkingHours(username: String): Either<DomainError, WorkingHours>

  /** Replaces all working hours of the user. */
  fun saveWorkingHours(username: String, ranges: List<WorkingTimeRange>): Either<DomainError, WorkingHours>
}
