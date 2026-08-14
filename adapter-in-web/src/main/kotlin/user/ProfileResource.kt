package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.i18n.UserMessages
import de.chrgroth.familywall.domain.error.UserProfileError
import de.chrgroth.familywall.domain.port.`in`.user.UserProfileServicePort
import io.quarkus.qute.Location
import io.quarkus.qute.Template
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.FormParam
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.net.URI
import de.chrgroth.familywall.adapter.`in`.web.CsrfContext
import de.chrgroth.familywall.adapter.`in`.web.CsrfTokenService

@Path("/ui/profile")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class ProfileResource {

  @Inject
  @Location("ui/profile.html")
  private lateinit var profileTemplate: Template

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var userProfileService: UserProfileServicePort

  @Inject
  private lateinit var csrfTokenService: CsrfTokenService

  @Inject
  private lateinit var csrfContext: CsrfContext

  @Inject
  private lateinit var messages: UserMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun profile(): Any = httpResponseMetrics.timed("page.profile.view") { renderProfile() }

  @GET
  @Produces(MediaType.TEXT_HTML)
  @Path("/success")
  fun profileSuccess(@jakarta.ws.rs.QueryParam("msg") msg: String?): Any = httpResponseMetrics.timed("page.profile.success") {
    renderProfile(successMsg = msg?.let { successMessage(it) })
  }

  @GET
  @Produces(MediaType.TEXT_HTML)
  @Path("/error")
  fun profileError(@jakarta.ws.rs.QueryParam("error") error: String?): Any = httpResponseMetrics.timed("page.profile.error") {
    renderProfile(errorMsg = error?.let { errorMessage(it) })
  }

  @POST
  @Path("/username")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  fun changeUsername(
    @FormParam("newUsername") newUsername: String?,
    @FormParam("_csrf") csrf: String?,
  ): Response = httpResponseMetrics.timed("rest.profile.change-username") {
    if (!csrfTokenService.validate(csrfContext.nonce, csrf)) {
      return@timed Response.seeOther(URI.create("/ui/profile/error?error=csrf")).build()
    }
    val currentUsername = securityIdentity.principal.name
    if (newUsername.isNullOrBlank()) {
      return@timed Response.seeOther(URI.create("/ui/profile/error?error=${UserProfileError.BLANK_INPUT.code}")).build()
    }
    userProfileService.changeUsername(currentUsername, newUsername).fold(
      ifLeft = { error -> Response.seeOther(URI.create("/ui/profile/error?error=${error.code}")).build() },
      ifRight = { Response.seeOther(URI.create("/ui/profile/success?msg=username-changed")).build() },
    )
  }

  @POST
  @Path("/password")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  fun changePassword(
    @FormParam("currentPassword") currentPassword: String?,
    @FormParam("newPassword") newPassword: String?,
    @FormParam("confirmPassword") confirmPassword: String?,
    @FormParam("_csrf") csrf: String?,
  ): Response = httpResponseMetrics.timed("rest.profile.change-password") {
    if (!csrfTokenService.validate(csrfContext.nonce, csrf)) {
      return@timed Response.seeOther(URI.create("/ui/profile/error?error=csrf")).build()
    }
    val username = securityIdentity.principal.name
    if (currentPassword.isNullOrBlank() || newPassword.isNullOrBlank() || confirmPassword.isNullOrBlank()) {
      return@timed Response.seeOther(URI.create("/ui/profile/error?error=${UserProfileError.BLANK_INPUT.code}")).build()
    }
    if (newPassword != confirmPassword) {
      return@timed Response.seeOther(URI.create("/ui/profile/error?error=${UserProfileError.PASSWORDS_DO_NOT_MATCH.code}")).build()
    }
    userProfileService.changePassword(username, currentPassword, newPassword).fold(
      ifLeft = { error -> Response.seeOther(URI.create("/ui/profile/error?error=${error.code}")).build() },
      ifRight = { Response.seeOther(URI.create("/ui/profile/success?msg=password-changed")).build() },
    )
  }

  private fun successMessage(code: String): String = when (code) {
    "username-changed" -> messages.userUsernameChangedMessage()
    "password-changed" -> messages.userPasswordChangedMessage()
    else -> messages.userOperationCompletedMessage()
  }

  private fun errorMessage(code: String): String = when (code) {
    UserProfileError.USER_NOT_FOUND.code -> messages.userNotFoundError()
    UserProfileError.USERNAME_ALREADY_EXISTS.code -> messages.userUsernameAlreadyExistsError()
    UserProfileError.INVALID_CURRENT_PASSWORD.code -> messages.userInvalidCurrentPasswordError()
    UserProfileError.BLANK_INPUT.code -> messages.userBlankInputError()
    UserProfileError.PASSWORDS_DO_NOT_MATCH.code -> messages.userPasswordsDoNotMatchError()
    "csrf" -> messages.userSessionExpiredError()
    else -> messages.userUnexpectedError()
  }

  private fun renderProfile(successMsg: String? = null, errorMsg: String? = null): Any {
    val username = securityIdentity.principal.name
    return userProfileService.getProfile(username).fold(
      ifLeft = {
        profileTemplate
          .data("username", username)
          .data("createdAt", null)
          .data("lastLoginAt", null)
          .data("successMessage", successMsg)
          .data("errorMessage", errorMsg)
      },
      ifRight = { user ->
        profileTemplate
          .data("username", user.username.value)
          .data("createdAt", user.createdAt)
          .data("lastLoginAt", user.lastLoginAt)
          .data("successMessage", successMsg)
          .data("errorMessage", errorMsg)
      },
    )
  }
}
