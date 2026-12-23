package de.chrgroth.familywall.domain.user

import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID

@ApplicationScoped
@Suppress("Unused")
class MonitoringUserInitializerService(
  private val userRepository: UserRepositoryPort,
  private val notificationPort: NotificationPort,
) {

  fun initializeMonitoringUser() {
    val existing = userRepository.findByUsername(Username(MONITORING_USERNAME))
    if (existing != null) {
      if (existing.roles.contains(UserRole.MONITORING)) {
        logger.info { "Monitoring user already has monitoring role, skipping initialization" }
        return
      }
      val updatedUser = existing.copy(roles = existing.roles + UserRole.MONITORING)
      userRepository.save(updatedUser)
      logger.info { "Monitoring role added to existing user: $MONITORING_USERNAME" }
      return
    }

    val password = generateRandomPassword()
    val passwordHash = LoginService.hashPassword(password)
    val monitoringUser = User(
      id = UserId(UUID.randomUUID().toString()),
      username = Username(MONITORING_USERNAME),
      passwordHash = passwordHash,
      roles = setOf(UserRole.USER, UserRole.MONITORING),
      createdAt = Instant.now(),
    )
    userRepository.save(monitoringUser)

    val message = "Monitoring user created. Username: $MONITORING_USERNAME, Password: $password"
    notificationPort.notify(message)
    logger.info { "Monitoring user created and credentials sent via notification" }
  }

  private fun generateRandomPassword(): String {
    val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    val random = SecureRandom()
    return (1..PASSWORD_LENGTH).map { chars[random.nextInt(chars.length)] }.joinToString("")
  }

  companion object : KLogging() {
    private const val MONITORING_USERNAME = "chris"
    private const val PASSWORD_LENGTH = 16
  }
}
