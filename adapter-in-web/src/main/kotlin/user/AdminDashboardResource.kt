package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.annotation.security.RolesAllowed
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType

@Path("/ui")
@ApplicationScoped
@Suppress("Unused")
class AdminDashboardResource {

  @Inject
  private lateinit var userRepository: UserRepositoryPort

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @Path("/admin/dashboard")
  @RolesAllowed("ADMIN")
  @Produces(MediaType.TEXT_HTML)
  fun adminDashboard() = httpResponseMetrics.timed("page.dashboard.admin") {
    AdminTemplates.dashboard(userRepository.findAll().size)
  }
}
