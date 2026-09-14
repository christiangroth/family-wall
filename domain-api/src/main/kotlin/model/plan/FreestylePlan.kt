package de.chrgroth.familywall.domain.model.plan

import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.user.UserId
import java.time.DayOfWeek
import java.time.LocalTime

@JvmInline
value class FreestylePlanId(val value: String)

@JvmInline
value class FreestylePlanEventId(val value: String)

@JvmInline
value class FreestylePlanEvaluationId(val value: String)

data class FreestylePlanEvent(
  val id: FreestylePlanEventId,
  val weekIndex: Int,
  val dayOfWeek: DayOfWeek,
  val start: LocalTime,
  val end: LocalTime,
  val title: String,
  val color: String,
  val memberIds: List<UserId> = emptyList(),
)

enum class FreestylePlanEvaluationMatchType {
  TEXT,
  REGEX,
  COLOR,
  ;
}

data class FreestylePlanEvaluation(
  val id: FreestylePlanEvaluationId,
  val label: String,
  val matchType: FreestylePlanEvaluationMatchType,
  val matchValue: String,
)

data class FreestylePlan(
  val id: FreestylePlanId,
  val familyId: FamilyId,
  val name: String,
  val weekCount: Int,
  val dailyStart: LocalTime,
  val dailyEnd: LocalTime,
  val weekdays: List<DayOfWeek>,
  val events: List<FreestylePlanEvent> = emptyList(),
  val evaluations: List<FreestylePlanEvaluation> = emptyList(),
)
