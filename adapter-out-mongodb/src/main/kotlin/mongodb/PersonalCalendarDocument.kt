package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

@MongoEntity(collection = "personal_calendar")
class PersonalCalendarDocument {

  @BsonId
  lateinit var id: String
  lateinit var ownerId: String
  lateinit var name: String
  lateinit var icalUrl: String
  lateinit var color: String
  var authCredentials: PersonalCalendarAuthCredentialsDocument? = null

  // Nullable: documents written before task lists existed have no kind and are calendars (EVENTS).
  var kind: String? = null
}

/**
 * Exactly one of [encryptedPassword] and [password] is set: [password] only exists in documents written before passwords were
 * encrypted and is removed by the one-time encryption migration.
 */
class PersonalCalendarAuthCredentialsDocument {
  lateinit var username: String
  var encryptedPassword: String? = null
  var password: String? = null
}

@ApplicationScoped
class PersonalCalendarDocumentRepository : PanacheMongoRepositoryBase<PersonalCalendarDocument, String>
