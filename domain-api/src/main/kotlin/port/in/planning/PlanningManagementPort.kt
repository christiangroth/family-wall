package de.chrgroth.familywall.domain.port.`in`.planning

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.planning.PlanningOverview
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import java.time.DayOfWeek
import java.time.LocalDate

/** [startDate] is only used for [PlanningRhythmUnit.DAYS] (default: today), [startDay] only for [PlanningRhythmUnit.WEEKS] (default: Monday). */
data class PlanningRhythmInput(
  val unit: PlanningRhythmUnit,
  val length: Int,
  val startDate: LocalDate? = null,
  val startDay: DayOfWeek? = null,
  val maxProjects: Int? = null,
  val maxGoalsPerProject: Int? = null,
)

interface PlanningManagementPort {

  /** The rhythm and its stages relative to [today], or null when the user has not set up a rhythm yet. */
  fun getOverview(username: String, today: LocalDate): Either<DomainError, PlanningOverview?>
  fun saveRhythm(username: String, input: PlanningRhythmInput, today: LocalDate): Either<DomainError, PlanningOverview>
}
