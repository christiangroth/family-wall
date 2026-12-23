package de.chrgroth.familywall.domain.dashboard

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.StagePlanningError
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocus
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocusGoal
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocusProject
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocusStage
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardFocusPort
import de.chrgroth.familywall.domain.port.`in`.planning.StagePlanningPort
import de.chrgroth.familywall.domain.port.`in`.project.ProjectManagementPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import java.time.Clock
import java.time.LocalDate

/**
 * Builds the dashboard focus from the user's own planning: the current stage (as the stage planning sees it, so already planned stages keep
 * their period) and the projects planned for it with their project goals. Open goals come first (earliest due date first, undated last),
 * done goals last; done goals are only shown when they were completed within the current stage (older ones and ones without a recorded
 * completion moment are hidden). Projects that no longer exist are skipped.
 */
@ApplicationScoped
class DashboardFocusService @Inject constructor(
  private val stagePlanning: StagePlanningPort,
  private val projectManagement: ProjectManagementPort,
) : DashboardFocusPort {

  private var clock: Clock = Clock.systemDefaultZone()

  internal constructor(stagePlanning: StagePlanningPort, projectManagement: ProjectManagementPort, clock: Clock) : this(stagePlanning, projectManagement) {
    this.clock = clock
  }

  override fun getFocus(username: String, today: LocalDate): Either<DomainError, DashboardFocus?> {
    val overview = stagePlanning.getOverview(username, today).getOrElse { error ->
      return if (error == StagePlanningError.NO_RHYTHM) null.right() else error.left()
    }
    val projectsById = projectManagement.listProjects(username).getOrElse { return it.left() }.associateBy { it.id }
    val stage = overview.current.stage
    val projects = overview.current.plan?.entries.orEmpty()
      .mapNotNull { projectsById[it.projectId] }
      .sortedBy { it.name.lowercase() }
      .map { project ->
        val goals = project.goals.filter { !it.isDone || it.wasDoneWithin(stage) }.sortedWith(GOAL_ORDER).map(::goal)
        DashboardFocusProject(project.id.value, project.name, goals)
      }
    return DashboardFocus(DashboardFocusStage(stage.start, stage.lastDay), projects).right()
  }

  private fun ProjectGoal.wasDoneWithin(stage: Stage): Boolean = doneAt?.let { stage.contains(it.atZone(clock.zone).toLocalDate()) } ?: false

  private fun goal(goal: ProjectGoal) = DashboardFocusGoal(goal.id.value, goal.text, goal.dueDate, goal.isDone)

  private companion object {
    val GOAL_ORDER: Comparator<ProjectGoal> = compareBy({ it.isDone }, { it.dueDate ?: LocalDate.MAX })
  }
}
