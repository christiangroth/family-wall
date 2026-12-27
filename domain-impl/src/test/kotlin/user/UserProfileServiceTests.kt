package de.chrgroth.familywall.domain.user

import de.chrgroth.familywall.domain.error.UserProfileError
import de.chrgroth.familywall.domain.model.user.DashboardTab
import de.chrgroth.familywall.domain.model.user.DisplaySettings
import de.chrgroth.familywall.domain.model.user.FontSize
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class UserProfileServiceTests {

  private val userRepository: UserRepositoryPort = mockk()
  private val service = UserProfileService(userRepository)

  private val user = User(
    id = UserId("user-id"),
    username = Username("user"),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.EPOCH,
  )

  @Test
  fun `new users get all tabs and the normal font size`() {
    assertThat(user.displaySettings.visibleTabs).containsExactlyInAnyOrder(*DashboardTab.entries.toTypedArray())
    assertThat(user.displaySettings.fontSize).isEqualTo(FontSize.NORMAL)
  }

  @Test
  fun `changeDisplaySettings stores the chosen tabs and font size`() {
    every { userRepository.findByUsername(Username("user")) } returns user
    val saved = slot<User>()
    justRun { userRepository.save(capture(saved)) }

    val result = service.changeDisplaySettings("user", setOf(DashboardTab.STATUS, DashboardTab.TODAY), FontSize.LARGE)

    assertThat(result.isRight()).isTrue()
    assertThat(saved.captured.displaySettings).isEqualTo(DisplaySettings(setOf(DashboardTab.TODAY, DashboardTab.STATUS), FontSize.LARGE))
    assertThat(saved.captured.displaySettings.orderedTabs).containsExactly(DashboardTab.TODAY, DashboardTab.STATUS)
    assertThat(saved.captured.passwordHash).isEqualTo(user.passwordHash)
  }

  @Test
  fun `changeDisplaySettings accepts a single tab`() {
    every { userRepository.findByUsername(Username("user")) } returns user
    justRun { userRepository.save(any()) }

    val result = service.changeDisplaySettings("user", setOf(DashboardTab.FOCUS), FontSize.SMALL)

    assertThat(result.getOrNull()?.displaySettings?.orderedTabs).containsExactly(DashboardTab.FOCUS)
  }

  @Test
  fun `changeDisplaySettings rejects an empty tab selection`() {
    every { userRepository.findByUsername(Username("user")) } returns user

    val result = service.changeDisplaySettings("user", emptySet(), FontSize.NORMAL)

    assertThat(result.leftOrNull()).isEqualTo(UserProfileError.NO_VISIBLE_TAB)
    verify(exactly = 0) { userRepository.save(any()) }
  }

  @Test
  fun `changeDisplaySettings fails for an unknown user`() {
    every { userRepository.findByUsername(Username("unknown")) } returns null

    val result = service.changeDisplaySettings("unknown", setOf(DashboardTab.TODAY), FontSize.NORMAL)

    assertThat(result.leftOrNull()).isEqualTo(UserProfileError.USER_NOT_FOUND)
  }
}
