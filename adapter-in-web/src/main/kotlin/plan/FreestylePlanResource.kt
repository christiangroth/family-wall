package de.chrgroth.familywall.adapter.`in`.web.plan

import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.ApiResult
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.family.toView
import de.chrgroth.familywall.adapter.`in`.web.i18n.PlanMessages
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.error.FreestylePlanError
import de.chrgroth.familywall.domain.port.`in`.family.FamilyManagementPort
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationMatchType
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanEvaluationInput
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanEventInput
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanInput
import de.chrgroth.familywall.domain.port.`in`.plan.FreestylePlanManagementPort
import de.chrgroth.familywall.domain.port.`in`.plan.WeekInsertPosition
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.qute.Location
import io.quarkus.qute.Template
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
import java.time.DayOfWeek
import java.time.LocalTime

@Path("/ui/{familyId}/plans")
@ApplicationScoped
@Authenticated
@Suppress("Unused", "TooManyFunctions")
class FreestylePlanResource {

  @Inject
  @Location("ui/family/plans.html")
  private lateinit var plansTemplate: Template

  @Inject
  @Location("ui/family/plan.html")
  private lateinit var planTemplate: Template

  @Inject
  private lateinit var messages: PlanMessages

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var planManagement: FreestylePlanManagementPort

  @Inject
  private lateinit var familyManagement: FamilyManagementPort

  @Inject
  private lateinit var userRepository: UserRepositoryPort

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  // -- HTML pages --------------------------------------------------------

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun plans(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("page.plan.plans") { renderPlans(familyId, fragment = false) }

  @GET
  @Path("/table")
  @Produces(MediaType.TEXT_HTML)
  fun plansTable(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("fragment.plan.plans-table") { renderPlans(familyId, fragment = true) }

  @GET
  @Path("/{planId}")
  @Produces(MediaType.TEXT_HTML)
  fun plan(@PathParam("familyId") familyId: String, @PathParam("planId") planId: String): Response = httpResponseMetrics.timed("page.plan.plan") {
    renderPlan(familyId, planId, fragment = false)
  }

  @GET
  @Path("/{planId}/grid")
  @Produces(MediaType.TEXT_HTML)
  fun planGrid(@PathParam("familyId") familyId: String, @PathParam("planId") planId: String): Response = httpResponseMetrics.timed("fragment.plan.plan-grid") {
    renderPlan(familyId, planId, fragment = true)
  }

  @GET
  @Path("/{planId}/evaluations")
  @Produces(MediaType.TEXT_HTML)
  fun planEvaluations(@PathParam("familyId") familyId: String, @PathParam("planId") planId: String): Response = httpResponseMetrics.timed("fragment.plan.plan-evaluations") {
    renderPlanEvaluations(familyId, planId)
  }

  // -- JSON mutation endpoints --------------------------------------------

  @PUT
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun createPlan(
    @PathParam("familyId") familyId: String,
    @FormParam("name") name: String?,
    @FormParam("weekCount") weekCount: Int?,
    @FormParam("dailyStart") dailyStart: String?,
    @FormParam("dailyEnd") dailyEnd: String?,
    @FormParam("weekdays") weekdays: List<String>?,
  ): Response = httpResponseMetrics.timed("rest.plan.plan-create") {
    val username = securityIdentity.principal.name
    val input = buildPlanInput(name, weekCount, dailyStart, dailyEnd, weekdays)
    planManagement.createPlan(familyId, username, input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planCreatedMessage())).build() },
    )
  }

  @POST
  @Path("/{planId}")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun updatePlan(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @FormParam("name") name: String?,
    @FormParam("weekCount") weekCount: Int?,
    @FormParam("dailyStart") dailyStart: String?,
    @FormParam("dailyEnd") dailyEnd: String?,
    @FormParam("weekdays") weekdays: List<String>?,
  ): Response = httpResponseMetrics.timed("rest.plan.plan-update") {
    val username = securityIdentity.principal.name
    val input = buildPlanInput(name, weekCount, dailyStart, dailyEnd, weekdays)
    planManagement.updatePlan(familyId, username, planId, input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planUpdatedMessage())).build() },
    )
  }

  @DELETE
  @Path("/{planId}")
  @Produces(MediaType.APPLICATION_JSON)
  fun deletePlan(@PathParam("familyId") familyId: String, @PathParam("planId") planId: String): Response = httpResponseMetrics.timed("rest.plan.plan-delete") {
    val username = securityIdentity.principal.name
    planManagement.deletePlan(familyId, username, planId).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planDeletedMessage())).build() },
    )
  }

  @PUT
  @Path("/{planId}/events")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun addEvent(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @FormParam("weekIndex") weekIndex: Int?,
    @FormParam("dayOfWeek") dayOfWeek: String?,
    @FormParam("start") start: String?,
    @FormParam("end") end: String?,
    @FormParam("title") title: String?,
    @FormParam("color") color: String?,
    @FormParam("members") members: List<String>?,
  ): Response = httpResponseMetrics.timed("rest.plan.event-add") {
    val username = securityIdentity.principal.name
    val input = buildEventInput(weekIndex, dayOfWeek, start, end, title, color, members) ?: return@timed invalidEventSlotResult()
    planManagement.addEvent(familyId, username, planId, input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planEventAddedMessage())).build() },
    )
  }

  @POST
  @Path("/{planId}/events/{eventId}")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun updateEvent(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @PathParam("eventId") eventId: String,
    @FormParam("weekIndex") weekIndex: Int?,
    @FormParam("dayOfWeek") dayOfWeek: String?,
    @FormParam("start") start: String?,
    @FormParam("end") end: String?,
    @FormParam("title") title: String?,
    @FormParam("color") color: String?,
    @FormParam("members") members: List<String>?,
  ): Response = httpResponseMetrics.timed("rest.plan.event-update") {
    val username = securityIdentity.principal.name
    val input = buildEventInput(weekIndex, dayOfWeek, start, end, title, color, members) ?: return@timed invalidEventSlotResult()
    planManagement.updateEvent(familyId, username, planId, eventId, input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planEventUpdatedMessage())).build() },
    )
  }

  @DELETE
  @Path("/{planId}/events/{eventId}")
  @Produces(MediaType.APPLICATION_JSON)
  fun deleteEvent(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @PathParam("eventId") eventId: String,
  ): Response = httpResponseMetrics.timed("rest.plan.event-delete") {
    val username = securityIdentity.principal.name
    planManagement.deleteEvent(familyId, username, planId, eventId).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planEventDeletedMessage())).build() },
    )
  }

  @PUT
  @Path("/{planId}/weeks")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun insertWeek(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @FormParam("position") position: String?,
  ): Response = httpResponseMetrics.timed("rest.plan.week-insert") {
    val username = securityIdentity.principal.name
    val weekInsertPosition = position?.let { runCatching { WeekInsertPosition.valueOf(it) }.getOrNull() } ?: WeekInsertPosition.END
    planManagement.insertWeek(familyId, username, planId, weekInsertPosition).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planWeekInsertedMessage())).build() },
    )
  }

  @DELETE
  @Path("/{planId}/weeks/{weekIndex}/events")
  @Produces(MediaType.APPLICATION_JSON)
  fun clearWeek(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @PathParam("weekIndex") weekIndex: Int,
  ): Response = httpResponseMetrics.timed("rest.plan.week-clear") {
    val username = securityIdentity.principal.name
    planManagement.clearWeek(familyId, username, planId, weekIndex).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planWeekClearedMessage())).build() },
    )
  }

  @DELETE
  @Path("/{planId}/weeks/{weekIndex}/days/{dayOfWeek}/events")
  @Produces(MediaType.APPLICATION_JSON)
  fun clearDay(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @PathParam("weekIndex") weekIndex: Int,
    @PathParam("dayOfWeek") dayOfWeek: String,
  ): Response = httpResponseMetrics.timed("rest.plan.day-clear") {
    val username = securityIdentity.principal.name
    val day = runCatching { DayOfWeek.valueOf(dayOfWeek) }.getOrNull() ?: return@timed invalidEventSlotResult()
    planManagement.clearDay(familyId, username, planId, weekIndex, day).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planDayClearedMessage())).build() },
    )
  }

  @PUT
  @Path("/{planId}/weeks/{weekIndex}/days/{dayOfWeek}/copy")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun copyDay(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @PathParam("weekIndex") weekIndex: Int,
    @PathParam("dayOfWeek") dayOfWeek: String,
    @FormParam("targetWeekIndex") targetWeekIndex: Int?,
  ): Response = httpResponseMetrics.timed("rest.plan.day-copy") {
    val username = securityIdentity.principal.name
    val day = runCatching { DayOfWeek.valueOf(dayOfWeek) }.getOrNull() ?: return@timed invalidEventSlotResult()
    planManagement.copyDay(familyId, username, planId, weekIndex, day, targetWeekIndex ?: -1).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planDayCopiedMessage())).build() },
    )
  }

  @PUT
  @Path("/{planId}/evaluations")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun addEvaluation(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @FormParam("label") label: String?,
    @FormParam("matchType") matchType: String?,
    @FormParam("matchValue") matchValue: String?,
  ): Response = httpResponseMetrics.timed("rest.plan.evaluation-add") {
    val username = securityIdentity.principal.name
    val input = buildEvaluationInput(label, matchType, matchValue) ?: return@timed invalidEvaluationMatchTypeResult()
    planManagement.addEvaluation(familyId, username, planId, input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planEvaluationAddedMessage())).build() },
    )
  }

  @POST
  @Path("/{planId}/evaluations/{evaluationId}")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun updateEvaluation(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @PathParam("evaluationId") evaluationId: String,
    @FormParam("label") label: String?,
    @FormParam("matchType") matchType: String?,
    @FormParam("matchValue") matchValue: String?,
  ): Response = httpResponseMetrics.timed("rest.plan.evaluation-update") {
    val username = securityIdentity.principal.name
    val input = buildEvaluationInput(label, matchType, matchValue) ?: return@timed invalidEvaluationMatchTypeResult()
    planManagement.updateEvaluation(familyId, username, planId, evaluationId, input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planEvaluationUpdatedMessage())).build() },
    )
  }

  @DELETE
  @Path("/{planId}/evaluations/{evaluationId}")
  @Produces(MediaType.APPLICATION_JSON)
  fun removeEvaluation(
    @PathParam("familyId") familyId: String,
    @PathParam("planId") planId: String,
    @PathParam("evaluationId") evaluationId: String,
  ): Response = httpResponseMetrics.timed("rest.plan.evaluation-remove") {
    val username = securityIdentity.principal.name
    planManagement.removeEvaluation(familyId, username, planId, evaluationId).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planEvaluationRemovedMessage())).build() },
    )
  }

  // -- helpers -------------------------------------------------------------

  private fun buildPlanInput(name: String?, weekCount: Int?, dailyStart: String?, dailyEnd: String?, weekdays: List<String>?): FreestylePlanInput =
    FreestylePlanInput(
      name = name.orEmpty(),
      weekCount = weekCount ?: 0,
      dailyStart = parseTime(dailyStart, LocalTime.of(8, 0)),
      dailyEnd = parseTime(dailyEnd, LocalTime.of(20, 0)),
      weekdays = weekdays.orEmpty().mapNotNull { runCatching { DayOfWeek.valueOf(it) }.getOrNull() },
    )

  private fun buildEventInput(
    weekIndex: Int?,
    dayOfWeek: String?,
    start: String?,
    end: String?,
    title: String?,
    color: String?,
    members: List<String>?,
  ): FreestylePlanEventInput? {
    val day = dayOfWeek?.let { runCatching { DayOfWeek.valueOf(it) }.getOrNull() } ?: return null
    return FreestylePlanEventInput(
      weekIndex = weekIndex ?: 0,
      dayOfWeek = day,
      start = parseTime(start, LocalTime.MIDNIGHT),
      end = parseTime(end, LocalTime.MIDNIGHT),
      title = title.orEmpty(),
      color = color.orEmpty(),
      memberUsernames = members.orEmpty(),
    )
  }

  private fun invalidEventSlotResult(): Response = Response.ok(ApiResult(false, errorMessage(FreestylePlanError.INVALID_EVENT_SLOT.code))).build()

  private fun buildEvaluationInput(label: String?, matchType: String?, matchValue: String?): FreestylePlanEvaluationInput? {
    val type = matchType?.let { runCatching { FreestylePlanEvaluationMatchType.valueOf(it) }.getOrNull() } ?: return null
    return FreestylePlanEvaluationInput(label = label.orEmpty(), matchType = type, matchValue = matchValue.orEmpty())
  }

  private fun invalidEvaluationMatchTypeResult(): Response = Response.ok(ApiResult(false, errorMessage(FreestylePlanError.BLANK_INPUT.code))).build()

  private fun renderPlans(familyId: String, fragment: Boolean): Response {
    val username = securityIdentity.principal.name
    return familyManagement.getFamily(familyId, username).fold(
      ifLeft = { error -> Response.status(statusFor(error)).build() },
      ifRight = { family ->
        val familyView = family.toView(userRepository, username)
        val plans = planManagement.listPlans(familyId, username).getOrElse { emptyList() }.map { it.toListView() }
        val template = if (fragment) plansTemplate.getFragment("plans_table") else plansTemplate
        Response.ok(
          template
            .data("family", familyView)
            .data("plans", plans),
        ).build()
      },
    )
  }

  private fun renderPlan(familyId: String, planId: String, fragment: Boolean): Response {
    val username = securityIdentity.principal.name
    return familyManagement.getFamily(familyId, username).fold(
      ifLeft = { error -> Response.status(statusFor(error)).build() },
      ifRight = { family ->
        planManagement.getPlan(familyId, username, planId).fold(
          ifLeft = { error -> Response.status(statusFor(error)).build() },
          ifRight = { plan ->
            val familyView = family.toView(userRepository, username)
            val detail = plan.toDetailView(family, userRepository, messages)
            val template = if (fragment) planTemplate.getFragment("plan_grid") else planTemplate
            Response.ok(
              template
                .data("family", familyView)
                .data("plan", detail),
            ).build()
          },
        )
      },
    )
  }

  private fun renderPlanEvaluations(familyId: String, planId: String): Response {
    val username = securityIdentity.principal.name
    return familyManagement.getFamily(familyId, username).fold(
      ifLeft = { error -> Response.status(statusFor(error)).build() },
      ifRight = { family ->
        planManagement.getPlan(familyId, username, planId).fold(
          ifLeft = { error -> Response.status(statusFor(error)).build() },
          ifRight = { plan ->
            Response.ok(
              planTemplate.getFragment("plan_evaluations")
                .data("plan", plan.toDetailView(family, userRepository, messages)),
            ).build()
          },
        )
      },
    )
  }

  private fun statusFor(error: DomainError): Response.Status = when (error) {
    FamilyError.FAMILY_NOT_FOUND, FreestylePlanError.PLAN_NOT_FOUND -> Response.Status.NOT_FOUND
    FamilyError.NOT_MEMBER, FamilyError.NOT_OWNER, FreestylePlanError.NOT_MEMBER -> Response.Status.FORBIDDEN
    else -> Response.Status.BAD_REQUEST
  }

  private fun errorMessage(code: String): String = when (code) {
    FreestylePlanError.PLAN_NOT_FOUND.code -> messages.planNotFoundError()
    FreestylePlanError.NOT_MEMBER.code -> messages.planNotMemberError()
    FreestylePlanError.BLANK_INPUT.code -> messages.planBlankInputError()
    FreestylePlanError.INVALID_WEEK_COUNT.code -> messages.planInvalidWeekCountError()
    FreestylePlanError.INVALID_TIME_RANGE.code -> messages.planInvalidTimeRangeError()
    FreestylePlanError.INVALID_WEEKDAYS.code -> messages.planInvalidWeekdaysError()
    FreestylePlanError.EVENT_NOT_FOUND.code -> messages.planEventNotFoundError()
    FreestylePlanError.INVALID_MEMBER.code -> messages.planInvalidMemberError()
    FreestylePlanError.INVALID_EVENT_SLOT.code -> messages.planInvalidEventSlotError()
    FreestylePlanError.INVALID_TIME_GRANULARITY.code -> messages.planInvalidTimeGranularityError()
    FreestylePlanError.EVALUATION_NOT_FOUND.code -> messages.planEvaluationNotFoundError()
    FreestylePlanError.INVALID_EVALUATION_REGEX.code -> messages.planInvalidEvaluationRegexError()
    FamilyError.FAMILY_NOT_FOUND.code -> messages.planFamilyNotFoundError()
    else -> messages.planUnexpectedError()
  }
}
