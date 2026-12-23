package de.chrgroth.familywall.domain.device

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DeviceError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.device.CreatedDeviceToken
import de.chrgroth.familywall.domain.model.device.DeviceAccess
import de.chrgroth.familywall.domain.model.device.DeviceToken
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.device.DeviceTokenPort
import de.chrgroth.familywall.domain.port.device.DeviceTokenRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import mu.KLogging
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.util.Base64
import java.util.HexFormat
import java.util.UUID

/**
 * Device tokens are 256 random bits (base64url). Only their SHA-256 hash is stored: a high-entropy token needs no slow password hash, and the
 * hash allows an indexed lookup. The found hash is compared again in constant time. Tokens are never logged.
 */
@ApplicationScoped
class DeviceTokenService @Inject constructor(
  private val users: UserRepositoryPort,
  private val repository: DeviceTokenRepositoryPort,
) : DeviceTokenPort {
  private var clock: Clock = Clock.systemUTC()
  private val random = SecureRandom()

  internal constructor(users: UserRepositoryPort, repository: DeviceTokenRepositoryPort, clock: Clock) : this(users, repository) {
    this.clock = clock
  }

  override fun create(username: String, name: String): Either<DomainError, CreatedDeviceToken> = withUser(username) { user ->
    val trimmed = name.trim()
    when {
      trimmed.isEmpty() || trimmed.length > MAX_NAME_LENGTH -> DeviceError.INVALID_NAME.left()
      repository.findByOwner(user.id).size >= MAX_DEVICES_PER_USER -> DeviceError.TOO_MANY.left()
      else -> {
        val token = newToken()
        val device = DeviceToken(
          id = UUID.randomUUID().toString(),
          ownerId = user.id,
          name = trimmed,
          tokenHash = hash(token),
          createdAt = clock.instant(),
          lastUsedAt = null,
        )
        repository.save(device)
        logger.info { "Device token ${device.id} created for user ${user.username.value}" }
        CreatedDeviceToken(device, token).right()
      }
    }
  }

  override fun list(username: String): Either<DomainError, List<DeviceToken>> = withUser(username) { user ->
    repository.findByOwner(user.id).sortedBy { it.createdAt }.right()
  }

  override fun revoke(username: String, deviceId: String): Either<DomainError, Unit> = withUser(username) { user ->
    if (repository.delete(user.id, deviceId)) {
      logger.info { "Device token $deviceId revoked by user ${user.username.value}" }
      Unit.right()
    } else {
      DeviceError.NOT_FOUND.left()
    }
  }

  override fun authenticate(token: String): DeviceAccess? {
    if (!TOKEN_PATTERN.matches(token)) return null
    val presentedHash = hash(token)
    val device = repository.findByHash(presentedHash) ?: return null
    if (!MessageDigest.isEqual(device.tokenHash.toByteArray(), presentedHash.toByteArray())) return null
    val user = users.findById(device.ownerId)?.takeIf { it.active } ?: return null
    val now = clock.instant()
    val lastUsed = device.lastUsedAt
    if (lastUsed == null || Duration.between(lastUsed, now) >= LAST_USED_RESOLUTION) {
      repository.updateLastUsed(device.id, now)
    }
    return DeviceAccess(user.username.value, device.id)
  }

  private fun newToken(): String {
    val bytes = ByteArray(TOKEN_BYTES)
    random.nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
  }

  private fun <T> withUser(username: String, block: (User) -> Either<DomainError, T>): Either<DomainError, T> {
    val user = users.findByUsername(Username(username)) ?: return DeviceError.USER_NOT_FOUND.left()
    return block(user)
  }

  internal companion object : KLogging() {
    const val MAX_NAME_LENGTH = 60
    const val MAX_DEVICES_PER_USER = 20
    private const val TOKEN_BYTES = 32
    private val TOKEN_PATTERN = Regex("^[A-Za-z0-9_-]{43}$")

    /** Last-used is only written when it is older than this, so a wall polling every minute does not write on every request. */
    val LAST_USED_RESOLUTION: Duration = Duration.ofMinutes(5)

    fun hash(token: String): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.toByteArray()))
  }
}
