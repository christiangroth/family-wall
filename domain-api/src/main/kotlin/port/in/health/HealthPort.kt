package __BASE_PACKAGE__.domain.port.`in`.health

import __BASE_PACKAGE__.domain.model.health.HealthStats

interface HealthPort {
  fun getStats(): HealthStats
}
