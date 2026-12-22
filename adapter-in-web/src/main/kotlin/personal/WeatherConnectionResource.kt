package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.weather.WeatherConnectionPort
import io.quarkus.runtime.annotations.RegisterForReflection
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
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response

@RegisterForReflection
data class WeatherLocationDto(
  val name: String,
  val latitude: Double,
  val longitude: Double,
  val country: String?,
  val admin1: String?,
  val timezone: String?,
)

private fun WeatherLocation.toDto(): WeatherLocationDto = WeatherLocationDto(
  name = name,
  latitude = latitude,
  longitude = longitude,
  country = country,
  admin1 = admin1,
  timezone = timezone,
)

@Path("/ui/me/connections/weather")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class WeatherConnectionResource {
  @Inject
  private lateinit var identity: SecurityIdentity

  @Inject
  private lateinit var weather: WeatherConnectionPort

  private val username get() = identity.principal.name

  @GET
  @Path("/search")
  @Produces(MediaType.APPLICATION_JSON)
  fun search(@QueryParam("q") query: String?): Response =
    weather.searchLocations(query.orEmpty()).fold(
      { Response.status(Response.Status.BAD_REQUEST).build() },
      { locations -> Response.ok(locations.map { it.toDto() }).build() },
    )

  @POST
  @Path("/location")
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun saveLocation(
    @FormParam("name") name: String?,
    @FormParam("latitude") latitude: String?,
    @FormParam("longitude") longitude: String?,
    @FormParam("country") country: String?,
    @FormParam("admin1") admin1: String?,
    @FormParam("timezone") timezone: String?,
  ): Response {
    val lat = latitude?.trim()?.toDoubleOrNull()
    val lon = longitude?.trim()?.toDoubleOrNull()
    if (lat == null || lon == null) {
      return Response.status(Response.Status.BAD_REQUEST).build()
    }
    val location = WeatherLocation(
      name = name.orEmpty(),
      latitude = lat,
      longitude = lon,
      country = country,
      admin1 = admin1,
      timezone = timezone,
    )
    return weather.saveLocation(username, location).fold(
      { Response.status(Response.Status.BAD_REQUEST).build() },
      { saved -> Response.ok(saved.toDto()).build() },
    )
  }

  @POST
  @Path("/clear")
  fun clearLocation(): Response =
    weather.clearLocation(username).fold(
      { Response.status(Response.Status.BAD_REQUEST).build() },
      { Response.noContent().build() },
    )
}
