package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

/** One document per user, identified by the owner's user id. */
@MongoEntity(collection = "planning_rhythm")
class PlanningRhythmDocument {

  @BsonId
  lateinit var ownerId: String
  lateinit var unit: String
  var length: Int = 0

  // ISO-8601 date (yyyy-MM-dd)
  lateinit var anchorDate: String
  lateinit var startDay: String
  var maxProjects: Int? = null
  var maxGoalsPerProject: Int? = null
}

@ApplicationScoped
class PlanningRhythmDocumentRepository : PanacheMongoRepositoryBase<PlanningRhythmDocument, String>
