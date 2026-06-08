package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.domain.model.user.UserRole
import io.quarkus.qute.EngineBuilder
import io.quarkus.security.identity.SecurityIdentity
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

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var csrfContext: CsrfContext

  fun onEngineBuilder(@Observes builder: EngineBuilder) {
    builder.addTemplateInstanceInitializer { instance ->
      instance.data("appBuildVersion", version)
      instance.data("appName", appName)
      instance.data("csrfToken", csrfContext.token)
      val isAdmin = runCatching { securityIdentity.roles?.contains(UserRole.ADMIN.name) ?: false }.getOrDefault(false)
      instance.data("isAdmin", isAdmin)
      val isMonitoring = runCatching { securityIdentity.roles?.contains(UserRole.MONITORING.name) ?: false }.getOrDefault(false)
      instance.data("isMonitoring", isMonitoring)
    }
  }
}
