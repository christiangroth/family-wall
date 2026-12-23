package de.chrgroth.familywall.domain.port.push

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.push.PushDeliveryResult
import de.chrgroth.familywall.domain.model.push.PushMessage
import de.chrgroth.familywall.domain.model.push.PushResult
import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.model.user.UserId

/** Push notification devices of the logged-in user. */
interface PushSettingsPort {
  /** Whether push is available at all (VAPID keys are configured). */
  fun isAvailable(): Boolean

  /** Public VAPID key the browser needs as `applicationServerKey` to subscribe. */
  fun getPublicKey(): Either<DomainError, String>
  fun listSubscriptions(username: String): Either<DomainError, List<PushSubscription>>
  fun subscribe(username: String, endpoint: String, p256dh: String, auth: String, deviceLabel: String): Either<DomainError, Unit>
  fun unsubscribe(username: String, endpoint: String): Either<DomainError, Unit>

  /** Pushes a test notification to all devices of the user. */
  fun sendTest(username: String): Either<DomainError, PushResult>
}

/** Sends notifications to all devices of a user; for domain services that notify users about events. */
interface PushNotificationPort {
  fun push(userId: UserId, message: PushMessage): PushResult
}

interface PushSubscriptionRepositoryPort {
  fun findByUser(userId: UserId): List<PushSubscription>

  /** Inserts or replaces the subscription with the same endpoint (a browser re-subscribing may switch users). */
  fun upsert(subscription: PushSubscription)

  /** Deletes the subscription only if it belongs to [userId]; returns whether one was deleted. */
  fun delete(userId: UserId, endpoint: String): Boolean
}

interface WebPushPort {
  /** Public VAPID key (base64url, raw P-256 point), or null if Web Push is not configured. */
  fun publicKey(): String?
  fun send(subscription: PushSubscription, message: PushMessage): PushDeliveryResult
}
