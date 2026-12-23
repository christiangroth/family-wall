package de.chrgroth.familywall.adapter.out.webpush

import com.sun.net.httpserver.HttpServer
import de.chrgroth.familywall.domain.model.push.PushDeliveryResult
import de.chrgroth.familywall.domain.model.push.PushMessage
import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.model.push.VapidKeys
import de.chrgroth.familywall.domain.model.user.UserId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class WebPushAdapterTests {

  private val vapidKeyPair = WebPushCrypto.generateKeyPair()
  private val vapidPublic = WebPushCrypto.base64Url(WebPushCrypto.encodePublicKey(vapidKeyPair.public as ECPublicKey))
  private val vapidPrivate = WebPushCrypto.base64Url(WebPushCrypto.encodePrivateKey(vapidKeyPair.private as ECPrivateKey))
  private val keys = VapidKeys(vapidPublic, vapidPrivate)
  private val browserKeys = WebPushCrypto.generateKeyPair()
  private val authSecret = ByteArray(16).also { SecureRandom().nextBytes(it) }
  private val message = PushMessage("Family Wall", "Test \"läuft\"", "/ui/me/notifications", "test")

  private val received = ConcurrentHashMap<String, Received>()
  private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
    createContext("/") { exchange ->
      val path = exchange.requestURI.path
      received[path] = Received(exchange.requestHeaders.toMap().mapKeys { it.key.lowercase() }.mapValues { it.value.first() }, exchange.requestBody.readBytes())
      val status = when (path) {
        "/gone" -> 410
        "/missing" -> 404
        "/broken" -> 500
        else -> 201
      }
      exchange.sendResponseHeaders(status, -1)
      exchange.close()
    }
    start()
  }

  private data class Received(val headers: Map<String, String>, val body: ByteArray)

  @AfterEach
  fun stopServer() = server.stop(0)

  private fun adapter(subject: String = "mailto:admin@example.org") = WebPushAdapter(subject)

  private fun subscription(path: String) = PushSubscription(
    endpoint = "http://127.0.0.1:${server.address.port}$path",
    userId = UserId("u-1"),
    p256dh = WebPushCrypto.base64Url(WebPushCrypto.encodePublicKey(browserKeys.public as ECPublicKey)),
    auth = WebPushCrypto.base64Url(authSecret),
    deviceLabel = "Test",
    createdAt = Instant.EPOCH,
  )

  @Test
  fun `delivers an encrypted message with vapid authorization the browser can decrypt`() {
    val result = adapter().send(subscription("/push/abc"), message, keys)

    assertThat(result).isEqualTo(PushDeliveryResult.DELIVERED)
    val request = received.getValue("/push/abc")
    assertThat(request.headers["content-encoding"]).isEqualTo("aes128gcm")
    assertThat(request.headers["ttl"]).isEqualTo("86400")
    assertThat(decrypt(request.body)).isEqualTo(WebPushAdapter.payload(message))

    val (tokenPart, keyPart) = request.headers.getValue("authorization").removePrefix("vapid ").split(", ")
    assertThat(keyPart).isEqualTo("k=$vapidPublic")
    val (header, claims, signature) = tokenPart.removePrefix("t=").split(".")
    assertThat(String(WebPushCrypto.decodeBase64(claims))).contains(""""aud":"http://127.0.0.1:${server.address.port}"""", """"sub":"mailto:admin@example.org"""")
    val valid = Signature.getInstance("SHA256withECDSAinP1363Format").run {
      initVerify(vapidKeyPair.public)
      update("$header.$claims".toByteArray())
      verify(WebPushCrypto.decodeBase64(signature))
    }
    assertThat(valid).isTrue()
  }

  @Test
  fun `expired subscriptions are reported as gone`() {
    assertThat(adapter().send(subscription("/gone"), message, keys)).isEqualTo(PushDeliveryResult.SUBSCRIPTION_GONE)
    assertThat(adapter().send(subscription("/missing"), message, keys)).isEqualTo(PushDeliveryResult.SUBSCRIPTION_GONE)
  }

  @Test
  fun `server errors and unreachable endpoints are failures`() {
    assertThat(adapter().send(subscription("/broken"), message, keys)).isEqualTo(PushDeliveryResult.FAILED)
    val unreachable = subscription("/x").copy(endpoint = "http://127.0.0.1:1/x")
    assertThat(adapter().send(unreachable, message, keys)).isEqualTo(PushDeliveryResult.FAILED)
  }

  @Test
  fun `generated vapid keys are a matching p256 key pair usable for signing`() {
    val generated = adapter().generateVapidKeys()

    assertThat(WebPushCrypto.decodeBase64(generated.publicKey)).hasSize(65)
    assertThat(WebPushCrypto.decodeBase64(generated.privateKey)).hasSize(32)
    assertThat(adapter().generateVapidKeys().publicKey).isNotEqualTo(generated.publicKey)
    val data = "check".toByteArray()
    val signature = Signature.getInstance("SHA256withECDSAinP1363Format").run {
      initSign(WebPushCrypto.decodePrivateKey(WebPushCrypto.decodeBase64(generated.privateKey)))
      update(data)
      sign()
    }
    val valid = Signature.getInstance("SHA256withECDSAinP1363Format").run {
      initVerify(WebPushCrypto.decodePublicKey(WebPushCrypto.decodeBase64(generated.publicKey)))
      update(data)
      verify(signature)
    }
    assertThat(valid).isTrue()
  }

  @Test
  fun `the default subject is used without or with an invalid configuration`() {
    adapter(WebPushAdapter.DEFAULT_SUBJECT).send(subscription("/push/default"), message, keys)
    adapter("admin@example.org").send(subscription("/push/invalid"), message, keys)

    listOf("/push/default", "/push/invalid").forEach { path ->
      val claims = received.getValue(path).headers.getValue("authorization").removePrefix("vapid t=").split(".")[1]
      assertThat(String(WebPushCrypto.decodeBase64(claims))).contains(""""sub":"https://github.com"""")
    }
  }

  @Test
  fun `vapid subject keeps mailto and reduces https urls to their origin`() {
    assertThat(WebPushAdapter.vapidSubject("mailto:me@example.org")).isEqualTo("mailto:me@example.org")
    assertThat(WebPushAdapter.vapidSubject(" https://wall.example.org/ui/me ")).isEqualTo("https://wall.example.org")
    assertThat(WebPushAdapter.vapidSubject("http://wall.example.org")).isNull()
    assertThat(WebPushAdapter.vapidSubject("mailto:")).isNull()
  }

  @Test
  fun `payload is valid json with escaped content`() {
    val payload = WebPushAdapter.payload(PushMessage("Say \"hi\"", "line1\nline2", "/ui/dashboard", "test"))

    assertThat(payload).isEqualTo("""{"title":"Say \"hi\"","body":"line1\nline2","link":"/ui/dashboard","tag":"test"}""")
  }

  private fun decrypt(body: ByteArray): String {
    val buffer = ByteBuffer.wrap(body)
    val salt = ByteArray(16).also { buffer.get(it) }
    buffer.getInt()
    val asPublic = ByteArray(buffer.get().toInt()).also { buffer.get(it) }
    val ciphertext = ByteArray(buffer.remaining()).also { buffer.get(it) }
    val ecdhSecret = KeyAgreement.getInstance("ECDH").run {
      init(browserKeys.private)
      doPhase(WebPushCrypto.decodePublicKey(asPublic), true)
      generateSecret()
    }
    val uaPublic = WebPushCrypto.encodePublicKey(browserKeys.public as ECPublicKey)
    val (cek, nonce) = WebPushCrypto.deriveContentKeys(ecdhSecret, authSecret, uaPublic, asPublic, salt)
    val plaintext = Cipher.getInstance("AES/GCM/NoPadding").run {
      init(Cipher.DECRYPT_MODE, SecretKeySpec(cek, "AES"), GCMParameterSpec(128, nonce))
      doFinal(ciphertext)
    }
    return String(plaintext.copyOf(plaintext.size - 1))
  }
}
