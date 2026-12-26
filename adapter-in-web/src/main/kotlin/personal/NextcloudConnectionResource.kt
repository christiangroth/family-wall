package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.domain.model.nextcloud.CalendarRole
import de.chrgroth.familywall.domain.model.nextcloud.NewCalendarRole
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudConnectionPort
import de.chrgroth.familywall.domain.port.weather.WeatherConnectionPort
import de.chrgroth.familywall.domain.port.grafana.GrafanaConnectionPort
import de.chrgroth.familywall.domain.model.grafana.GrafanaSystem
import de.chrgroth.familywall.domain.model.grafana.GrafanaTemplate
import de.chrgroth.familywall.domain.model.grafana.SystemThresholds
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

@Path("/ui/me/connections")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class NextcloudConnectionResource {
  @Inject private lateinit var identity: SecurityIdentity
  @Inject private lateinit var service: NextcloudConnectionPort
  @Inject private lateinit var grafana: GrafanaConnectionPort
  @Inject private lateinit var weather: WeatherConnectionPort
  @Inject private lateinit var metrics: HttpResponseMetrics
  private val username get() = identity.principal.name

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun page(): Response = metrics.timed("page.personal.connections") {
    Response.ok(PersonalTemplates.connections(service.get(username).getOrElse { null }, grafana.get(username).getOrElse { emptyList() }, weather.getLocation(username).getOrElse { null })).build()
  }

  @POST
  @Path("/grafana/connect")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun connectGrafana(@FormParam("stackUrl") stackUrl: String?, @FormParam("token") token: String?) =
    grafana.connect(username, stackUrl.orEmpty(), token.orEmpty()).fold({ Response.status(400).build() }, { Response.ok(mapOf("ok" to true, "systems" to it.size)).build() })

  @POST
  @Path("/grafana/configure")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun configureGrafana(@FormParam("job") job: String?, @FormParam("name") name: String?, @FormParam("template") template: String?, @FormParam("visible") visible: String?,
    @FormParam("warningPercent") warningPercent: String?, @FormParam("criticalPercent") criticalPercent: String?, @FormParam("warningHours") warningHours: String?, @FormParam("criticalHours") criticalHours: String?) =
    grafana.configure(username, GrafanaSystem(job.orEmpty(), name.orEmpty(), runCatching { GrafanaTemplate.valueOf(template.orEmpty()) }.getOrDefault(GrafanaTemplate.GENERIC), visible == "true",
      SystemThresholds(warningPercent.toOptionalDouble(), criticalPercent.toOptionalDouble(), warningHours.toOptionalDouble(), criticalHours.toOptionalDouble())))
      .fold({ Response.status(400).build() }, { Response.ok(mapOf("ok" to true)).build() })

  private fun String?.toOptionalDouble(): Double? = this?.trim()?.takeIf { it.isNotEmpty() }?.toDoubleOrNull()

  @POST
  @Path("/grafana/disconnect")
  fun disconnectGrafana(): Response = grafana.disconnect(username).fold({ Response.status(400).build() }, { Response.noContent().build() })

  @POST
  @Path("/connect")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun connect(@FormParam("serverUrl") serverUrl: String?) = service.begin(username, serverUrl.orEmpty())
    .fold({ Response.status(400).entity(mapOf("error" to it.code)).build() }, { Response.ok(it).build() })

  @POST
  @Path("/poll")
  @Produces(MediaType.APPLICATION_JSON)
  fun poll() = service.poll(username).fold({ Response.status(400).build() }, { Response.ok(it).build() })

  @POST
  @Path("/discover")
  @Produces(MediaType.APPLICATION_JSON)
  fun discover() = service.discover(username).fold({ Response.status(400).build() }, { Response.ok(it).build() })

  @POST
  @Path("/role")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun role(@FormParam("key") key: String?, @FormParam("role") role: String?, @FormParam("alwaysPrivate") alwaysPrivate: String?) =
    service.setRole(username, key.orEmpty(), runCatching { CalendarRole.valueOf(role.orEmpty()) }.getOrDefault(CalendarRole.HIDDEN), alwaysPrivate == "true")
      .fold({ Response.status(400).build() }, { Response.ok(it).build() })

  @POST
  @Path("/default-role")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun defaultRole(@FormParam("role") role: String?) = service.setDefaultRole(username, runCatching { NewCalendarRole.valueOf(role.orEmpty()) }.getOrDefault(NewCalendarRole.SHOW))
    .fold({ Response.status(400).build() }, { Response.ok(it).build() })

  @POST
  @Path("/disconnect")
  fun disconnect(): Response = service.disconnect(username).fold({ Response.status(400).build() }, { Response.noContent().build() })
}
