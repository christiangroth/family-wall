package de.chrgroth.familywall.adapter.`in`.web.personal

import io.quarkus.security.Authenticated
import jakarta.enterprise.context.ApplicationScoped
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.core.Response
import java.net.URI

/**
 * The former settings overview. Its entries moved to the menu in the dashboard header, so old links and bookmarks are sent on to the dashboard.
 */
@Path("/ui/me")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class PersonalAreaResource {

  @GET
  fun overview(): Response = Response.seeOther(DASHBOARD_URI).build()

  private companion object {
    val DASHBOARD_URI: URI = URI.create("/ui/dashboard")
  }
}
