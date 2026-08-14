package de.chrgroth.familywall.adapter.`in`.web.family

import de.chrgroth.familywall.adapter.`in`.web.ApiResult
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.calendar.CalendarSseAdapter
import de.chrgroth.familywall.adapter.`in`.web.calendar.dayOffset
import de.chrgroth.familywall.adapter.`in`.web.calendar.toView
import de.chrgroth.familywall.adapter.`in`.web.i18n.FamilyMessages
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarManagementPort
import de.chrgroth.familywall.domain.port.`in`.family.FamilyManagementPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.qute.Location
import io.quarkus.qute.Template
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import io.smallrye.mutiny.Multi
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
import java.net.URI
import org.jboss.resteasy.reactive.RestStreamElementType

@Path("/ui")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class FamilyResource {

  @Inject
  @Location("ui/family/overview.html")
  private lateinit var overviewTemplate: Template

  @Inject
  @Location("ui/family/dashboard.html")
  private lateinit var dashboardTemplate: Template

  @Inject
  @Location("ui/family/users.html")
  private lateinit var usersTemplate: Template

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var familyManagement: FamilyManagementPort

  @Inject
  private lateinit var calendarManagement: CalendarManagementPort

  @Inject
  private lateinit var calendarSseAdapter: CalendarSseAdapter

  @Inject
  private lateinit var userRepository: UserRepositoryPort

  @Inject
  private lateinit var messages: FamilyMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  // -- HTML pages --------------------------------------------------------

  @GET
  @Path("/dashboard")
  @Produces(MediaType.TEXT_HTML)
  fun overview(): Response = httpResponseMetrics.timed("page.family.overview") {
    val username = securityIdentity.principal.name
    val soleFamilyId = soleFamilyRedirectTarget(username)
    if (soleFamilyId != null) {
      return@timed Response.seeOther(URI.create("/ui/$soleFamilyId/dashboard")).build()
    }
    Response.ok(renderOverview()).build()
  }

  @GET
  @Path("/dashboard/families")
  @Produces(MediaType.TEXT_HTML)
  fun overviewFragment(): Any = httpResponseMetrics.timed("fragment.family.families") { renderOverview(fragment = true) }

  @GET
  @Path("/{familyId}/dashboard")
  @Produces(MediaType.TEXT_HTML)
  fun familyDashboard(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("page.family.dashboard") {
    renderFamilyDashboard(familyId, fragment = false)
  }

  @GET
  @Path("/{familyId}/dashboard/events")
  @Produces(MediaType.TEXT_HTML)
  fun familyDashboardEvents(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("fragment.family.dashboard-events") {
    renderFamilyDashboard(familyId, fragment = true)
  }

  // Not wrapped in httpResponseMetrics.timed: this is a long-lived SSE stream, not a bounded request/response.
  @GET
  @Path("/{familyId}/dashboard/events-stream")
  @Produces(MediaType.SERVER_SENT_EVENTS)
  @RestStreamElementType(MediaType.TEXT_PLAIN)
  fun familyDashboardEventsStream(@PathParam("familyId") familyId: String): Multi<String> {
    val username = securityIdentity.principal.name
    return familyManagement.getFamily(familyId, username).fold(
      ifLeft = { Multi.createFrom().empty() },
      ifRight = { calendarSseAdapter.stream(FamilyId(familyId)) },
    )
  }

  @GET
  @Path("/{familyId}/users")
  @Produces(MediaType.TEXT_HTML)
  fun users(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("page.family.users") {
    renderUsers(familyId, fragment = false)
  }

  @GET
  @Path("/{familyId}/users/table")
  @Produces(MediaType.TEXT_HTML)
  fun usersTable(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("fragment.family.users-table") {
    renderUsers(familyId, fragment = true)
  }

  // -- JSON mutation endpoints --------------------------------------------

  @PUT
  @Path("/families")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun createFamily(@FormParam("name") name: String?): Response = httpResponseMetrics.timed("rest.family.family-create") {
    val username = securityIdentity.principal.name
    familyManagement.createFamily(name.orEmpty(), username).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.familyCreatedMessage())).build() },
    )
  }

  @DELETE
  @Path("/families/{familyId}")
  @Produces(MediaType.APPLICATION_JSON)
  fun deleteFamily(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("rest.family.family-delete") {
    val username = securityIdentity.principal.name
    familyManagement.deleteFamily(familyId, username).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.familyDeletedMessage())).build() },
    )
  }

  @POST
  @Path("/families/{familyId}/leave")
  @Produces(MediaType.APPLICATION_JSON)
  fun leaveFamily(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("rest.family.family-leave") {
    val username = securityIdentity.principal.name
    familyManagement.leaveFamily(familyId, username).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.familyLeftMessage())).build() },
    )
  }

  @POST
  @Path("/families/{familyId}/members")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun inviteMember(@PathParam("familyId") familyId: String, @FormParam("username") inviteeUsername: String?): Response = httpResponseMetrics.timed("rest.family.member-invite") {
    val username = securityIdentity.principal.name
    familyManagement.inviteMember(familyId, username, inviteeUsername.orEmpty()).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.familyInvitationSentMessage())).build() },
    )
  }

  @DELETE
  @Path("/families/{familyId}/members/{username}")
  @Produces(MediaType.APPLICATION_JSON)
  fun removeMember(@PathParam("familyId") familyId: String, @PathParam("username") memberUsername: String): Response = httpResponseMetrics.timed("rest.family.member-remove") {
    val username = securityIdentity.principal.name
    familyManagement.removeMember(familyId, username, memberUsername).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.familyMemberRemovedMessage())).build() },
    )
  }

  @POST
  @Path("/families/{familyId}/emoji")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun setEmoji(@PathParam("familyId") familyId: String, @FormParam("emoji") emoji: String?): Response = httpResponseMetrics.timed("rest.family.emoji-set") {
    val username = securityIdentity.principal.name
    familyManagement.setMemberEmoji(familyId, username, emoji).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.familyEmojiSavedMessage())).build() },
    )
  }

  @POST
  @Path("/families/{familyId}/accept")
  @Produces(MediaType.APPLICATION_JSON)
  fun acceptInvitation(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("rest.family.invitation-accept") {
    val username = securityIdentity.principal.name
    familyManagement.acceptInvitation(familyId, username).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.familyInvitationAcceptedMessage())).build() },
    )
  }

  @POST
  @Path("/families/{familyId}/decline")
  @Produces(MediaType.APPLICATION_JSON)
  fun declineInvitation(@PathParam("familyId") familyId: String): Response = httpResponseMetrics.timed("rest.family.invitation-decline") {
    val username = securityIdentity.principal.name
    familyManagement.declineInvitation(familyId, username).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.familyInvitationDeclinedMessage())).build() },
    )
  }

  // -- helpers -------------------------------------------------------------

  private fun soleFamilyRedirectTarget(username: String): String? {
    val families = familyManagement.listFamilies(username)
    if (families.size != 1) return null
    if (familyManagement.listInvitations(username).isNotEmpty()) return null
    return families.first().id.value
  }

  private fun renderOverview(fragment: Boolean = false): Any {
    val username = securityIdentity.principal.name
    val families = familyManagement.listFamilies(username).map { it.toView(userRepository, username) }
    val invitations = familyManagement.listInvitations(username).map { it.toInvitationView(userRepository) }
    val template = if (fragment) overviewTemplate.getFragment("dashboard_body") else overviewTemplate
    return template
      .data("families", families)
      .data("invitations", invitations)
  }

  private fun renderFamilyDashboard(familyId: String, fragment: Boolean): Response {
    val username = securityIdentity.principal.name
    return familyManagement.getFamily(familyId, username).fold(
      ifLeft = { error -> Response.status(statusFor(error)).build() },
      ifRight = { family ->
        val view = family.toView(userRepository, username)
        val currentUserId = userRepository.findByUsername(Username(username))?.id ?: UserId("")
        val calendars = calendarManagement.listCalendars(familyId, username).fold({ emptyList() }, { it })
        val calendarColors = calendars.associate { it.id.value to it.color }
        val events = calendarManagement.getEvents(familyId, username, memberOnly = false).fold({ emptyList() }, { it })
          .filter { it.dayOffset() in 0..6 }
          .map { event -> event.toView(family, calendarColors[event.calendarId.value] ?: "#999999", currentUserId) }
        val template = if (fragment) dashboardTemplate.getFragment("events_list") else dashboardTemplate
        Response.ok(
          template
            .data("family", view)
            .data("events", events)
            .data("calendars", calendars.map { it.toView(userRepository) }),
        ).build()
      },
    )
  }

  private fun renderUsers(familyId: String, fragment: Boolean): Response {
    val username = securityIdentity.principal.name
    return familyManagement.getFamily(familyId, username).fold(
      ifLeft = { error -> Response.status(statusFor(error)).build() },
      ifRight = { family ->
        val view = family.toView(userRepository, username)
        val template = if (fragment) usersTemplate.getFragment("members_table") else usersTemplate
        Response.ok(
          template
            .data("family", view)
            .data("currentUsername", username),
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
    FamilyError.FAMILY_NOT_FOUND.code -> messages.familyNotFoundError()
    FamilyError.NOT_OWNER.code -> messages.familyNotOwnerError()
    FamilyError.USER_NOT_FOUND.code -> messages.familyUserNotFoundError()
    FamilyError.ALREADY_MEMBER.code -> messages.familyAlreadyMemberError()
    FamilyError.MEMBER_NOT_FOUND.code -> messages.familyMemberNotFoundError()
    FamilyError.CANNOT_REMOVE_OWNER.code -> messages.familyCannotRemoveOwnerError()
    FamilyError.BLANK_INPUT.code -> messages.familyBlankInputError()
    FamilyError.NOT_INVITED.code -> messages.familyNotInvitedError()
    FamilyError.OWNER_CANNOT_LEAVE.code -> messages.familyOwnerCannotLeaveError()
    FamilyError.NOT_MEMBER.code -> messages.familyNotMemberError()
    else -> messages.familyUnexpectedError()
  }
}
