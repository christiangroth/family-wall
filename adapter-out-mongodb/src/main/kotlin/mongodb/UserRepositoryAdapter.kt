package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import com.mongodb.client.model.Updates
import de.chrgroth.familywall.domain.model.user.DashboardTab
import de.chrgroth.familywall.domain.model.user.DisplaySettings
import de.chrgroth.familywall.domain.model.user.FontSize
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.Instant
import java.util.UUID

/** Users in MongoDB; reads go through a short-lived [UserCache] that every write here clears. */
@ApplicationScoped
class UserRepositoryAdapter(
  private val userDocumentRepository: UserDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : UserRepositoryPort {
  private val cache = UserCache()

  override fun findById(id: UserId): User? = cache.byId(id.value) {
    mongoQueryMetrics.timed("app_user.findById") {
      userDocumentRepository.findById(id.value)?.toDomain()
    }
  }

  override fun findByUsername(username: Username): User? = cache.byUsername(username.value) {
    mongoQueryMetrics.timed("app_user.findByUsername") {
      userDocumentRepository.find(USERNAME_FIELD, username.value).firstResult()?.toDomain()
    }
  }

  override fun findAll(): List<User> =
    mongoQueryMetrics.timed("app_user.findAll") {
      userDocumentRepository.listAll().map { it.toDomain() }
    }

  override fun save(user: User) = writing {
    mongoQueryMetrics.timed("app_user.save") {
      val doc = user.toDocument()
      userDocumentRepository.mongoCollection().replaceOne(
        Filters.eq(ID_FIELD, user.id.value),
        doc,
        ReplaceOptions().upsert(true),
      )
    }
  }

  override fun delete(id: UserId) = writing {
    mongoQueryMetrics.timed("app_user.delete") {
      userDocumentRepository.mongoCollection().deleteOne(
        Filters.eq(ID_FIELD, id.value),
      )
    }
  }

  override fun backfillCreatedAtAndActive() = writing {
    mongoQueryMetrics.timed("app_user.backfillCreatedAtAndActive") {
      userDocumentRepository.mongoCollection().updateMany(
        Filters.exists(CREATED_AT_FIELD, false),
        Updates.combine(
          Updates.set(CREATED_AT_FIELD, Instant.now()),
          Updates.set(ACTIVE_FIELD, true),
        ),
      )
      userDocumentRepository.mongoCollection().updateMany(
        Filters.exists(ACTIVE_FIELD, false),
        Updates.set(ACTIVE_FIELD, true),
      )
    }
  }

  override fun backfillUserIds() = writing {
    mongoQueryMetrics.timed("app_user.backfillUserIds") {
      val docsToMigrate = userDocumentRepository.listAll()
        .filterNot { runCatching { UUID.fromString(it.id) }.isSuccess }
      docsToMigrate.forEach { legacyDoc ->
        val migratedDoc = UserDocument().also { doc ->
          doc.id = UUID.randomUUID().toString()
          doc.username = legacyDoc.username
          doc.passwordHash = legacyDoc.passwordHash
          doc.roles = legacyDoc.roles
          doc.createdAt = legacyDoc.createdAt
          doc.lastLoginAt = legacyDoc.lastLoginAt
          doc.active = legacyDoc.active
          doc.visibleTabs = legacyDoc.visibleTabs
          doc.fontSize = legacyDoc.fontSize
        }
        userDocumentRepository.persist(migratedDoc)
        userDocumentRepository.mongoCollection().deleteOne(Filters.eq(ID_FIELD, legacyDoc.id))
      }
    }
  }

  private fun writing(write: () -> Unit) {
    try {
      write()
    } finally {
      cache.invalidate()
    }
  }

  private fun UserDocument.toDomain() = User(
    id = UserId(id),
    username = Username(username),
    passwordHash = passwordHash,
    roles = roles.mapNotNull { runCatching { UserRole.valueOf(it) }.getOrNull() }.toSet(),
    createdAt = createdAt,
    lastLoginAt = lastLoginAt,
    active = active,
    sessionInvalidatedAt = sessionInvalidatedAt,
    displaySettings = displaySettings(),
  )

  // users stored before the display settings existed (or with only unknown values) get the defaults
  private fun UserDocument.displaySettings(): DisplaySettings {
    val tabs = visibleTabs.orEmpty().mapNotNull { runCatching { DashboardTab.valueOf(it) }.getOrNull() }.toSet()
    return DisplaySettings(
      visibleTabs = tabs.ifEmpty { DisplaySettings.DEFAULT.visibleTabs },
      fontSize = fontSize?.let { runCatching { FontSize.valueOf(it) }.getOrNull() } ?: DisplaySettings.DEFAULT.fontSize,
    )
  }

  private fun User.toDocument() = UserDocument().also { doc ->
    doc.id = id.value
    doc.username = username.value
    doc.passwordHash = passwordHash
    doc.roles = roles.map { it.name }.toSet()
    doc.createdAt = createdAt
    doc.lastLoginAt = lastLoginAt
    doc.active = active
    doc.sessionInvalidatedAt = sessionInvalidatedAt
    doc.visibleTabs = displaySettings.orderedTabs.map { it.name }
    doc.fontSize = displaySettings.fontSize.name
  }

  companion object {
    internal const val ID_FIELD = "_id"
    internal const val USERNAME_FIELD = "username"
    private const val CREATED_AT_FIELD = "createdAt"
    private const val ACTIVE_FIELD = "active"
  }
}
