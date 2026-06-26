package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import org.bson.codecs.pojo.annotations.BsonId

class FamilyMemberDocument {
  lateinit var userId: String
  var emoji: String? = null
  lateinit var status: String
}

@MongoEntity(collection = "family")
class FamilyDocument {

  @BsonId
  lateinit var id: String
  lateinit var name: String
  lateinit var ownerId: String
  lateinit var members: List<FamilyMemberDocument>
}
