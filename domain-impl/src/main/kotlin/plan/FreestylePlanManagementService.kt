package de.chrgroth.familywall.domain.plan

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.error.FreestylePlanError
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.plan.FreestylePlan
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluation
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationId
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationMatchType
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvent
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEventId
import de.chrgroth.familywall.domain.model.plan.FreestylePlanId
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanEvaluationInput
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanEventInput
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanInput
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanManagementPort
import de.chrgroth.familywall.domain.port.`in`.plan.WeekInsertPosition
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.plan.FreestylePlanRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.UUID

@ApplicationScoped
@Suppress("TooManyFunctions")
class FreestylePlanManagementService(
  private val planRepository: FreestylePlanRepositoryPort,
  private val familyRepository: FamilyRepositoryPort,
  private val userRepository: UserRepositoryPort,
) : FreestylePlanManagementPort {

  override fun listPlans(familyId: String, username: String): Either<DomainError, List<FreestylePlan>> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    return planRepository.findByFamilyId(family.id).right()
  }

  override fun getPlan(familyId: String, username: String, planId: String): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    return findOwnedPlan(family.id, planId)
  }

  override fun createPlan(familyId: String, username: String, input: FreestylePlanInput): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    validatePlanInput(input)?.let { return it.left() }

    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = input.name.trim(),
      weekCount = input.weekCount,
      dailyStart = input.dailyStart,
      dailyEnd = input.dailyEnd,
      weekdays = input.weekdays,
    )
    planRepository.save(plan)
    logger.info { "Freestyle plan created: ${plan.name} for family $familyId by $username" }
    return plan.right()
  }

  override fun updatePlan(familyId: String, username: String, planId: String, input: FreestylePlanInput): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    validatePlanInput(input)?.let { return it.left() }
    val existing = findOwnedPlan(family.id, planId).getOrElse { return it.left() }

    val updated = existing.copy(
      name = input.name.trim(),
      weekCount = input.weekCount,
      dailyStart = input.dailyStart,
      dailyEnd = input.dailyEnd,
      weekdays = input.weekdays,
      events = existing.events.filter { it.fitsInto(input) },
    )
    planRepository.save(updated)
    logger.info { "Freestyle plan updated: ${updated.name} for family $familyId by $username" }
    return updated.right()
  }

  override fun deletePlan(familyId: String, username: String, planId: String): Either<DomainError, Unit> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val existing = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    planRepository.delete(existing.id)
    logger.info { "Freestyle plan deleted: $planId from family $familyId by $username" }
    return Unit.right()
  }

  override fun addEvent(familyId: String, username: String, planId: String, input: FreestylePlanEventInput): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    validateEventInput(plan, input)?.let { return it.left() }
    val memberIds = resolveMembers(family, input.memberUsernames).getOrElse { return it.left() }

    val event = FreestylePlanEvent(
      id = FreestylePlanEventId(UUID.randomUUID().toString()),
      weekIndex = input.weekIndex,
      dayOfWeek = input.dayOfWeek,
      start = input.start,
      end = input.end,
      title = input.title.trim(),
      color = input.color,
      memberIds = memberIds,
    )
    val updated = plan.copy(events = plan.events + event)
    planRepository.save(updated)
    logger.info { "Freestyle plan event added to plan $planId by $username" }
    return updated.right()
  }

  override fun updateEvent(familyId: String, username: String, planId: String, eventId: String, input: FreestylePlanEventInput): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    if (plan.events.none { it.id.value == eventId }) return FreestylePlanError.EVENT_NOT_FOUND.left()
    validateEventInput(plan, input)?.let { return it.left() }
    val memberIds = resolveMembers(family, input.memberUsernames).getOrElse { return it.left() }

    val updated = plan.copy(
      events = plan.events.map { event ->
        if (event.id.value == eventId) {
          event.copy(
            weekIndex = input.weekIndex,
            dayOfWeek = input.dayOfWeek,
            start = input.start,
            end = input.end,
            title = input.title.trim(),
            color = input.color,
            memberIds = memberIds,
          )
        } else {
          event
        }
      },
    )
    planRepository.save(updated)
    logger.info { "Freestyle plan event $eventId updated on plan $planId by $username" }
    return updated.right()
  }

  override fun deleteEvent(familyId: String, username: String, planId: String, eventId: String): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    if (plan.events.none { it.id.value == eventId }) return FreestylePlanError.EVENT_NOT_FOUND.left()

    val updated = plan.copy(events = plan.events.filterNot { it.id.value == eventId })
    planRepository.save(updated)
    logger.info { "Freestyle plan event $eventId deleted from plan $planId by $username" }
    return updated.right()
  }

  override fun insertWeek(familyId: String, username: String, planId: String, position: WeekInsertPosition): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    if (plan.weekCount >= MAX_WEEK_COUNT) return FreestylePlanError.INVALID_WEEK_COUNT.left()

    val updated = plan.copy(
      weekCount = plan.weekCount + 1,
      events = if (position == WeekInsertPosition.START) plan.events.map { it.copy(weekIndex = it.weekIndex + 1) } else plan.events,
    )
    planRepository.save(updated)
    logger.info { "Freestyle plan week inserted at ${position.name} for plan $planId by $username" }
    return updated.right()
  }

  override fun clearWeek(familyId: String, username: String, planId: String, weekIndex: Int): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    if (weekIndex !in 0 until plan.weekCount) return FreestylePlanError.INVALID_EVENT_SLOT.left()

    val updated = plan.copy(events = plan.events.filterNot { it.weekIndex == weekIndex })
    planRepository.save(updated)
    logger.info { "Freestyle plan week $weekIndex cleared for plan $planId by $username" }
    return updated.right()
  }

  override fun clearDay(familyId: String, username: String, planId: String, weekIndex: Int, dayOfWeek: DayOfWeek): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    if (weekIndex !in 0 until plan.weekCount || dayOfWeek !in plan.weekdays) return FreestylePlanError.INVALID_EVENT_SLOT.left()

    val updated = plan.copy(events = plan.events.filterNot { it.weekIndex == weekIndex && it.dayOfWeek == dayOfWeek })
    planRepository.save(updated)
    logger.info { "Freestyle plan day $dayOfWeek of week $weekIndex cleared for plan $planId by $username" }
    return updated.right()
  }

  override fun copyDay(
    familyId: String,
    username: String,
    planId: String,
    weekIndex: Int,
    dayOfWeek: DayOfWeek,
    targetWeekIndex: Int,
  ): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    if (
      weekIndex !in 0 until plan.weekCount ||
      targetWeekIndex !in 0 until plan.weekCount ||
      targetWeekIndex == weekIndex ||
      dayOfWeek !in plan.weekdays
    ) {
      return FreestylePlanError.INVALID_EVENT_SLOT.left()
    }

    val sourceEvents = plan.events.filter { it.weekIndex == weekIndex && it.dayOfWeek == dayOfWeek }
    val remainingEvents = plan.events.filterNot { it.weekIndex == targetWeekIndex && it.dayOfWeek == dayOfWeek }
    val copiedEvents = sourceEvents.map { it.copy(id = FreestylePlanEventId(UUID.randomUUID().toString()), weekIndex = targetWeekIndex) }

    val updated = plan.copy(events = remainingEvents + copiedEvents)
    planRepository.save(updated)
    logger.info { "Freestyle plan day $dayOfWeek of week $weekIndex copied to week $targetWeekIndex for plan $planId by $username" }
    return updated.right()
  }

  override fun addEvaluation(familyId: String, username: String, planId: String, input: FreestylePlanEvaluationInput): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    validateEvaluationInput(input)?.let { return it.left() }

    val evaluation = FreestylePlanEvaluation(
      id = FreestylePlanEvaluationId(UUID.randomUUID().toString()),
      label = input.label.trim(),
      matchType = input.matchType,
      matchValue = input.matchValue.trim(),
    )
    val updated = plan.copy(evaluations = plan.evaluations + evaluation)
    planRepository.save(updated)
    logger.info { "Freestyle plan evaluation added to plan $planId by $username" }
    return updated.right()
  }

  override fun updateEvaluation(familyId: String, username: String, planId: String, evaluationId: String, input: FreestylePlanEvaluationInput): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    if (plan.evaluations.none { it.id.value == evaluationId }) return FreestylePlanError.EVALUATION_NOT_FOUND.left()
    validateEvaluationInput(input)?.let { return it.left() }

    val updated = plan.copy(
      evaluations = plan.evaluations.map { evaluation ->
        if (evaluation.id.value == evaluationId) {
          evaluation.copy(label = input.label.trim(), matchType = input.matchType, matchValue = input.matchValue.trim())
        } else {
          evaluation
        }
      },
    )
    planRepository.save(updated)
    logger.info { "Freestyle plan evaluation $evaluationId updated on plan $planId by $username" }
    return updated.right()
  }

  override fun removeEvaluation(familyId: String, username: String, planId: String, evaluationId: String): Either<DomainError, FreestylePlan> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val plan = findOwnedPlan(family.id, planId).getOrElse { return it.left() }
    if (plan.evaluations.none { it.id.value == evaluationId }) return FreestylePlanError.EVALUATION_NOT_FOUND.left()

    val updated = plan.copy(evaluations = plan.evaluations.filterNot { it.id.value == evaluationId })
    planRepository.save(updated)
    logger.info { "Freestyle plan evaluation $evaluationId removed from plan $planId by $username" }
    return updated.right()
  }

  private fun FreestylePlanEvent.fitsInto(input: FreestylePlanInput): Boolean =
    weekIndex < input.weekCount && dayOfWeek in input.weekdays

  private fun resolveMembers(family: Family, usernames: List<String>): Either<DomainError, List<UserId>> {
    val activeMemberIds = family.members.map { it.userId }.toSet()
    val resolved = usernames.filter { it.isNotBlank() }.map { candidate ->
      val user = userRepository.findByUsername(Username(candidate)) ?: return FreestylePlanError.INVALID_MEMBER.left()
      if (user.id !in activeMemberIds) return FreestylePlanError.INVALID_MEMBER.left()
      user.id
    }
    return resolved.right()
  }

  private fun validatePlanInput(input: FreestylePlanInput): DomainError? {
    if (input.name.isBlank()) return FreestylePlanError.BLANK_INPUT
    if (input.weekCount !in MIN_WEEK_COUNT..MAX_WEEK_COUNT) return FreestylePlanError.INVALID_WEEK_COUNT
    if (input.weekdays.isEmpty() || input.weekdays.toSet().size != input.weekdays.size) return FreestylePlanError.INVALID_WEEKDAYS
    if (!input.dailyStart.hasQuarterHourGranularity() || !input.dailyEnd.hasQuarterHourGranularity()) return FreestylePlanError.INVALID_TIME_GRANULARITY
    if (!input.dailyStart.isBefore(input.dailyEnd)) return FreestylePlanError.INVALID_TIME_RANGE
    return null
  }

  private fun validateEventInput(plan: FreestylePlan, input: FreestylePlanEventInput): DomainError? {
    if (input.title.isBlank() || input.color.isBlank()) return FreestylePlanError.BLANK_INPUT
    if (!input.start.hasQuarterHourGranularity() || !input.end.hasQuarterHourGranularity()) return FreestylePlanError.INVALID_TIME_GRANULARITY
    if (!input.start.isBefore(input.end)) return FreestylePlanError.INVALID_TIME_RANGE
    if (input.weekIndex !in 0 until plan.weekCount || input.dayOfWeek !in plan.weekdays) return FreestylePlanError.INVALID_EVENT_SLOT
    if (input.start.isBefore(plan.dailyStart) || input.end.isAfter(plan.dailyEnd)) return FreestylePlanError.INVALID_TIME_RANGE
    return null
  }

  private fun validateEvaluationInput(input: FreestylePlanEvaluationInput): DomainError? {
    if (input.label.isBlank() || input.matchValue.isBlank()) return FreestylePlanError.BLANK_INPUT
    if (input.matchType == FreestylePlanEvaluationMatchType.REGEX && runCatching { Regex(input.matchValue) }.isFailure) {
      return FreestylePlanError.INVALID_EVALUATION_REGEX
    }
    return null
  }

  private fun LocalTime.hasQuarterHourGranularity(): Boolean = second == 0 && nano == 0 && minute % 15 == 0

  private fun findOwnedPlan(familyId: FamilyId, planId: String): Either<DomainError, FreestylePlan> {
    val plan = planRepository.findById(FreestylePlanId(planId)) ?: return FreestylePlanError.PLAN_NOT_FOUND.left()
    if (plan.familyId != familyId) {
      logger.warn { "Freestyle plan operation denied: plan $planId does not belong to family ${familyId.value}" }
      return FreestylePlanError.PLAN_NOT_FOUND.left()
    }
    return plan.right()
  }

  private fun requireActiveMember(familyId: String, username: String): Either<DomainError, Family> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    if (family.members.none { it.userId == user.id && it.status == FamilyMemberStatus.ACTIVE }) {
      logger.warn { "Freestyle plan operation denied: $username is not an active member of family $familyId" }
      return FreestylePlanError.NOT_MEMBER.left()
    }
    return family.right()
  }

  private fun findUser(username: String): User? = userRepository.findByUsername(Username(username))

  companion object : KLogging() {
    private const val MIN_WEEK_COUNT = 1
    private const val MAX_WEEK_COUNT = 8
  }
}
