package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.project.descendantIdsOf
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * One row of the flattened project tree (depth-first, siblings sorted by name). [excludedParentIds] are the project
 * itself and its descendants, which cannot become its new parent.
 */
data class ProjectNodeView(
  val id: String,
  val name: String,
  val path: String,
  val parentId: String,
  val depth: Int,
  val isArchived: Boolean,
  val subtreeSize: Int,
  val excludedParentIds: String,
  val goals: List<ProjectGoalView>,
  val openGoalCount: Int,
  val nextDueDate: String,
)

data class ProjectGoalView(
  val id: String,
  val text: String,
  val dueDate: String,
  val dueDateIso: String,
  val isDone: Boolean,
  val isOverdue: Boolean,
  val doneAt: String = "",
)

private val dateFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

// Open goals first (earliest due date first, undated last), done goals at the end.
private fun List<ProjectGoal>.toViews(today: LocalDate): List<ProjectGoalView> =
  sortedWith(compareBy<ProjectGoal>({ it.status == ProjectGoalStatus.DONE }, { it.dueDate ?: LocalDate.MAX })).map { goal ->
    ProjectGoalView(
      id = goal.id.value,
      text = goal.text,
      dueDate = goal.dueDate?.format(dateFormatter).orEmpty(),
      dueDateIso = goal.dueDate?.toString().orEmpty(),
      isDone = goal.status == ProjectGoalStatus.DONE,
      isOverdue = goal.status == ProjectGoalStatus.OPEN && goal.dueDate?.isBefore(today) == true,
      doneAt = goal.doneAt?.atZone(ZoneId.systemDefault())?.format(dateFormatter).orEmpty(),
    )
  }

private const val PATH_SEPARATOR = " › "

fun List<Project>.toTreeViews(today: LocalDate = LocalDate.now()): List<ProjectNodeView> {
  val childrenByParent = groupBy { it.parentId }.mapValues { (_, children) -> children.sortedBy { it.name.lowercase() } }
  val views = mutableListOf<ProjectNodeView>()

  fun visit(parentId: ProjectId?, depth: Int, parentPath: String) {
    childrenByParent[parentId].orEmpty().forEach { project ->
      val path = if (parentPath.isEmpty()) project.name else parentPath + PATH_SEPARATOR + project.name
      val descendants = descendantIdsOf(project.id)
      views += ProjectNodeView(
        id = project.id.value,
        name = project.name,
        path = path,
        parentId = project.parentId?.value.orEmpty(),
        depth = depth,
        isArchived = project.status == ProjectStatus.ARCHIVED,
        subtreeSize = descendants.size,
        excludedParentIds = (descendants + project.id).joinToString(",") { it.value },
        goals = project.goals.toViews(today),
        openGoalCount = project.goals.count { it.status == ProjectGoalStatus.OPEN },
        nextDueDate = project.goals.filter { it.status == ProjectGoalStatus.OPEN }.mapNotNull { it.dueDate }.minOrNull()?.format(dateFormatter).orEmpty(),
      )
      visit(project.id, depth + 1, path)
    }
  }

  visit(null, 0, "")
  return views
}
