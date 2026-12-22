package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

@MongoEntity(collection = "grafana_connection")
class GrafanaConnectionDocument {
  @BsonId lateinit var ownerId: String
  lateinit var payload: String
}

@ApplicationScoped
class GrafanaConnectionDocumentRepository : PanacheMongoRepositoryBase<GrafanaConnectionDocument, String>
