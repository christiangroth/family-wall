package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.Either
import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.ApiResult
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.ProjectError
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.port.`in`.project.ProjectManagementPort
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.DELETE
import jakarta.ws.rs.FormParam
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response

@Path("/ui/me/projects")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class ProjectResource {

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var projectManagement: ProjectManagementPort

  @Inject
  private lateinit var messages: PersonalMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  // -- HTML pages --------------------------------------------------------

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun projects(): Response = httpResponseMetrics.timed("page.personal.projects") {
    Response.ok(PersonalTemplates.projects(treeViews())).build()
  }

  @GET
  @Path("/tree")
  @Produces(MediaType.TEXT_HTML)
  fun projectTree(): Response = httpResponseMetrics.timed("fragment.personal.project-tree") {
    Response.ok(PersonalTemplates.`projects$project_tree`(treeViews())).build()
  }

  // -- JSON mutation endpoints --------------------------------------------

  @PUT
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun createProject(@FormParam("name") name: String?, @FormParam("parentId") parentId: String?): Response =
    httpResponseMetrics.timed("rest.personal.project-create") {
      projectManagement.createProject(currentUsername(), name.orEmpty(), parentId?.takeIf { it.isNotBlank() })
        .toApiResponse(messages.projectCreatedMessage())
    }

  @POST
  @Path("/{projectId}/name")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun renameProject(@PathParam("projectId") projectId: String, @FormParam("name") name: String?): Response =
    httpResponseMetrics.timed("rest.personal.project-rename") {
      projectManagement.renameProject(currentUsername(), projectId, name.orEmpty()).toApiResponse(messages.projectUpdatedMessage())
    }

  @POST
  @Path("/{projectId}/parent")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun moveProject(@PathParam("projectId") projectId: String, @FormParam("parentId") parentId: String?): Response =
    httpResponseMetrics.timed("rest.personal.project-move") {
      projectManagement.moveProject(currentUsername(), projectId, parentId?.takeIf { it.isNotBlank() }).toApiResponse(messages.projectMovedMessage())
    }

  @POST
  @Path("/{projectId}/status")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun setProjectStatus(@PathParam("projectId") projectId: String, @FormParam("status") status: String?): Response =
    httpResponseMetrics.timed("rest.personal.project-status") {
      val projectStatus = ProjectStatus.entries.find { it.name == status }
        ?: return@timed Response.ok(ApiResult(false, messages.unexpectedError())).build()
      projectManagement.setProjectStatus(currentUsername(), projectId, projectStatus).toApiResponse(
        if (projectStatus == ProjectStatus.ARCHIVED) messages.projectArchivedMessage() else messages.projectRestoredMessage(),
      )
    }

  @DELETE
  @Path("/{projectId}")
  @Produces(MediaType.APPLICATION_JSON)
  fun deleteProject(@PathParam("projectId") projectId: String): Response = httpResponseMetrics.timed("rest.personal.project-delete") {
    projectManagement.deleteProject(currentUsername(), projectId).toApiResponse(messages.projectDeletedMessage())
  }

  // -- helpers -------------------------------------------------------------

  private fun currentUsername(): String = securityIdentity.principal.name

  private fun treeViews(): List<ProjectNodeView> = projectManagement.listProjects(currentUsername()).getOrElse { emptyList() }.toTreeViews()

  private fun Either<DomainError, *>.toApiResponse(successMessage: String): Response = fold(
    ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
    ifRight = { Response.ok(ApiResult(true, successMessage)).build() },
  )

  private fun errorMessage(code: String): String = when (code) {
    ProjectError.PROJECT_NOT_FOUND.code -> messages.projectNotFoundError()
    ProjectError.USER_NOT_FOUND.code -> messages.userNotFoundError()
    ProjectError.BLANK_NAME.code -> messages.projectBlankNameError()
    ProjectError.INVALID_NAME.code -> messages.projectInvalidNameError()
    ProjectError.DUPLICATE_NAME.code -> messages.projectDuplicateNameError()
    ProjectError.INVALID_PARENT.code -> messages.projectInvalidParentError()
    else -> messages.unexpectedError()
  }
}
