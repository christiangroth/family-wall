package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.load.LoadSnapshot
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.load.LoadSnapshotRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID

@QuarkusTest
class LoadSnapshotRepositoryTests {
  @Inject
  lateinit var repository: LoadSnapshotRepositoryPort

  private val day = LocalDate.of(2026, 12, 1)

  @Test
  fun `stores snapshots per user and day, finds them by range, overwrites the same day and deletes per user`() {
    val first = UserId(UUID.randomUUID().toString())
    val second = UserId(UUID.randomUUID().toString())
    assertThat(repository.find(first, day, day.plusDays(30))).isEmpty()

    repository.saveAll((0L..9L).map { LoadSnapshot(first, day.plusDays(it), it.toInt(), 1) })
    repository.saveAll(listOf(LoadSnapshot(second, day, 42, 0)))
    repository.saveAll(emptyList())

    assertThat(repository.find(first, day.plusDays(2), day.plusDays(4)).map { it.date }).containsExactly(day.plusDays(2), day.plusDays(3), day.plusDays(4))
    assertThat(repository.find(first, day, day.plusDays(30))).hasSize(10)
    assertThat(repository.find(second, day, day)).containsExactly(LoadSnapshot(second, day, 42, 0))

    repository.saveAll(listOf(LoadSnapshot(first, day, 7, 7)))
    assertThat(repository.find(first, day, day)).containsExactly(LoadSnapshot(first, day, 7, 7))
    assertThat(repository.find(first, day, day.plusDays(30))).hasSize(10)

    repository.deleteAll(first)
    assertThat(repository.find(first, day, day.plusDays(30))).isEmpty()
    assertThat(repository.find(second, day, day)).hasSize(1)

    repository.deleteAll(first)
    assertThat(repository.find(first, day, day.plusDays(30))).isEmpty()
    assertThat(repository.find(second, day, day)).hasSize(1)
  }
}
