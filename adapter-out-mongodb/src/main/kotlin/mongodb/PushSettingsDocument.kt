package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

/** Application-wide Web Push settings; currently only the document [VAPID_KEYS_ID] holding the VAPID key pair (private key encrypted). */
@MongoEntity(collection = "push_settings")
class PushSettingsDocument {
  @BsonId
  lateinit var id: String
  var vapidPublicKey: String? = null
  var vapidEncryptedPrivateKey: String? = null

  companion object {
    const val VAPID_KEYS_ID = "vapid-keys"
  }
}

@ApplicationScoped
class PushSettingsDocumentRepository : PanacheMongoRepositoryBase<PushSettingsDocument, String>
