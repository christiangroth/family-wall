package de.chrgroth.familywall.adapter.out.webpush

import de.chrgroth.familywall.domain.model.push.PushDeliveryResult
import de.chrgroth.familywall.domain.model.push.PushMessage
import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.model.push.VapidKeys
import de.chrgroth.familywall.domain.port.push.WebPushPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.time.Duration
import java.time.Instant

/**
 * Delivers encrypted Web Push messages to the push service endpoint of each subscribed browser and generates the VAPID key pair, which
 * the domain stores. The VAPID subject has a working default, so Web Push needs no configuration.
 */
@ApplicationScoped
@Suppress("TooGenericExceptionCaught")
class WebPushAdapter(
  @ConfigProperty(name = "app.webpush.subject", defaultValue = DEFAULT_SUBJECT)
  configuredSubject: String,
) : WebPushPort {

  private val subject: String = vapidSubject(configuredSubject) ?: DEFAULT_SUBJECT.also {
    logger.warn { "Invalid VAPID subject '$configuredSubject' (mailto: or https: URL expected), using $DEFAULT_SUBJECT" }
  }

  override fun generateVapidKeys(): VapidKeys {
    val keyPair = WebPushCrypto.generateKeyPair()
    return VapidKeys(
      publicKey = WebPushCrypto.base64Url(WebPushCrypto.encodePublicKey(keyPair.public as ECPublicKey)),
      privateKey = WebPushCrypto.base64Url(WebPushCrypto.encodePrivateKey(keyPair.private as ECPrivateKey)),
    )
  }

  override fun send(subscription: PushSubscription, message: PushMessage, keys: VapidKeys): PushDeliveryResult = try {
    val endpoint = URI.create(subscription.endpoint)
    val body = WebPushCrypto.encrypt(
      payload = payload(message).toByteArray(),
      uaPublic = WebPushCrypto.decodeBase64(subscription.p256dh),
      authSecret = WebPushCrypto.decodeBase64(subscription.auth),
    )
    val authorization = WebPushCrypto.vapidAuthorization(
      audience = "${endpoint.scheme}://${endpoint.authority}",
      subject = subject,
      publicKey = WebPushCrypto.decodeBase64(keys.publicKey),
      privateKey = WebPushCrypto.decodeBase64(keys.privateKey),
      expiresAtEpochSeconds = Instant.now().plus(TOKEN_VALIDITY).epochSecond,
    )
    val request = HttpRequest.newBuilder(endpoint)
      .timeout(REQUEST_TIMEOUT)
      .header("Authorization", authorization)
      .header("Content-Encoding", "aes128gcm")
      .header("Content-Type", "application/octet-stream")
      .header("TTL", TIME_TO_LIVE_SECONDS.toString())
      .header("Urgency", "normal")
      .POST(HttpRequest.BodyPublishers.ofByteArray(body))
      .build()
    val response = httpClient.value.send(request, HttpResponse.BodyHandlers.ofString())
    when (response.statusCode()) {
      in HTTP_SUCCESS -> PushDeliveryResult.DELIVERED
      HTTP_NOT_FOUND, HTTP_GONE -> PushDeliveryResult.SUBSCRIPTION_GONE
      else -> {
        logger.warn { "Push to device '${subscription.deviceLabel}' failed with status ${response.statusCode()}: ${response.body().take(MAX_LOGGED_BODY)}" }
        PushDeliveryResult.FAILED
      }
    }
  } catch (e: Exception) {
    logger.error(e) { "Failed to send push notification to device '${subscription.deviceLabel}'" }
    PushDeliveryResult.FAILED
  }

  companion object : KLogging() {
    /** Push services only need a way to identify the sender; without a configured contact this generic https origin is used. */
    internal const val DEFAULT_SUBJECT = "https://github.com"

    private val HTTP_SUCCESS = 200..299
    private const val HTTP_NOT_FOUND = 404
    private const val HTTP_GONE = 410
    private const val TIME_TO_LIVE_SECONDS = 24 * 60 * 60
    private const val MAX_LOGGED_BODY = 300
    private val TOKEN_VALIDITY: Duration = Duration.ofHours(12)
    private val REQUEST_TIMEOUT: Duration = Duration.ofSeconds(10)

    // lazy so the JDK HttpClient (initialized at run time in the native image) is not created during build-time class initialization
    private val httpClient: Lazy<HttpClient> = lazy { HttpClient.newBuilder().connectTimeout(REQUEST_TIMEOUT).build() }

    internal fun payload(message: PushMessage): String = with(WebPushCrypto) {
      """{"title":${jsonString(message.title)},"body":${jsonString(message.body)},"link":${jsonString(message.link)},"tag":${jsonString(message.tag)}}"""
    }

    /** Push services require a `mailto:` or an `https:` URL; an https URL is reduced to its origin. Returns null for other values. */
    internal fun vapidSubject(configured: String): String? {
      val value = configured.trim()
      return when {
        value.startsWith("mailto:") && value.length > "mailto:".length -> value
        value.startsWith("https://") -> try {
          URI.create(value).let { uri -> uri.authority?.let { "https://$it" } }
        } catch (_: IllegalArgumentException) {
          null
        }
        else -> null
      }
    }
  }
}
