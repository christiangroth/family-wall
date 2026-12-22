package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardPort
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.time.LocalDate

@Path("/ui/dashboard")
@ApplicationScoped
@Authenticated
class DashboardResource {
  @Inject lateinit var identity: SecurityIdentity
  @Inject lateinit var dashboard: DashboardPort
  @Inject lateinit var metrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun page(): Response = Response.ok(PersonalTemplates.dashboard()).build()

}

@Path("/api/dashboard")
@ApplicationScoped
@Authenticated
class DashboardApiResource {
  @Inject lateinit var identity: SecurityIdentity
  @Inject lateinit var dashboard: DashboardPort
  @Inject lateinit var metrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.APPLICATION_JSON)
  fun api(@QueryParam("from") fromValue: String?, @QueryParam("to") toValue: String?): Response = metrics.timed("rest.dashboard.read") {
    val from = fromValue?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val to = toValue?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    if (from == null || to == null) return@timed Response.status(400).build()
    val result = dashboard.getDashboard(identity.principal.name, from, to)
    if (result.isLeft()) Response.status(400).build() else Response.ok(result.getOrNull()).build()
  }
}
