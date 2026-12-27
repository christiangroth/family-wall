package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.device.DeviceView
import de.chrgroth.familywall.adapter.`in`.web.device.ViewPresetView
import de.chrgroth.familywall.adapter.`in`.web.device.WidgetOptionView
import de.chrgroth.familywall.adapter.`in`.web.personal.PlanPageView
import de.chrgroth.familywall.adapter.`in`.web.personal.PlanningView
import de.chrgroth.familywall.adapter.`in`.web.personal.ProjectGoalView
import de.chrgroth.familywall.adapter.`in`.web.personal.ProjectNodeView
import de.chrgroth.familywall.adapter.`in`.web.personal.ProjectOptionView
import de.chrgroth.familywall.adapter.`in`.web.personal.PushDeviceView
import de.chrgroth.familywall.adapter.`in`.web.personal.PushPageView
import de.chrgroth.familywall.adapter.`in`.web.personal.StageCardView
import de.chrgroth.familywall.adapter.`in`.web.personal.StageEntryView
import de.chrgroth.familywall.adapter.`in`.web.personal.StageGoalView
import de.chrgroth.familywall.adapter.`in`.web.personal.StageHistoryView
import de.chrgroth.familywall.adapter.`in`.web.personal.StagePlanningView
import de.chrgroth.familywall.adapter.`in`.web.personal.StageView
import de.chrgroth.familywall.adapter.`in`.web.personal.WeekdayOption
import de.chrgroth.familywall.domain.model.health.HealthStats
import de.chrgroth.familywall.domain.model.scheduler.CronjobStats
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudConnectionView
import de.chrgroth.familywall.domain.model.nextcloud.CalendarAssignment
import de.chrgroth.familywall.domain.model.nextcloud.DiscoveredCalendar
import de.chrgroth.familywall.domain.model.grafana.GrafanaSystem
import de.chrgroth.familywall.domain.model.grafana.SystemThresholds
import io.quarkus.qute.TemplateData

// Qute resolves properties like `stats.xyz` in templates via reflection (no @CheckedTemplate). Classes bound this
// way aren't reliably reachable by GraalVM's native-image analysis, which surfaces as "Property not found" only in
// native mode - this can hit plain constructor properties too, not just getter-only ones. @TemplateData generates a
// build-time ValueResolver instead of relying on runtime reflection, avoiding the issue entirely (in both JVM and
// native mode). Every class below is bound untyped to a template (directly or as part of another bound class's
// object graph, e.g. HealthStats' nested types) and needs to be listed here explicitly.
//
// Plain enum classes (UserRole, MongoViewerFieldType) are intentionally NOT listed here: they only ever
// reach templates as loop variables or through implicit `toString()`, which Qute's rendering resolves via a direct
// virtual call, not reflection - no registration needed. The one exception is explicit `.name` navigation (e.g.
// `field.fieldType.name`), which needs its own fix - see EnumTemplateExtensions.kt.
@TemplateData(target = HealthStats::class)
@TemplateData(target = PushPageView::class)
@TemplateData(target = PushDeviceView::class)
@TemplateData(target = CronjobStats::class)
@TemplateData(target = User::class)
@TemplateData(target = DisplaySettingsView::class)
@TemplateData(target = DisplayOptionView::class)
@TemplateData(target = NextcloudConnectionView::class)
@TemplateData(target = de.chrgroth.familywall.domain.model.nextcloud.NextcloudStatus::class)
@TemplateData(target = CalendarAssignment::class)
@TemplateData(target = DiscoveredCalendar::class)
@TemplateData(target = GrafanaSystem::class)
@TemplateData(target = SystemThresholds::class)
@TemplateData(target = de.chrgroth.familywall.domain.model.weather.WeatherLocation::class)
@TemplateData(target = ReleaseNotesGroupView::class)
@TemplateData(target = ProjectNodeView::class)
@TemplateData(target = ProjectGoalView::class)
@TemplateData(target = PlanningView::class)
@TemplateData(target = StageView::class)
@TemplateData(target = WeekdayOption::class)
@TemplateData(target = StagePlanningView::class)
@TemplateData(target = StageCardView::class)
@TemplateData(target = StageEntryView::class)
@TemplateData(target = StageGoalView::class)
@TemplateData(target = ProjectOptionView::class)
@TemplateData(target = StageHistoryView::class)
@TemplateData(target = PlanPageView::class)
@TemplateData(target = ViewPresetView::class)
@TemplateData(target = WidgetOptionView::class)
@TemplateData(target = DeviceView::class)
class QuteTemplateDataConfig
