package de.chrgroth.familywall.domain.health

import de.chrgroth.familywall.domain.model.health.HealthStats
import de.chrgroth.familywall.domain.port.`in`.health.HealthPort
import de.chrgroth.familywall.domain.port.out.health.DatabaseStatusPort
import de.chrgroth.familywall.domain.port.out.health.StarterStatusPort
import de.chrgroth.familywall.domain.port.out.scheduler.CronjobInfoPort
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
@Suppress("Unused")
class HealthService(
  private val databaseStatus: DatabaseStatusPort,
  private val starterStatus: StarterStatusPort,
  private val cronjobInfo: CronjobInfoPort,
) : HealthPort {

  override fun getStats(): HealthStats = HealthStats(
    databaseUp = databaseStatus.isDatabaseUp(),
    startersCompleted = starterStatus.allCompleted(),
    cronjobStats = cronjobInfo.getCronjobStats(),
  )
}
