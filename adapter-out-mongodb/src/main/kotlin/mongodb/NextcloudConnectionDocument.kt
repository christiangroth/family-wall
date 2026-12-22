package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

@MongoEntity(collection = "nextcloud_connection")
class NextcloudConnectionDocument {
  @BsonId lateinit var ownerId: String
  lateinit var payload: String
}

@ApplicationScoped
class NextcloudConnectionDocumentRepository : PanacheMongoRepositoryBase<NextcloudConnectionDocument, String>
