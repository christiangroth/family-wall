package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.error.DashboardError
import de.chrgroth.familywall.domain.model.dashboard.DASHBOARD_MAX_DAYS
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
import java.time.format.DateTimeParseException

/** The personal dashboard page (start page after login). The page shell is rendered here, the content is loaded by `/dashboard/dashboard.js`. */
@Path("/ui/dashboard")
@ApplicationScoped
@Authenticated
class DashboardResource {
  @Inject
  lateinit var metrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun page(): Response = metrics.timed("page.personal.dashboard") {
    Response.ok(PersonalTemplates.dashboard()).build()
  }
}

/** Dashboard data in the shape of the mockup's `data.js`; `from` defaults to today, `to` to `from` plus four weeks. */
@Path("/api/dashboard")
@ApplicationScoped
@Authenticated
class DashboardApiResource {
  @Inject
  lateinit var identity: SecurityIdentity

  @Inject
  lateinit var dashboard: DashboardPort

  @Inject
  lateinit var messages: PersonalMessages

  @Inject
  lateinit var metrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.APPLICATION_JSON)
  fun get(@QueryParam("from") fromValue: String?, @QueryParam("to") toValue: String?): Response = metrics.timed("rest.personal.dashboard") {
    val badRequest = Response.status(Response.Status.BAD_REQUEST).build()
    val from = if (fromValue.isNullOrBlank()) dashboard.today() else parse(fromValue) ?: return@timed badRequest
    val to = if (toValue.isNullOrBlank()) from.plusDays(DASHBOARD_MAX_DAYS - 1L) else parse(toValue) ?: return@timed badRequest
    dashboard.getDashboard(identity.principal.name, from, to).fold(
      ifLeft = { error -> if (error == DashboardError.USER_NOT_FOUND) Response.status(Response.Status.NOT_FOUND).build() else badRequest },
      ifRight = { Response.ok(DashboardDtoMapper.map(it, labels())).build() },
    )
  }

  private fun parse(value: String): LocalDate? = try {
    LocalDate.parse(value)
  } catch (_: DateTimeParseException) {
    null
  }

  private fun labels() = DashboardLabels(
    today = messages.dashboardLabelToday(),
    tomorrow = messages.dashboardLabelTomorrow(),
    loadMethod = messages.dashboardLoadMethod(),
    weekdaysShort = messages.dashboardWeekdaysShort().split(','),
    weekdaysLong = messages.dashboardWeekdaysLong().split(','),
  )
}
