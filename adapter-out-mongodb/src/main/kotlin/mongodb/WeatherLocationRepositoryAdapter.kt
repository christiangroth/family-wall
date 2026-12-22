package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.weather.WeatherLocationRepositoryPort
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
class WeatherLocationRepositoryAdapter(
  private val documents: WeatherLocationDocumentRepository,
  private val metrics: MongoQueryMetrics,
) : WeatherLocationRepositoryPort {

  override fun find(ownerId: UserId): WeatherLocation? =
    metrics.timed("weather.location.find") {
      documents.findById(ownerId.value)?.toDomain()
    }

  override fun save(ownerId: UserId, location: WeatherLocation) {
    metrics.timed("weather.location.save") {
      val document = WeatherLocationDocument().apply {
        this.ownerId = ownerId.value
        name = location.name
        latitude = location.latitude
        longitude = location.longitude
        country = location.country
        admin1 = location.admin1
        timezone = location.timezone
      }
      documents.mongoCollection().replaceOne(Filters.eq("_id", ownerId.value), document, ReplaceOptions().upsert(true))
    }
  }

  override fun delete(ownerId: UserId) {
    metrics.timed("weather.location.delete") {
      documents.deleteById(ownerId.value)
    }
  }

  private fun WeatherLocationDocument.toDomain(): WeatherLocation =
    WeatherLocation(
      name = name,
      latitude = latitude,
      longitude = longitude,
      country = country,
      admin1 = admin1,
      timezone = timezone,
    )
}
