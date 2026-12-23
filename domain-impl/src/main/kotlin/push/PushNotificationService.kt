package de.chrgroth.familywall.domain.push

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.PushError
import de.chrgroth.familywall.domain.model.push.PushDeliveryResult
import de.chrgroth.familywall.domain.model.push.PushMessage
import de.chrgroth.familywall.domain.model.push.PushResult
import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.push.PushNotificationPort
import de.chrgroth.familywall.domain.port.push.PushSettingsPort
import de.chrgroth.familywall.domain.port.push.PushSubscriptionRepositoryPort
import de.chrgroth.familywall.domain.port.push.WebPushPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.net.URI
import java.net.URISyntaxException
import java.time.Instant

/**
 * Web Push devices of the users and delivery to them. Subscriptions the push service reports as gone (expired or revoked in the
 * browser) are removed on the first failed delivery.
 */
@ApplicationScoped
class PushNotificationService(
  private val users: UserRepositoryPort,
  private val subscriptions: PushSubscriptionRepositoryPort,
  private val webPush: WebPushPort,
) : PushSettingsPort, PushNotificationPort {

  override fun isAvailable(): Boolean = webPush.publicKey() != null

  override fun getPublicKey(): Either<DomainError, String> = webPush.publicKey()?.right() ?: PushError.NOT_CONFIGURED.left()

  override fun listSubscriptions(username: String): Either<DomainError, List<PushSubscription>> =
    withUser(username) { user -> subscriptions.findByUser(user.id).sortedBy { it.createdAt }.right() }

  override fun subscribe(username: String, endpoint: String, p256dh: String, auth: String, deviceLabel: String): Either<DomainError, Unit> =
    withUser(username) { user ->
      val cleanEndpoint = endpoint.trim()
      if (!isValidSubscription(cleanEndpoint, p256dh, auth)) return@withUser PushError.INVALID_SUBSCRIPTION.left()
      val label = deviceLabel.trim().take(MAX_DEVICE_LABEL_LENGTH).ifBlank { DEFAULT_DEVICE_LABEL }
      subscriptions.upsert(PushSubscription(cleanEndpoint, user.id, p256dh.trim(), auth.trim(), label, Instant.now()))
      logger.info { "Registered push subscription for device '$label' of ${user.username.value}" }
      Unit.right()
    }

  override fun unsubscribe(username: String, endpoint: String): Either<DomainError, Unit> =
    withUser(username) { user ->
      if (subscriptions.delete(user.id, endpoint.trim())) {
        logger.info { "Removed push subscription of ${user.username.value}" }
        Unit.right()
      } else {
        PushError.SUBSCRIPTION_NOT_FOUND.left()
      }
    }

  override fun sendTest(username: String): Either<DomainError, PushResult> =
    withUser(username) { user ->
      if (!isAvailable()) return@withUser PushError.NOT_CONFIGURED.left()
      val result = push(user.id, TEST_MESSAGE)
      logger.info { "Sent test notification of ${user.username.value} to ${result.delivered}/${result.devices} device(s)" }
      result.right()
    }

  override fun push(userId: UserId, message: PushMessage): PushResult {
    val devices = subscriptions.findByUser(userId)
    if (devices.isEmpty() || !isAvailable()) return PushResult(devices = devices.size, delivered = 0)
    val delivered = devices.count { subscription ->
      when (webPush.send(subscription, message)) {
        PushDeliveryResult.DELIVERED -> true
        PushDeliveryResult.SUBSCRIPTION_GONE -> {
          logger.info { "Removing expired push subscription of device '${subscription.deviceLabel}'" }
          subscriptions.delete(userId, subscription.endpoint)
          false
        }
        PushDeliveryResult.FAILED -> false
      }
    }
    return PushResult(devices = devices.size, delivered = delivered)
  }

  private fun isValidSubscription(endpoint: String, p256dh: String, auth: String): Boolean =
    endpoint.length <= MAX_ENDPOINT_LENGTH && isKnownPushService(endpoint) &&
      p256dh.isNotBlank() && p256dh.length <= MAX_KEY_LENGTH && auth.isNotBlank() && auth.length <= MAX_KEY_LENGTH

  /** The server posts to the endpoint, so only https URLs of the browsers' push services are accepted (no requests to arbitrary hosts). */
  private fun isKnownPushService(endpoint: String): Boolean {
    val uri = try {
      URI(endpoint)
    } catch (_: URISyntaxException) {
      return false
    }
    val host = uri.host?.lowercase() ?: return false
    return uri.scheme == "https" && uri.port == -1 && uri.userInfo == null && PUSH_SERVICE_HOSTS.any { host == it || host.endsWith(".$it") }
  }

  private fun <T> withUser(username: String, action: (User) -> Either<DomainError, T>): Either<DomainError, T> =
    users.findByUsername(Username(username))?.let(action) ?: PushError.USER_NOT_FOUND.left()

  companion object : KLogging() {
    private const val MAX_DEVICE_LABEL_LENGTH = 100
    private const val MAX_ENDPOINT_LENGTH = 2048
    private const val MAX_KEY_LENGTH = 200
    private const val DEFAULT_DEVICE_LABEL = "Unbekanntes Gerät"

    /** Push services of Safari/iOS, Chromium based browsers, Firefox and Edge (the host itself or any subdomain). */
    internal val PUSH_SERVICE_HOSTS = listOf("push.apple.com", "fcm.googleapis.com", "android.googleapis.com", "push.services.mozilla.com", "notify.windows.com")
    internal val TEST_MESSAGE = PushMessage(
      title = "Family Wall",
      body = "Test-Benachrichtigung: Push funktioniert auf diesem Gerät.",
      link = "/ui/me/notifications",
      tag = "test",
    )
  }
}
