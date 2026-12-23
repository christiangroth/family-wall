package de.chrgroth.familywall.domain.user

import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class AdminUserInitializerServiceTests {

  private val userRepository: UserRepositoryPort = mockk()
  private val notificationPort: NotificationPort = mockk()
  private val service = AdminUserInitializerService(userRepository, notificationPort)

  @Test
  fun `creating the admin user sends the generated credentials as notification`() {
    val saved = slot<User>()
    val message = slot<String>()
    every { userRepository.findAll() } returns emptyList()
    every { userRepository.findByUsername(Username("admin")) } returns null
    justRun { userRepository.save(capture(saved)) }
    justRun { notificationPort.notify(capture(message)) }

    service.initializeAdminUser()

    assertThat(message.captured).startsWith("Admin user created. Username: admin, Password: ")
    val password = message.captured.substringAfter("Password: ")
    assertThat(LoginService.verifyPassword(password, saved.captured.passwordHash)).isTrue()
  }

  @Test
  fun `no notification when an admin already exists`() {
    every { userRepository.findAll() } returns listOf(user(setOf(UserRole.ADMIN)))

    service.initializeAdminUser()

    verify(exactly = 0) { notificationPort.notify(any()) }
  }

  private fun user(roles: Set<UserRole>) = User(UserId("id"), Username("someone"), "hash", roles, Instant.now())
}
