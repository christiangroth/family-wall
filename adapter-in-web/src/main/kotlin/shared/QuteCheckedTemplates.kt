package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.calendar.CalendarView
import de.chrgroth.familywall.adapter.`in`.web.calendar.EventView
import de.chrgroth.familywall.adapter.`in`.web.calendar.LinkableCalendarView
import de.chrgroth.familywall.adapter.`in`.web.family.FamilyView
import de.chrgroth.familywall.adapter.`in`.web.family.InvitationView
import de.chrgroth.familywall.adapter.`in`.web.personal.PersonalCalendarView
import de.chrgroth.familywall.adapter.`in`.web.personal.PlanningView
import de.chrgroth.familywall.adapter.`in`.web.personal.ProjectNodeView
import de.chrgroth.familywall.adapter.`in`.web.personal.StageCalendarView
import de.chrgroth.familywall.adapter.`in`.web.personal.StagePlanningView
import de.chrgroth.familywall.adapter.`in`.web.personal.WorkingDayView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanDetailView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanListView
import de.chrgroth.familywall.domain.model.config.ConfigurationStats
import de.chrgroth.familywall.domain.model.health.HealthStats
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.viewer.MongoViewerResult
import io.quarkus.qute.CheckedTemplate
import io.quarkus.qute.TemplateInstance
import java.time.Instant

// Type-safe template/fragment bindings, validated at build time by Qute. Method names must match the template file's
// base name (for a page) or "templateBaseName$fragmentId" (for a `{#fragment id="..."}` section), and are kept in a
// single top-level object per basePath (rather than nested per resource) so the default "flat" template lookup
// applies, matching the flat layout of src/main/resources/templates. Templates nested in a subdirectory need their
// own @CheckedTemplate class with a matching basePath, since basePath applies to the whole class.
@CheckedTemplate
object Templates {

  @JvmStatic
  external fun config(stats: ConfigurationStats): TemplateInstance

  @JvmStatic
  external fun docs(title: String, markdownContent: String): TemplateInstance

  @JvmStatic
  external fun error(statusCode: Int, errorType: String, errorMessage: String?, stackTrace: String?): TemplateInstance

  @JvmStatic
  external fun health(stats: HealthStats): TemplateInstance

  @JvmStatic
  external fun `health$snippet_cronjobs`(stats: HealthStats): TemplateInstance

  @JvmStatic
  external fun `health$snippet_mongodb_collections`(stats: HealthStats): TemplateInstance

  @JvmStatic
  external fun `health$snippet_mongodb_queries`(stats: HealthStats): TemplateInstance

  @JvmStatic
  external fun `health$snippet_http_responses`(stats: HealthStats): TemplateInstance

  @JvmStatic
  external fun login(errorMessage: String?, csrfToken: String): TemplateInstance

  @JvmStatic
  external fun logs(entries: List<UiLogEntry>, isGroupedView: Boolean, groups: List<UiLogGroup>): TemplateInstance

  @JvmStatic
  external fun `mongodb-viewer`(result: MongoViewerResult, pageSizes: List<Int>): TemplateInstance

  @JvmStatic
  external fun `release-notes`(groups: List<ReleaseNotesGroupView>): TemplateInstance
}

@CheckedTemplate(basePath = "ui")
object ProfileTemplates {

  @JvmStatic
  external fun profile(
    username: String,
    createdAt: Instant?,
    lastLoginAt: Instant?,
    successMessage: String?,
    errorMessage: String?,
    csrfToken: String,
  ): TemplateInstance
}

@CheckedTemplate(basePath = "ui/me")
object PersonalTemplates {

  @JvmStatic
  external fun overview(planning: PlanningView): TemplateInstance

  @JvmStatic
  external fun planning(planning: PlanningView): TemplateInstance

  @JvmStatic
  external fun `planning$stages`(planning: PlanningView): TemplateInstance

  @JvmStatic
  external fun stages(planning: StagePlanningView): TemplateInstance

  @JvmStatic
  external fun `working-hours`(days: List<WorkingDayView>): TemplateInstance

  @JvmStatic
  external fun `stage-calendar`(calendar: StageCalendarView?, errorMessage: String?): TemplateInstance

  @JvmStatic
  external fun `stages$stage_board`(planning: StagePlanningView): TemplateInstance

  @JvmStatic
  external fun projects(projects: List<ProjectNodeView>): TemplateInstance

  @JvmStatic
  external fun `projects$project_tree`(projects: List<ProjectNodeView>): TemplateInstance

  @JvmStatic
  external fun calendars(calendars: List<PersonalCalendarView>, taskLists: List<PersonalCalendarView>): TemplateInstance

  @JvmStatic
  external fun `calendars$sources`(calendars: List<PersonalCalendarView>, taskLists: List<PersonalCalendarView>): TemplateInstance
}

@CheckedTemplate(basePath = "ui/admin")
object AdminTemplates {

  @JvmStatic
  external fun dashboard(userCount: Int): TemplateInstance

  @JvmStatic
  external fun users(users: List<User>, allRoles: List<UserRole>): TemplateInstance

  @JvmStatic
  external fun `users$users_table`(users: List<User>, allRoles: List<UserRole>): TemplateInstance
}

@CheckedTemplate(basePath = "ui/family")
object FamilyTemplates {

  @JvmStatic
  external fun overview(families: List<FamilyView>, invitations: List<InvitationView>): TemplateInstance

  @JvmStatic
  external fun `overview$dashboard_body`(families: List<FamilyView>, invitations: List<InvitationView>): TemplateInstance

  @JvmStatic
  external fun dashboard(family: FamilyView, events: List<EventView>, calendars: List<CalendarView>): TemplateInstance

  @JvmStatic
  external fun `dashboard$events_list`(family: FamilyView, events: List<EventView>, calendars: List<CalendarView>): TemplateInstance

  @JvmStatic
  external fun users(family: FamilyView, currentUsername: String): TemplateInstance

  @JvmStatic
  external fun `users$members_table`(family: FamilyView, currentUsername: String): TemplateInstance

  @JvmStatic
  external fun calendars(family: FamilyView, calendars: List<CalendarView>, linkable: List<LinkableCalendarView>): TemplateInstance

  @JvmStatic
  external fun `calendars$calendars_table`(family: FamilyView, calendars: List<CalendarView>, linkable: List<LinkableCalendarView>): TemplateInstance

  @JvmStatic
  external fun plans(family: FamilyView, plans: List<FreestylePlanListView>): TemplateInstance

  @JvmStatic
  external fun `plans$plans_table`(family: FamilyView, plans: List<FreestylePlanListView>): TemplateInstance

  @JvmStatic
  external fun plan(family: FamilyView, plan: FreestylePlanDetailView): TemplateInstance

  @JvmStatic
  external fun `plan$plan_grid`(family: FamilyView, plan: FreestylePlanDetailView): TemplateInstance

  @JvmStatic
  external fun `plan$plan_evaluations`(plan: FreestylePlanDetailView): TemplateInstance
}
