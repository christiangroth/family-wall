package de.chrgroth.familywall.domain.load

import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import kotlin.math.roundToInt

/** Median, p25 and p75 of the given day totals, using linear interpolation between the closest ranks; `null` without values. */
internal fun baselineOf(values: List<Int>): DashboardBaseline? {
  if (values.isEmpty()) return null
  val sorted = values.sorted()
  return DashboardBaseline(median = percentile(sorted, MEDIAN), p25 = percentile(sorted, P25), p75 = percentile(sorted, P75))
}

private fun percentile(sorted: List<Int>, p: Double): Int {
  val rank = p * (sorted.size - 1)
  val lower = rank.toInt()
  val upper = minOf(lower + 1, sorted.size - 1)
  return (sorted[lower] + (sorted[upper] - sorted[lower]) * (rank - lower)).roundToInt()
}

private const val P25 = 0.25
private const val MEDIAN = 0.5
private const val P75 = 0.75
