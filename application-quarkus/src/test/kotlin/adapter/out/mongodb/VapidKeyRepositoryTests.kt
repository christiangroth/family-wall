package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.MongoClient
import com.mongodb.client.MongoCollection
import com.mongodb.client.model.Filters
import de.chrgroth.familywall.domain.model.push.StoredVapidKeys
import de.chrgroth.familywall.domain.port.push.VapidKeyRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.bson.Document
import org.eclipse.microprofile.config.inject.ConfigProperty
import org.junit.jupiter.api.Test

@QuarkusTest
class VapidKeyRepositoryTests {
  @Inject
  lateinit var repository: VapidKeyRepositoryPort

  @Inject
  lateinit var mongoClient: MongoClient

  @ConfigProperty(name = "quarkus.mongodb.database")
  lateinit var databaseName: String

  private fun collection(): MongoCollection<Document> = mongoClient.getDatabase(databaseName).getCollection("push_settings")

  private fun deleteKeys() {
    collection().deleteOne(Filters.eq("_id", PushSettingsDocument.VAPID_KEYS_ID))
  }

  @Test
  fun `the first stored key pair is kept and never overwritten`() {
    // other tests may have generated keys already: restore them afterwards
    val previous = repository.load()
    deleteKeys()
    try {
      assertThat(repository.load()).isNull()

      val first = StoredVapidKeys("BFirstPublic", "first-encrypted")
      assertThat(repository.saveIfAbsent(first)).isEqualTo(first)
      assertThat(repository.saveIfAbsent(StoredVapidKeys("BSecondPublic", "second-encrypted"))).isEqualTo(first)
      assertThat(repository.load()).isEqualTo(first)
      val document = collection().find(Filters.eq("_id", PushSettingsDocument.VAPID_KEYS_ID)).first()
      assertThat(document?.getString("vapidPublicKey")).isEqualTo("BFirstPublic")
      assertThat(document?.getString("vapidEncryptedPrivateKey")).isEqualTo("first-encrypted")
    } finally {
      deleteKeys()
      previous?.let { repository.saveIfAbsent(it) }
    }
  }
}
