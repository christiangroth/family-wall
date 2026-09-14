package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import org.bson.codecs.pojo.annotations.BsonId

class FreestylePlanEventDocument {
  lateinit var id: String
  var weekIndex: Int = 0
  lateinit var dayOfWeek: String
  lateinit var start: String
  lateinit var end: String
  lateinit var title: String
  lateinit var color: String
  lateinit var memberIds: List<String>
}

class FreestylePlanEvaluationDocument {
  lateinit var id: String
  var label: String? = null
  var matchType: String? = null
  var matchValue: String? = null

  // legacy field from before matchType/matchValue existed; evaluations persisted back then only matched an exact event title
  var title: String? = null
}

@MongoEntity(collection = "freestyle_plan")
class FreestylePlanDocument {

  @BsonId
  lateinit var id: String
  lateinit var familyId: String
  lateinit var name: String
  var weekCount: Int = 1
  lateinit var dailyStart: String
  lateinit var dailyEnd: String
  lateinit var weekdays: List<String>
  lateinit var events: List<FreestylePlanEventDocument>
  var evaluations: List<FreestylePlanEvaluationDocument> = emptyList()
}
