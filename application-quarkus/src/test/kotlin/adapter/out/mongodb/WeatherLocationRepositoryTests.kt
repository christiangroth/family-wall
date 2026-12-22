package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.weather.WeatherLocationRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

@QuarkusTest
class WeatherLocationRepositoryTests {
  @Inject
  lateinit var repository: WeatherLocationRepositoryPort

  @Test
  fun `save, overwrite, isolate per user, and delete weather location`() {
    val firstOwner = UserId(UUID.randomUUID().toString())
    val secondOwner = UserId(UUID.randomUUID().toString())
    val munich = WeatherLocation("München", 48.13743, 11.57549, "Deutschland", "Bayern", "Europe/Berlin")
    val berlin = WeatherLocation("Berlin", 52.52, 13.405, "Deutschland", "Berlin", "Europe/Berlin")

    assertThat(repository.find(firstOwner)).isNull()

    repository.save(firstOwner, munich)
    repository.save(secondOwner, berlin)
    assertThat(repository.find(firstOwner)).isEqualTo(munich)
    assertThat(repository.find(secondOwner)).isEqualTo(berlin)

    repository.save(firstOwner, berlin.copy(name = "Berlin Mitte"))
    assertThat(repository.find(firstOwner)).isEqualTo(berlin.copy(name = "Berlin Mitte"))
    assertThat(repository.find(secondOwner)).isEqualTo(berlin)

    repository.delete(firstOwner)
    assertThat(repository.find(firstOwner)).isNull()
    assertThat(repository.find(secondOwner)).isEqualTo(berlin)
  }
}
