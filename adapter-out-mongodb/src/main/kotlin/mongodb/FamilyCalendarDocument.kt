package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import org.bson.codecs.pojo.annotations.BsonId

class CalendarFilterRuleDocument {
  lateinit var pattern: String
  lateinit var memberId: String
}

class CalendarAuthCredentialsDocument {
  lateinit var username: String
  lateinit var password: String
}

@MongoEntity(collection = "family_calendar")
class FamilyCalendarDocument {

  @BsonId
  lateinit var id: String
  lateinit var familyId: String
  lateinit var name: String
  lateinit var icalUrl: String
  lateinit var color: String
  var authCredentials: CalendarAuthCredentialsDocument? = null
  lateinit var filterRules: List<CalendarFilterRuleDocument>
}
