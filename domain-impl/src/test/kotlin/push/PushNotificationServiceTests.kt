package de.chrgroth.familywall.domain.push

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.PushError
import de.chrgroth.familywall.domain.error.TokenError
import de.chrgroth.familywall.domain.model.push.PushDeliveryResult
import de.chrgroth.familywall.domain.model.push.PushMessage
import de.chrgroth.familywall.domain.model.push.PushResult
import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.model.push.StoredVapidKeys
import de.chrgroth.familywall.domain.model.push.VapidKeys
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.push.PushSubscriptionRepositoryPort
import de.chrgroth.familywall.domain.port.push.VapidKeyRepositoryPort
import de.chrgroth.familywall.domain.port.push.WebPushPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class PushNotificationServiceTests {

  private val users: UserRepositoryPort = mockk()
  private val subscriptions: PushSubscriptionRepositoryPort = mockk()
  private val webPush: WebPushPort = mockk()
  private val vapidKeyRepository: VapidKeyRepositoryPort = mockk()
  private val tokenEncryption: TokenEncryptionPort = mockk()
  private val service = PushNotificationService(users, subscriptions, webPush, vapidKeyRepository, tokenEncryption)
  private val keys = VapidKeys("BPublicKey", "private-key")
  private val alice = User(UserId("alice-id"), Username("alice"), "hash", setOf(UserRole.USER), Instant.EPOCH)
  private val message = PushMessage("Titel", "Text", "/ui/dashboard", "tag")

  init {
    every { users.findByUsername(alice.username) } returns alice
    every { users.findByUsername(Username("ghost")) } returns null
    every { vapidKeyRepository.load() } returns StoredVapidKeys("BPublicKey", "encrypted-private-key")
    every { tokenEncryption.decrypt("encrypted-private-key") } returns "private-key".right()
  }

  private fun subscription(endpoint: String, createdAt: Instant = Instant.EPOCH) =
    PushSubscription(endpoint, alice.id, "p256dh", "auth", "iPhone (Home Screen App)", createdAt)

  @Test
  fun `vapid keys are generated and stored encrypted on first use`() {
    every { vapidKeyRepository.load() } returns null
    every { webPush.generateVapidKeys() } returns VapidKeys("BNewPublic", "new-private")
    every { tokenEncryption.encrypt("new-private") } returns "new-encrypted".right()
    every { vapidKeyRepository.saveIfAbsent(StoredVapidKeys("BNewPublic", "new-encrypted")) } returns StoredVapidKeys("BNewPublic", "new-encrypted")
    every { tokenEncryption.decrypt("new-encrypted") } returns "new-private".right()

    assertThat(service.getPublicKey().getOrNull()).isEqualTo("BNewPublic")
    assertThat(service.isAvailable()).isTrue()
    service.getPublicKey()

    verify(exactly = 1) { webPush.generateVapidKeys() }
    verify(exactly = 1) { vapidKeyRepository.saveIfAbsent(StoredVapidKeys("BNewPublic", "new-encrypted")) }
  }

  @Test
  fun `stored vapid keys are reused and decrypted once`() {
    val device = subscription("https://web.push.apple.com/ok")
    every { subscriptions.findByUser(alice.id) } returns listOf(device)
    every { webPush.send(device, message, keys) } returns PushDeliveryResult.DELIVERED

    assertThat(service.getPublicKey().getOrNull()).isEqualTo("BPublicKey")
    assertThat(service.push(alice.id, message)).isEqualTo(PushResult(devices = 1, delivered = 1))

    verify(exactly = 0) { webPush.generateVapidKeys() }
    verify(exactly = 1) { vapidKeyRepository.load() }
    verify(exactly = 1) { tokenEncryption.decrypt("encrypted-private-key") }
  }

  @Test
  fun `a key pair stored concurrently wins over the generated one`() {
    every { vapidKeyRepository.load() } returns null
    every { webPush.generateVapidKeys() } returns VapidKeys("BLoser", "loser-private")
    every { tokenEncryption.encrypt("loser-private") } returns "loser-encrypted".right()
    every { vapidKeyRepository.saveIfAbsent(any()) } returns StoredVapidKeys("BPublicKey", "encrypted-private-key")

    assertThat(service.getPublicKey().getOrNull()).isEqualTo("BPublicKey")
  }

  @Test
  fun `encryption round trip of the private key goes through the token encryption`() {
    val vault = mutableMapOf<String, String>()
    every { vapidKeyRepository.load() } returns null
    every { webPush.generateVapidKeys() } returns VapidKeys("BNewPublic", "secret-private")
    every { tokenEncryption.encrypt(any()) } answers { "enc-${vault.size}".also { vault[it] = firstArg() }.right() }
    every { tokenEncryption.decrypt(any()) } answers { vault.getValue(firstArg()).right() }
    val saved = slot<StoredVapidKeys>()
    every { vapidKeyRepository.saveIfAbsent(capture(saved)) } answers { saved.captured }
    val device = subscription("https://web.push.apple.com/ok")
    every { subscriptions.findByUser(alice.id) } returns listOf(device)
    every { webPush.send(device, message, VapidKeys("BNewPublic", "secret-private")) } returns PushDeliveryResult.DELIVERED

    assertThat(service.push(alice.id, message).delivered).isEqualTo(1)
    assertThat(saved.captured.encryptedPrivateKey).isNotEqualTo("secret-private")
  }

  @Test
  fun `push is unavailable when the stored private key cannot be decrypted`() {
    every { tokenEncryption.decrypt("encrypted-private-key") } returns TokenError.DECRYPTION_FAILED.left()

    assertThat(service.isAvailable()).isFalse()
    assertThat(service.getPublicKey().leftOrNull()).isEqualTo(PushError.KEYS_UNAVAILABLE)
    assertThat(service.sendTest("alice").leftOrNull()).isEqualTo(PushError.KEYS_UNAVAILABLE)
    verify(exactly = 0) { webPush.generateVapidKeys() }
  }

  @Test
  fun `push is unavailable when the generated private key cannot be encrypted`() {
    every { vapidKeyRepository.load() } returns null
    every { webPush.generateVapidKeys() } returns VapidKeys("BNewPublic", "new-private")
    every { tokenEncryption.encrypt("new-private") } returns TokenError.ENCRYPTION_FAILED.left()

    assertThat(service.getPublicKey().leftOrNull()).isEqualTo(PushError.KEYS_UNAVAILABLE)
    verify(exactly = 0) { vapidKeyRepository.saveIfAbsent(any()) }
  }

  @Test
  fun `subscribe stores a trimmed subscription bound to the user`() {
    val saved = slot<PushSubscription>()
    justRun { subscriptions.upsert(capture(saved)) }

    val result = service.subscribe("alice", " https://web.push.apple.com/abc ", "p256dh", "auth", "  Mac (Safari)  ")

    assertThat(result.isRight()).isTrue()
    assertThat(saved.captured.endpoint).isEqualTo("https://web.push.apple.com/abc")
    assertThat(saved.captured.userId).isEqualTo(alice.id)
    assertThat(saved.captured.deviceLabel).isEqualTo("Mac (Safari)")
  }

  @Test
  fun `subscribe falls back to a default device label and truncates long ones`() {
    val saved = mutableListOf<PushSubscription>()
    justRun { subscriptions.upsert(capture(saved)) }

    service.subscribe("alice", "https://web.push.apple.com/1", "p256dh", "auth", " ")
    service.subscribe("alice", "https://web.push.apple.com/2", "p256dh", "auth", "x".repeat(500))

    assertThat(saved[0].deviceLabel).isEqualTo("Unbekanntes Gerät")
    assertThat(saved[1].deviceLabel).hasSize(100)
  }

  @Test
  fun `subscribe rejects non https endpoints and missing keys`() {
    assertThat(service.subscribe("alice", "http://push.example.org/abc", "p256dh", "auth", "").leftOrNull()).isEqualTo(PushError.INVALID_SUBSCRIPTION)
    assertThat(service.subscribe("alice", "https://web.push.apple.com/abc", " ", "auth", "").leftOrNull()).isEqualTo(PushError.INVALID_SUBSCRIPTION)
    assertThat(service.subscribe("alice", "https://web.push.apple.com/abc", "p256dh", "", "").leftOrNull()).isEqualTo(PushError.INVALID_SUBSCRIPTION)
    verify(exactly = 0) { subscriptions.upsert(any()) }
  }

  @Test
  fun `only endpoints of the browsers push services are accepted`() {
    justRun { subscriptions.upsert(any()) }
    val accepted = listOf(
      "https://web.push.apple.com/QGuQyavXutnMH",
      "https://fcm.googleapis.com/fcm/send/dAbc:APA91",
      "https://updates.push.services.mozilla.com/wpush/v2/gAAAA",
      "https://wns2-par02p.notify.windows.com/w/?token=BQYAAA",
    )
    val rejected = listOf(
      "https://localhost/push",
      "https://10.0.0.1/push",
      "https://evil-push.apple.com.example.org/x",
      "https://notpush.apple.com/x",
      "https://web.push.apple.com:8443/x",
      "https://user@web.push.apple.com/x",
      "not a url",
    )

    accepted.forEach { assertThat(service.subscribe("alice", it, "p256dh", "auth", "").isRight()).describedAs(it).isTrue() }
    rejected.forEach { assertThat(service.subscribe("alice", it, "p256dh", "auth", "").leftOrNull()).describedAs(it).isEqualTo(PushError.INVALID_SUBSCRIPTION) }
  }

  @Test
  fun `unknown users are rejected`() {
    assertThat(service.subscribe("ghost", "https://web.push.apple.com/abc", "p256dh", "auth", "").leftOrNull()).isEqualTo(PushError.USER_NOT_FOUND)
    assertThat(service.listSubscriptions("ghost").leftOrNull()).isEqualTo(PushError.USER_NOT_FOUND)
    assertThat(service.sendTest("ghost").leftOrNull()).isEqualTo(PushError.USER_NOT_FOUND)
  }

  @Test
  fun `unsubscribe only deletes subscriptions of the user`() {
    every { subscriptions.delete(alice.id, "https://web.push.apple.com/mine") } returns true
    every { subscriptions.delete(alice.id, "https://web.push.apple.com/foreign") } returns false

    assertThat(service.unsubscribe("alice", "https://web.push.apple.com/mine").isRight()).isTrue()
    assertThat(service.unsubscribe("alice", "https://web.push.apple.com/foreign").leftOrNull()).isEqualTo(PushError.SUBSCRIPTION_NOT_FOUND)
  }

  @Test
  fun `devices are listed oldest first`() {
    every { subscriptions.findByUser(alice.id) } returns listOf(
      subscription("https://web.push.apple.com/new", Instant.parse("2026-12-20T10:00:00Z")),
      subscription("https://web.push.apple.com/old", Instant.parse("2026-12-01T10:00:00Z")),
    )

    assertThat(service.listSubscriptions("alice").getOrNull()!!.map { it.endpoint })
      .containsExactly("https://web.push.apple.com/old", "https://web.push.apple.com/new")
  }

  @Test
  fun `push delivers to all devices and removes expired subscriptions`() {
    val ok = subscription("https://web.push.apple.com/ok")
    val gone = subscription("https://web.push.apple.com/gone")
    val failing = subscription("https://web.push.apple.com/failing")
    every { subscriptions.findByUser(alice.id) } returns listOf(ok, gone, failing)
    every { webPush.send(ok, message, keys) } returns PushDeliveryResult.DELIVERED
    every { webPush.send(gone, message, keys) } returns PushDeliveryResult.SUBSCRIPTION_GONE
    every { webPush.send(failing, message, keys) } returns PushDeliveryResult.FAILED
    every { subscriptions.delete(alice.id, gone.endpoint) } returns true

    val result = service.push(alice.id, message)

    assertThat(result).isEqualTo(PushResult(devices = 3, delivered = 1))
    verify(exactly = 1) { subscriptions.delete(alice.id, gone.endpoint) }
    verify(exactly = 0) { subscriptions.delete(alice.id, failing.endpoint) }
  }

  @Test
  fun `push without devices or keys sends nothing`() {
    every { subscriptions.findByUser(alice.id) } returns emptyList()
    assertThat(service.push(alice.id, message)).isEqualTo(PushResult(devices = 0, delivered = 0))
    verify(exactly = 0) { vapidKeyRepository.load() }

    every { subscriptions.findByUser(alice.id) } returns listOf(subscription("https://web.push.apple.com/ok"))
    every { tokenEncryption.decrypt(any()) } returns TokenError.DECRYPTION_FAILED.left()
    assertThat(service.push(alice.id, message)).isEqualTo(PushResult(devices = 1, delivered = 0))
    verify(exactly = 0) { webPush.send(any(), any(), any()) }
  }

  @Test
  fun `test notification goes to all devices of the user`() {
    val device = subscription("https://web.push.apple.com/ok")
    every { subscriptions.findByUser(alice.id) } returns listOf(device)
    every { webPush.send(device, PushNotificationService.TEST_MESSAGE, keys) } returns PushDeliveryResult.DELIVERED

    assertThat(service.sendTest("alice").getOrNull()).isEqualTo(PushResult(devices = 1, delivered = 1))
  }
}
