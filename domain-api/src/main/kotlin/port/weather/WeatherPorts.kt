package de.chrgroth.familywall.domain.port.weather

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.weather.RawWeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherLocation

interface WeatherConnectionPort {
  fun getLocation(username: String): Either<DomainError, WeatherLocation?>
  fun searchLocations(query: String): Either<DomainError, List<WeatherLocation>>
  fun saveLocation(username: String, location: WeatherLocation): Either<DomainError, WeatherLocation>
  fun clearLocation(username: String): Either<DomainError, Unit>
}

interface WeatherQueryPort {
  fun getWeather(username: String): Either<DomainError, WeatherForecast>
}

interface WeatherLocationRepositoryPort {
  fun find(ownerId: UserId): WeatherLocation?
  fun save(ownerId: UserId, location: WeatherLocation)
  fun delete(ownerId: UserId)
}

interface WeatherClientPort {
  fun searchLocations(query: String): Either<DomainError, List<WeatherLocation>>
  fun fetchForecast(latitude: Double, longitude: Double): Either<DomainError, RawWeatherForecast>
}
