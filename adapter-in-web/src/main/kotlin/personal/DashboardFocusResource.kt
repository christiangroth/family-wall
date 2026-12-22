package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.Either
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.ProjectError
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardFocusPort
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardPort
import de.chrgroth.familywall.domain.port.`in`.project.ProjectManagementPort
import io.quarkus.runtime.annotations.RegisterForReflection
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.GET
import jakarta.ws.rs.HeaderParam
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.time.LocalDate
import java.time.format.DateTimeParseException

@RegisterForReflection
data class FocusGoalTextRequest(val text: String? = null)

@RegisterForReflection
data class FocusGoalDoneRequest(val done: Boolean? = null)

/** [due] is an ISO date; null or blank removes the due date. */
@RegisterForReflection
data class FocusGoalDueRequest(val due: String? = null)

/** Successful changes answer with the whole, freshly loaded focus, so the dashboard can show the server state (including new ids). */
@RegisterForReflection
data class FocusResponse(val focus: DashboardFocusDto?)

@RegisterForReflection
data class FocusErrorResponse(val message: String)

/**
 * Quick capture in the dashboard's focus panel: complete and reopen goals, add goals, set due dates. Changes are only possible for the user's
 * own projects (others are reported as not found). Mutations must carry the `X-CSRF-Token` header; the [de.chrgroth.familywall.adapter.`in`.web.CsrfFilter]
 * validates its value, this resource rejects requests without it.
 */
@Path("/api/dashboard/focus")
@ApplicationScoped
@Authenticated
class DashboardFocusResource {
  @Inject
  lateinit var identity: SecurityIdentity

  @Inject
  lateinit var dashboard: DashboardPort

  @Inject
  lateinit var focus: DashboardFocusPort

  @Inject
  lateinit var projects: ProjectManagementPort

  @Inject
  lateinit var messages: PersonalMessages

  @Inject
  lateinit var metrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.APPLICATION_JSON)
  fun get(): Response = metrics.timed("rest.personal.dashboard-focus") { focusResponse() }

  @POST
  @Path("/projects/{projectId}/goals")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  fun addGoal(@HeaderParam(CSRF_HEADER) csrf: String?, @PathParam("projectId") projectId: String, request: FocusGoalTextRequest?): Response =
    metrics.timed("rest.personal.dashboard-focus-goal-add") {
      if (csrf.isNullOrBlank()) return@timed forbidden()
      projects.addGoal(username(), projectId, request?.text.orEmpty(), null).toResponse()
    }

  @PUT
  @Path("/projects/{projectId}/goals/{goalId}/status")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  fun setDone(
    @HeaderParam(CSRF_HEADER) csrf: String?,
    @PathParam("projectId") projectId: String,
    @PathParam("goalId") goalId: String,
    request: FocusGoalDoneRequest?,
  ): Response = metrics.timed("rest.personal.dashboard-focus-goal-status") {
    if (csrf.isNullOrBlank()) return@timed forbidden()
    val done = request?.done ?: return@timed badRequest(messages.unexpectedError())
    projects.setGoalStatus(username(), projectId, goalId, if (done) ProjectGoalStatus.DONE else ProjectGoalStatus.OPEN).toResponse()
  }

  @PUT
  @Path("/projects/{projectId}/goals/{goalId}/due")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  fun setDue(
    @HeaderParam(CSRF_HEADER) csrf: String?,
    @PathParam("projectId") projectId: String,
    @PathParam("goalId") goalId: String,
    request: FocusGoalDueRequest?,
  ): Response = metrics.timed("rest.personal.dashboard-focus-goal-due") {
    if (csrf.isNullOrBlank()) return@timed forbidden()
    val value = request?.due?.trim()
    val due = if (value.isNullOrEmpty()) null else parse(value) ?: return@timed badRequest(messages.goalInvalidDateError())
    projects.setGoalDueDate(username(), projectId, goalId, due).toResponse()
  }

  private fun username(): String = identity.principal.name

  private fun parse(value: String): LocalDate? = try {
    LocalDate.parse(value)
  } catch (_: DateTimeParseException) {
    null
  }

  private fun focusResponse(): Response = focus.getFocus(username(), dashboard.today()).fold(
    ifLeft = { Response.status(Response.Status.NOT_FOUND).entity(FocusErrorResponse(messages.userNotFoundError())).build() },
    ifRight = { Response.ok(FocusResponse(it?.let(DashboardDtoMapper::focus))).build() },
  )

  private fun Either<DomainError, *>.toResponse(): Response = fold(
    ifLeft = { error ->
      when (error) {
        ProjectError.BLANK_GOAL -> badRequest(messages.goalBlankError())
        ProjectError.INVALID_GOAL -> badRequest(messages.goalInvalidError())
        ProjectError.GOAL_NOT_FOUND -> notFound(messages.goalNotFoundError())
        ProjectError.PROJECT_NOT_FOUND -> notFound(messages.projectNotFoundError())
        ProjectError.USER_NOT_FOUND -> notFound(messages.userNotFoundError())
        else -> badRequest(messages.unexpectedError())
      }
    },
    ifRight = { focusResponse() },
  )

  private fun badRequest(message: String): Response = Response.status(Response.Status.BAD_REQUEST).entity(FocusErrorResponse(message)).build()

  private fun notFound(message: String): Response = Response.status(Response.Status.NOT_FOUND).entity(FocusErrorResponse(message)).build()

  private fun forbidden(): Response = Response.status(Response.Status.FORBIDDEN).entity(FocusErrorResponse(messages.unexpectedError())).build()

  private companion object {
    const val CSRF_HEADER = "X-CSRF-Token"
  }
}
