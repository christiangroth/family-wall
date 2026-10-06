package de.chrgroth.familywall.domain.planning

import arrow.core.left
import de.chrgroth.familywall.domain.error.StagePlanningError
import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.PlanningRules
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.planning.StageGoal
import de.chrgroth.familywall.domain.model.planning.StageGoalId
import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.planning.StagePlanEntry
import de.chrgroth.familywall.domain.model.project.Project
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
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

class StagePlanningServiceTests {

  private val rhythmRepository: PlanningRhythmRepositoryPort = mockk()
  private val stagePlanRepository: StagePlanRepositoryPort = mockk()
  private val projectRepository: ProjectRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val service = StagePlanningService(rhythmRepository, stagePlanRepository, projectRepository, userRepository)

  private val owner = User(UserId("owner"), Username("owner"), "hash", setOf(UserRole.USER), Instant.now())
  private val stranger = User(UserId("stranger"), Username("stranger"), "hash", setOf(UserRole.USER), Instant.now())

  private fun date(value: String) = LocalDate.parse(value)

  // Wednesday in the stage 2026-10-05 .. 2026-10-18
  private val today = date("2026-10-07")
  private val currentStage = Stage(date("2026-10-05"), date("2026-10-19"))
  private val nextStage = Stage(date("2026-10-19"), date("2026-11-02"))

  private val music = Project(ProjectId("music"), owner.id, null, "Musik")
  private val server = Project(ProjectId("server"), owner.id, null, "Server")
  private val archived = Project(ProjectId("archived"), owner.id, null, "Alt", ProjectStatus.ARCHIVED)
  private val foreign = Project(ProjectId("foreign"), stranger.id, null, "Fremd")

  private val saved = slot<StagePlan>()

  init {
    every { userRepository.findByUsername(owner.username) } returns owner
    rhythm(PlanningRules(maxProjects = 2, maxGoalsPerProject = 1))
    every { stagePlanRepository.findByOwnerId(owner.id) } returns emptyList()
    justRun { stagePlanRepository.save(capture(saved)) }
    listOf(music, server, archived, foreign).forEach { every { projectRepository.findById(it.id) } returns it }
  }

  private fun rhythm(rules: PlanningRules = PlanningRules()) {
    every { rhythmRepository.findByOwnerId(owner.id) } returns
      PlanningRhythm(owner.id, PlanningRhythmUnit.WEEKS, 2, anchorDate = date("2026-09-21"), rules = rules)
  }

  private fun plans(vararg plans: StagePlan) {
    every { stagePlanRepository.findByOwnerId(owner.id) } returns plans.toList()
  }

  @Test
  fun `overview requires a rhythm`() {
    every { rhythmRepository.findByOwnerId(owner.id) } returns null

    assertThat(service.getOverview("owner", today)).isEqualTo(StagePlanningError.NO_RHYTHM.left())
  }

  @Test
  fun `overview shows current and next stage and past plans as history`() {
    val pastPlan = StagePlan(owner.id, Stage(date("2026-09-21"), date("2026-10-05")), listOf(StagePlanEntry(music.id)))
    val currentPlan = StagePlan(owner.id, currentStage, listOf(StagePlanEntry(server.id)))
    plans(pastPlan, currentPlan)

    val overview = service.getOverview("owner", today).getOrNull()!!

    assertThat(overview.current.stage).isEqualTo(currentStage)
    assertThat(overview.current.plan).isEqualTo(currentPlan)
    assertThat(overview.next.stage).isEqualTo(nextStage)
    assertThat(overview.next.plan).isNull()
    assertThat(overview.past).containsExactly(pastPlan)
    assertThat(overview.rules).isEqualTo(PlanningRules(maxProjects = 2, maxGoalsPerProject = 1))
  }

  @Test
  fun `already planned stages keep their period when the rhythm changes`() {
    val plannedWithOldRhythm = StagePlan(owner.id, Stage(date("2026-10-01"), date("2026-10-11")), listOf(StagePlanEntry(music.id)))
    plans(plannedWithOldRhythm)

    val overview = service.getOverview("owner", today).getOrNull()!!

    assertThat(overview.current.stage).isEqualTo(plannedWithOldRhythm.stage)
    assertThat(overview.next.stage).isEqualTo(Stage(date("2026-10-11"), date("2026-10-25")))
  }

  @Test
  fun `projects of any level can be added to the next stage`() {
    service.addProject("owner", nextStage.start, music.id.value, today)

    assertThat(saved.captured.stage).isEqualTo(nextStage)
    assertThat(saved.captured.entries.map { it.projectId }).containsExactly(music.id)
  }

  @Test
  fun `past and far future stages are not editable`() {
    assertThat(service.addProject("owner", date("2026-09-21"), music.id.value, today)).isEqualTo(StagePlanningError.STAGE_NOT_EDITABLE.left())
    assertThat(service.addProject("owner", date("2026-11-02"), music.id.value, today)).isEqualTo(StagePlanningError.STAGE_NOT_EDITABLE.left())
    verify(exactly = 0) { stagePlanRepository.save(any()) }
  }

  @Test
  fun `archived, foreign and unknown projects cannot be planned`() {
    every { projectRepository.findById(ProjectId("unknown")) } returns null

    listOf(archived.id, foreign.id, ProjectId("unknown")).forEach { projectId ->
      assertThat(service.addProject("owner", currentStage.start, projectId.value, today)).isEqualTo(StagePlanningError.PROJECT_NOT_FOUND.left())
    }
  }

  @Test
  fun `a project cannot be planned twice and the max projects rule is enforced`() {
    plans(StagePlan(owner.id, currentStage, listOf(StagePlanEntry(music.id))))
    assertThat(service.addProject("owner", currentStage.start, music.id.value, today)).isEqualTo(StagePlanningError.PROJECT_ALREADY_PLANNED.left())

    plans(StagePlan(owner.id, currentStage, listOf(StagePlanEntry(music.id), StagePlanEntry(ProjectId("other")))))
    assertThat(service.addProject("owner", currentStage.start, server.id.value, today)).isEqualTo(StagePlanningError.TOO_MANY_PROJECTS.left())
  }

  @Test
  fun `stage goals are validated and limited per project`() {
    plans(StagePlan(owner.id, currentStage, listOf(StagePlanEntry(music.id))))

    assertThat(service.addGoal("owner", currentStage.start, music.id.value, " ", today)).isEqualTo(StagePlanningError.BLANK_GOAL.left())
    assertThat(service.addGoal("owner", currentStage.start, music.id.value, "x".repeat(251), today)).isEqualTo(StagePlanningError.INVALID_GOAL.left())
    assertThat(service.addGoal("owner", currentStage.start, server.id.value, "Song fertig", today)).isEqualTo(StagePlanningError.PROJECT_NOT_PLANNED.left())

    assertThat(service.addGoal("owner", currentStage.start, music.id.value, "  Song fertig  ", today).isRight()).isTrue()
    assertThat(saved.captured.entryFor(music.id)!!.goals.map { it.text }).containsExactly("Song fertig")

    plans(saved.captured)
    assertThat(service.addGoal("owner", currentStage.start, music.id.value, "Noch eins", today)).isEqualTo(StagePlanningError.TOO_MANY_GOALS.left())
  }

  @Test
  fun `projects and goals can be removed again`() {
    val goal = StageGoal(StageGoalId("goal"), "Song fertig")
    plans(StagePlan(owner.id, currentStage, listOf(StagePlanEntry(music.id, listOf(goal)), StagePlanEntry(server.id))))

    service.removeGoal("owner", currentStage.start, music.id.value, goal.id.value, today)
    assertThat(saved.captured.entryFor(music.id)!!.goals).isEmpty()

    service.removeProject("owner", currentStage.start, server.id.value, today)
    assertThat(saved.captured.entries.map { it.projectId }).containsExactly(music.id)

    assertThat(service.removeGoal("owner", currentStage.start, music.id.value, "unknown", today)).isEqualTo(StagePlanningError.GOAL_NOT_FOUND.left())
  }
}
