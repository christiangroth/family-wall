package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.planning.PlannedStage
import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.planning.StagePlanEntry
import de.chrgroth.familywall.domain.model.planning.StagePlanningOverview
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectStatus

data class StageGoalView(val id: String, val text: String)

/** [goalSuggestions] are open goals of the project that are not yet stage goals, offered as templates. */
data class StageEntryView(
  val projectId: String,
  val path: String,
  val goals: List<StageGoalView>,
  val canAddGoal: Boolean,
  val goalSuggestions: List<String>,
)

data class ProjectOptionView(val id: String, val path: String)

data class StageCardView(
  val key: String,
  val stageStart: String,
  val stageLabel: String,
  val entries: List<StageEntryView>,
  val projectCountLabel: String,
  val canAddProject: Boolean,
  val availableProjects: List<ProjectOptionView>,
)

data class StageHistoryView(val stageLabel: String, val entries: List<StageEntryView>)

data class StagePlanningView(
  val isConfigured: Boolean,
  val current: StageCardView?,
  val next: StageCardView?,
  val past: List<StageHistoryView>,
)

private const val UNKNOWN_PROJECT_PATH = "?"

/** Builds the stage board from the planning overview; [projects] are all projects of the user, used for paths and suggestions. */
fun StagePlanningOverview?.toStagePlanningView(projects: List<Project>): StagePlanningView {
  if (this == null) {
    return StagePlanningView(isConfigured = false, current = null, next = null, past = emptyList())
  }
  val paths = projects.toTreeViews().associate { it.id to it.path }
  val projectsById = projects.associateBy { it.id.value }

  fun StagePlanEntry.toView(isEditable: Boolean): StageEntryView {
    val stageGoalTexts = goals.map { it.text }.toSet()
    val maxGoals = rules.maxGoalsPerProject
    return StageEntryView(
      projectId = projectId.value,
      path = paths[projectId.value] ?: UNKNOWN_PROJECT_PATH,
      goals = goals.map { StageGoalView(it.id.value, it.text) },
      canAddGoal = isEditable && (maxGoals == null || goals.size < maxGoals),
      goalSuggestions = projectsById[projectId.value]?.goals.orEmpty()
        .filter { it.status == ProjectGoalStatus.OPEN && it.text !in stageGoalTexts }
        .map { it.text },
    )
  }

  fun PlannedStage.toCard(key: String): StageCardView {
    val entries = plan?.entries.orEmpty()
    val plannedIds = entries.map { it.projectId.value }.toSet()
    val maxProjects = rules.maxProjects
    return StageCardView(
      key = key,
      stageStart = stage.start.toString(),
      stageLabel = stage.toView().label,
      entries = entries.map { it.toView(isEditable) }.sortedBy { it.path.lowercase() },
      projectCountLabel = if (maxProjects == null) entries.size.toString() else "${entries.size} / $maxProjects",
      canAddProject = isEditable && (maxProjects == null || entries.size < maxProjects),
      availableProjects = projects
        .filter { it.status == ProjectStatus.ACTIVE && it.id.value !in plannedIds }
        .map { ProjectOptionView(it.id.value, paths[it.id.value] ?: it.name) }
        .sortedBy { it.path.lowercase() },
    )
  }

  fun StagePlan.toHistory() = StageHistoryView(
    stageLabel = stage.toView().label,
    entries = entries.map { it.toView(isEditable = false) }.sortedBy { it.path.lowercase() },
  )

  return StagePlanningView(
    isConfigured = true,
    current = current.toCard("current"),
    next = next.toCard("next"),
    past = past.map { it.toHistory() },
  )
}
