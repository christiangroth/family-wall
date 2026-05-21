package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.domain.port.`in`.health.HealthPort
import io.quarkus.qute.Location
import io.quarkus.qute.Template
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
  @Location("health.html")
  private lateinit var healthTemplate: Template

  @Inject
  private lateinit var health: HealthPort

  @GET
  @RolesAllowed("ADMIN", "MONITORING")
  @Produces(MediaType.TEXT_HTML)
  fun health(): TemplateInstance = healthTemplate.data("stats", health.getStats())

  @GET
  @Path("/snippets/cronjobs")
  @RolesAllowed("ADMIN", "MONITORING")
  @Produces(MediaType.TEXT_HTML)
  fun snippetCronjobs(): TemplateInstance =
    healthTemplate.getFragment("snippet_cronjobs").data("stats", health.getStats())

  @GET
  @Path("/snippets/mongodb-collections")
  @RolesAllowed("ADMIN", "MONITORING")
  @Produces(MediaType.TEXT_HTML)
  fun snippetMongoDbCollections(): TemplateInstance =
    healthTemplate.getFragment("snippet_mongodb_collections").data("stats", health.getStats())

  @GET
  @Path("/snippets/mongodb-queries")
  @RolesAllowed("ADMIN", "MONITORING")
  @Produces(MediaType.TEXT_HTML)
  fun snippetMongoDbQueries(): TemplateInstance =
    healthTemplate.getFragment("snippet_mongodb_queries").data("stats", health.getStats())

  @GET
  @Path("/snippets/scripting")
  @RolesAllowed("ADMIN", "MONITORING")
  @Produces(MediaType.TEXT_HTML)
  fun snippetScripting(): TemplateInstance =
    healthTemplate.getFragment("snippet_scripting").data("stats", health.getStats())
}
