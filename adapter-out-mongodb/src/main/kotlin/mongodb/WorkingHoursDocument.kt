package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

/** Times are ISO-8601 local times (HH:mm). */
class WorkingTimeRangeDocument {
  lateinit var dayOfWeek: String
  lateinit var start: String
  lateinit var end: String
}

/** One document per user, identified by the owner's user id. */
@MongoEntity(collection = "working_hours")
class WorkingHoursDocument {

  @BsonId
  lateinit var ownerId: String
  var ranges: List<WorkingTimeRangeDocument>? = null
}

@ApplicationScoped
class WorkingHoursDocumentRepository : PanacheMongoRepositoryBase<WorkingHoursDocument, String>
