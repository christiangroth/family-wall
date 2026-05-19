package __BASE_PACKAGE__.domain.model.health

import __BASE_PACKAGE__.domain.model.config.ConfigurationStats
import __BASE_PACKAGE__.domain.model.mongoviewer.MongoCollectionStats
import __BASE_PACKAGE__.domain.model.mongoviewer.MongoQueryStats
import __BASE_PACKAGE__.domain.model.scheduler.CronjobStats
import __BASE_PACKAGE__.domain.model.scripting.ScriptExecutionStats

data class HealthStats(
  val mongoCollectionStats: List<MongoCollectionStats>,
  val mongoQueryStats: List<MongoQueryStats>,
  val cronjobStats: List<CronjobStats>,
  val configurationStats: ConfigurationStats,
  val scriptStats: List<ScriptExecutionStats>,
) {
  val mongoCollectionDocumentTotal: Long get() = mongoCollectionStats.sumOf { it.documentCount }
  val mongoCollectionSizeTotalKb: Long get() = mongoCollectionStats.sumOf { it.sizeKb }
}
