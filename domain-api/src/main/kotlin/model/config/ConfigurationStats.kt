package de.chrgroth.familywall.domain.model.config

data class ConfigurationStats(
  val configEntries: List<ConfigEntry>,
  val envEntries: List<ConfigEntry>,
)
