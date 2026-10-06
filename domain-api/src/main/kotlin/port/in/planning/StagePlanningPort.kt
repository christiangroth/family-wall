package de.chrgroth.familywall.domain.port.`in`.planning

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.planning.StagePlanningOverview
import java.time.LocalDate

/**
 * Stages are addressed by their start date. Only the current and the next stage (relative to [today]) can be changed;
 * past stages stay readable as history.
 */
interface StagePlanningPort {
  fun getOverview(username: String, today: LocalDate): Either<DomainError, StagePlanningOverview>
  fun addProject(username: String, stageStart: LocalDate, projectId: String, today: LocalDate): Either<DomainError, StagePlan>
  fun removeProject(username: String, stageStart: LocalDate, projectId: String, today: LocalDate): Either<DomainError, StagePlan>
  fun addGoal(username: String, stageStart: LocalDate, projectId: String, text: String, today: LocalDate): Either<DomainError, StagePlan>
  fun removeGoal(username: String, stageStart: LocalDate, projectId: String, goalId: String, today: LocalDate): Either<DomainError, StagePlan>
}
