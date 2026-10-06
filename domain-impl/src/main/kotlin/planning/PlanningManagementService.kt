package de.chrgroth.familywall.domain.planning

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.PlanningError
import de.chrgroth.familywall.domain.model.planning.PlanningOverview
import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.PlanningRules
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.planning.PlanningManagementPort
import de.chrgroth.familywall.domain.port.`in`.planning.PlanningRhythmInput
import de.chrgroth.familywall.domain.port.out.planning.PlanningRhythmRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@ApplicationScoped
@Suppress("Unused")
class PlanningManagementService(
  private val rhythmRepository: PlanningRhythmRepositoryPort,
  private val userRepository: UserRepositoryPort,
) : PlanningManagementPort {

  override fun getOverview(username: String, today: LocalDate): Either<DomainError, PlanningOverview?> {
    val user = userRepository.findByUsername(Username(username)) ?: return PlanningError.USER_NOT_FOUND.left()
    return rhythmRepository.findByOwnerId(user.id)?.overview(today).right()
  }

  override fun saveRhythm(username: String, input: PlanningRhythmInput, today: LocalDate): Either<DomainError, PlanningOverview> {
    val user = userRepository.findByUsername(Username(username)) ?: return PlanningError.USER_NOT_FOUND.left()
    validate(input)?.let { return it.left() }

    val existing = rhythmRepository.findByOwnerId(user.id)
    val startDay = input.startDay ?: DayOfWeek.MONDAY
    val anchorDate = when (input.unit) {
      PlanningRhythmUnit.DAYS -> input.startDate ?: today
      // Keep the anchor while the week structure is unchanged (e.g. only the rules change), so the stages do not shift.
      PlanningRhythmUnit.WEEKS -> existing?.takeIf { it.unit == PlanningRhythmUnit.WEEKS && it.startDay == startDay && it.length == input.length }?.anchorDate
        ?: today.with(TemporalAdjusters.previousOrSame(startDay))
    }

    val rhythm = PlanningRhythm(
      ownerId = user.id,
      unit = input.unit,
      length = input.length,
      anchorDate = anchorDate,
      startDay = startDay,
      rules = PlanningRules(maxProjects = input.maxProjects, maxGoalsPerProject = input.maxGoalsPerProject),
    )
    rhythmRepository.save(rhythm)
    logger.info { "Planning rhythm saved for $username: ${rhythm.length} ${rhythm.unit} from ${rhythm.anchorDate}" }
    return rhythm.overview(today).right()
  }

  private fun validate(input: PlanningRhythmInput): DomainError? {
    val maxLength = if (input.unit == PlanningRhythmUnit.WEEKS) MAX_WEEKS else MAX_DAYS
    if (input.length !in 1..maxLength) {
      return PlanningError.INVALID_LENGTH
    }
    if (listOfNotNull(input.maxProjects, input.maxGoalsPerProject).any { it !in 1..MAX_RULE_VALUE }) {
      return PlanningError.INVALID_RULE
    }
    return null
  }

  private fun PlanningRhythm.overview(today: LocalDate): PlanningOverview {
    val current = stageContaining(today)
    return PlanningOverview(rhythm = this, currentStage = current, nextStage = stageAfter(current))
  }

  companion object : KLogging() {
    const val MAX_DAYS = 365
    const val MAX_WEEKS = 52
    const val MAX_RULE_VALUE = 50
  }
}
