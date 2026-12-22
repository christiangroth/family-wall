package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.PlanningRules
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.planning.StagePlanEntry
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.model.project.ProjectGoalId
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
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
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@QuarkusTest
@TestSecurity(user = "stage-owner")
class StagePageTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var rhythmRepository: PlanningRhythmRepositoryPort

  @Inject
  lateinit var stagePlanRepository: StagePlanRepositoryPort

  @Inject
  lateinit var projectRepository: ProjectRepositoryPort

  // Every test uses a fresh user, so plans of other tests never interfere.
  private fun freshOwner(): User {
    val existing = userRepository.findByUsername(Username("stage-owner"))
    if (existing != null) {
      userRepository.delete(existing.id)
    }
    return User(UserId(UUID.randomUUID().toString()), Username("stage-owner"), "hash", setOf(UserRole.USER), Instant.now()).also { userRepository.save(it) }
  }

  private fun dayRhythm(owner: User, rules: PlanningRules = PlanningRules()): PlanningRhythm =
    PlanningRhythm(owner.id, PlanningRhythmUnit.DAYS, 7, anchorDate = LocalDate.now(), rules = rules).also { rhythmRepository.save(it) }

  private fun project(owner: User, name: String) = Project(ProjectId(UUID.randomUUID().toString()), owner.id, null, name).also { projectRepository.save(it) }

  @Test
  fun `stages page asks for a rhythm first`() {
    freshOwner()

    given().`when`().get("/ui/me/planning").then()
      .statusCode(200)
      .body(containsString("""data-testid="stages-not-configured""""))
  }

  @Test
  fun `projects and goals can be planned for the current and the next stage`() {
    val owner = freshOwner()
    val rhythm = dayRhythm(owner, PlanningRules(maxProjects = 1, maxGoalsPerProject = 2))
    val music = project(owner, "Musik").copy(goals = listOf(ProjectGoal(ProjectGoalId("g"), "Album fertig"))).also { projectRepository.save(it) }
    val server = project(owner, "Server")
    val current = rhythm.stageContaining(LocalDate.now())
    val next = rhythm.stageAfter(current)

    given().`when`().get("/ui/me/planning").then()
      .statusCode(200)
      .body(containsString("""data-testid="stage-card-current""""))
      .body(containsString("""data-testid="stage-card-next""""))

    given().contentType("application/x-www-form-urlencoded").formParam("projectId", music.id.value)
      .`when`().put("/ui/me/stages/${next.start}/projects").then().body(containsString(""""ok":true"""))
    given().contentType("application/x-www-form-urlencoded").formParam("projectId", server.id.value)
      .`when`().put("/ui/me/stages/${next.start}/projects").then().body(containsString(""""ok":false"""))
    given().contentType("application/x-www-form-urlencoded").formParam("text", "Drei Songs aufnehmen")
      .`when`().put("/ui/me/stages/${next.start}/projects/${music.id.value}/goals").then().body(containsString(""""ok":true"""))

    val plan = stagePlanRepository.findByOwnerId(owner.id).single()
    assertThat(plan.stage).isEqualTo(next)
    assertThat(plan.entryFor(music.id)!!.goals.map { it.text }).containsExactly("Drei Songs aufnehmen")

    given().`when`().get("/ui/me/planning/body").then()
      .statusCode(200)
      .body(containsString("Drei Songs aufnehmen"))
      .body(containsString("""<option value="Album fertig">"""))

    given().contentType("application/x-www-form-urlencoded").formParam("projectId", server.id.value)
      .`when`().put("/ui/me/stages/${current.start}/projects").then().body(containsString(""""ok":true"""))
  }

  @Test
  fun `past stages are shown as read-only history`() {
    val owner = freshOwner()
    val rhythm = dayRhythm(owner)
    val past = Stage(rhythm.anchorDate.minusDays(7), rhythm.anchorDate)
    val music = project(owner, "Musik")
    stagePlanRepository.save(StagePlan(owner.id, past, listOf(StagePlanEntry(music.id))))

    given().`when`().get("/ui/me/planning").then().body(containsString("""data-testid="stage-history-entry""""))
    given().contentType("application/x-www-form-urlencoded").formParam("projectId", music.id.value)
      .`when`().put("/ui/me/stages/${past.start}/projects").then().body(containsString(""""ok":false"""))
  }

  @Test
  fun `deleting a project of the current stage archives it instead`() {
    val owner = freshOwner()
    val rhythm = dayRhythm(owner)
    val music = project(owner, "Musik")
    stagePlanRepository.save(StagePlan(owner.id, rhythm.stageContaining(LocalDate.now()), listOf(StagePlanEntry(music.id))))

    given().`when`().delete("/ui/me/projects/${music.id.value}").then().body(containsString("archiviert statt gelöscht"))

    assertThat(projectRepository.findById(music.id)?.status).isEqualTo(ProjectStatus.ARCHIVED)
  }
}
