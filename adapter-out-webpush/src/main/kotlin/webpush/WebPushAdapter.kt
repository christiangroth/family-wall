package de.chrgroth.familywall.adapter.out.webpush

import de.chrgroth.familywall.domain.model.push.PushDeliveryResult
import de.chrgroth.familywall.domain.model.push.PushMessage
import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.port.push.WebPushPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.Signature
import java.time.Duration
import java.time.Instant
import java.util.Optional

/**
 * Delivers encrypted Web Push messages to the push service endpoint of each subscribed browser. The VAPID key pair and subject come from
 * the configuration; without a complete and valid configuration Web Push is disabled ([publicKey] returns null).
 */
@ApplicationScoped
@Suppress("TooGenericExceptionCaught")
class WebPushAdapter(
  @param:ConfigProperty(name = "app.webpush.public-key")
  private val configuredPublicKey: Optional<String>,
  @param:ConfigProperty(name = "app.webpush.private-key")
  private val configuredPrivateKey: Optional<String>,
  @param:ConfigProperty(name = "app.webpush.subject")
  private val configuredSubject: Optional<String>,
) : WebPushPort {

  private val vapid: VapidConfig? by lazy { vapidConfig(configuredPublicKey.orElse(""), configuredPrivateKey.orElse(""), configuredSubject.orElse("")) }

  override fun publicKey(): String? = vapid?.publicKey

  override fun send(subscription: PushSubscription, message: PushMessage): PushDeliveryResult {
    val config = vapid ?: return PushDeliveryResult.FAILED
    return try {
      val endpoint = URI.create(subscription.endpoint)
      val body = WebPushCrypto.encrypt(
        payload = payload(message).toByteArray(),
        uaPublic = WebPushCrypto.decodeBase64(subscription.p256dh),
        authSecret = WebPushCrypto.decodeBase64(subscription.auth),
      )
      val authorization = WebPushCrypto.vapidAuthorization(
        audience = "${endpoint.scheme}://${endpoint.authority}",
        subject = config.subject,
        publicKey = WebPushCrypto.decodeBase64(config.publicKey),
        privateKey = WebPushCrypto.decodeBase64(config.privateKey),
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
  }

  internal data class VapidConfig(val publicKey: String, val privateKey: String, val subject: String)

  companion object : KLogging() {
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

    /**
     * Validates the configured VAPID values: both keys must be a matching raw P-256 key pair (base64url) and the subject a `mailto:` or
     * `https:` URL (an https URL is reduced to its origin, as push services expect). Returns null, with a hint in the log, otherwise.
     */
    internal fun vapidConfig(publicKey: String, privateKey: String, subject: String): VapidConfig? {
      if (publicKey.isBlank() && privateKey.isBlank() && subject.isBlank()) {
        logger.info { "Web Push is disabled: set APP_WEBPUSH_PUBLIC_KEY, APP_WEBPUSH_PRIVATE_KEY and APP_WEBPUSH_SUBJECT to enable it" }
        return null
      }
      val normalizedSubject = vapidSubject(subject)
      if (normalizedSubject == null) {
        logger.warn { "Web Push is disabled: APP_WEBPUSH_SUBJECT must be a mailto: or https: URL" }
        return null
      }
      if (!isMatchingKeyPair(publicKey, privateKey)) {
        logger.warn { "Web Push is disabled: APP_WEBPUSH_PUBLIC_KEY and APP_WEBPUSH_PRIVATE_KEY are missing or not a matching P-256 key pair" }
        return null
      }
      return VapidConfig(publicKey.trim(), privateKey.trim(), normalizedSubject)
    }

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

    private fun isMatchingKeyPair(publicKey: String, privateKey: String): Boolean = try {
      val data = "vapid-key-check".toByteArray()
      val signature = Signature.getInstance("SHA256withECDSAinP1363Format").run {
        initSign(WebPushCrypto.decodePrivateKey(WebPushCrypto.decodeBase64(privateKey)))
        update(data)
        sign()
      }
      Signature.getInstance("SHA256withECDSAinP1363Format").run {
        initVerify(WebPushCrypto.decodePublicKey(WebPushCrypto.decodeBase64(publicKey)))
        update(data)
        verify(signature)
      }
    } catch (e: Exception) {
      logger.debug(e) { "Invalid VAPID key pair" }
      false
    }
  }
}
