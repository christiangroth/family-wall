package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.ErrorCategory
import com.mongodb.MongoWriteException
import com.mongodb.client.model.Filters
import com.mongodb.client.model.UpdateOptions
import com.mongodb.client.model.Updates
import de.chrgroth.familywall.domain.model.push.StoredVapidKeys
import de.chrgroth.familywall.domain.port.push.VapidKeyRepositoryPort
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
class VapidKeyRepositoryAdapter(
  private val documents: PushSettingsDocumentRepository,
  private val metrics: MongoQueryMetrics,
) : VapidKeyRepositoryPort {

  override fun load(): StoredVapidKeys? =
    metrics.timed("push.vapid-keys.load") {
      documents.findById(PushSettingsDocument.VAPID_KEYS_ID)?.toDomain()
    }

  /** Upsert that only sets the keys on insert: an existing key pair is never overwritten, a concurrent insert of the same id loses. */
  override fun saveIfAbsent(keys: StoredVapidKeys): StoredVapidKeys =
    metrics.timed("push.vapid-keys.save-if-absent") {
      try {
        documents.mongoCollection().updateOne(
          Filters.eq("_id", PushSettingsDocument.VAPID_KEYS_ID),
          Updates.combine(Updates.setOnInsert(PUBLIC_KEY_FIELD, keys.publicKey), Updates.setOnInsert(PRIVATE_KEY_FIELD, keys.encryptedPrivateKey)),
          UpdateOptions().upsert(true),
        )
      } catch (e: MongoWriteException) {
        if (e.error.category != ErrorCategory.DUPLICATE_KEY) throw e
      }
      documents.findById(PushSettingsDocument.VAPID_KEYS_ID)?.toDomain() ?: error("VAPID keys missing after insert")
    }

  private fun PushSettingsDocument.toDomain(): StoredVapidKeys? {
    val publicKey = vapidPublicKey ?: return null
    val privateKey = vapidEncryptedPrivateKey ?: return null
    return StoredVapidKeys(publicKey, privateKey)
  }

  companion object {
    private const val PUBLIC_KEY_FIELD = "vapidPublicKey"
    private const val PRIVATE_KEY_FIELD = "vapidEncryptedPrivateKey"
  }
}
