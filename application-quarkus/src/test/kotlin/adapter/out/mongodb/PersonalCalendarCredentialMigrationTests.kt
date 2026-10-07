package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.MongoClient
import com.mongodb.client.MongoCollection
import com.mongodb.client.model.Filters
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.StoredPassword
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarCredentialMigrationPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.bson.Document
import org.junit.jupiter.api.Test
import java.util.UUID

@QuarkusTest
class PersonalCalendarCredentialMigrationTests {

  @Inject
  lateinit var credentialMigration: PersonalCalendarCredentialMigrationPort

  @Inject
  lateinit var calendarRepository: PersonalCalendarRepositoryPort

  @Inject
  lateinit var tokenEncryption: TokenEncryptionPort

  @Inject
  lateinit var mongoClient: MongoClient

  private fun collection(): MongoCollection<Document> = mongoClient.getDatabase("familywall").getCollection("personal_calendar")

  // Writes a document in the shape personal calendars had before passwords were encrypted.
  private fun savePlaintextDocument(password: String): String {
    val id = UUID.randomUUID().toString()
    collection().insertOne(
      Document("_id", id)
        .append("ownerId", UUID.randomUUID().toString())
        .append("name", "Privat")
        .append("icalUrl", "https://cloud.example/$id.ics")
        .append("color", "#1db954")
        .append("kind", "EVENTS")
        .append("authCredentials", Document("username", "chris").append("password", password)),
    )
    return id
  }

  @Test
  fun `migration encrypts plaintext passwords so the stored document no longer contains them`() {
    val password = "plaintext-${UUID.randomUUID()}"
    val id = savePlaintextDocument(password)

    credentialMigration.encryptPlaintextPasswords()

    val document = collection().find(Filters.eq("_id", id)).first()!!
    assertThat(document.toJson()).doesNotContain(password)
    val credentials = document.get("authCredentials", Document::class.java)
    assertThat(credentials.containsKey("password")).isFalse()
    assertThat(tokenEncryption.decrypt(credentials.getString("encryptedPassword")).getOrNull()).isEqualTo(password)

    val calendar = calendarRepository.findById(PersonalCalendarId(id))
    assertThat(calendar?.authCredentials?.password).isInstanceOf(StoredPassword.Encrypted::class.java)
  }

  @Test
  fun `migration leaves already encrypted passwords untouched`() {
    val id = savePlaintextDocument("secret")
    credentialMigration.encryptPlaintextPasswords()
    val encrypted = calendarRepository.findById(PersonalCalendarId(id))?.authCredentials

    credentialMigration.encryptPlaintextPasswords()

    assertThat(encrypted?.password).isInstanceOf(StoredPassword.Encrypted::class.java)
    assertThat(calendarRepository.findById(PersonalCalendarId(id))?.authCredentials).isEqualTo(encrypted)
  }
}
