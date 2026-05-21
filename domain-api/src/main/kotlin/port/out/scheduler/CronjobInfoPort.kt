package de.chrgroth.familywall.domain.port.out.scheduler

import de.chrgroth.familywall.domain.model.scheduler.CronjobStats

interface CronjobInfoPort {
  fun getCronjobStats(): List<CronjobStats>
}
