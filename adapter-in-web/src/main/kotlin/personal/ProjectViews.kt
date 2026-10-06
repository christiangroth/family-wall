package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.project.descendantIdsOf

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
)

private const val PATH_SEPARATOR = " › "

fun List<Project>.toTreeViews(): List<ProjectNodeView> {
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
      )
      visit(project.id, depth + 1, path)
    }
  }

  visit(null, 0, "")
  return views
}
