package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import io.quarkus.security.Authenticated
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response

/** Entry page of the personal area: everything that belongs to the user, independent of families. */
@Path("/ui/me")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class PersonalAreaResource {

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun overview(): Response = httpResponseMetrics.timed("page.personal.overview") {
    Response.ok(PersonalTemplates.overview()).build()
  }
}
