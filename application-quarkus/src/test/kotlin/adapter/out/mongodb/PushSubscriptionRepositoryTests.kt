package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.push.PushSubscriptionRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@QuarkusTest
class PushSubscriptionRepositoryTests {
  @Inject
  lateinit var repository: PushSubscriptionRepositoryPort

  @Test
  fun `upsert, isolate per user, move between users, and delete only own subscriptions`() {
    val alice = UserId(UUID.randomUUID().toString())
    val bob = UserId(UUID.randomUUID().toString())
    val now = Instant.now().truncatedTo(ChronoUnit.MILLIS)
    val phone = PushSubscription("https://push.example.org/${UUID.randomUUID()}", alice, "p256dh", "auth", "iPhone", now)
    val laptop = PushSubscription("https://push.example.org/${UUID.randomUUID()}", alice, "p256dh-2", "auth-2", "Mac", now)

    repository.upsert(phone)
    repository.upsert(laptop)
    assertThat(repository.findByUser(alice)).containsExactlyInAnyOrder(phone, laptop)
    assertThat(repository.findByUser(bob)).isEmpty()

    // the same browser subscribing again for another user moves the subscription
    val phoneOfBob = phone.copy(userId = bob, auth = "auth-new")
    repository.upsert(phoneOfBob)
    assertThat(repository.findByUser(alice)).containsExactly(laptop)
    assertThat(repository.findByUser(bob)).containsExactly(phoneOfBob)

    assertThat(repository.delete(alice, phone.endpoint)).isFalse()
    assertThat(repository.findByUser(bob)).containsExactly(phoneOfBob)
    assertThat(repository.delete(bob, phone.endpoint)).isTrue()
    assertThat(repository.findByUser(bob)).isEmpty()
  }
}
