package __BASE_PACKAGE__.domain.port.out.config

import __BASE_PACKAGE__.domain.model.config.ConfigurationStats

interface ConfigurationInfoPort {
  fun getConfigurationStats(): ConfigurationStats
}
