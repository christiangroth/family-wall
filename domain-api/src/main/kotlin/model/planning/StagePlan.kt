package de.chrgroth.familywall.domain.model.planning

import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.user.UserId

@JvmInline
value class StageGoalId(val value: String)

/** A single-line goal for one project within one stage. */
data class StageGoal(val id: StageGoalId, val text: String)

data class StagePlanEntry(val projectId: ProjectId, val goals: List<StageGoal> = emptyList())

/**
 * The user's focus for one [stage]: the selected projects (any hierarchy level) and optional stage goals per project.
 * The stage period is stored with the plan, so later rhythm changes do not move already planned stages.
 */
data class StagePlan(
  val ownerId: UserId,
  val stage: Stage,
  val entries: List<StagePlanEntry> = emptyList(),
) {
  fun entryFor(projectId: ProjectId): StagePlanEntry? = entries.find { it.projectId == projectId }
}

/** A stage together with its plan, if one was made. [isEditable] is true for the current and the next stage only. */
data class PlannedStage(val stage: Stage, val plan: StagePlan?, val isEditable: Boolean)

data class StagePlanningOverview(
  val rules: PlanningRules,
  val current: PlannedStage,
  val next: PlannedStage,
  val past: List<StagePlan>,
)
