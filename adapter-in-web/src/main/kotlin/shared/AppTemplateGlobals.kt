package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.i18n.Language
import de.chrgroth.familywall.domain.model.user.UserRole
import io.quarkus.qute.EngineBuilder
import io.quarkus.security.identity.SecurityIdentity
import io.vertx.ext.web.RoutingContext
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import org.eclipse.microprofile.config.inject.ConfigProperty

@ApplicationScoped
@Suppress("Unused")
class AppTemplateGlobals {

  @field:ConfigProperty(name = "quarkus.application.version")
  lateinit var version: String

  @field:ConfigProperty(name = "quarkus.application.name")
  lateinit var appName: String

  @field:ConfigProperty(name = "grafana.cloud.stack-url", defaultValue = "")
  lateinit var grafanaCloudStackUrl: String

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var csrfContext: CsrfContext

  @Inject
  private lateinit var routingContext: RoutingContext

  fun onEngineBuilder(@Observes builder: EngineBuilder) {
    builder.addTemplateInstanceInitializer { instance ->
      instance.data("appBuildVersion", version)
      instance.data("appName", appName)
      instance.data("grafanaCloudStackUrl", grafanaCloudStackUrl)
      instance.data("csrfToken", csrfContext.token)
      val isAdmin = runCatching { securityIdentity.roles?.contains(UserRole.ADMIN.name) ?: false }.getOrDefault(false)
      instance.data("isAdmin", isAdmin)
      val isMonitoring = runCatching { securityIdentity.roles?.contains(UserRole.MONITORING.name) ?: false }.getOrDefault(false)
      instance.data("isMonitoring", isMonitoring)
      val language = currentLanguage(isMonitoring)
      instance.setLocale(language.locale)
      instance.data("currentLanguage", language.code)
    }
  }

  // The `xx` pseudo-locale is a QA aid restricted to MONITORING users: unlike the cookie-only toggle in the
  // reference implementations, an `xx` cookie from a non-monitoring request is ignored here rather than honored,
  // so the restriction holds even if the cookie was set while previously authenticated as a monitoring user.
  private fun currentLanguage(isMonitoring: Boolean): Language {
    val cookieValue = runCatching { routingContext.request().getCookie(Language.COOKIE_NAME)?.value }.getOrNull()
    val requested = Language.fromCode(cookieValue)
    return if (requested == Language.UNDERSCORE && !isMonitoring) Language.GERMAN else requested
  }
}
