package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.adapter.`in`.web.i18n.UserMessages
import de.chrgroth.familywall.domain.error.UserProfileError
import de.chrgroth.familywall.domain.model.user.DisplaySettings
import de.chrgroth.familywall.domain.port.`in`.user.UserProfileServicePort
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
  private lateinit var personalMessages: PersonalMessages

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

  @POST
  @Path("/display")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  fun changeDisplaySettings(
    @FormParam("tab") tabs: List<String>?,
    @FormParam("fontSize") fontSize: String?,
    @FormParam("_csrf") csrf: String?,
  ): Response = httpResponseMetrics.timed("rest.profile.change-display-settings") {
    if (!csrfTokenService.validate(csrfContext.nonce, csrf)) {
      return@timed Response.seeOther(URI.create("/ui/profile/error?error=csrf")).build()
    }
    val tabKeys = tabs.orEmpty()
    val visibleTabs = tabKeys.mapNotNull(::dashboardTabOf).toSet()
    val parsedFontSize = fontSize?.let(::fontSizeOf)
    if (parsedFontSize == null || visibleTabs.size != tabKeys.toSet().size) {
      return@timed Response.seeOther(URI.create("/ui/profile/error?error=${UserProfileError.INVALID_DISPLAY_SETTINGS.code}")).build()
    }
    userProfileService.changeDisplaySettings(securityIdentity.principal.name, visibleTabs, parsedFontSize).fold(
      ifLeft = { error -> Response.seeOther(URI.create("/ui/profile/error?error=${error.code}")).build() },
      ifRight = { Response.seeOther(URI.create("/ui/profile/success?msg=display-changed")).build() },
    )
  }

  private fun successMessage(code: String): String = when (code) {
    "username-changed" -> messages.userUsernameChangedMessage()
    "password-changed" -> messages.userPasswordChangedMessage()
    "display-changed" -> personalMessages.displaySettingsChangedMessage()
    else -> messages.userOperationCompletedMessage()
  }

  private fun errorMessage(code: String): String = when (code) {
    UserProfileError.USER_NOT_FOUND.code -> messages.userNotFoundError()
    UserProfileError.USERNAME_ALREADY_EXISTS.code -> messages.userUsernameAlreadyExistsError()
    UserProfileError.INVALID_CURRENT_PASSWORD.code -> messages.userInvalidCurrentPasswordError()
    UserProfileError.BLANK_INPUT.code -> messages.userBlankInputError()
    UserProfileError.PASSWORDS_DO_NOT_MATCH.code -> messages.userPasswordsDoNotMatchError()
    UserProfileError.NO_VISIBLE_TAB.code -> personalMessages.displayNoVisibleTabError()
    UserProfileError.INVALID_DISPLAY_SETTINGS.code -> personalMessages.displayInvalidSettingsError()
    "csrf" -> messages.userSessionExpiredError()
    else -> messages.userUnexpectedError()
  }

  private fun renderProfile(successMsg: String? = null, errorMsg: String? = null): Any {
    val username = securityIdentity.principal.name
    return userProfileService.getProfile(username).fold(
      ifLeft = {
        ProfileTemplates.profile(username, null, null, displaySettingsView(DisplaySettings.DEFAULT), successMsg, errorMsg, csrfContext.token)
      },
      ifRight = { user ->
        ProfileTemplates.profile(
          user.username.value,
          user.createdAt,
          user.lastLoginAt,
          displaySettingsView(user.displaySettings),
          successMsg,
          errorMsg,
          csrfContext.token,
        )
      },
    )
  }

  private fun displaySettingsView(settings: DisplaySettings) = DisplaySettingsView.of(settings, personalMessages)
}
