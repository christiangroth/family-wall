package de.chrgroth.familywall.domain.device

import de.chrgroth.familywall.domain.error.DeviceError
import de.chrgroth.familywall.domain.model.device.DeviceToken
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.device.DeviceTokenRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class DeviceTokenServiceTests {
  private val alice = User(UserId("u1"), Username("alice"), "hash", setOf(UserRole.USER), Instant.EPOCH)
  private val bob = User(UserId("u2"), Username("bob"), "hash", setOf(UserRole.USER), Instant.EPOCH)
  private val users = mockk<UserRepositoryPort>()
  private val repository = InMemoryDeviceTokens()
  private var now = Instant.parse("2026-12-23T10:00:00Z")
  private val clock = object : Clock() {
    override fun getZone() = ZoneOffset.UTC
    override fun withZone(zone: java.time.ZoneId?) = this
    override fun instant() = now
  }
  private val service = DeviceTokenService(users, repository, clock)

  @BeforeEach
  fun setUp() {
    listOf(alice, bob).forEach { user ->
      every { users.findByUsername(user.username) } answers { user }
      every { users.findById(user.id) } answers { user }
    }
  }

  @Test
  fun `create returns a random token once and stores only its hash`() {
    val created = service.create("alice", "  Wand Küche ").getOrNull()!!
    val other = service.create("alice", "Tablet").getOrNull()!!

    assertThat(created.token).hasSize(43).matches("[A-Za-z0-9_-]+")
    assertThat(created.token).isNotEqualTo(other.token)
    assertThat(created.device.name).isEqualTo("Wand Küche")
    val stored = repository.findByOwner(alice.id).first { it.id == created.device.id }
    assertThat(stored.tokenHash).isEqualTo(DeviceTokenService.hash(created.token)).isNotEqualTo(created.token).doesNotContain(created.token)
    assertThat(stored.tokenHash).hasSize(64)
  }

  @Test
  fun `create rejects blank or too long names and too many devices`() {
    assertThat(service.create("alice", "  ").leftOrNull()).isEqualTo(DeviceError.INVALID_NAME)
    assertThat(service.create("alice", "x".repeat(61)).leftOrNull()).isEqualTo(DeviceError.INVALID_NAME)
    repeat(DeviceTokenService.MAX_DEVICES_PER_USER) { service.create("alice", "d$it") }
    assertThat(service.create("alice", "one more").leftOrNull()).isEqualTo(DeviceError.TOO_MANY)
  }

  @Test
  fun `unknown user is reported`() {
    every { users.findByUsername(Username("nobody")) } returns null
    assertThat(service.create("nobody", "Wand").leftOrNull()).isEqualTo(DeviceError.USER_NOT_FOUND)
    assertThat(service.list("nobody").leftOrNull()).isEqualTo(DeviceError.USER_NOT_FOUND)
  }

  @Test
  fun `authenticate finds the owner of a valid token`() {
    val created = service.create("alice", "Wand").getOrNull()!!

    val access = service.authenticate(created.token)

    assertThat(access?.username).isEqualTo("alice")
    assertThat(access?.deviceId).isEqualTo(created.device.id)
  }

  @Test
  fun `authenticate rejects unknown, malformed and altered tokens`() {
    val created = service.create("alice", "Wand").getOrNull()!!
    val altered = (if (created.token[0] == 'A') 'B' else 'A') + created.token.substring(1)

    assertThat(service.authenticate(altered)).isNull()
    assertThat(service.authenticate("")).isNull()
    assertThat(service.authenticate("short")).isNull()
    assertThat(service.authenticate(created.token + "x")).isNull()
    assertThat(service.authenticate(DeviceTokenService.hash(created.token))).isNull()
  }

  @Test
  fun `authenticate rejects tokens of deactivated users`() {
    val created = service.create("alice", "Wand").getOrNull()!!
    every { users.findById(alice.id) } returns alice.copy(active = false)

    assertThat(service.authenticate(created.token)).isNull()
  }

  @Test
  fun `revoked token is rejected and only the owner can revoke`() {
    val created = service.create("alice", "Wand").getOrNull()!!

    assertThat(service.revoke("bob", created.device.id).leftOrNull()).isEqualTo(DeviceError.NOT_FOUND)
    assertThat(service.authenticate(created.token)).isNotNull()

    assertThat(service.revoke("alice", created.device.id).isRight()).isTrue()
    assertThat(service.authenticate(created.token)).isNull()
    assertThat(service.list("alice").getOrNull()).isEmpty()
    assertThat(service.revoke("alice", created.device.id).leftOrNull()).isEqualTo(DeviceError.NOT_FOUND)
  }

  @Test
  fun `list shows only the own devices`() {
    service.create("alice", "Wand")
    service.create("bob", "Tablet")

    assertThat(service.list("alice").getOrNull()!!.map { it.name }).containsExactly("Wand")
  }

  @Test
  fun `last used is updated at most every few minutes`() {
    val created = service.create("alice", "Wand").getOrNull()!!
    service.authenticate(created.token)
    assertThat(repository.byId(created.device.id).lastUsedAt).isEqualTo(now)
    val firstUse = now

    now = now.plusSeconds(60)
    service.authenticate(created.token)
    assertThat(repository.byId(created.device.id).lastUsedAt).isEqualTo(firstUse)

    now = now.plus(DeviceTokenService.LAST_USED_RESOLUTION)
    service.authenticate(created.token)
    assertThat(repository.byId(created.device.id).lastUsedAt).isEqualTo(now)
  }

  private class InMemoryDeviceTokens : DeviceTokenRepositoryPort {
    private val tokens = mutableMapOf<String, DeviceToken>()
    fun byId(id: String) = tokens.getValue(id)
    override fun save(token: DeviceToken) {
      tokens[token.id] = token
    }
    override fun findByHash(tokenHash: String) = tokens.values.firstOrNull { it.tokenHash == tokenHash }
    override fun findByOwner(ownerId: UserId) = tokens.values.filter { it.ownerId == ownerId }
    override fun delete(ownerId: UserId, deviceId: String) = tokens[deviceId]?.takeIf { it.ownerId == ownerId }?.let { tokens.remove(deviceId) } != null
    override fun updateLastUsed(deviceId: String, lastUsedAt: Instant) {
      tokens.computeIfPresent(deviceId) { _, token -> token.copy(lastUsedAt = lastUsedAt) }
    }
  }
}
