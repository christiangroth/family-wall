package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.ApiResult
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.adapter.`in`.web.calendar.CalendarTestResult
import de.chrgroth.familywall.adapter.`in`.web.i18n.CalendarMessages
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.error.PersonalCalendarError
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarConnectionInput
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarInput
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarManagementPort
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

@Path("/ui/me/calendars")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class PersonalCalendarResource {

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var personalCalendarManagement: PersonalCalendarManagementPort

  @Inject
  private lateinit var messages: PersonalMessages

  @Inject
  private lateinit var calendarMessages: CalendarMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  // -- HTML pages --------------------------------------------------------

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun calendars(): Response = httpResponseMetrics.timed("page.personal.calendars") {
    val (calendars, taskLists) = listViewsByKind()
    Response.ok(PersonalTemplates.calendars(calendars, taskLists)).build()
  }

  @GET
  @Path("/table")
  @Produces(MediaType.TEXT_HTML)
  fun calendarsTable(): Response = httpResponseMetrics.timed("fragment.personal.calendars-table") {
    val (calendars, taskLists) = listViewsByKind()
    Response.ok(PersonalTemplates.`calendars$sources`(calendars, taskLists)).build()
  }

  // -- JSON mutation endpoints --------------------------------------------

  @PUT
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun addCalendar(
    @FormParam("name") name: String?,
    @FormParam("url") url: String?,
    @FormParam("color") color: String?,
    @FormParam("authUsername") authUsername: String?,
    @FormParam("authPassword") authPassword: String?,
    @FormParam("kind") kind: String?,
  ): Response = httpResponseMetrics.timed("rest.personal.calendar-add") {
    val input = PersonalCalendarInput(name.orEmpty(), url.orEmpty(), color.orEmpty(), authUsername, authPassword, kindOf(kind))
    personalCalendarManagement.addCalendar(currentUsername(), input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.personalCalendarAddedMessage())).build() },
    )
  }

  @POST
  @Path("/{calendarId}")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun updateCalendar(
    @PathParam("calendarId") calendarId: String,
    @FormParam("name") name: String?,
    @FormParam("url") url: String?,
    @FormParam("color") color: String?,
    @FormParam("authUsername") authUsername: String?,
    @FormParam("authPassword") authPassword: String?,
  ): Response = httpResponseMetrics.timed("rest.personal.calendar-update") {
    val input = PersonalCalendarInput(name.orEmpty(), url.orEmpty(), color.orEmpty(), authUsername, authPassword)
    personalCalendarManagement.updateCalendar(currentUsername(), calendarId, input).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.personalCalendarUpdatedMessage())).build() },
    )
  }

  @DELETE
  @Path("/{calendarId}")
  @Produces(MediaType.APPLICATION_JSON)
  fun deleteCalendar(@PathParam("calendarId") calendarId: String): Response = httpResponseMetrics.timed("rest.personal.calendar-delete") {
    personalCalendarManagement.deleteCalendar(currentUsername(), calendarId).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.personalCalendarDeletedMessage())).build() },
    )
  }

  @POST
  @Path("/test")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun testConnection(
    @FormParam("url") url: String?,
    @FormParam("authUsername") authUsername: String?,
    @FormParam("authPassword") authPassword: String?,
    @FormParam("calendarId") calendarId: String?,
    @FormParam("kind") kind: String?,
  ): Response = httpResponseMetrics.timed("rest.personal.calendar-connection-test") {
    val input = PersonalCalendarConnectionInput(url.orEmpty(), authUsername, authPassword, calendarId?.takeIf { it.isNotBlank() }, kindOf(kind))
    personalCalendarManagement.testConnection(currentUsername(), input).fold(
      ifLeft = { error -> Response.ok(CalendarTestResult(false, errorMessage(error.code))).build() },
      ifRight = { result -> Response.ok(result.toApiResult(messages, calendarMessages)).build() },
    )
  }

  // -- helpers -------------------------------------------------------------

  private fun currentUsername(): String = securityIdentity.principal.name

  // Unknown values fall back to a calendar: the form only ever sends the two enum names.
  private fun kindOf(kind: String?): PersonalCalendarKind = PersonalCalendarKind.entries.find { it.name == kind } ?: PersonalCalendarKind.EVENTS

  private fun listViewsByKind(): Pair<List<PersonalCalendarView>, List<PersonalCalendarView>> {
    val sources = personalCalendarManagement.listCalendars(currentUsername()).getOrElse { emptyList() }
    val (taskLists, calendars) = sources.partition { it.kind == PersonalCalendarKind.TASKS }
    return calendars.map { it.toView() } to taskLists.map { it.toView() }
  }

  private fun errorMessage(code: String): String = when (code) {
    PersonalCalendarError.CALENDAR_NOT_FOUND.code -> messages.personalCalendarNotFoundError()
    PersonalCalendarError.USER_NOT_FOUND.code -> messages.userNotFoundError()
    PersonalCalendarError.BLANK_INPUT.code -> messages.blankInputError()
    PersonalCalendarError.INVALID_URL.code -> messages.invalidUrlError()
    PersonalCalendarError.INVALID_COLOR.code -> messages.invalidColorError()
    CalendarError.FETCH_FAILED.code -> messages.fetchFailedError()
    else -> messages.unexpectedError()
  }
}
