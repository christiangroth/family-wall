package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.adapter.`in`.web.displaySettingsOf
import de.chrgroth.familywall.adapter.`in`.web.key
import de.chrgroth.familywall.domain.port.`in`.user.UserProfileServicePort
import de.chrgroth.familywall.domain.port.`in`.planning.PlanningManagementPort
import de.chrgroth.familywall.domain.port.`in`.planning.StagePlanningPort
import de.chrgroth.familywall.domain.port.`in`.project.ProjectManagementPort
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.net.URI
import java.time.LocalDate

/** Everything structural of the own planning on one page: stages, project tree with goals, rhythm and rules. Reached via "Planen →" on the dashboard and in the menu of the dashboard header. */
data class PlanPageView(val stages: StagePlanningView, val projects: List<ProjectNodeView>, val rhythm: PlanningView) {
  val stageCards: List<StageCardView> get() = listOfNotNull(stages.current, stages.next)
}

/** The former separate pages for projects, stages and the rhythm lead here; their change endpoints stay where they are. */
val PLAN_PAGE_URI: URI = URI.create("/ui/me/planning")

@Path("/ui/me/planning")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class PlanPageResource {

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var projectManagement: ProjectManagementPort

  @Inject
  private lateinit var stagePlanning: StagePlanningPort

  @Inject
  private lateinit var planningManagement: PlanningManagementPort

  @Inject
  private lateinit var userProfile: UserProfileServicePort

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun page(): Response = httpResponseMetrics.timed("page.personal.plan") {
    Response.ok(PersonalTemplates.plan(view(), userProfile.displaySettingsOf(securityIdentity.principal.name).fontSize.key)).build()
  }

  /** The page content without the frame, reloaded by the page after every change. */
  @GET
  @Path("/body")
  @Produces(MediaType.TEXT_HTML)
  fun body(): Response = httpResponseMetrics.timed("fragment.personal.plan-body") {
    Response.ok(PersonalTemplates.`plan$plan_body`(view())).build()
  }

  private fun view(): PlanPageView {
    val username = securityIdentity.principal.name
    val today = LocalDate.now()
    val projects = projectManagement.listProjects(username).getOrElse { emptyList() }
    return PlanPageView(
      stages = stagePlanning.getOverview(username, today).getOrElse { null }.toStagePlanningView(projects),
      projects = projects.toTreeViews(today),
      rhythm = planningManagement.getOverview(username, today).getOrElse { null }.toPlanningView(),
    )
  }
}
