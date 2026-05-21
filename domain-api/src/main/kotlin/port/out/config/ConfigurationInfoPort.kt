package de.chrgroth.familywall.domain.port.out.config

import de.chrgroth.familywall.domain.model.config.ConfigurationStats

interface ConfigurationInfoPort {
  fun getConfigurationStats(): ConfigurationStats
}
