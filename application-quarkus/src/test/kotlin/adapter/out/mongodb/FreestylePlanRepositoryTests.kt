package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.plan.FreestylePlan
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluation
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationId
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationMatchType
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvent
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEventId
import de.chrgroth.familywall.domain.model.plan.FreestylePlanId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.plan.FreestylePlanRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.UUID

@QuarkusTest
class FreestylePlanRepositoryTests {

  @Inject
  lateinit var planRepository: FreestylePlanRepositoryPort

  private fun plan(
    familyId: FamilyId,
    events: List<FreestylePlanEvent> = emptyList(),
    evaluations: List<FreestylePlanEvaluation> = emptyList(),
  ) = FreestylePlan(
    id = FreestylePlanId(UUID.randomUUID().toString()),
    familyId = familyId,
    name = "Wochenplan",
    weekCount = 2,
    dailyStart = LocalTime.of(8, 0),
    dailyEnd = LocalTime.of(20, 0),
    weekdays = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
    events = events,
    evaluations = evaluations,
  )

  @Test
  fun `findById returns null when plan does not exist`() {
    assertThat(planRepository.findById(FreestylePlanId(UUID.randomUUID().toString()))).isNull()
  }

  @Test
  fun `save creates plan and findById retrieves it with events`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val memberId = UserId(UUID.randomUUID().toString())
    val event = FreestylePlanEvent(
      id = FreestylePlanEventId(UUID.randomUUID().toString()),
      weekIndex = 0,
      dayOfWeek = DayOfWeek.MONDAY,
      start = LocalTime.of(9, 0),
      end = LocalTime.of(10, 0),
      title = "Fußballtraining",
      color = "#1db954",
      memberIds = listOf(memberId),
    )
    val plan = plan(familyId, events = listOf(event))

    planRepository.save(plan)

    val found = planRepository.findById(plan.id)
    assertThat(found).isEqualTo(plan)
  }

  @Test
  fun `save creates plan and findById retrieves it with evaluations`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val evaluation = FreestylePlanEvaluation(
      id = FreestylePlanEvaluationId(UUID.randomUUID().toString()),
      label = "Fußball",
      matchType = FreestylePlanEvaluationMatchType.TEXT,
      matchValue = "Fußballtraining",
    )
    val plan = plan(familyId, evaluations = listOf(evaluation))

    planRepository.save(plan)

    val found = planRepository.findById(plan.id)
    assertThat(found).isEqualTo(plan)
  }

  @Test
  fun `save updates existing plan`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val plan = plan(familyId)
    planRepository.save(plan)

    val updated = plan.copy(name = "Neuer Name", weekCount = 3)
    planRepository.save(updated)

    val found = planRepository.findById(plan.id)!!
    assertThat(found.name).isEqualTo("Neuer Name")
    assertThat(found.weekCount).isEqualTo(3)
  }

  @Test
  fun `findByFamilyId returns only plans of that family`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val otherFamilyId = FamilyId(UUID.randomUUID().toString())
    val plan = plan(familyId)
    val otherPlan = plan(otherFamilyId)
    planRepository.save(plan)
    planRepository.save(otherPlan)

    val found = planRepository.findByFamilyId(familyId)

    assertThat(found.map { it.id }).containsExactly(plan.id)
  }

  @Test
  fun `delete removes the plan`() {
    val plan = plan(FamilyId(UUID.randomUUID().toString()))
    planRepository.save(plan)

    planRepository.delete(plan.id)

    assertThat(planRepository.findById(plan.id)).isNull()
  }
}
