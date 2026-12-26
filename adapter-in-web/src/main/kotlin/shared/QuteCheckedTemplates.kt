package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.device.DeviceView
import de.chrgroth.familywall.adapter.`in`.web.device.ViewPresetView
import de.chrgroth.familywall.adapter.`in`.web.personal.PlanBackTarget
import de.chrgroth.familywall.adapter.`in`.web.personal.PlanPageView
import de.chrgroth.familywall.adapter.`in`.web.personal.PlanningView
import de.chrgroth.familywall.adapter.`in`.web.personal.PushPageView
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudConnectionView
import de.chrgroth.familywall.domain.model.grafana.GrafanaSystem
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.model.health.HealthStats
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserRole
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
  external fun docs(title: String, markdownContent: String): TemplateInstance

  @JvmStatic
  external fun device(): TemplateInstance

  @JvmStatic
  external fun error(statusCode: Int, errorType: String, errorMessage: String?, stackTrace: String?): TemplateInstance

  @JvmStatic
  external fun health(stats: HealthStats): TemplateInstance

  @JvmStatic
  external fun login(errorMessage: String?, csrfToken: String): TemplateInstance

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
  external fun dashboard(views: String, wall: Boolean): TemplateInstance

  @JvmStatic
  external fun devices(views: List<ViewPresetView>, devices: List<DeviceView>): TemplateInstance

  @JvmStatic
  external fun overview(planning: PlanningView): TemplateInstance

  @JvmStatic
  external fun plan(view: PlanPageView, back: PlanBackTarget): TemplateInstance

  @JvmStatic
  external fun `plan$plan_body`(view: PlanPageView): TemplateInstance

  @JvmStatic
  external fun connections(connection: NextcloudConnectionView?, grafanaSystems: List<GrafanaSystem>, weatherLocation: WeatherLocation?): TemplateInstance

  @JvmStatic
  external fun notifications(view: PushPageView): TemplateInstance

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
