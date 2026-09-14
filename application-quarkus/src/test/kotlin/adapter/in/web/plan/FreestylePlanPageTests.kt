package de.chrgroth.familywall.adapter.`in`.web.plan

import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.plan.FreestylePlan
import de.chrgroth.familywall.domain.model.plan.FreestylePlanId
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.plan.FreestylePlanRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.util.UUID

private fun testUser(username: String) = User(
  id = UserId(UUID.randomUUID().toString()),
  username = Username(username),
  passwordHash = "hash",
  roles = setOf(UserRole.USER),
  createdAt = Instant.now(),
)

@QuarkusTest
@TestSecurity(user = "plan-owner")
class FreestylePlanPageTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var familyRepository: FamilyRepositoryPort

  @Inject
  lateinit var planRepository: FreestylePlanRepositoryPort

  private lateinit var owner: User
  private lateinit var family: Family

  private fun setUp(): Family {
    owner = userRepository.findByUsername(Username("plan-owner")) ?: testUser("plan-owner").also { userRepository.save(it) }
    val newFamily = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(newFamily)
    family = newFamily
    return newFamily
  }

  @Test
  fun `plans page is available and shows add button`() {
    setUp()

    given()
      .`when`()
      .get("/ui/${family.id.value}/plans")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="add-plan-button""""))
  }

  @Test
  fun `plan detail page renders the grid and the event modal with member checkboxes`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 2,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
    )
    planRepository.save(plan)

    given()
      .`when`()
      .get("/ui/${family.id.value}/plans/${plan.id.value}")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""data-testid="plan-grid""""))
      .body(containsString("""data-testid="event-members-input""""))
      .body(containsString("""name="members" value="${owner.username.value}""""))
  }

  @Test
  fun `plan detail page includes click-to-create grid script with 30 minute raster and title focus`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .`when`()
      .get("/ui/${family.id.value}/plans/${plan.id.value}")
      .then()
      .statusCode(200)
      .body(containsString("RASTER_MINUTES = 30"))
      .body(containsString("data-prefill-start"))
      .body(containsString("document.getElementById('eventTitle').focus();"))
  }

  @Test
  fun `create plan succeeds and appears in list`() {
    setUp()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Wochenplan")
      .formParam("weekCount", "2")
      .formParam("dailyStart", "08:00")
      .formParam("dailyEnd", "20:00")
      .formParam("weekdays", "MONDAY", "TUESDAY")
      .`when`()
      .put("/ui/${family.id.value}/plans")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val plans = planRepository.findByFamilyId(family.id)
    assertThat(plans).hasSize(1)
    assertThat(plans.first().name).isEqualTo("Wochenplan")
    assertThat(plans.first().weekdays).containsExactly(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)

    given()
      .`when`()
      .get("/ui/${family.id.value}/plans/table")
      .then()
      .statusCode(200)
      .body(containsString("Wochenplan"))
  }

  @Test
  fun `create plan fails with blank name`() {
    setUp()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "")
      .formParam("weekCount", "1")
      .formParam("dailyStart", "08:00")
      .formParam("dailyEnd", "20:00")
      .formParam("weekdays", "MONDAY")
      .`when`()
      .put("/ui/${family.id.value}/plans")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
  }

  @Test
  fun `delete plan removes it from the family`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .`when`()
      .delete("/ui/${family.id.value}/plans/${plan.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    assertThat(planRepository.findById(plan.id)).isNull()
  }

  @Test
  fun `add event to plan succeeds and shows up in the grid`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("weekIndex", "0")
      .formParam("dayOfWeek", "MONDAY")
      .formParam("start", "09:00")
      .formParam("end", "10:00")
      .formParam("title", "Fußballtraining")
      .formParam("color", "#1db954")
      .formParam("members", owner.username.value)
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/events")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val stored = planRepository.findById(plan.id)!!
    assertThat(stored.events).hasSize(1)
    assertThat(stored.events.first().memberIds).containsExactly(owner.id)

    given()
      .`when`()
      .get("/ui/${family.id.value}/plans/${plan.id.value}/grid")
      .then()
      .statusCode(200)
      .body(containsString("Fußballtraining"))
  }

  @Test
  fun `add event fails when slot is outside the plan weekdays`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("weekIndex", "0")
      .formParam("dayOfWeek", "SUNDAY")
      .formParam("start", "09:00")
      .formParam("end", "10:00")
      .formParam("title", "Fußballtraining")
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/events")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))

    assertThat(planRepository.findById(plan.id)!!.events).isEmpty()
  }

  @Test
  fun `delete event removes it from the plan`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("weekIndex", "0")
      .formParam("dayOfWeek", "MONDAY")
      .formParam("start", "09:00")
      .formParam("end", "10:00")
      .formParam("title", "Fußballtraining")
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/events")
      .then()
      .statusCode(200)
    val eventId = planRepository.findById(plan.id)!!.events.single().id.value

    given()
      .`when`()
      .delete("/ui/${family.id.value}/plans/${plan.id.value}/events/$eventId")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    assertThat(planRepository.findById(plan.id)!!.events).isEmpty()
  }

  @Test
  fun `overlapping events in the grid are laid out side by side in separate columns`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)
    addEvent(plan, start = "09:00", end = "10:00", title = "Schwimmen")
    addEvent(plan, start = "09:30", end = "10:30", title = "Klavier")

    val body = given()
      .`when`()
      .get("/ui/${family.id.value}/plans/${plan.id.value}/grid")
      .then()
      .statusCode(200)
      .extract().body().asString()

    assertThat(body).contains("width: calc(50.00% - 4px)")
    assertThat(body).contains("left: calc(0.00% + 2px)")
    assertThat(body).contains("left: calc(50.00% + 2px)")
    assertThat(body).doesNotContain("width: calc(100.00% - 4px)")
  }

  @Test
  fun `non-overlapping events in the grid each span the full day column width`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)
    addEvent(plan, start = "09:00", end = "10:00", title = "Schwimmen")
    addEvent(plan, start = "11:00", end = "12:00", title = "Klavier")

    val body = given()
      .`when`()
      .get("/ui/${family.id.value}/plans/${plan.id.value}/grid")
      .then()
      .statusCode(200)
      .extract().body().asString()

    assertThat(body.split("width: calc(100.00% - 4px)")).hasSize(3)
    assertThat(body).doesNotContain("width: calc(50.00% - 4px)")
  }

  @Test
  fun `plan grid omits the week number when the plan has only one week`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .`when`()
      .get("/ui/${family.id.value}/plans/${plan.id.value}")
      .then()
      .statusCode(200)
      .body(not(containsString("""data-testid="plan-week-number"""")))
  }

  @Test
  fun `plan grid shows the week number when the plan has multiple weeks`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 2,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .`when`()
      .get("/ui/${family.id.value}/plans/${plan.id.value}")
      .then()
      .statusCode(200)
      .body(containsString("""<div class="plan-week-number app-section-label" data-testid="plan-week-number">1</div>"""))
      .body(containsString("""<div class="plan-week-number app-section-label" data-testid="plan-week-number">2</div>"""))
  }

  @Test
  fun `plan grid shows copy and clear day buttons only where applicable`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 3,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    val body = given()
      .`when`()
      .get("/ui/${family.id.value}/plans/${plan.id.value}")
      .then()
      .statusCode(200)
      .extract().body().asString()

    assertThat(body).contains("""data-testid="clear-week-button"""")
    assertThat(body).contains("""data-testid="clear-day-button"""")
    assertThat(body).contains("""data-testid="insert-week-start-button"""")
    assertThat(body).contains("""data-testid="insert-week-end-button"""")
    // first week (index 0): no copy-to-previous button, but copy-to-next is present
    assertThat(body.substringBefore("""data-week-index="1"""")).doesNotContain("copy-day-prev-button")
    assertThat(body.substringBefore("""data-week-index="1"""")).contains("copy-day-next-button")
    // last week (index 2): copy-to-previous present, no copy-to-next
    val lastWeekSection = body.substringAfterLast("""data-testid="plan-week-row" data-week-index="2"""")
    assertThat(lastWeekSection).contains("copy-day-prev-button")
    assertThat(lastWeekSection).doesNotContain("copy-day-next-button")
  }

  @Test
  fun `insert week at start shifts existing events into the following week`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)
    addEvent(plan, start = "09:00", end = "10:00", title = "Fußballtraining")

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("position", "START")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/weeks")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = planRepository.findById(plan.id)!!
    assertThat(updated.weekCount).isEqualTo(2)
    assertThat(updated.events.single().weekIndex).isEqualTo(1)
  }

  @Test
  fun `insert week at end keeps existing events in place`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)
    addEvent(plan, start = "09:00", end = "10:00", title = "Fußballtraining")

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("position", "END")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/weeks")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = planRepository.findById(plan.id)!!
    assertThat(updated.weekCount).isEqualTo(2)
    assertThat(updated.events.single().weekIndex).isEqualTo(0)
  }

  @Test
  fun `clear week deletes all events of that week only`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 2,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)
    addEvent(plan, start = "09:00", end = "10:00", title = "Woche1")
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("weekIndex", "1")
      .formParam("dayOfWeek", "MONDAY")
      .formParam("start", "09:00")
      .formParam("end", "10:00")
      .formParam("title", "Woche2")
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/events")
      .then()
      .statusCode(200)

    given()
      .`when`()
      .delete("/ui/${family.id.value}/plans/${plan.id.value}/weeks/0/events")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = planRepository.findById(plan.id)!!
    assertThat(updated.events).hasSize(1)
    assertThat(updated.events.single().title).isEqualTo("Woche2")
  }

  @Test
  fun `clear day deletes all events of that day only`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
    )
    planRepository.save(plan)
    addEvent(plan, start = "09:00", end = "10:00", title = "Montag")
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("weekIndex", "0")
      .formParam("dayOfWeek", "TUESDAY")
      .formParam("start", "09:00")
      .formParam("end", "10:00")
      .formParam("title", "Dienstag")
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/events")
      .then()
      .statusCode(200)

    given()
      .`when`()
      .delete("/ui/${family.id.value}/plans/${plan.id.value}/weeks/0/days/MONDAY/events")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = planRepository.findById(plan.id)!!
    assertThat(updated.events).hasSize(1)
    assertThat(updated.events.single().title).isEqualTo("Dienstag")
  }

  @Test
  fun `copy day copies events to the following week and overwrites existing events there`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 2,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)
    addEvent(plan, start = "09:00", end = "10:00", title = "Woche1")
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("weekIndex", "1")
      .formParam("dayOfWeek", "MONDAY")
      .formParam("start", "11:00")
      .formParam("end", "12:00")
      .formParam("title", "AlteWoche2")
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/events")
      .then()
      .statusCode(200)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("targetWeekIndex", "1")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/weeks/0/days/MONDAY/copy")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = planRepository.findById(plan.id)!!
    assertThat(updated.events).hasSize(2)
    assertThat(updated.events.map { it.title }).containsExactlyInAnyOrder("Woche1", "Woche1")
  }

  @Test
  fun `add evaluation succeeds and shows up in the evaluations fragment`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "  Fußball  ")
      .formParam("matchType", "TEXT")
      .formParam("matchValue", "  Fußballtraining  ")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/evaluations")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val stored = planRepository.findById(plan.id)!!
    assertThat(stored.evaluations).hasSize(1)
    val evaluation = stored.evaluations.first()
    assertThat(evaluation.label).isEqualTo("Fußball")
    assertThat(evaluation.matchType.name).isEqualTo("TEXT")
    assertThat(evaluation.matchValue).isEqualTo("Fußballtraining")

    given()
      .`when`()
      .get("/ui/${family.id.value}/plans/${plan.id.value}/evaluations")
      .then()
      .statusCode(200)
      .body(containsString("Fußball"))
      .body(containsString("""data-testid="evaluation-row""""))
  }

  @Test
  fun `add evaluation accepts a regex match value`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "Sport")
      .formParam("matchType", "REGEX")
      .formParam("matchValue", "^Fußball.*")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/evaluations")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    assertThat(planRepository.findById(plan.id)!!.evaluations.single().matchType.name).isEqualTo("REGEX")
  }

  @Test
  fun `add evaluation accepts a color match value`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "Grün")
      .formParam("matchType", "COLOR")
      .formParam("matchValue", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/evaluations")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    assertThat(planRepository.findById(plan.id)!!.evaluations.single().matchType.name).isEqualTo("COLOR")
  }

  @Test
  fun `add evaluation fails with a blank label`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "   ")
      .formParam("matchType", "TEXT")
      .formParam("matchValue", "Fußball")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/evaluations")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))

    assertThat(planRepository.findById(plan.id)!!.evaluations).isEmpty()
  }

  @Test
  fun `add evaluation fails with an invalid regex`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "Sport")
      .formParam("matchType", "REGEX")
      .formParam("matchValue", "[")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/evaluations")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))

    assertThat(planRepository.findById(plan.id)!!.evaluations).isEmpty()
  }

  @Test
  fun `update evaluation replaces label, match type and match value`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "Schwimmen")
      .formParam("matchType", "TEXT")
      .formParam("matchValue", "Schwimmen")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/evaluations")
      .then()
      .statusCode(200)
    val evaluationId = planRepository.findById(plan.id)!!.evaluations.single().id.value

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "Sport")
      .formParam("matchType", "REGEX")
      .formParam("matchValue", "^Sport.*")
      .`when`()
      .post("/ui/${family.id.value}/plans/${plan.id.value}/evaluations/$evaluationId")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = planRepository.findById(plan.id)!!.evaluations.single()
    assertThat(updated.id.value).isEqualTo(evaluationId)
    assertThat(updated.label).isEqualTo("Sport")
    assertThat(updated.matchType.name).isEqualTo("REGEX")
    assertThat(updated.matchValue).isEqualTo("^Sport.*")
  }

  @Test
  fun `update evaluation fails for an unknown evaluation id`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "Sport")
      .formParam("matchType", "TEXT")
      .formParam("matchValue", "Sport")
      .`when`()
      .post("/ui/${family.id.value}/plans/${plan.id.value}/evaluations/unknown-evaluation")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
  }

  @Test
  fun `remove evaluation deletes only the given evaluation`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "Schwimmen")
      .formParam("matchType", "TEXT")
      .formParam("matchValue", "Schwimmen")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/evaluations")
      .then()
      .statusCode(200)
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("label", "Klavier")
      .formParam("matchType", "TEXT")
      .formParam("matchValue", "Klavier")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/evaluations")
      .then()
      .statusCode(200)
    val evaluationToRemove = planRepository.findById(plan.id)!!.evaluations.first { it.label == "Schwimmen" }.id.value

    given()
      .`when`()
      .delete("/ui/${family.id.value}/plans/${plan.id.value}/evaluations/$evaluationToRemove")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))

    val updated = planRepository.findById(plan.id)!!
    assertThat(updated.evaluations).hasSize(1)
    assertThat(updated.evaluations.single().label).isEqualTo("Klavier")
  }

  @Test
  fun `remove evaluation fails for an unknown evaluation id`() {
    setUp()
    val plan = FreestylePlan(
      id = FreestylePlanId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = "Wochenplan",
      weekCount = 1,
      dailyStart = LocalTime.of(8, 0),
      dailyEnd = LocalTime.of(20, 0),
      weekdays = listOf(DayOfWeek.MONDAY),
    )
    planRepository.save(plan)

    given()
      .`when`()
      .delete("/ui/${family.id.value}/plans/${plan.id.value}/evaluations/unknown-evaluation")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
  }

  private fun addEvent(plan: FreestylePlan, start: String, end: String, title: String) {
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("weekIndex", "0")
      .formParam("dayOfWeek", "MONDAY")
      .formParam("start", start)
      .formParam("end", end)
      .formParam("title", title)
      .formParam("color", "#1db954")
      .`when`()
      .put("/ui/${family.id.value}/plans/${plan.id.value}/events")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }
}
