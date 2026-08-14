package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.i18n.UserMessages
import de.chrgroth.familywall.domain.error.LoginError
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.port.`in`.user.LoginServicePort
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import io.quarkus.qute.Location
import io.quarkus.qute.Template
import io.quarkus.security.identity.SecurityIdentity
import jakarta.annotation.security.PermitAll
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.FormParam
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.NewCookie
import jakarta.ws.rs.core.Response
import java.net.URI
import de.chrgroth.familywall.adapter.`in`.web.CsrfContext
import de.chrgroth.familywall.adapter.`in`.web.CsrfTokenService

@Path("/")
@ApplicationScoped
@Suppress("Unused")
class LoginResource {

  @Inject
  @Location("login.html")
  private lateinit var loginTemplate: Template

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var loginService: LoginServicePort

  @Inject
  private lateinit var tokenEncryption: TokenEncryptionPort

  @Inject
  private lateinit var csrfTokenService: CsrfTokenService

  @Inject
  private lateinit var csrfContext: CsrfContext

  @Inject
  private lateinit var messages: UserMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @PermitAll
  @Produces(MediaType.TEXT_HTML)
  fun index(@QueryParam("error") error: String?): Response = httpResponseMetrics.timed("page.user.login") {
    if (!securityIdentity.isAnonymous) {
      return@timed Response.temporaryRedirect(URI.create(dashboardUri(securityIdentity))).build()
    }
    Response.ok(loginTemplate.data("errorMessage", error?.let { errorMessage(it) })).build()
  }

  @POST
  @Path("/login")
  @PermitAll
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  fun login(
    @FormParam("username") username: String?,
    @FormParam("password") password: String?,
    @FormParam("_csrf") csrf: String?,
  ): Response = httpResponseMetrics.timed("rest.user.login-submit") {
    if (!csrfTokenService.validate(csrfContext.nonce, csrf)) {
      return@timed Response.seeOther(URI.create("/?error=csrf")).build()
    }
    if (username.isNullOrBlank() || password.isNullOrBlank()) {
      return@timed Response.seeOther(URI.create("/?error=${LoginError.INVALID_CREDENTIALS.code}")).build()
    }
    val result = loginService.login(username, password)
    result.fold(
      ifLeft = { Response.seeOther(URI.create("/?error=${LoginError.INVALID_CREDENTIALS.code}")).build() },
      ifRight = { user ->
        val encrypted = tokenEncryption.encrypt(CookieAuthMechanism.buildPayload(user.username.value)).getOrNull()
          ?: return@timed Response.seeOther(URI.create("/?error=session")).build()
        val cookie = NewCookie.Builder(CookieAuthMechanism.COOKIE_NAME)
          .value(encrypted)
          .path("/")
          .httpOnly(true)
          .maxAge(CookieAuthMechanism.COOKIE_MAX_AGE_SECONDS)
          .build()
        val redirectUri = when {
          user.roles.contains(UserRole.ADMIN) -> "/ui/admin/dashboard"
          else -> "/ui/dashboard"
        }
        Response.seeOther(URI.create(redirectUri))
          .cookie(cookie)
          .build()
      },
    )
  }

  @GET
  @Path("/logout")
  @PermitAll
  fun logout(): Response = httpResponseMetrics.timed("rest.user.logout") {
    val expiredCookie = NewCookie.Builder(CookieAuthMechanism.COOKIE_NAME)
      .value("")
      .path("/")
      .httpOnly(true)
      .maxAge(0)
      .build()
    Response.temporaryRedirect(URI.create("/"))
      .cookie(expiredCookie)
      .build()
  }

  private fun dashboardUri(identity: SecurityIdentity): String {
    val roles = identity.roles
    return when {
      roles.contains(UserRole.ADMIN.name) -> "/ui/admin/dashboard"
      else -> "/ui/dashboard"
    }
  }

  private fun errorMessage(code: String): String = when (code) {
    LoginError.INVALID_CREDENTIALS.code -> messages.userInvalidCredentialsError()
    "rate-limited" -> messages.userRateLimitedError()
    "csrf" -> messages.userSessionExpiredError()
    else -> messages.userUnexpectedError()
  }
}
