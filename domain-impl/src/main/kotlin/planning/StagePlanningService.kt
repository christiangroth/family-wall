package de.chrgroth.familywall.domain.planning

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.StagePlanningError
import de.chrgroth.familywall.domain.model.planning.PlannedStage
import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.planning.StageGoal
import de.chrgroth.familywall.domain.model.planning.StageGoalId
import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.planning.StagePlanEntry
import de.chrgroth.familywall.domain.model.planning.StagePlanningOverview
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.planning.StagePlanningPort
import de.chrgroth.familywall.domain.port.out.planning.PlanningRhythmRepositoryPort
import de.chrgroth.familywall.domain.port.out.planning.StagePlanRepositoryPort
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.time.LocalDate
import java.util.UUID

@ApplicationScoped
@Suppress("Unused")
class StagePlanningService(
  private val rhythmRepository: PlanningRhythmRepositoryPort,
  private val stagePlanRepository: StagePlanRepositoryPort,
  private val projectRepository: ProjectRepositoryPort,
  private val userRepository: UserRepositoryPort,
) : StagePlanningPort {

  /** Everything needed to work on the stages of one user at one day. */
  private data class Context(val user: User, val rhythm: PlanningRhythm, val plans: List<StagePlan>, val current: Stage, val next: Stage)

  override fun getOverview(username: String, today: LocalDate): Either<DomainError, StagePlanningOverview> {
    val context = context(username, today).getOrElse { return it.left() }
    return StagePlanningOverview(
      rules = context.rhythm.rules,
      current = PlannedStage(context.current, context.planFor(context.current), isEditable = true),
      next = PlannedStage(context.next, context.planFor(context.next), isEditable = true),
      past = context.plans.filter { !it.stage.endExclusive.isAfter(context.current.start) }.sortedByDescending { it.stage.start },
    ).right()
  }

  override fun addProject(username: String, stageStart: LocalDate, projectId: String, today: LocalDate): Either<DomainError, StagePlan> =
    changePlan(username, stageStart, today) { context, plan ->
      val project = projectRepository.findById(ProjectId(projectId))
        ?.takeIf { it.ownerId == context.user.id && it.status == ProjectStatus.ACTIVE }
        ?: return@changePlan StagePlanningError.PROJECT_NOT_FOUND.left()
      if (plan.entryFor(project.id) != null) {
        return@changePlan StagePlanningError.PROJECT_ALREADY_PLANNED.left()
      }
      val maxProjects = context.rhythm.rules.maxProjects
      if (maxProjects != null && plan.entries.size >= maxProjects) {
        return@changePlan StagePlanningError.TOO_MANY_PROJECTS.left()
      }
      plan.copy(entries = plan.entries + StagePlanEntry(project.id)).right()
    }

  override fun removeProject(username: String, stageStart: LocalDate, projectId: String, today: LocalDate): Either<DomainError, StagePlan> =
    changePlan(username, stageStart, today) { _, plan ->
      plan.entryFor(ProjectId(projectId)) ?: return@changePlan StagePlanningError.PROJECT_NOT_PLANNED.left()
      plan.copy(entries = plan.entries.filterNot { it.projectId.value == projectId }).right()
    }

  override fun addGoal(username: String, stageStart: LocalDate, projectId: String, text: String, today: LocalDate): Either<DomainError, StagePlan> =
    changePlan(username, stageStart, today) { context, plan ->
      val entry = plan.entryFor(ProjectId(projectId)) ?: return@changePlan StagePlanningError.PROJECT_NOT_PLANNED.left()
      val validText = validateGoalText(text).getOrElse { return@changePlan it.left() }
      val maxGoals = context.rhythm.rules.maxGoalsPerProject
      if (maxGoals != null && entry.goals.size >= maxGoals) {
        return@changePlan StagePlanningError.TOO_MANY_GOALS.left()
      }
      val updated = entry.copy(goals = entry.goals + StageGoal(StageGoalId(UUID.randomUUID().toString()), validText))
      plan.copy(entries = plan.entries.map { if (it.projectId == entry.projectId) updated else it }).right()
    }

  override fun removeGoal(username: String, stageStart: LocalDate, projectId: String, goalId: String, today: LocalDate): Either<DomainError, StagePlan> =
    changePlan(username, stageStart, today) { _, plan ->
      val entry = plan.entryFor(ProjectId(projectId)) ?: return@changePlan StagePlanningError.PROJECT_NOT_PLANNED.left()
      if (entry.goals.none { it.id.value == goalId }) {
        return@changePlan StagePlanningError.GOAL_NOT_FOUND.left()
      }
      val updated = entry.copy(goals = entry.goals.filterNot { it.id.value == goalId })
      plan.copy(entries = plan.entries.map { if (it.projectId == entry.projectId) updated else it }).right()
    }

  private fun changePlan(
    username: String,
    stageStart: LocalDate,
    today: LocalDate,
    change: (Context, StagePlan) -> Either<DomainError, StagePlan>,
  ): Either<DomainError, StagePlan> {
    val context = context(username, today).getOrElse { return it.left() }
    val stage = listOf(context.current, context.next).find { it.start == stageStart } ?: return StagePlanningError.STAGE_NOT_EDITABLE.left()
    val plan = context.planFor(stage) ?: StagePlan(ownerId = context.user.id, stage = stage)

    val changed = change(context, plan).getOrElse { return it.left() }
    stagePlanRepository.save(changed)
    logger.info { "Stage plan ${stage.start} of $username changed: ${changed.entries.size} projects" }
    return changed.right()
  }

  // Already planned stages keep their period, even when the rhythm changed afterwards; only unplanned stages follow the rhythm.
  private fun context(username: String, today: LocalDate): Either<DomainError, Context> {
    val user = userRepository.findByUsername(Username(username)) ?: return StagePlanningError.USER_NOT_FOUND.left()
    val rhythm = rhythmRepository.findByOwnerId(user.id) ?: return StagePlanningError.NO_RHYTHM.left()
    val plans = stagePlanRepository.findByOwnerId(user.id)
    val current = plans.find { it.stage.contains(today) }?.stage ?: rhythm.stageContaining(today)
    val next = plans.find { it.stage.start == current.endExclusive }?.stage ?: Stage(current.endExclusive, current.endExclusive.plusDays(rhythm.lengthInDays))
    return Context(user, rhythm, plans, current, next).right()
  }

  private fun Context.planFor(stage: Stage): StagePlan? = plans.find { it.stage.start == stage.start }

  private fun validateGoalText(text: String): Either<DomainError, String> {
    val trimmed = text.trim()
    return when {
      trimmed.isEmpty() -> StagePlanningError.BLANK_GOAL.left()
      trimmed.length > MAX_GOAL_LENGTH || trimmed.any { it == '\n' || it == '\r' } -> StagePlanningError.INVALID_GOAL.left()
      else -> trimmed.right()
    }
  }

  companion object : KLogging() {
    const val MAX_GOAL_LENGTH = 250
  }
}
