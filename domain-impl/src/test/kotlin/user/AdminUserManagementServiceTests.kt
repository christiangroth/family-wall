package de.chrgroth.familywall.domain.user

import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class AdminUserManagementServiceTests {

  private val userRepository: UserRepositoryPort = mockk()
  private val service = AdminUserManagementService(userRepository)

  private val regularUser = User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username("user"),
    passwordHash = LoginService.hashPassword("password"),
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  )

  @Test
  fun `setRoles succeeds when assigning admin role to non-admin user`() {
    every { userRepository.findByUsername(Username("user")) } returns regularUser
    justRun { userRepository.save(any()) }

    val result = service.setRoles("user", setOf(UserRole.ADMIN), "admin")

    assertThat(result.isRight()).isTrue()
  }

  @Test
  fun `setRoles succeeds when assigning admin role plus additional roles`() {
    val userWithNoAdmin = User(
      id = UserId(UUID.randomUUID().toString()),
      username = Username("user2"),
      passwordHash = LoginService.hashPassword("password"),
      roles = setOf(UserRole.USER),
      createdAt = Instant.now(),
    )
    every { userRepository.findByUsername(Username("user2")) } returns userWithNoAdmin
    justRun { userRepository.save(any()) }

    val result = service.setRoles("user2", setOf(UserRole.USER, UserRole.ADMIN), "admin")

    assertThat(result.isRight()).isTrue()
  }

  @Test
  fun `setRoles succeeds when removing own admin role`() {
    val adminUser = User(
      id = UserId(UUID.randomUUID().toString()),
      username = Username("admin"),
      passwordHash = LoginService.hashPassword("password"),
      roles = setOf(UserRole.ADMIN),
      createdAt = Instant.now(),
    )
    every { userRepository.findByUsername(Username("admin")) } returns adminUser
    justRun { userRepository.save(any()) }

    val result = service.setRoles("admin", setOf(UserRole.USER), "admin")

    assertThat(result.isRight()).isTrue()
  }
}
