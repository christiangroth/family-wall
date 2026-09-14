package de.chrgroth.familywall.domain.port.`in`.plan

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.plan.FreestylePlan
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationMatchType
import java.time.DayOfWeek
import java.time.LocalTime

data class FreestylePlanInput(
  val name: String,
  val weekCount: Int,
  val dailyStart: LocalTime,
  val dailyEnd: LocalTime,
  val weekdays: List<DayOfWeek>,
)

data class FreestylePlanEventInput(
  val weekIndex: Int,
  val dayOfWeek: DayOfWeek,
  val start: LocalTime,
  val end: LocalTime,
  val title: String,
  val color: String,
  val memberUsernames: List<String>,
)

data class FreestylePlanEvaluationInput(
  val label: String,
  val matchType: FreestylePlanEvaluationMatchType,
  val matchValue: String,
)

enum class WeekInsertPosition {
  START,
  END,
  ;
}

interface FreestylePlanManagementPort {
  fun listPlans(familyId: String, username: String): Either<DomainError, List<FreestylePlan>>
  fun getPlan(familyId: String, username: String, planId: String): Either<DomainError, FreestylePlan>
  fun createPlan(familyId: String, username: String, input: FreestylePlanInput): Either<DomainError, FreestylePlan>
  fun updatePlan(familyId: String, username: String, planId: String, input: FreestylePlanInput): Either<DomainError, FreestylePlan>
  fun deletePlan(familyId: String, username: String, planId: String): Either<DomainError, Unit>
  fun addEvent(familyId: String, username: String, planId: String, input: FreestylePlanEventInput): Either<DomainError, FreestylePlan>
  fun updateEvent(familyId: String, username: String, planId: String, eventId: String, input: FreestylePlanEventInput): Either<DomainError, FreestylePlan>
  fun deleteEvent(familyId: String, username: String, planId: String, eventId: String): Either<DomainError, FreestylePlan>
  fun insertWeek(familyId: String, username: String, planId: String, position: WeekInsertPosition): Either<DomainError, FreestylePlan>
  fun clearWeek(familyId: String, username: String, planId: String, weekIndex: Int): Either<DomainError, FreestylePlan>
  fun clearDay(familyId: String, username: String, planId: String, weekIndex: Int, dayOfWeek: DayOfWeek): Either<DomainError, FreestylePlan>
  fun copyDay(familyId: String, username: String, planId: String, weekIndex: Int, dayOfWeek: DayOfWeek, targetWeekIndex: Int): Either<DomainError, FreestylePlan>
  fun addEvaluation(familyId: String, username: String, planId: String, input: FreestylePlanEvaluationInput): Either<DomainError, FreestylePlan>
  fun updateEvaluation(familyId: String, username: String, planId: String, evaluationId: String, input: FreestylePlanEvaluationInput): Either<DomainError, FreestylePlan>
  fun removeEvaluation(familyId: String, username: String, planId: String, evaluationId: String): Either<DomainError, FreestylePlan>
}
