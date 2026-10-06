package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

class StageGoalDocument {
  lateinit var id: String
  lateinit var text: String
}

class StagePlanEntryDocument {
  lateinit var projectId: String
  var goals: List<StageGoalDocument>? = null
}

/** One document per user and stage; the id combines owner and stage start. Dates are ISO-8601 (yyyy-MM-dd). */
@MongoEntity(collection = "stage_plan")
class StagePlanDocument {

  @BsonId
  lateinit var id: String
  lateinit var ownerId: String
  lateinit var stageStart: String
  lateinit var stageEndExclusive: String
  var entries: List<StagePlanEntryDocument>? = null
}

@ApplicationScoped
class StagePlanDocumentRepository : PanacheMongoRepositoryBase<StagePlanDocument, String>
