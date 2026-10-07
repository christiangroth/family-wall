package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.Either
import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.ApiResult
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.StagePlanningError
import de.chrgroth.familywall.domain.port.`in`.planning.StageCalendarPort
import de.chrgroth.familywall.domain.port.`in`.planning.StagePlanningPort
import de.chrgroth.familywall.domain.port.`in`.project.ProjectManagementPort
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.DELETE
import jakarta.ws.rs.FormParam
import jakarta.ws.rs.GET
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

@Path("/ui/me/stages")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class StageResource {

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var stagePlanning: StagePlanningPort

  @Inject
  private lateinit var projectManagement: ProjectManagementPort

  @Inject
  private lateinit var stageCalendar: StageCalendarPort

  @Inject
  private lateinit var messages: PersonalMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  // -- HTML pages --------------------------------------------------------

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun stages(): Response = httpResponseMetrics.timed("page.personal.stages") {
    Response.ok(PersonalTemplates.stages(stagePlanningView())).build()
  }

  @GET
  @Path("/board")
  @Produces(MediaType.TEXT_HTML)
  fun board(): Response = httpResponseMetrics.timed("fragment.personal.stage-board") {
    Response.ok(PersonalTemplates.`stages$stage_board`(stagePlanningView())).build()
  }

  /** Read-only calendar of a stage, fetched live from all personal sources on every request ("reload" simply requests it again). */
  @GET
  @Path("/calendar")
  @Produces(MediaType.TEXT_HTML)
  fun calendar(@QueryParam("start") start: String?): Response = httpResponseMetrics.timed("fragment.personal.stage-calendar") {
    val stageStart = try {
      LocalDate.parse(start.orEmpty())
    } catch (e: DateTimeParseException) {
      return@timed Response.ok(PersonalTemplates.`stage-calendar`(null, messages.stageNotEditableError())).build()
    }
    val today = LocalDate.now()
    stageCalendar.getStageCalendar(currentUsername(), stageStart, today, ZoneId.systemDefault()).fold(
      ifLeft = { error -> Response.ok(PersonalTemplates.`stage-calendar`(null, errorMessage(error.code))).build() },
      ifRight = { calendar -> Response.ok(PersonalTemplates.`stage-calendar`(calendar.toView(messages, today), null)).build() },
    )
  }

  // -- JSON mutation endpoints --------------------------------------------

  @PUT
  @Path("/{stageStart}/projects")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun addProject(@PathParam("stageStart") stageStart: String, @FormParam("projectId") projectId: String?): Response =
    httpResponseMetrics.timed("rest.personal.stage-project-add") {
      withStageStart(stageStart) { start ->
        stagePlanning.addProject(currentUsername(), start, projectId.orEmpty(), LocalDate.now()).toApiResponse(messages.stageProjectAddedMessage())
      }
    }

  @DELETE
  @Path("/{stageStart}/projects/{projectId}")
  @Produces(MediaType.APPLICATION_JSON)
  fun removeProject(@PathParam("stageStart") stageStart: String, @PathParam("projectId") projectId: String): Response =
    httpResponseMetrics.timed("rest.personal.stage-project-remove") {
      withStageStart(stageStart) { start ->
        stagePlanning.removeProject(currentUsername(), start, projectId, LocalDate.now()).toApiResponse(messages.stageProjectRemovedMessage())
      }
    }

  @PUT
  @Path("/{stageStart}/projects/{projectId}/goals")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun addGoal(@PathParam("stageStart") stageStart: String, @PathParam("projectId") projectId: String, @FormParam("text") text: String?): Response =
    httpResponseMetrics.timed("rest.personal.stage-goal-add") {
      withStageStart(stageStart) { start ->
        stagePlanning.addGoal(currentUsername(), start, projectId, text.orEmpty(), LocalDate.now()).toApiResponse(messages.goalAddedMessage())
      }
    }

  @DELETE
  @Path("/{stageStart}/projects/{projectId}/goals/{goalId}")
  @Produces(MediaType.APPLICATION_JSON)
  fun removeGoal(@PathParam("stageStart") stageStart: String, @PathParam("projectId") projectId: String, @PathParam("goalId") goalId: String): Response =
    httpResponseMetrics.timed("rest.personal.stage-goal-remove") {
      withStageStart(stageStart) { start ->
        stagePlanning.removeGoal(currentUsername(), start, projectId, goalId, LocalDate.now()).toApiResponse(messages.goalDeletedMessage())
      }
    }

  // -- helpers -------------------------------------------------------------

  private fun currentUsername(): String = securityIdentity.principal.name

  private fun stagePlanningView(): StagePlanningView {
    val overview = stagePlanning.getOverview(currentUsername(), LocalDate.now()).getOrElse { null }
    val projects = projectManagement.listProjects(currentUsername()).getOrElse { emptyList() }
    return overview.toStagePlanningView(projects)
  }

  private fun withStageStart(value: String, action: (LocalDate) -> Response): Response {
    val start = try {
      LocalDate.parse(value)
    } catch (e: DateTimeParseException) {
      return Response.ok(ApiResult(false, messages.stageNotEditableError())).build()
    }
    return action(start)
  }

  private fun Either<DomainError, *>.toApiResponse(successMessage: String): Response = fold(
    ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
    ifRight = { Response.ok(ApiResult(true, successMessage)).build() },
  )

  private fun errorMessage(code: String): String = when (code) {
    StagePlanningError.USER_NOT_FOUND.code -> messages.userNotFoundError()
    StagePlanningError.NO_RHYTHM.code -> messages.stageNoRhythmError()
    StagePlanningError.STAGE_NOT_EDITABLE.code -> messages.stageNotEditableError()
    StagePlanningError.PROJECT_NOT_FOUND.code -> messages.projectNotFoundError()
    StagePlanningError.PROJECT_ALREADY_PLANNED.code -> messages.stageProjectAlreadyPlannedError()
    StagePlanningError.PROJECT_NOT_PLANNED.code -> messages.stageProjectNotPlannedError()
    StagePlanningError.TOO_MANY_PROJECTS.code -> messages.stageTooManyProjectsError()
    StagePlanningError.TOO_MANY_GOALS.code -> messages.stageTooManyGoalsError()
    StagePlanningError.BLANK_GOAL.code -> messages.goalBlankError()
    StagePlanningError.INVALID_GOAL.code -> messages.goalInvalidError()
    StagePlanningError.GOAL_NOT_FOUND.code -> messages.goalNotFoundError()
    else -> messages.unexpectedError()
  }
}
