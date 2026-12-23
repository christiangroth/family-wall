package de.chrgroth.familywall.domain.model.push

import de.chrgroth.familywall.domain.model.user.UserId
import java.time.Instant

/**
 * A Web Push subscription of one browser or installed web app of a user, as delivered by `PushManager.subscribe()`.
 * [p256dh] and [auth] are the base64url encoded client keys used to encrypt the payload; the [endpoint] identifies the device.
 */
data class PushSubscription(
  val endpoint: String,
  val userId: UserId,
  val p256dh: String,
  val auth: String,
  val deviceLabel: String,
  val createdAt: Instant,
)

/** A notification to show on the user's devices. Notifications with the same [tag] replace each other on a device. */
data class PushMessage(
  val title: String,
  val body: String,
  val link: String,
  val tag: String,
)

enum class PushDeliveryResult {
  DELIVERED,

  /** The push service reports the subscription as expired or unsubscribed; it should be removed. */
  SUBSCRIPTION_GONE,
  FAILED,
}

data class PushResult(
  val devices: Int,
  val delivered: Int,
)

/** VAPID key pair identifying this server against the push services, both base64url encoded (raw P-256 point and scalar). */
data class VapidKeys(
  val publicKey: String,
  val privateKey: String,
)

/** Persisted form of [VapidKeys]: the private key is encrypted at rest. */
data class StoredVapidKeys(
  val publicKey: String,
  val encryptedPrivateKey: String,
)
