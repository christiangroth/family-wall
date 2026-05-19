package __BASE_PACKAGE__.domain.port.out.scheduler

import __BASE_PACKAGE__.domain.model.scheduler.CronjobStats

interface CronjobInfoPort {
  fun getCronjobStats(): List<CronjobStats>
}
