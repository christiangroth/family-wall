package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.adapter.`in`.web.CsrfTokenService
import de.chrgroth.familywall.domain.model.push.PushDeliveryResult
import de.chrgroth.familywall.domain.model.push.PushMessage
import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.model.push.VapidKeys
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.push.PushSubscriptionRepositoryPort
import de.chrgroth.familywall.domain.port.push.VapidKeyRepositoryPort
import de.chrgroth.familywall.domain.port.push.WebPushPort
import io.quarkus.test.InjectMock
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import io.restassured.specification.RequestSpecification
import jakarta.inject.Inject
import jakarta.ws.rs.core.MediaType
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.not
import org.hamcrest.Matchers.anyOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.Instant
import java.util.UUID

@QuarkusTest
@TestSecurity(user = "push-owner", roles = ["USER"])
class PushNotificationApiTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var subscriptionRepository: PushSubscriptionRepositoryPort

  @Inject
  lateinit var csrfTokenService: CsrfTokenService

  @Inject
  lateinit var vapidKeyRepository: VapidKeyRepositoryPort

  @InjectMock
  lateinit var webPush: WebPushPort

  private lateinit var owner: User
  private lateinit var other: User
  private val nonce = "push-api-test-nonce"
  private val base = "/ui/me/notifications"

  // Fresh users for every test, so subscriptions of other tests never interfere.
  @BeforeEach
  fun setUp() {
    owner = freshUser("push-owner")
    other = freshUser("push-other")
    `when`(webPush.generateVapidKeys()).thenReturn(VapidKeys("BTestPublicKey", "test-private-key"))
  }

  private fun freshUser(name: String): User {
    userRepository.findByUsername(Username(name))?.let { userRepository.delete(it.id) }
    return User(UserId(UUID.randomUUID().toString()), Username(name), "hash", setOf(UserRole.USER), Instant.now()).also { userRepository.save(it) }
  }

  private fun withCsrf(): RequestSpecification =
    given().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", csrfTokenService.tokenForNonce(nonce)).contentType(MediaType.APPLICATION_JSON)

  // Mockito matchers return null, which Kotlin rejects for non-null parameters, so a placeholder is handed over instead.
  private fun anySubscription(): PushSubscription =
    ArgumentMatchers.any(PushSubscription::class.java) ?: PushSubscription("", UserId(""), "", "", "", Instant.EPOCH)

  private fun anyMessage(): PushMessage = ArgumentMatchers.any(PushMessage::class.java) ?: PushMessage("", "", "", "")

  private fun anyKeys(): VapidKeys = ArgumentMatchers.any(VapidKeys::class.java) ?: VapidKeys("", "")

  private fun endpoint() = "https://web.push.apple.com/${UUID.randomUUID()}"

  private fun subscribeBody(endpoint: String, label: String = "iPhone (Web-App)") =
    """{"endpoint":"$endpoint","p256dh":"BKeyOfTheBrowser","auth":"authSecret","deviceLabel":"$label"}"""

  @Test
  fun `settings page lists the devices of the user only`() {
    subscriptionRepository.upsert(PushSubscription(endpoint(), owner.id, "p", "a", "Mein iPhone", Instant.now()))
    subscriptionRepository.upsert(PushSubscription(endpoint(), other.id, "p", "a", "Fremdes Gerät", Instant.now()))

    given().`when`().get(base).then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("Benachrichtigungen"), containsString("Mein iPhone"), containsString("Test-Benachrichtigung senden"))
      .body(not(containsString("Fremdes Gerät")), not(containsString("push-not-configured")))
  }

  @Test
  fun `vapid keys are generated on first use and stored with the private key encrypted`() {
    val publicKey = given().`when`().get("$base/public-key").then()
      .statusCode(200)
      .extract().path<String>("publicKey")

    val stored = vapidKeyRepository.load()
    assertThat(stored).isNotNull
    assertThat(stored!!.publicKey).isEqualTo(publicKey)
    assertThat(stored.encryptedPrivateKey).isNotEqualTo("test-private-key")
    given().`when`().get("$base/public-key").then().statusCode(200).body("publicKey", equalTo(publicKey))
  }

  @Test
  fun `personal area links to the notification settings`() {
    given().`when`().get("/ui/me").then()
      .statusCode(200)
      .body(containsString("href=\"/ui/me/notifications\""))
  }

  @Test
  fun `subscribe stores the device for the logged in user`() {
    val endpoint = endpoint()

    withCsrf().body(subscribeBody(endpoint)).`when`().post("$base/subscriptions").then()
      .statusCode(200)
      .body("status", equalTo("ok"))

    assertThat(subscriptionRepository.findByUser(owner.id).map { it.endpoint to it.deviceLabel }).containsExactly(endpoint to "iPhone (Web-App)")
    assertThat(subscriptionRepository.findByUser(other.id)).isEmpty()
  }

  @Test
  fun `subscribe rejects invalid subscriptions`() {
    withCsrf().body(subscribeBody("http://insecure.example.org/1")).`when`().post("$base/subscriptions").then()
      .statusCode(400)
      .body("message", equalTo("Das Abonnement des Browsers ist ungültig."))
  }

  @Test
  fun `mutations without csrf token are rejected`() {
    given().contentType(MediaType.APPLICATION_JSON).body(subscribeBody(endpoint())).`when`().post("$base/subscriptions").then().statusCode(403)
    given().contentType(MediaType.APPLICATION_JSON).body("""{"endpoint":"x"}""").`when`().post("$base/subscriptions/remove").then().statusCode(403)
    given().`when`().post("$base/test").then().statusCode(403)
    given().cookie("_csrf-nonce", nonce).header("X-CSRF-Token", "falsch").contentType(MediaType.APPLICATION_JSON).body(subscribeBody(endpoint()))
      .`when`().post("$base/subscriptions").then().statusCode(403)

    assertThat(subscriptionRepository.findByUser(owner.id)).isEmpty()
    verify(webPush, never()).send(anySubscription(), anyMessage(), anyKeys())
  }

  @Test
  fun `devices of other users cannot be removed`() {
    val foreign = endpoint()
    subscriptionRepository.upsert(PushSubscription(foreign, other.id, "p", "a", "Fremdes Gerät", Instant.now()))

    withCsrf().body("""{"endpoint":"$foreign"}""").`when`().post("$base/subscriptions/remove").then().statusCode(404)

    assertThat(subscriptionRepository.findByUser(other.id)).hasSize(1)
  }

  @Test
  fun `own devices can be removed`() {
    val own = endpoint()
    subscriptionRepository.upsert(PushSubscription(own, owner.id, "p", "a", "Mein iPhone", Instant.now()))

    withCsrf().body("""{"endpoint":"$own"}""").`when`().post("$base/subscriptions/remove").then().statusCode(200)

    assertThat(subscriptionRepository.findByUser(owner.id)).isEmpty()
  }

  @Test
  fun `test notification is sent to the devices of the user and expired ones are removed`() {
    val active = PushSubscription(endpoint(), owner.id, "p", "a", "Mein iPhone", Instant.now())
    val expired = PushSubscription(endpoint(), owner.id, "p", "a", "Alter Laptop", Instant.now())
    val foreign = PushSubscription(endpoint(), other.id, "p", "a", "Fremdes Gerät", Instant.now())
    listOf(active, expired, foreign).forEach { subscriptionRepository.upsert(it) }
    `when`(webPush.send(anySubscription(), anyMessage(), anyKeys())).thenAnswer { invocation ->
      if ((invocation.arguments[0] as PushSubscription).endpoint == expired.endpoint) PushDeliveryResult.SUBSCRIPTION_GONE else PushDeliveryResult.DELIVERED
    }

    withCsrf().`when`().post("$base/test").then()
      .statusCode(200)
      .body("devices", equalTo(2))
      .body("delivered", equalTo(1))
      .body("message", equalTo("Test-Benachrichtigung an 1 von 2 Gerät(en) zugestellt."))

    assertThat(subscriptionRepository.findByUser(owner.id).map { it.endpoint }).containsExactly(active.endpoint)
    assertThat(subscriptionRepository.findByUser(other.id)).hasSize(1)
  }

  @Test
  fun `test notification without devices explains what to do`() {
    withCsrf().`when`().post("$base/test").then()
      .statusCode(200)
      .body("devices", equalTo(0))
      .body("message", equalTo("Es ist noch kein Gerät für Benachrichtigungen eingerichtet."))
  }
}

@QuarkusTest
class PushNotificationUnauthenticatedTests {

  @Test
  fun `notification settings require a login`() {
    given().redirects().follow(false).`when`().get("/ui/me/notifications").then().statusCode(307)
    given().redirects().follow(false).`when`().get("/ui/me/notifications/public-key").then().statusCode(307)
    given().redirects().follow(false).contentType(MediaType.APPLICATION_JSON).header("X-CSRF-Token", "x").body("{}")
      .`when`().post("/ui/me/notifications/subscriptions").then().statusCode(anyOf(equalTo(307), equalTo(401), equalTo(403)))
  }
}
