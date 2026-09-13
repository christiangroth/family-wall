package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.i18n.AdminMessages
import de.chrgroth.familywall.domain.error.UserAdminError
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.port.`in`.user.AdminUserManagementPort
import io.quarkus.qute.Location
import io.quarkus.qute.Template
import io.quarkus.runtime.annotations.RegisterForReflection
import io.quarkus.security.identity.SecurityIdentity
import jakarta.annotation.security.RolesAllowed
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

// Every JSON mutation endpoint across the app (admin/calendar/family/plan resources) returns this wrapped in a
// generic `Response`, not as the declared method return type - Quarkus's build-time Jackson scan (which registers
// reflection metadata for JSON bodies by statically inspecting resource method signatures) can't see through that to
// find ApiResult, so without explicit registration Jackson silently serializes it as an empty JSON object `{}` in
// native mode instead of throwing: the HTTP response is a normal 200 OK, but `ok`/`message` are both `undefined` on
// the client. JVM mode never hits this because its reflection isn't restricted to build-time-discovered classes.
@RegisterForReflection
data class ApiResult(val ok: Boolean, val message: String)

@Path("/ui/admin/users")
@ApplicationScoped
@RolesAllowed("ADMIN")
@Suppress("Unused")
class AdminUserManagementResource {

  @Inject
  @Location("ui/admin/users.html")
  private lateinit var usersTemplate: Template

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var adminUserManagement: AdminUserManagementPort

  @Inject
  private lateinit var messages: AdminMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun users(): Any = httpResponseMetrics.timed("page.admin.users") { renderUsers() }

  @GET
  @Path("/table")
  @Produces(MediaType.TEXT_HTML)
  fun usersTable(): Any = httpResponseMetrics.timed("fragment.admin.users-table") { renderUsersTable() }

  @PUT
  @Path("/{username}")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun createUser(
    @PathParam("username") username: String,
    @FormParam("password") password: String?,
  ): Response = httpResponseMetrics.timed("rest.admin.user-create") {
    if (password.isNullOrBlank()) {
      return@timed Response.ok(ApiResult(false, errorMessage(UserAdminError.BLANK_INPUT.code))).build()
    }
    val callingUsername = securityIdentity.principal.name
    adminUserManagement.createUser(username, password, callingUsername).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.adminUserCreatedSuccess())).build() },
    )
  }

  @POST
  @Path("/{username}/activation")
  @Produces(MediaType.APPLICATION_JSON)
  fun activateUser(@PathParam("username") username: String): Response = httpResponseMetrics.timed("rest.admin.user-activate") {
    adminUserManagement.activateUser(username).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.adminUserActivatedSuccess())).build() },
    )
  }

  @DELETE
  @Path("/{username}/activation")
  @Produces(MediaType.APPLICATION_JSON)
  fun deactivateUser(@PathParam("username") username: String): Response = httpResponseMetrics.timed("rest.admin.user-deactivate") {
    val callingUsername = securityIdentity.principal.name
    adminUserManagement.deactivateUser(username, callingUsername).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.adminUserDeactivatedSuccess())).build() },
    )
  }

  @POST
  @Path("/{username}/password")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun setPassword(
    @PathParam("username") username: String,
    @FormParam("newPassword") newPassword: String?,
  ): Response = httpResponseMetrics.timed("rest.admin.user-set-password") {
    if (newPassword.isNullOrBlank()) {
      return@timed Response.ok(ApiResult(false, errorMessage("password-blank"))).build()
    }
    adminUserManagement.setPassword(username, newPassword).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.adminPasswordSetSuccess())).build() },
    )
  }

  @POST
  @Path("/{username}/roles")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun setRoles(
    @PathParam("username") username: String,
    @FormParam("roles") roleNames: List<String>?,
  ): Response = httpResponseMetrics.timed("rest.admin.user-set-roles") {
    val roles = roleNames
      ?.mapNotNull { runCatching { UserRole.valueOf(it) }.getOrNull() }
      ?.toSet()
      ?: emptySet()
    val callingUsername = securityIdentity.principal.name
    adminUserManagement.setRoles(username, roles, callingUsername).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.adminRolesUpdatedSuccess())).build() },
    )
  }

  @DELETE
  @Path("/{username}")
  @Produces(MediaType.APPLICATION_JSON)
  fun deleteUser(@PathParam("username") username: String): Response = httpResponseMetrics.timed("rest.admin.user-delete") {
    val callingUsername = securityIdentity.principal.name
    adminUserManagement.deleteUser(username, callingUsername).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.adminUserDeletedSuccess())).build() },
    )
  }

  private fun renderUsers(): Any {
    val users = adminUserManagement.listUsers()
    return usersTemplate
      .data("users", users)
      .data("allRoles", UserRole.entries)
  }

  private fun renderUsersTable(): Any {
    val users = adminUserManagement.listUsers()
    return usersTemplate.getFragment("users_table")
      .data("users", users)
      .data("allRoles", UserRole.entries)
  }

  private fun errorMessage(code: String): String = when (code) {
    UserAdminError.USER_NOT_FOUND.code -> messages.adminUserNotFoundError()
    UserAdminError.USERNAME_ALREADY_EXISTS.code -> messages.adminUsernameAlreadyExistsError()
    UserAdminError.BLANK_INPUT.code -> messages.adminBlankInputError()
    UserAdminError.CANNOT_DEACTIVATE_SELF.code -> messages.adminCannotDeactivateSelfError()
    UserAdminError.CANNOT_DELETE_SELF.code -> messages.adminCannotDeleteSelfError()
    "password-blank" -> messages.adminPasswordBlankError()
    else -> messages.adminUnexpectedError()
  }
}
