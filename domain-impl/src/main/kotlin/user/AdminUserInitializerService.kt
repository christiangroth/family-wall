package de.chrgroth.familywall.domain.user

import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.user.AdminUserInitializerPort
import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID

@ApplicationScoped
@Suppress("Unused")
class AdminUserInitializerService(
  private val userRepository: UserRepositoryPort,
  private val notificationPort: NotificationPort,
) : AdminUserInitializerPort {

  override fun initializeAdminUser() {
    if (userRepository.findAll().any { it.roles.contains(UserRole.ADMIN) }) {
      logger.info { "At least one admin user already exists, skipping initialization" }
      return
    }

    val existingAdminUsernameUser = userRepository.findByUsername(Username(ADMIN_USERNAME))
    if (existingAdminUsernameUser != null) {
      val updatedUser = existingAdminUsernameUser.copy(roles = existingAdminUsernameUser.roles + UserRole.ADMIN)
      userRepository.save(updatedUser)
      logger.info { "Assigned admin role to existing user: $ADMIN_USERNAME" }
      return
    }

    val password = generateRandomPassword()
    val passwordHash = LoginService.hashPassword(password)
    val admin = User(
      id = UserId(UUID.randomUUID().toString()),
      username = Username(ADMIN_USERNAME),
      passwordHash = passwordHash,
      roles = setOf(UserRole.ADMIN),
      createdAt = Instant.now(),
    )
    userRepository.save(admin)

    val message = "Admin user created. Username: $ADMIN_USERNAME, Password: $password"
    notificationPort.notify(message)
    logger.info { "Admin bootstrap user created and credentials sent via notification" }
  }

  private fun generateRandomPassword(): String {
    val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    val random = SecureRandom()
    return (1..PASSWORD_LENGTH).map { chars[random.nextInt(chars.length)] }.joinToString("")
  }

  companion object : KLogging() {
    private const val ADMIN_USERNAME = "admin"
    private const val PASSWORD_LENGTH = 16
  }
}
