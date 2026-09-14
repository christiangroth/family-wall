package de.chrgroth.familywall.domain.plan

import arrow.core.right
import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.error.FreestylePlanError
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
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
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanEvaluationInput
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanEventInput
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanInput
import de.chrgroth.familywall.domain.port.`in`.plan.WeekInsertPosition
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.plan.FreestylePlanRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.util.UUID

class FreestylePlanManagementServiceTests {

  private val planRepository: FreestylePlanRepositoryPort = mockk()
  private val familyRepository: FamilyRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val service = FreestylePlanManagementService(planRepository, familyRepository, userRepository)

  private fun user(username: String) = User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username(username),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  )

  private val owner = user("owner")
  private val stranger = user("stranger")

  private fun family(members: List<FamilyMember> = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE))) =
    Family(id = FamilyId(UUID.randomUUID().toString()), name = "Schmidt", ownerId = owner.id, members = members)

  private fun plan(
    familyId: FamilyId,
    weekCount: Int = 2,
    weekdays: List<DayOfWeek> = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
    events: List<FreestylePlanEvent> = emptyList(),
    evaluations: List<FreestylePlanEvaluation> = emptyList(),
  ) = FreestylePlan(
    id = FreestylePlanId(UUID.randomUUID().toString()),
    familyId = familyId,
    name = "Wochenplan",
    weekCount = weekCount,
    dailyStart = LocalTime.of(8, 0),
    dailyEnd = LocalTime.of(20, 0),
    weekdays = weekdays,
    events = events,
    evaluations = evaluations,
  )

  private fun planInput(
    weekCount: Int = 2,
    weekdays: List<DayOfWeek> = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
    dailyStart: LocalTime = LocalTime.of(8, 0),
    dailyEnd: LocalTime = LocalTime.of(20, 0),
    name: String = "Wochenplan",
  ) = FreestylePlanInput(name = name, weekCount = weekCount, dailyStart = dailyStart, dailyEnd = dailyEnd, weekdays = weekdays)

  private fun eventInput(
    weekIndex: Int = 0,
    dayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    start: LocalTime = LocalTime.of(9, 0),
    end: LocalTime = LocalTime.of(10, 0),
    title: String = "Fußballtraining",
    color: String = "#1db954",
    memberUsernames: List<String> = emptyList(),
  ) = FreestylePlanEventInput(weekIndex = weekIndex, dayOfWeek = dayOfWeek, start = start, end = end, title = title, color = color, memberUsernames = memberUsernames)

  private fun mockUsers(vararg users: User) {
    users.forEach { every { userRepository.findByUsername(it.username) } returns it }
  }

  @Test
  fun `createPlan fails when caller is not an active member`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.createPlan(f.id.value, "stranger", planInput())

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.NOT_MEMBER)
  }

  @Test
  fun `createPlan fails with blank name`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.createPlan(f.id.value, "owner", planInput(name = "  "))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.BLANK_INPUT)
  }

  @Test
  fun `createPlan fails with invalid week count`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.createPlan(f.id.value, "owner", planInput(weekCount = 0))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_WEEK_COUNT)
  }

  @Test
  fun `createPlan fails with no weekdays selected`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.createPlan(f.id.value, "owner", planInput(weekdays = emptyList()))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_WEEKDAYS)
  }

  @Test
  fun `createPlan fails when daily start is not before daily end`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.createPlan(f.id.value, "owner", planInput(dailyStart = LocalTime.of(20, 0), dailyEnd = LocalTime.of(8, 0)))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_TIME_RANGE)
  }

  @Test
  fun `createPlan fails when daily start minute is not a quarter hour`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.createPlan(f.id.value, "owner", planInput(dailyStart = LocalTime.of(8, 5)))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_TIME_GRANULARITY)
  }

  @Test
  fun `createPlan fails when daily end minute is not a quarter hour`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.createPlan(f.id.value, "owner", planInput(dailyEnd = LocalTime.of(20, 10)))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_TIME_GRANULARITY)
  }

  @Test
  fun `createPlan succeeds for active member and persists the plan`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    justRun { planRepository.save(any()) }

    val result = service.createPlan(f.id.value, "owner", planInput())

    assertThat(result.isRight()).isTrue()
    val created = result.getOrNull()!!
    assertThat(created.familyId).isEqualTo(f.id)
    verify { planRepository.save(created) }
  }

  @Test
  fun `updatePlan drops events that no longer fit into the new week count or weekdays`() {
    val f = family()
    val fittingEvent = FreestylePlanEvent(FreestylePlanEventId("e1"), weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "A", color = "#fff")
    val droppedByWeek = FreestylePlanEvent(FreestylePlanEventId("e2"), weekIndex = 1, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "B", color = "#fff")
    val droppedByWeekday = FreestylePlanEvent(FreestylePlanEventId("e3"), weekIndex = 0, dayOfWeek = DayOfWeek.TUESDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "C", color = "#fff")
    val existing = plan(f.id, weekCount = 2, weekdays = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), events = listOf(fittingEvent, droppedByWeek, droppedByWeekday))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(existing.id) } returns existing
    justRun { planRepository.save(any()) }

    val result = service.updatePlan(f.id.value, "owner", existing.id.value, planInput(weekCount = 1, weekdays = listOf(DayOfWeek.MONDAY)))

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.events).containsExactly(fittingEvent)
  }

  @Test
  fun `updatePlan fails for plan of another family`() {
    val f = family()
    val otherPlan = plan(FamilyId(UUID.randomUUID().toString()))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(otherPlan.id) } returns otherPlan

    val result = service.updatePlan(f.id.value, "owner", otherPlan.id.value, planInput())

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.PLAN_NOT_FOUND)
  }

  @Test
  fun `deletePlan succeeds for the owning family`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.delete(p.id) }

    val result = service.deletePlan(f.id.value, "owner", p.id.value)

    assertThat(result.isRight()).isTrue()
    verify { planRepository.delete(p.id) }
  }

  @Test
  fun `addEvent fails when the slot is outside the plan week count or weekdays`() {
    val f = family()
    val p = plan(f.id, weekCount = 1, weekdays = listOf(DayOfWeek.MONDAY))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.addEvent(f.id.value, "owner", p.id.value, eventInput(weekIndex = 5, dayOfWeek = DayOfWeek.SUNDAY))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_EVENT_SLOT)
  }

  @Test
  fun `addEvent fails when start minute is not a quarter hour`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.addEvent(f.id.value, "owner", p.id.value, eventInput(start = LocalTime.of(9, 5)))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_TIME_GRANULARITY)
  }

  @Test
  fun `addEvent fails when end minute is not a quarter hour`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.addEvent(f.id.value, "owner", p.id.value, eventInput(end = LocalTime.of(10, 50)))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_TIME_GRANULARITY)
  }

  @Test
  fun `addEvent fails when start is before the plan daily start`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.addEvent(f.id.value, "owner", p.id.value, eventInput(start = LocalTime.of(6, 0)))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_TIME_RANGE)
  }

  @Test
  fun `addEvent fails for a member that does not belong to the family`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    every { userRepository.findByUsername(Username("intruder")) } returns null

    val result = service.addEvent(f.id.value, "owner", p.id.value, eventInput(memberUsernames = listOf("intruder")))

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_MEMBER)
  }

  @Test
  fun `addEvent succeeds and assigns the given family members`() {
    val f = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)))
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    every { userRepository.findByUsername(owner.username) } returns owner
    justRun { planRepository.save(any()) }

    val result = service.addEvent(f.id.value, "owner", p.id.value, eventInput(memberUsernames = listOf("owner")))

    assertThat(result.isRight()).isTrue()
    val addedEvent = result.getOrNull()!!.events.single()
    assertThat(addedEvent.memberIds).containsExactly(owner.id)
  }

  @Test
  fun `updateEvent fails for unknown event id`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.updateEvent(f.id.value, "owner", p.id.value, "unknown-event", eventInput())

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.EVENT_NOT_FOUND)
  }

  @Test
  fun `updateEvent replaces the event fields`() {
    val f = family()
    val existingEvent = FreestylePlanEvent(FreestylePlanEventId("e1"), weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "Old", color = "#fff")
    val p = plan(f.id, events = listOf(existingEvent))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.updateEvent(f.id.value, "owner", p.id.value, "e1", eventInput(title = "New"))

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.events.single().title).isEqualTo("New")
  }

  @Test
  fun `deleteEvent removes the event from the plan`() {
    val f = family()
    val existingEvent = FreestylePlanEvent(FreestylePlanEventId("e1"), weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "Old", color = "#fff")
    val p = plan(f.id, events = listOf(existingEvent))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.deleteEvent(f.id.value, "owner", p.id.value, "e1")

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.events).isEmpty()
  }

  @Test
  fun `insertWeek at start shifts existing events by one week and increments week count`() {
    val f = family()
    val existingEvent = FreestylePlanEvent(FreestylePlanEventId("e1"), weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "A", color = "#fff")
    val p = plan(f.id, weekCount = 2, events = listOf(existingEvent))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.insertWeek(f.id.value, "owner", p.id.value, position = WeekInsertPosition.START)

    assertThat(result.isRight()).isTrue()
    val updated = result.getOrNull()!!
    assertThat(updated.weekCount).isEqualTo(3)
    assertThat(updated.events.single().weekIndex).isEqualTo(1)
  }

  @Test
  fun `insertWeek at end leaves existing events untouched and increments week count`() {
    val f = family()
    val existingEvent = FreestylePlanEvent(FreestylePlanEventId("e1"), weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "A", color = "#fff")
    val p = plan(f.id, weekCount = 2, events = listOf(existingEvent))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.insertWeek(f.id.value, "owner", p.id.value, position = WeekInsertPosition.END)

    assertThat(result.isRight()).isTrue()
    val updated = result.getOrNull()!!
    assertThat(updated.weekCount).isEqualTo(3)
    assertThat(updated.events.single().weekIndex).isEqualTo(0)
  }

  @Test
  fun `insertWeek fails when the plan already has the maximum number of weeks`() {
    val f = family()
    val p = plan(f.id, weekCount = 8)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.insertWeek(f.id.value, "owner", p.id.value, position = WeekInsertPosition.END)

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_WEEK_COUNT)
  }

  @Test
  fun `insertWeek succeeds when the plan is just below the maximum number of weeks`() {
    val f = family()
    val p = plan(f.id, weekCount = 7)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.insertWeek(f.id.value, "owner", p.id.value, position = WeekInsertPosition.END)

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.weekCount).isEqualTo(8)
  }

  @Test
  fun `clearWeek removes only events of the given week`() {
    val f = family()
    val week0Event = FreestylePlanEvent(FreestylePlanEventId("e1"), weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "A", color = "#fff")
    val week1Event = FreestylePlanEvent(FreestylePlanEventId("e2"), weekIndex = 1, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "B", color = "#fff")
    val p = plan(f.id, weekCount = 2, events = listOf(week0Event, week1Event))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.clearWeek(f.id.value, "owner", p.id.value, weekIndex = 0)

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.events).containsExactly(week1Event)
  }

  @Test
  fun `clearWeek fails for a week index outside the plan`() {
    val f = family()
    val p = plan(f.id, weekCount = 2)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.clearWeek(f.id.value, "owner", p.id.value, weekIndex = 5)

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_EVENT_SLOT)
  }

  @Test
  fun `clearDay removes only events of the given week and weekday`() {
    val f = family()
    val mondayEvent = FreestylePlanEvent(FreestylePlanEventId("e1"), weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "A", color = "#fff")
    val tuesdayEvent = FreestylePlanEvent(FreestylePlanEventId("e2"), weekIndex = 0, dayOfWeek = DayOfWeek.TUESDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "B", color = "#fff")
    val p = plan(f.id, weekCount = 2, events = listOf(mondayEvent, tuesdayEvent))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.clearDay(f.id.value, "owner", p.id.value, weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY)

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.events).containsExactly(tuesdayEvent)
  }

  @Test
  fun `clearDay fails for a weekday outside the plan`() {
    val f = family()
    val p = plan(f.id, weekCount = 1, weekdays = listOf(DayOfWeek.MONDAY))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.clearDay(f.id.value, "owner", p.id.value, weekIndex = 0, dayOfWeek = DayOfWeek.SUNDAY)

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_EVENT_SLOT)
  }

  @Test
  fun `copyDay copies source day events to the target week with new ids and overwrites existing target events`() {
    val f = family()
    val sourceEvent = FreestylePlanEvent(FreestylePlanEventId("e1"), weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "A", color = "#fff")
    val overwrittenEvent = FreestylePlanEvent(FreestylePlanEventId("e2"), weekIndex = 1, dayOfWeek = DayOfWeek.MONDAY, start = LocalTime.of(11, 0), end = LocalTime.of(12, 0), title = "B", color = "#fff")
    val otherDayEvent = FreestylePlanEvent(FreestylePlanEventId("e3"), weekIndex = 1, dayOfWeek = DayOfWeek.TUESDAY, start = LocalTime.of(9, 0), end = LocalTime.of(10, 0), title = "C", color = "#fff")
    val p = plan(f.id, weekCount = 2, events = listOf(sourceEvent, overwrittenEvent, otherDayEvent))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.copyDay(f.id.value, "owner", p.id.value, weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, targetWeekIndex = 1)

    assertThat(result.isRight()).isTrue()
    val updated = result.getOrNull()!!
    assertThat(updated.events).hasSize(3)
    assertThat(updated.events).contains(sourceEvent, otherDayEvent)
    assertThat(updated.events).doesNotContain(overwrittenEvent)
    val copiedEvent = updated.events.single { it.id != sourceEvent.id && it.id != otherDayEvent.id }
    assertThat(copiedEvent.title).isEqualTo("A")
    assertThat(copiedEvent.weekIndex).isEqualTo(1)
    assertThat(copiedEvent.id).isNotEqualTo(sourceEvent.id)
  }

  @Test
  fun `copyDay fails when target week index is out of range`() {
    val f = family()
    val p = plan(f.id, weekCount = 2)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.copyDay(f.id.value, "owner", p.id.value, weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, targetWeekIndex = 5)

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_EVENT_SLOT)
  }

  @Test
  fun `copyDay fails when target week equals the source week`() {
    val f = family()
    val p = plan(f.id, weekCount = 2)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.copyDay(f.id.value, "owner", p.id.value, weekIndex = 0, dayOfWeek = DayOfWeek.MONDAY, targetWeekIndex = 0)

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_EVENT_SLOT)
  }

  @Test
  fun `copyDay fails for a weekday outside the plan`() {
    val f = family()
    val p = plan(f.id, weekCount = 2, weekdays = listOf(DayOfWeek.MONDAY))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.copyDay(f.id.value, "owner", p.id.value, weekIndex = 0, dayOfWeek = DayOfWeek.SUNDAY, targetWeekIndex = 1)

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_EVENT_SLOT)
  }

  @Test
  fun `listPlans fails when family does not exist`() {
    mockUsers(owner)
    every { familyRepository.findById(any()) } returns null

    val result = service.listPlans("unknown-id", "owner")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.FAMILY_NOT_FOUND)
  }

  @Test
  fun `listPlans returns plans for the family`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findByFamilyId(f.id) } returns listOf(p)

    val result = service.listPlans(f.id.value, "owner")

    assertThat(result).isEqualTo(listOf(p).right())
  }

  @Test
  fun `addEvaluation trims label and match value and appends it to the plan`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.addEvaluation(
      f.id.value,
      "owner",
      p.id.value,
      FreestylePlanEvaluationInput(label = "  Fußball  ", matchType = FreestylePlanEvaluationMatchType.TEXT, matchValue = "  Fußballtraining  "),
    )

    assertThat(result.isRight()).isTrue()
    val evaluation = result.getOrNull()!!.evaluations.single()
    assertThat(evaluation.label).isEqualTo("Fußball")
    assertThat(evaluation.matchType).isEqualTo(FreestylePlanEvaluationMatchType.TEXT)
    assertThat(evaluation.matchValue).isEqualTo("Fußballtraining")
  }

  @Test
  fun `addEvaluation accepts a regex match value`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.addEvaluation(
      f.id.value,
      "owner",
      p.id.value,
      FreestylePlanEvaluationInput(label = "Sport", matchType = FreestylePlanEvaluationMatchType.REGEX, matchValue = "^Fußball.*"),
    )

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.evaluations.single().matchType).isEqualTo(FreestylePlanEvaluationMatchType.REGEX)
  }

  @Test
  fun `addEvaluation fails with an invalid regex`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.addEvaluation(
      f.id.value,
      "owner",
      p.id.value,
      FreestylePlanEvaluationInput(label = "Sport", matchType = FreestylePlanEvaluationMatchType.REGEX, matchValue = "["),
    )

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.INVALID_EVALUATION_REGEX)
  }

  @Test
  fun `addEvaluation accepts a color match value`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.addEvaluation(
      f.id.value,
      "owner",
      p.id.value,
      FreestylePlanEvaluationInput(label = "Grün", matchType = FreestylePlanEvaluationMatchType.COLOR, matchValue = "#1db954"),
    )

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.evaluations.single().matchType).isEqualTo(FreestylePlanEvaluationMatchType.COLOR)
  }

  @Test
  fun `addEvaluation fails with a blank label`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.addEvaluation(
      f.id.value,
      "owner",
      p.id.value,
      FreestylePlanEvaluationInput(label = "   ", matchType = FreestylePlanEvaluationMatchType.TEXT, matchValue = "Fußball"),
    )

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.BLANK_INPUT)
  }

  @Test
  fun `updateEvaluation replaces label, match type and match value`() {
    val f = family()
    val existing = FreestylePlanEvaluation(FreestylePlanEvaluationId("eval-1"), label = "Schwimmen", matchType = FreestylePlanEvaluationMatchType.TEXT, matchValue = "Schwimmen")
    val p = plan(f.id, evaluations = listOf(existing))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.updateEvaluation(
      f.id.value,
      "owner",
      p.id.value,
      "eval-1",
      FreestylePlanEvaluationInput(label = "Sport", matchType = FreestylePlanEvaluationMatchType.REGEX, matchValue = "^Sport.*"),
    )

    assertThat(result.isRight()).isTrue()
    val updated = result.getOrNull()!!.evaluations.single()
    assertThat(updated.id).isEqualTo(existing.id)
    assertThat(updated.label).isEqualTo("Sport")
    assertThat(updated.matchType).isEqualTo(FreestylePlanEvaluationMatchType.REGEX)
    assertThat(updated.matchValue).isEqualTo("^Sport.*")
  }

  @Test
  fun `updateEvaluation fails for an unknown evaluation id`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.updateEvaluation(
      f.id.value,
      "owner",
      p.id.value,
      "unknown-evaluation",
      FreestylePlanEvaluationInput(label = "Sport", matchType = FreestylePlanEvaluationMatchType.TEXT, matchValue = "Sport"),
    )

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.EVALUATION_NOT_FOUND)
  }

  @Test
  fun `removeEvaluation removes only the given evaluation`() {
    val f = family()
    val kept = FreestylePlanEvaluation(FreestylePlanEvaluationId("eval-1"), label = "Schwimmen", matchType = FreestylePlanEvaluationMatchType.TEXT, matchValue = "Schwimmen")
    val removed = FreestylePlanEvaluation(FreestylePlanEvaluationId("eval-2"), label = "Klavier", matchType = FreestylePlanEvaluationMatchType.TEXT, matchValue = "Klavier")
    val p = plan(f.id, evaluations = listOf(kept, removed))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p
    justRun { planRepository.save(any()) }

    val result = service.removeEvaluation(f.id.value, "owner", p.id.value, "eval-2")

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.evaluations).containsExactly(kept)
  }

  @Test
  fun `removeEvaluation fails for an unknown evaluation id`() {
    val f = family()
    val p = plan(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { planRepository.findById(p.id) } returns p

    val result = service.removeEvaluation(f.id.value, "owner", p.id.value, "unknown-evaluation")

    assertThat(result.leftOrNull()).isEqualTo(FreestylePlanError.EVALUATION_NOT_FOUND)
  }
}
