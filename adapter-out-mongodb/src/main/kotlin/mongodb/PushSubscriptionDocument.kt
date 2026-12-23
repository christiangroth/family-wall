package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId
import java.time.Instant

/** One Web Push subscription; the push service endpoint identifies the device and is the id. */
@MongoEntity(collection = "push_subscription")
class PushSubscriptionDocument {
  @BsonId
  lateinit var endpoint: String
  lateinit var userId: String
  lateinit var p256dh: String
  lateinit var auth: String
  lateinit var deviceLabel: String
  lateinit var createdAt: Instant
}

@ApplicationScoped
class PushSubscriptionDocumentRepository : PanacheMongoRepositoryBase<PushSubscriptionDocument, String>
