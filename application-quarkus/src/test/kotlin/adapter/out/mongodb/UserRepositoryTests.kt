package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.MongoClient
import de.chrgroth.familywall.domain.model.user.DashboardTab
import de.chrgroth.familywall.domain.model.user.DisplaySettings
import de.chrgroth.familywall.domain.model.user.FontSize
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.bson.Document
import org.eclipse.microprofile.config.inject.ConfigProperty
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

@QuarkusTest
class UserRepositoryTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var mongoClient: MongoClient

  @ConfigProperty(name = "quarkus.mongodb.database")
  lateinit var databaseName: String

  @Test
  fun `findByUsername returns null when user does not exist`() {
    assertThat(userRepository.findByUsername(Username("unknown-user"))).isNull()
  }

  @Test
  fun `save creates user and findByUsername retrieves it`() {
    val username = "test-${UUID.randomUUID()}"
    val user = User(
      id = UserId(UUID.randomUUID().toString()),
      username = Username(username),
      passwordHash = "hashed-password",
      roles = setOf(UserRole.USER),
      createdAt = Instant.now(),
    )

    userRepository.save(user)

    val found = userRepository.findByUsername(Username(username))
    assertThat(found).isNotNull()
    assertThat(found!!.username).isEqualTo(Username(username))
    assertThat(found.id).isEqualTo(user.id)
    assertThat(found.passwordHash).isEqualTo("hashed-password")
    assertThat(found.roles).containsExactly(UserRole.USER)
  }

  @Test
  fun `save updates existing user`() {
    val username = "test-${UUID.randomUUID()}"
    val original = User(
      id = UserId(UUID.randomUUID().toString()),
      username = Username(username),
      passwordHash = "original-hash",
      roles = setOf(UserRole.USER),
      createdAt = Instant.now(),
    )
    userRepository.save(original)

    val updated = original.copy(passwordHash = "updated-hash", roles = setOf(UserRole.ADMIN))
    userRepository.save(updated)

    val found = userRepository.findByUsername(Username(username))!!
    assertThat(found.passwordHash).isEqualTo("updated-hash")
    assertThat(found.roles).containsExactly(UserRole.ADMIN)
  }

  @Test
  fun `findAll returns all users`() {
    val username1 = "test-${UUID.randomUUID()}"
    val username2 = "test-${UUID.randomUUID()}"
    userRepository.save(User(UserId(UUID.randomUUID().toString()), Username(username1), "hash1", setOf(UserRole.USER), Instant.now()))
    userRepository.save(User(UserId(UUID.randomUUID().toString()), Username(username2), "hash2", setOf(UserRole.MONITORING), Instant.now()))

    val all = userRepository.findAll().map { it.username }
    assertThat(all).contains(Username(username1), Username(username2))
  }

  @Test
  fun `save keeps the display settings`() {
    val username = "test-${UUID.randomUUID()}"
    val settings = DisplaySettings(setOf(DashboardTab.WEEK, DashboardTab.FOCUS), FontSize.EXTRA_LARGE)
    val user = User(UserId(UUID.randomUUID().toString()), Username(username), "hash", setOf(UserRole.USER), Instant.now(), displaySettings = settings)

    userRepository.save(user)

    assertThat(userRepository.findByUsername(Username(username))!!.displaySettings).isEqualTo(settings)
  }

  @Test
  fun `users stored without display settings get the defaults`() {
    val username = "test-${UUID.randomUUID()}"
    val id = UUID.randomUUID().toString()
    mongoClient.getDatabase(databaseName).getCollection("app_user").insertOne(
      Document(mapOf("_id" to id, "username" to username, "passwordHash" to "hash", "roles" to listOf(UserRole.USER.name), "createdAt" to java.util.Date())),
    )

    assertThat(userRepository.findById(UserId(id))!!.displaySettings).isEqualTo(DisplaySettings.DEFAULT)
  }
}
