package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

class ProjectGoalDocument {
  lateinit var id: String
  lateinit var text: String

  // ISO-8601 date (yyyy-MM-dd)
  var dueDate: String? = null
  lateinit var status: String
}

@MongoEntity(collection = "project")
class ProjectDocument {

  @BsonId
  lateinit var id: String
  lateinit var ownerId: String
  var parentId: String? = null
  lateinit var name: String
  lateinit var status: String
  var goals: List<ProjectGoalDocument>? = null
}

@ApplicationScoped
class ProjectDocumentRepository : PanacheMongoRepositoryBase<ProjectDocument, String>
