package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.planning.PlanningOverview
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.Stage
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class StageView(val label: String, val lengthInDays: Long)

data class WeekdayOption(val value: String, val label: String, val isSelected: Boolean)

/** Form values of the rhythm settings; defaults (2 weeks starting Monday) when no rhythm is configured yet. */
data class PlanningView(
  val isConfigured: Boolean,
  val unit: String,
  val length: Int,
  val startDate: String,
  val weekdays: List<WeekdayOption>,
  val maxProjects: String,
  val maxGoalsPerProject: String,
  val currentStage: StageView?,
  val nextStage: StageView?,
)

private val stageDateFormatter = DateTimeFormatter.ofPattern("EE dd.MM.yyyy", Locale.GERMAN)

private const val DEFAULT_LENGTH_IN_WEEKS = 2

fun Stage.toView() = StageView(label = "${start.format(stageDateFormatter)} – ${lastDay.format(stageDateFormatter)}", lengthInDays = lengthInDays)

fun PlanningOverview?.toPlanningView(): PlanningView {
  val rhythm = this?.rhythm
  val startDay = rhythm?.startDay ?: DayOfWeek.MONDAY
  return PlanningView(
    isConfigured = rhythm != null,
    unit = (rhythm?.unit ?: PlanningRhythmUnit.WEEKS).name,
    length = rhythm?.length ?: DEFAULT_LENGTH_IN_WEEKS,
    startDate = rhythm?.takeIf { it.unit == PlanningRhythmUnit.DAYS }?.anchorDate?.toString().orEmpty(),
    weekdays = DayOfWeek.entries.map { WeekdayOption(it.name, it.getDisplayName(TextStyle.FULL, Locale.GERMAN), it == startDay) },
    maxProjects = rhythm?.rules?.maxProjects?.toString().orEmpty(),
    maxGoalsPerProject = rhythm?.rules?.maxGoalsPerProject?.toString().orEmpty(),
    currentStage = this?.currentStage?.toView(),
    nextStage = this?.nextStage?.toView(),
  )
}
