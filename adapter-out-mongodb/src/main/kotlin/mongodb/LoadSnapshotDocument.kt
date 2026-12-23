package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

/** Load of one past day for one user; the id is `<ownerId>:<date>`, the date an ISO string so ranges compare lexicographically. */
@MongoEntity(collection = "load_snapshot")
class LoadSnapshotDocument {
  @BsonId
  lateinit var id: String
  lateinit var ownerId: String
  lateinit var date: String
  var events: Int = 0
  var todos: Int = 0
}

@ApplicationScoped
class LoadSnapshotDocumentRepository : PanacheMongoRepositoryBase<LoadSnapshotDocument, String>
