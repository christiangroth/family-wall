package de.chrgroth.familywall.domain.planning

import arrow.core.left
import de.chrgroth.familywall.domain.error.WorkingHoursError
import de.chrgroth.familywall.domain.model.planning.WorkingHours
import de.chrgroth.familywall.domain.model.planning.WorkingTimeRange
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.planning.WorkingHoursRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime

class WorkingHoursServiceTests {

  private val workingHoursRepository: WorkingHoursRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val service = WorkingHoursService(workingHoursRepository, userRepository)

  private val owner = User(UserId("owner"), Username("owner"), "hash", setOf(UserRole.USER), Instant.now())
  private val saved = slot<WorkingHours>()

  init {
    every { userRepository.findByUsername(owner.username) } returns owner
    every { workingHoursRepository.findByOwnerId(owner.id) } returns null
    justRun { workingHoursRepository.save(capture(saved)) }
  }

  private fun range(day: DayOfWeek, start: String, end: String) = WorkingTimeRange(day, LocalTime.parse(start), LocalTime.parse(end))

  @Test
  fun `should return empty working hours when none are set`() {
    assertThat(service.getWorkingHours("owner").getOrNull()).isEqualTo(WorkingHours(owner.id))
  }

  @Test
  fun `should save several ranges per day sorted by day and start`() {
    val afternoon = range(DayOfWeek.MONDAY, "13:00", "16:30")
    val morning = range(DayOfWeek.MONDAY, "08:00", "12:00")
    val friday = range(DayOfWeek.FRIDAY, "08:00", "12:00")

    service.saveWorkingHours("owner", listOf(friday, afternoon, morning))

    assertThat(saved.captured.ranges).containsExactly(morning, afternoon, friday)
    assertThat(saved.captured.rangesOn(DayOfWeek.MONDAY)).containsExactly(morning, afternoon)
  }

  @Test
  fun `should allow adjacent ranges`() {
    assertThat(service.saveWorkingHours("owner", listOf(range(DayOfWeek.MONDAY, "08:00", "12:00"), range(DayOfWeek.MONDAY, "12:00", "16:00"))).isRight()).isTrue()
  }

  @Test
  fun `should reject ranges ending before or at their start`() {
    assertThat(service.saveWorkingHours("owner", listOf(range(DayOfWeek.MONDAY, "12:00", "08:00")))).isEqualTo(WorkingHoursError.INVALID_TIME_RANGE.left())
    assertThat(service.saveWorkingHours("owner", listOf(range(DayOfWeek.MONDAY, "08:00", "08:00")))).isEqualTo(WorkingHoursError.INVALID_TIME_RANGE.left())
    verify(exactly = 0) { workingHoursRepository.save(any()) }
  }

  @Test
  fun `should reject overlapping ranges on the same day only`() {
    val overlapping = listOf(range(DayOfWeek.MONDAY, "08:00", "12:00"), range(DayOfWeek.MONDAY, "11:00", "14:00"))
    assertThat(service.saveWorkingHours("owner", overlapping)).isEqualTo(WorkingHoursError.OVERLAPPING_TIME_RANGES.left())

    val differentDays = listOf(range(DayOfWeek.MONDAY, "08:00", "12:00"), range(DayOfWeek.TUESDAY, "11:00", "14:00"))
    assertThat(service.saveWorkingHours("owner", differentDays).isRight()).isTrue()
  }

  @Test
  fun `should limit ranges per day`() {
    val ranges = (0..WorkingHoursService.MAX_RANGES_PER_DAY).map { hour -> range(DayOfWeek.MONDAY, "%02d:00".format(hour + 6), "%02d:30".format(hour + 6)) }

    assertThat(service.saveWorkingHours("owner", ranges)).isEqualTo(WorkingHoursError.TOO_MANY_TIME_RANGES.left())
  }
}
