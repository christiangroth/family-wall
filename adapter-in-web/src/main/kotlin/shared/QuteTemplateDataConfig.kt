package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.calendar.CalendarView
import de.chrgroth.familywall.adapter.`in`.web.calendar.EventView
import de.chrgroth.familywall.adapter.`in`.web.family.FamilyMemberView
import de.chrgroth.familywall.adapter.`in`.web.family.FamilyView
import de.chrgroth.familywall.adapter.`in`.web.family.InvitationView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanDayOptionView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanDayView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanDetailView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanEvaluationView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanEventView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanHourMarkView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanListView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanWeekOptionView
import de.chrgroth.familywall.adapter.`in`.web.plan.FreestylePlanWeekView
import de.chrgroth.familywall.domain.model.config.ConfigEntry
import de.chrgroth.familywall.domain.model.config.ConfigurationStats
import de.chrgroth.familywall.domain.model.health.HealthStats
import de.chrgroth.familywall.domain.model.mongoviewer.MongoCollectionStats
import de.chrgroth.familywall.domain.model.mongoviewer.MongoQueryStats
import de.chrgroth.familywall.domain.model.scheduler.CronjobStats
import de.chrgroth.familywall.domain.model.scripting.ScriptExecutionStats
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.viewer.MongoViewerField
import de.chrgroth.familywall.domain.model.viewer.MongoViewerResult
import de.chrgroth.familywall.domain.model.webmetrics.HttpResponseStats
import io.quarkus.qute.TemplateData

// Qute resolves properties like `stats.xyz` in templates via reflection (no @CheckedTemplate). Classes bound this
// way aren't reliably reachable by GraalVM's native-image analysis, which surfaces as "Property not found" only in
// native mode - this can hit plain constructor properties too, not just getter-only ones. @TemplateData generates a
// build-time ValueResolver instead of relying on runtime reflection, avoiding the issue entirely (in both JVM and
// native mode). Every class below is bound untyped to a template (directly or as part of another bound class's
// object graph, e.g. HealthStats' nested types) and needs to be listed here explicitly.
//
// Plain enum classes (UserRole, ScriptType, MongoViewerFieldType) are intentionally NOT listed here: they only ever
// reach templates as loop variables or through implicit `toString()`, which Qute's rendering resolves via a direct
// virtual call, not reflection - no registration needed. The one exception is explicit `.name` navigation (e.g.
// `field.fieldType.name`), which needs its own fix - see EnumTemplateExtensions.kt.
@TemplateData(target = ConfigurationStats::class)
@TemplateData(target = ConfigEntry::class)
@TemplateData(target = HealthStats::class)
@TemplateData(target = MongoCollectionStats::class)
@TemplateData(target = MongoQueryStats::class)
@TemplateData(target = HttpResponseStats::class)
@TemplateData(target = CronjobStats::class)
@TemplateData(target = ScriptExecutionStats::class)
@TemplateData(target = User::class)
@TemplateData(target = MongoViewerResult::class)
@TemplateData(target = MongoViewerField::class)
@TemplateData(target = UiLogEntry::class)
@TemplateData(target = UiLogGroup::class)
@TemplateData(target = FamilyView::class)
@TemplateData(target = FamilyMemberView::class)
@TemplateData(target = InvitationView::class)
@TemplateData(target = CalendarView::class)
@TemplateData(target = EventView::class)
@TemplateData(target = ReleaseNotesGroupView::class)
@TemplateData(target = FreestylePlanListView::class)
@TemplateData(target = FreestylePlanDetailView::class)
@TemplateData(target = FreestylePlanWeekView::class)
@TemplateData(target = FreestylePlanDayView::class)
@TemplateData(target = FreestylePlanEventView::class)
@TemplateData(target = FreestylePlanDayOptionView::class)
@TemplateData(target = FreestylePlanWeekOptionView::class)
@TemplateData(target = FreestylePlanHourMarkView::class)
@TemplateData(target = FreestylePlanEvaluationView::class)
class QuteTemplateDataConfig
