package de.chrgroth.familywall.domain.port.out.mongoviewer

import de.chrgroth.familywall.domain.model.mongoviewer.MongoCollectionStats
import de.chrgroth.familywall.domain.model.mongoviewer.MongoQueryStats

interface MongoStatsPort {
  fun getCollectionStats(): List<MongoCollectionStats>
  fun getQueryStats(): List<MongoQueryStats>
}
