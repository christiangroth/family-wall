package de.chrgroth.familywall.domain.port.`in`.health

import de.chrgroth.familywall.domain.model.health.HealthStats

interface HealthPort {
  fun getStats(): HealthStats
}
