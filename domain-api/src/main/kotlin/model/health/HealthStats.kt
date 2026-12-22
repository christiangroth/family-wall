package de.chrgroth.familywall.domain.model.health

import de.chrgroth.familywall.domain.model.scheduler.CronjobStats

data class HealthStats(
  val databaseUp: Boolean,
  val startersCompleted: Boolean,
  val cronjobStats: List<CronjobStats>,
) {
  val statusUp: Boolean get() = databaseUp && startersCompleted
}
