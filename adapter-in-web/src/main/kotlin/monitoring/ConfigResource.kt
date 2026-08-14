package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.domain.port.out.config.ConfigurationInfoPort
import io.quarkus.qute.Location
import io.quarkus.qute.Template
import io.quarkus.qute.TemplateInstance
import jakarta.annotation.security.RolesAllowed
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType

@Path("/config")
@ApplicationScoped
@Suppress("Unused")
class ConfigResource {

  @Inject
  @Location("config.html")
  private lateinit var configTemplate: Template

  @Inject
  private lateinit var configurationInfo: ConfigurationInfoPort

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @RolesAllowed("ADMIN", "MONITORING")
  @Produces(MediaType.TEXT_HTML)
  fun config(): TemplateInstance = httpResponseMetrics.timed("page.config.view") {
    configTemplate.data("stats", configurationInfo.getConfigurationStats())
  }
}
