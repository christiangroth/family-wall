package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.domain.port.`in`.planning.PlanningManagementPort
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.time.LocalDate

/** Entry page of the personal area: everything that belongs to the user, independent of families. */
@Path("/ui/me")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class PersonalAreaResource {

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var planningManagement: PlanningManagementPort

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun overview(): Response = httpResponseMetrics.timed("page.personal.overview") {
    val planning = planningManagement.getOverview(securityIdentity.principal.name, LocalDate.now()).getOrElse { null }.toPlanningView()
    Response.ok(PersonalTemplates.overview(planning)).build()
  }
}
