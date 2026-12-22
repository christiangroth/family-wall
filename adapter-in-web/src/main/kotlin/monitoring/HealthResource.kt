package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.domain.port.`in`.health.HealthPort
import io.quarkus.qute.TemplateInstance
import jakarta.annotation.security.RolesAllowed
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType

@Path("/health")
@ApplicationScoped
@Suppress("Unused")
class HealthResource {

  @Inject
  private lateinit var health: HealthPort

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @RolesAllowed("ADMIN", "MONITORING")
  @Produces(MediaType.TEXT_HTML)
  fun health(): TemplateInstance = httpResponseMetrics.timed("page.health.view") {
    Templates.health(health.getStats())
  }
}
