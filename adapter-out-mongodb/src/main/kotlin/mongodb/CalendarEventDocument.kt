package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import org.bson.codecs.pojo.annotations.BsonId
import java.time.Instant

@MongoEntity(collection = "calendar_event")
class CalendarEventDocument {

  @BsonId
  lateinit var id: String
  lateinit var calendarId: String
  lateinit var familyId: String
  lateinit var title: String
  lateinit var start: Instant
  lateinit var end: Instant
  lateinit var assignedMemberIds: List<String>
}
