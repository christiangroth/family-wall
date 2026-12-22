package de.chrgroth.familywall.domain.dashboard

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.ProjectError
import de.chrgroth.familywall.domain.error.StagePlanningError
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocusGoal
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocusStage
import de.chrgroth.familywall.domain.model.planning.PlannedStage
import de.chrgroth.familywall.domain.model.planning.PlanningRules
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.planning.StagePlanEntry
import de.chrgroth.familywall.domain.model.planning.StagePlanningOverview
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.model.project.ProjectGoalId
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.`in`.planning.StagePlanningPort
import de.chrgroth.familywall.domain.port.`in`.project.ProjectManagementPort
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate

class DashboardFocusServiceTests {
  private val stagePlanning: StagePlanningPort = mockk()
  private val projectManagement: ProjectManagementPort = mockk()
  private val service = DashboardFocusService(stagePlanning, projectManagement)

  private val owner = UserId("owner")
  private val today = LocalDate.parse("2026-12-22")
  private val current = Stage(LocalDate.parse("2026-12-14"), LocalDate.parse("2026-12-28"))
  private val next = Stage(current.endExclusive, LocalDate.parse("2027-01-11"))

  private fun goal(id: String, due: String? = null, done: Boolean = false) =
    ProjectGoal(ProjectGoalId(id), "Ziel $id", due?.let(LocalDate::parse), if (done) ProjectGoalStatus.DONE else ProjectGoalStatus.OPEN)

  private val wall = Project(
    ProjectId("wall"), owner, null, "Wall",
    goals = listOf(goal("done", done = true), goal("undated"), goal("late", due = "2026-12-30"), goal("soon", due = "2026-12-23")),
  )
  private val health = Project(ProjectId("health"), owner, null, "gesundheit")
  private val unplanned = Project(ProjectId("other"), owner, null, "Anderes", goals = listOf(goal("x")))

  private fun overview(plan: StagePlan?) = StagePlanningOverview(PlanningRules(), PlannedStage(current, plan, true), PlannedStage(next, null, true), emptyList())

  private fun plan(vararg ids: String) = StagePlan(owner, current, ids.map { StagePlanEntry(ProjectId(it)) })

  init {
    every { projectManagement.listProjects("alice") } returns listOf(wall, health, unplanned).right()
  }

  @Test
  fun `delivers the current stage with its planned projects sorted by name and their goals open first by due date`() {
    every { stagePlanning.getOverview("alice", today) } returns overview(plan("wall", "health", "deleted")).right()

    val focus = service.getFocus("alice", today).getOrNull()!!

    assertThat(focus.stage).isEqualTo(DashboardFocusStage(LocalDate.parse("2026-12-14"), LocalDate.parse("2026-12-27")))
    assertThat(focus.projects.map { it.id }).containsExactly("health", "wall")
    assertThat(focus.projects.last().name).isEqualTo("Wall")
    assertThat(focus.projects.last().goals.map { it.id }).containsExactly("soon", "late", "undated", "done")
    assertThat(focus.projects.last().goals.first()).isEqualTo(DashboardFocusGoal("soon", "Ziel soon", LocalDate.parse("2026-12-23"), false))
    assertThat(focus.projects.last().goals.last().done).isTrue
  }

  @Test
  fun `delivers the current stage without projects when nothing is planned yet`() {
    every { stagePlanning.getOverview("alice", today) } returns overview(null).right()

    val focus = service.getFocus("alice", today).getOrNull()!!

    assertThat(focus.stage.start).isEqualTo(current.start)
    assertThat(focus.projects).isEmpty()
  }

  @Test
  fun `has no focus without a planning rhythm`() {
    every { stagePlanning.getOverview("alice", today) } returns StagePlanningError.NO_RHYTHM.left()

    assertThat(service.getFocus("alice", today)).isEqualTo(null.right())
  }

  @Test
  fun `reports other errors`() {
    every { stagePlanning.getOverview("bob", today) } returns StagePlanningError.USER_NOT_FOUND.left()
    every { stagePlanning.getOverview("alice", today) } returns overview(plan("wall")).right()
    every { projectManagement.listProjects("alice") } returns ProjectError.USER_NOT_FOUND.left()

    assertThat(service.getFocus("bob", today)).isEqualTo(StagePlanningError.USER_NOT_FOUND.left())
    assertThat(service.getFocus("alice", today)).isEqualTo(ProjectError.USER_NOT_FOUND.left())
  }
}
