package de.chrgroth.familywall.domain.model.health

import de.chrgroth.familywall.domain.model.config.ConfigurationStats
import de.chrgroth.familywall.domain.model.mongoviewer.MongoCollectionStats
import de.chrgroth.familywall.domain.model.mongoviewer.MongoQueryStats
import de.chrgroth.familywall.domain.model.scheduler.CronjobStats
import de.chrgroth.familywall.domain.model.scripting.ScriptExecutionStats
import de.chrgroth.familywall.domain.model.webmetrics.HttpResponseStats

data class HealthStats(
  val mongoCollectionStats: List<MongoCollectionStats>,
  val mongoQueryStats: List<MongoQueryStats>,
  val httpResponseStats: List<HttpResponseStats>,
  val cronjobStats: List<CronjobStats>,
  val configurationStats: ConfigurationStats,
  val scriptStats: List<ScriptExecutionStats>,
) {
  val mongoCollectionDocumentTotal: Long get() = mongoCollectionStats.sumOf { it.documentCount }
  val mongoCollectionSizeTotalKb: Long get() = mongoCollectionStats.sumOf { it.sizeKb }
}
