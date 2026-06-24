package de.chrgroth.familywall.adapter.`in`.web.family

import io.quarkus.qute.Location
import io.quarkus.qute.Template
import jakarta.annotation.security.RolesAllowed
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType

/**
 * Click-through prototype for the Family Management and Calendar features described in
 * docs/features-first-version.md. Pages render static mock data only – there is intentionally
 * no domain logic, persistence or REST API behind them yet, this is for design exploration only.
 */
@Path("/ui")
@ApplicationScoped
@Suppress("Unused")
class FamilyPrototypeResource {

  @Inject
  @Location("ui/family/overview.html")
  private lateinit var overviewTemplate: Template

  @Inject
  @Location("ui/family/dashboard.html")
  private lateinit var dashboardTemplate: Template

  @Inject
  @Location("ui/family/users.html")
  private lateinit var usersTemplate: Template

  @Inject
  @Location("ui/family/calendars.html")
  private lateinit var calendarsTemplate: Template

  @GET
  @Path("/dashboard")
  @RolesAllowed("USER", "ADMIN")
  @Produces(MediaType.TEXT_HTML)
  fun overview(): Any = overviewTemplate
    .data("families", MockFamilyData.families)
    .data("invitations", MockFamilyData.invitations)

  @GET
  @Path("/{familyId}/dashboard")
  @RolesAllowed("USER", "ADMIN")
  @Produces(MediaType.TEXT_HTML)
  fun familyDashboard(@PathParam("familyId") familyId: String): Any {
    val family = MockFamilyData.familyById(familyId)
    return dashboardTemplate
      .data("family", family)
      .data("events", MockFamilyData.events)
      .data("calendars", MockFamilyData.calendarsFor(family.id))
  }

  @GET
  @Path("/{familyId}/users")
  @RolesAllowed("USER", "ADMIN")
  @Produces(MediaType.TEXT_HTML)
  fun users(@PathParam("familyId") familyId: String): Any =
    usersTemplate.data("family", MockFamilyData.familyById(familyId))

  @GET
  @Path("/{familyId}/calendars")
  @RolesAllowed("USER", "ADMIN")
  @Produces(MediaType.TEXT_HTML)
  fun calendars(@PathParam("familyId") familyId: String): Any {
    val family = MockFamilyData.familyById(familyId)
    return calendarsTemplate
      .data("family", family)
      .data("calendars", MockFamilyData.calendarsFor(family.id))
  }
}
