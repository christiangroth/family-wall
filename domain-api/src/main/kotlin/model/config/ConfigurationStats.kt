package __BASE_PACKAGE__.domain.model.config

data class ConfigurationStats(
  val configEntries: List<ConfigEntry>,
  val envEntries: List<ConfigEntry>,
)
