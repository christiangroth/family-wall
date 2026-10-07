package de.chrgroth.familywall.domain.model.planning

import de.chrgroth.familywall.domain.model.user.UserId
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class PlanningRhythmUnit {
  DAYS,
  WEEKS,
}

/** Optional limits a stage plan has to respect; null means unlimited. */
data class PlanningRules(
  val maxProjects: Int? = null,
  val maxGoalsPerProject: Int? = null,
)

/** A concrete planning period: [start] inclusive, [endExclusive] exclusive. */
data class Stage(val start: LocalDate, val endExclusive: LocalDate) {
  val lastDay: LocalDate get() = endExclusive.minusDays(1)
  val lengthInDays: Long get() = ChronoUnit.DAYS.between(start, endExclusive)
  fun contains(date: LocalDate): Boolean = !date.isBefore(start) && date.isBefore(endExclusive)
}

/**
 * A user's planning rhythm: stages of [length] [unit]s, starting at [anchorDate] and repeating seamlessly in both
 * directions. For [PlanningRhythmUnit.WEEKS] the anchor always falls on [startDay]; for [PlanningRhythmUnit.DAYS] it is
 * the start date the user picked.
 */
data class PlanningRhythm(
  val ownerId: UserId,
  val unit: PlanningRhythmUnit,
  val length: Int,
  val anchorDate: LocalDate,
  val startDay: DayOfWeek = DayOfWeek.MONDAY,
  val rules: PlanningRules = PlanningRules(),
) {

  val lengthInDays: Long get() = if (unit == PlanningRhythmUnit.WEEKS) length * DAYS_PER_WEEK else length.toLong()

  /** True if every stage consists of whole weeks starting on the same weekday: week rhythms and day rhythms of exactly 7 days. */
  val isWeekAligned: Boolean get() = unit == PlanningRhythmUnit.WEEKS || length.toLong() == DAYS_PER_WEEK

  fun stageContaining(date: LocalDate): Stage {
    val index = Math.floorDiv(ChronoUnit.DAYS.between(anchorDate, date), lengthInDays)
    val start = anchorDate.plusDays(index * lengthInDays)
    return Stage(start, start.plusDays(lengthInDays))
  }

  fun stageAfter(stage: Stage): Stage = Stage(stage.endExclusive, stage.endExclusive.plusDays(lengthInDays))

  companion object {
    private const val DAYS_PER_WEEK = 7L
  }
}

/** The rhythm together with the stages derived from it for a given day. */
data class PlanningOverview(
  val rhythm: PlanningRhythm,
  val currentStage: Stage,
  val nextStage: Stage,
)
