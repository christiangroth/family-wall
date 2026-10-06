package de.chrgroth.familywall.adapter.`in`.web.calendar

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.adapter.`in`.web.ApiResult
import de.chrgroth.familywall.adapter.`in`.web.FamilyTemplates
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.family.toView
import de.chrgroth.familywall.adapter.`in`.web.i18n.CalendarMessages
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityFilter
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityMode
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarInput
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarManagementPort
import de.chrgroth.familywall.domain.port.`in`.family.FamilyManagementPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.BeanParam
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

@Path("/ui/{familyId}/calendars")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class CalendarResource {

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var calendarManagement: CalendarManagementPort

  @Inject
  private lateinit var familyManagement: FamilyManagementPort

  @Inject
  private lateinit var userRepository: UserRepositoryPort

  @Inject
  private lateinit var messages: CalendarMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  // -- HTML pages --------------------------------------------------------

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun calendars(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("page.calendar.calendars") {
    renderCalendars(familyId, fragment = false)
  }

  @GET
  @Path("/table")
  @Produces(MediaType.TEXT_HTML)
  fun calendarsTable(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("fragment.calendar.calendars-table") {
    renderCalendars(familyId, fragment = true)
  }

  // -- JSON mutation endpoints --------------------------------------------

  @PUT
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun addCalendar(
    @PathParam("familyId") familyId: String,
    @BeanParam form: CalendarForm,
  ): Response = httpResponseMetrics.timed("rest.calendar.calendar-add") {
    val username = securityIdentity.principal.name
    val input = buildInput(form).getOrElse { error ->
      return@timed Response.ok(ApiResult(false, errorMessage(error.code))).build()
    }
    calendarManagement.addCalendar(familyId, username, input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.calendarAddedMessage())).build() },
    )
  }

  @POST
  @Path("/{calendarId}")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun updateCalendar(
    @PathParam("familyId") familyId: String,
    @PathParam("calendarId") calendarId: String,
    @BeanParam form: CalendarForm,
  ): Response = httpResponseMetrics.timed("rest.calendar.calendar-update") {
    val username = securityIdentity.principal.name
    val input = buildInput(form).getOrElse { error ->
      return@timed Response.ok(ApiResult(false, errorMessage(error.code))).build()
    }
    calendarManagement.updateCalendar(familyId, username, calendarId, input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.calendarUpdatedMessage())).build() },
    )
  }

  @DELETE
  @Path("/{calendarId}")
  @Produces(MediaType.APPLICATION_JSON)
  fun deleteCalendar(@PathParam("familyId") familyId: String, @PathParam("calendarId") calendarId: String): Response = httpResponseMetrics.timed("rest.calendar.calendar-delete") {
    val username = securityIdentity.principal.name
    calendarManagement.deleteCalendar(familyId, username, calendarId).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.calendarDeletedMessage())).build() },
    )
  }

  // -- helpers -------------------------------------------------------------

  private fun buildInput(form: CalendarForm): Either<DomainError, CalendarInput> {
    val pattern = form.filterPattern.orEmpty().trim()
    val memberUsername = form.filterMemberUsername.orEmpty().trim()
    val filterRules = if (pattern.isNotEmpty() && memberUsername.isNotEmpty()) {
      val member = userRepository.findByUsername(Username(memberUsername))
        ?: return CalendarError.INVALID_MEMBER.left()
      listOf(CalendarFilterRule(pattern, member.id))
    } else {
      emptyList()
    }
    val visibilityFilters = patternLines(form.includePatterns).map { CalendarVisibilityFilter(it, CalendarVisibilityMode.INCLUDE) } +
      patternLines(form.excludePatterns).map { CalendarVisibilityFilter(it, CalendarVisibilityMode.EXCLUDE) }
    return CalendarInput(
      personalCalendarId = form.personalCalendarId?.takeIf { it.isNotBlank() },
      color = form.color.takeIf { form.colorOverride == "on" },
      visibilityFilters = visibilityFilters,
      filterRules = filterRules,
    ).right()
  }

  private fun patternLines(patterns: String?): List<String> = patterns.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }

  private fun renderCalendars(familyId: String, fragment: Boolean): Response {
    val username = securityIdentity.principal.name
    return familyManagement.getFamily(familyId, username).fold(
      ifLeft = { error -> Response.status(statusFor(error)).build() },
      ifRight = { family ->
        val familyView = family.toView(userRepository, username)
        val currentUserId = userRepository.findByUsername(Username(username))?.id
        val calendars = calendarManagement.listCalendars(familyId, username).getOrElse { emptyList() }.map { it.toView(userRepository, currentUserId) }
        val linkable = calendarManagement.listLinkableCalendars(familyId, username).getOrElse { emptyList() }.map { it.toLinkableView() }
        Response.ok(
          if (fragment) {
            FamilyTemplates.`calendars$calendars_table`(familyView, calendars, linkable)
          } else {
            FamilyTemplates.calendars(familyView, calendars, linkable)
          },
        ).build()
      },
    )
  }

  private fun statusFor(error: DomainError): Response.Status = when (error) {
    FamilyError.FAMILY_NOT_FOUND -> Response.Status.NOT_FOUND
    FamilyError.NOT_MEMBER, FamilyError.NOT_OWNER -> Response.Status.FORBIDDEN
    else -> Response.Status.BAD_REQUEST
  }

  private fun errorMessage(code: String): String = when (code) {
    CalendarError.CALENDAR_NOT_FOUND.code -> messages.calendarNotFoundError()
    CalendarError.NOT_MEMBER.code -> messages.notMemberError()
    CalendarError.BLANK_INPUT.code -> messages.blankInputError()
    CalendarError.FETCH_FAILED.code -> messages.fetchFailedError()
    CalendarError.INVALID_MEMBER.code -> messages.invalidMemberError()
    CalendarError.PERSONAL_CALENDAR_NOT_FOUND.code -> messages.personalCalendarNotFoundError()
    CalendarError.ALREADY_LINKED.code -> messages.alreadyLinkedError()
    CalendarError.NOT_SOURCE_OWNER.code -> messages.notSourceOwnerError()
    CalendarError.INVALID_COLOR.code -> messages.invalidColorError()
    CalendarError.INVALID_PATTERN.code -> messages.invalidPatternError()
    FamilyError.FAMILY_NOT_FOUND.code -> messages.familyNotFoundError()
    else -> messages.unexpectedError()
  }
}

class CalendarForm {
  @FormParam("personalCalendarId")
  var personalCalendarId: String? = null

  @FormParam("colorOverride")
  var colorOverride: String? = null

  @FormParam("color")
  var color: String? = null

  @FormParam("includePatterns")
  var includePatterns: String? = null

  @FormParam("excludePatterns")
  var excludePatterns: String? = null

  @FormParam("filterPattern")
  var filterPattern: String? = null

  @FormParam("filterMemberUsername")
  var filterMemberUsername: String? = null
}
