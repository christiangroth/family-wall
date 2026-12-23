package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.push.PushSubscription
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.push.PushSubscriptionRepositoryPort
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
class PushSubscriptionRepositoryAdapter(
  private val documents: PushSubscriptionDocumentRepository,
  private val metrics: MongoQueryMetrics,
) : PushSubscriptionRepositoryPort {

  override fun findByUser(userId: UserId): List<PushSubscription> =
    metrics.timed("push.subscription.find-by-user") {
      documents.find(USER_ID_FIELD, userId.value).list().map { it.toDomain() }
    }

  override fun upsert(subscription: PushSubscription) {
    metrics.timed("push.subscription.upsert") {
      val document = PushSubscriptionDocument().apply {
        endpoint = subscription.endpoint
        userId = subscription.userId.value
        p256dh = subscription.p256dh
        auth = subscription.auth
        deviceLabel = subscription.deviceLabel
        createdAt = subscription.createdAt
      }
      documents.mongoCollection().replaceOne(Filters.eq("_id", subscription.endpoint), document, ReplaceOptions().upsert(true))
    }
  }

  override fun delete(userId: UserId, endpoint: String): Boolean =
    metrics.timed("push.subscription.delete") {
      documents.mongoCollection().deleteOne(Filters.and(Filters.eq("_id", endpoint), Filters.eq(USER_ID_FIELD, userId.value))).deletedCount > 0
    }

  private fun PushSubscriptionDocument.toDomain(): PushSubscription =
    PushSubscription(
      endpoint = endpoint,
      userId = UserId(userId),
      p256dh = p256dh,
      auth = auth,
      deviceLabel = deviceLabel,
      createdAt = createdAt,
    )

  companion object {
    internal const val USER_ID_FIELD = "userId"
  }
}
