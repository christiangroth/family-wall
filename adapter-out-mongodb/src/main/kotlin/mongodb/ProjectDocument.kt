package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

@MongoEntity(collection = "project")
class ProjectDocument {

  @BsonId
  lateinit var id: String
  lateinit var ownerId: String
  var parentId: String? = null
  lateinit var name: String
  lateinit var status: String
}

@ApplicationScoped
class ProjectDocumentRepository : PanacheMongoRepositoryBase<ProjectDocument, String>
