package de.chrgroth.familywall.domain.planning

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.WorkingHoursError
import de.chrgroth.familywall.domain.model.planning.WorkingHours
import de.chrgroth.familywall.domain.model.planning.WorkingTimeRange
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.planning.WorkingHoursPort
import de.chrgroth.familywall.domain.port.out.planning.WorkingHoursRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging

@ApplicationScoped
@Suppress("Unused")
class WorkingHoursService(
  private val workingHoursRepository: WorkingHoursRepositoryPort,
  private val userRepository: UserRepositoryPort,
) : WorkingHoursPort {

  override fun getWorkingHours(username: String): Either<DomainError, WorkingHours> {
    val user = userRepository.findByUsername(Username(username)) ?: return WorkingHoursError.USER_NOT_FOUND.left()
    return (workingHoursRepository.findByOwnerId(user.id) ?: WorkingHours(user.id)).right()
  }

  override fun saveWorkingHours(username: String, ranges: List<WorkingTimeRange>): Either<DomainError, WorkingHours> {
    val user = userRepository.findByUsername(Username(username)) ?: return WorkingHoursError.USER_NOT_FOUND.left()
    validate(ranges)?.let { return it.left() }

    val workingHours = WorkingHours(user.id, ranges.sortedWith(compareBy({ it.dayOfWeek }, { it.start })))
    workingHoursRepository.save(workingHours)
    logger.info { "Working hours saved for $username: ${ranges.size} time ranges" }
    return workingHours.right()
  }

  private fun validate(ranges: List<WorkingTimeRange>): DomainError? {
    if (ranges.any { !it.end.isAfter(it.start) }) {
      return WorkingHoursError.INVALID_TIME_RANGE
    }
    val rangesByDay = ranges.groupBy { it.dayOfWeek }.values
    if (rangesByDay.any { it.size > MAX_RANGES_PER_DAY }) {
      return WorkingHoursError.TOO_MANY_TIME_RANGES
    }
    val hasOverlap = rangesByDay.any { dayRanges -> dayRanges.sortedBy { it.start }.zipWithNext().any { (first, second) -> second.start.isBefore(first.end) } }
    return if (hasOverlap) WorkingHoursError.OVERLAPPING_TIME_RANGES else null
  }

  companion object : KLogging() {
    const val MAX_RANGES_PER_DAY = 5
  }
}
