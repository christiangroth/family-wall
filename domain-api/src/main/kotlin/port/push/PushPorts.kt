package de.chrgroth.familywall.domain.port.push

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.push.PushDeliveryResult
import de.chrgroth.familywall.domain.model.push.PushMessage
import de.chrgroth.familywall.domain.model.push.PushResult
import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.model.push.StoredVapidKeys
import de.chrgroth.familywall.domain.model.push.VapidKeys
import de.chrgroth.familywall.domain.model.user.UserId

/** Push notification devices of the logged-in user. */
interface PushSettingsPort {
  /** Whether push is available (the VAPID key pair could be loaded or generated). */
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

/** Application-wide VAPID key pair; the private key is stored encrypted. */
interface VapidKeyRepositoryPort {
  fun load(): StoredVapidKeys?

  /**
   * Stores [keys] unless a key pair is stored already and returns the stored pair: [keys] or the pair stored before, e.g. by a
   * concurrent first use. This way there is only ever one key pair.
   */
  fun saveIfAbsent(keys: StoredVapidKeys): StoredVapidKeys
}

interface WebPushPort {
  /** Generates a new VAPID key pair (P-256). */
  fun generateVapidKeys(): VapidKeys
  fun send(subscription: PushSubscription, message: PushMessage, keys: VapidKeys): PushDeliveryResult
}
