package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId

@MongoEntity(collection = "weather_location")
class WeatherLocationDocument {
  @BsonId
  lateinit var ownerId: String
  lateinit var name: String
  var latitude: Double = 0.0
  var longitude: Double = 0.0
  var country: String? = null
  var admin1: String? = null
  var timezone: String? = null
}

@ApplicationScoped
class WeatherLocationDocumentRepository : PanacheMongoRepositoryBase<WeatherLocationDocument, String>
