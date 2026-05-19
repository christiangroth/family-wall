package __BASE_PACKAGE__.domain.port.out.mongoviewer

import __BASE_PACKAGE__.domain.model.mongoviewer.MongoCollectionStats
import __BASE_PACKAGE__.domain.model.mongoviewer.MongoQueryStats

interface MongoStatsPort {
  fun getCollectionStats(): List<MongoCollectionStats>
  fun getQueryStats(): List<MongoQueryStats>
}
