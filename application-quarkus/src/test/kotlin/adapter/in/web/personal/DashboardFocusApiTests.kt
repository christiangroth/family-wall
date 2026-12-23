package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.adapter.`in`.web.CsrfTokenService
import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.planning.StagePlanEntry
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.model.project.ProjectGoalId
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.planning.PlanningRhythmRepositoryPort
import de.chrgroth.familywall.domain.port.out.planning.StagePlanRepositoryPort
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import io.restassured.specification.RequestSpecification
import jakarta.inject.Inject
import jakarta.ws.rs.core.MediaType
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.hamcrest.CoreMatchers.endsWith
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.hasItem
import org.hamcrest.CoreMatchers.notNullValue
import org.hamcrest.CoreMatchers.nullValue
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

@QuarkusTest
@TestSecurity(user = "focus-owner", roles = ["USER"])
class DashboardFocusApiTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var rhythmRepository: PlanningRhythmRepositoryPort

  @Inject
  lateinit var stagePlanRepository: StagePlanRepositoryPort

  @Inject
  lateinit var projectRepository: ProjectRepositoryPort

  @Inject
  lateinit var csrfTokenService: CsrfTokenService

  private val today = LocalDate.now()
  private lateinit var owner: User
  private lateinit var project: Project
  private val nonce = "focus-api-test-nonce"

  // Every test uses a fresh user, so data of other tests never interferes.
  @BeforeEach
  fun setUp() {
    userRepository.findByUsername(Username("focus-owner"))?.let { userRepository.delete(it.id) }
    owner = user("focus-owner")
    project = Project(
      ProjectId(UUID.randomUUID().toString()), owner.id, null, "Family-Wall",
      goals = listOf(
        ProjectGoal(ProjectGoalId("g-done"), "Konzept schreiben", null, ProjectGoalStatus.DONE, Instant.now()),
        ProjectGoal(ProjectGoalId("g-soon"), "Fokus-Kachel bauen", today.plusDays(2)),
      ),
    ).also { projectRepository.save(it) }
  }

  private fun user(name: String) = User(UserId(UUID.randomUUID().toString()), Username(name), "hash", setOf(UserRole.USER), Instant.now()).also { userRepository.save(it) }

  private fun planCurrentStage(vararg projects: Project) {
    rhythmRepository.save(PlanningRhythm(owner.id, PlanningRhythmUnit.DAYS, 7, anchorDate = today))
    stagePlanRepository.save(StagePlan(owner.id, Stage(today, today.plusDays(7)), projects.map { StagePlanEntry(it.id) }))
  }

  private fun withCsrf(): RequestSpecification =
    given().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", csrfTokenService.tokenForNonce(nonce)).contentType(MediaType.APPLICATION_JSON)

  private fun goalsUrl(projectId: String = project.id.value) = "/api/dashboard/focus/projects/$projectId/goals"

  private fun storedGoals() = projectRepository.findById(project.id)!!.goals

  @Test
  fun `focus is empty without a planning rhythm`() {
    given().`when`().get("/api/dashboard/focus").then()
      .statusCode(200)
      .body("focus", nullValue())
  }

  @Test
  fun `focus shows the current stage with the planned projects and their goals, open first`() {
    planCurrentStage(project)

    given().`when`().get("/api/dashboard/focus").then()
      .statusCode(200)
      .body("focus.stage.start", equalTo(today.toString()))
      .body("focus.stage.end", equalTo(today.plusDays(6).toString()))
      .body("focus.stage.name", notNullValue())
      .body("focus.projects", hasSize<Any>(1))
      .body("focus.projects[0].id", equalTo(project.id.value))
      .body("focus.projects[0].name", equalTo("Family-Wall"))
      .body("focus.projects[0].goals.id", equalTo(listOf("g-soon", "g-done")))
      .body("focus.projects[0].goals[0].due", equalTo(today.plusDays(2).toString()))
      .body("focus.projects[0].goals[1].done", equalTo(true))
  }

  @Test
  fun `focus hides goals completed before the current stage or without a completion moment`() {
    val older = project.copy(
      goals = project.goals + listOf(
        ProjectGoal(ProjectGoalId("g-legacy"), "Altes Ziel", null, ProjectGoalStatus.DONE),
        ProjectGoal(ProjectGoalId("g-old"), "Früheres Ziel", null, ProjectGoalStatus.DONE, Instant.now().minus(Duration.ofDays(30))),
      ),
    ).also { projectRepository.save(it) }
    planCurrentStage(older)

    given().`when`().get("/api/dashboard/focus").then()
      .statusCode(200)
      .body("focus.projects[0].goals.id", equalTo(listOf("g-soon", "g-done")))
  }

  @Test
  fun `dashboard api delivers the own focus instead of sample data`() {
    planCurrentStage(project)

    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("focus.projects.name", equalTo(listOf("Family-Wall")))
      .body("focus.projects[0].goals.title", hasItem("Fokus-Kachel bauen"))
  }

  @Test
  fun `a goal can be added and the fresh focus is returned`() {
    planCurrentStage(project)

    withCsrf().body("""{"text":"  Detailkarte bauen  "}""").`when`().post(goalsUrl()).then()
      .statusCode(200)
      .body("focus.projects[0].goals.title", hasItem("Detailkarte bauen"))

    assertThat(storedGoals().map { it.text }).contains("Detailkarte bauen")
  }

  @Test
  fun `adding a goal is validated like in the domain`() {
    planCurrentStage(project)

    withCsrf().body("""{"text":"   "}""").`when`().post(goalsUrl()).then().statusCode(400).body("message", notNullValue())
    withCsrf().body("""{"text":"${"x".repeat(251)}"}""").`when`().post(goalsUrl()).then().statusCode(400)
    withCsrf().body("""{"text":"zwei\nZeilen"}""").`when`().post(goalsUrl()).then().statusCode(400)
    withCsrf().body("""{"text":"${"x".repeat(250)}"}""").`when`().post(goalsUrl()).then().statusCode(200)

    assertThat(storedGoals()).hasSize(3)
  }

  @Test
  fun `changes need the csrf header with a valid token`() {
    planCurrentStage(project)

    given().contentType(MediaType.APPLICATION_JSON).body("""{"text":"Ohne Token"}""").`when`().post(goalsUrl()).then().statusCode(403)
    given().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", "falsch").contentType(MediaType.APPLICATION_JSON).body("""{"done":true}""")
      .`when`().put(goalsUrl() + "/g-soon/status").then().statusCode(403)

    assertThat(storedGoals()).hasSize(2)
    assertThat(storedGoals().first { it.id.value == "g-soon" }.status).isEqualTo(ProjectGoalStatus.OPEN)
  }

  @Test
  fun `a goal can be completed and reopened`() {
    planCurrentStage(project)

    withCsrf().body("""{"done":true}""").`when`().put(goalsUrl() + "/g-soon/status").then()
      .statusCode(200)
      .body("focus.projects[0].goals.findAll { it.done }.id", equalTo(listOf("g-soon", "g-done")))
    val ticked = storedGoals().first { it.id.value == "g-soon" }
    assertThat(ticked.status).isEqualTo(ProjectGoalStatus.DONE)
    assertThat(ticked.doneAt).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES))
    assertThat(ticked.dueDate).isEqualTo(today.plusDays(2))

    withCsrf().body("""{"done":false}""").`when`().put(goalsUrl() + "/g-done/status").then().statusCode(200)
    assertThat(storedGoals().first { it.id.value == "g-done" }.status).isEqualTo(ProjectGoalStatus.OPEN)
    assertThat(storedGoals().first { it.id.value == "g-done" }.doneAt).isNull()

    withCsrf().body("""{}""").`when`().put(goalsUrl() + "/g-done/status").then().statusCode(400)
  }

  @Test
  fun `a due date can be set and removed`() {
    planCurrentStage(project)
    val due = today.plusDays(5)

    withCsrf().body("""{"due":"$due"}""").`when`().put(goalsUrl() + "/g-done/due").then()
      .statusCode(200)
      .body("focus.projects[0].goals.find { it.id == 'g-done' }.due", equalTo(due.toString()))
    assertThat(storedGoals().first { it.id.value == "g-done" }.dueDate).isEqualTo(due)
    assertThat(storedGoals().first { it.id.value == "g-done" }.text).isEqualTo("Konzept schreiben")

    withCsrf().body("""{"due":null}""").`when`().put(goalsUrl() + "/g-done/due").then().statusCode(200)
    assertThat(storedGoals().first { it.id.value == "g-done" }.dueDate).isNull()

    withCsrf().body("""{"due":"31.12.2026"}""").`when`().put(goalsUrl() + "/g-done/due").then().statusCode(400)
  }

  @Test
  fun `goals of other users and unknown goals cannot be changed`() {
    planCurrentStage(project)
    val stranger = user("focus-stranger-" + UUID.randomUUID())
    val foreign = Project(ProjectId(UUID.randomUUID().toString()), stranger.id, null, "Fremd", goals = listOf(ProjectGoal(ProjectGoalId("f1"), "Fremdes Ziel")))
      .also { projectRepository.save(it) }

    withCsrf().body("""{"text":"Eingeschleust"}""").`when`().post(goalsUrl(foreign.id.value)).then().statusCode(404)
    withCsrf().body("""{"done":true}""").`when`().put(goalsUrl(foreign.id.value) + "/f1/status").then().statusCode(404)
    withCsrf().body("""{"done":true}""").`when`().put(goalsUrl() + "/unknown/status").then().statusCode(404)

    assertThat(projectRepository.findById(foreign.id)!!.goals).containsExactly(foreign.goals.single())
  }
}

@QuarkusTest
class DashboardFocusApiUnauthenticatedTests {
  @Test
  fun `focus api is not available without authentication`() {
    given().redirects().follow(false).`when`().get("/api/dashboard/focus").then()
      .statusCode(307)
      .header("Location", endsWith("/"))
    given().redirects().follow(false).contentType(MediaType.APPLICATION_JSON).body("""{"text":"x"}""")
      .`when`().post("/api/dashboard/focus/projects/p/goals").then()
      .statusCode(307)
  }
}
