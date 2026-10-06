package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import org.bson.codecs.pojo.annotations.BsonId

class CalendarFilterRuleDocument {
  lateinit var pattern: String
  lateinit var memberId: String
}

class CalendarVisibilityFilterDocument {
  lateinit var pattern: String
  lateinit var mode: String
}

class CalendarAuthCredentialsDocument {
  lateinit var username: String
  lateinit var password: String
}

/**
 * A family's reference to a personal calendar. Documents written before personal calendars existed have no
 * [personalCalendarId] but carry [name], [icalUrl] and [authCredentials] themselves; they are only read by the
 * migration, which turns them into references.
 */
@MongoEntity(collection = "family_calendar")
class FamilyCalendarDocument {

  @BsonId
  lateinit var id: String
  lateinit var familyId: String
  var personalCalendarId: String? = null
  var color: String? = null
  var visibilityFilters: List<CalendarVisibilityFilterDocument>? = null
  var filterRules: List<CalendarFilterRuleDocument>? = null

  // legacy fields (pre-reference shape)
  var name: String? = null
  var icalUrl: String? = null
  var authCredentials: CalendarAuthCredentialsDocument? = null
}
