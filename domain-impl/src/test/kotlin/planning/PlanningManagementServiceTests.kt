package de.chrgroth.familywall.domain.planning

import arrow.core.left
import de.chrgroth.familywall.domain.error.PlanningError
import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.PlanningRules
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.planning.PlanningRhythmInput
import de.chrgroth.familywall.domain.port.out.planning.PlanningRhythmRepositoryPort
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
import java.time.LocalDate

class PlanningManagementServiceTests {

  private val rhythmRepository: PlanningRhythmRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val service = PlanningManagementService(rhythmRepository, userRepository)

  private val owner = User(UserId("owner"), Username("owner"), "hash", setOf(UserRole.USER), Instant.now())
  private val saved = slot<PlanningRhythm>()

  // 2026-10-07 is a Wednesday
  private val wednesday = LocalDate.parse("2026-10-07")

  init {
    every { userRepository.findByUsername(owner.username) } returns owner
    every { rhythmRepository.findByOwnerId(owner.id) } returns null
    justRun { rhythmRepository.save(capture(saved)) }
  }

  private fun date(value: String) = LocalDate.parse(value)

  // -- stage computation (pure domain logic) ------------------------------------------

  @Test
  fun `two week rhythm yields seamless stages before and after the anchor`() {
    val rhythm = PlanningRhythm(owner.id, PlanningRhythmUnit.WEEKS, 2, anchorDate = date("2026-10-05"), startDay = DayOfWeek.MONDAY)

    assertThat(rhythm.stageContaining(date("2026-10-05"))).isEqualTo(Stage(date("2026-10-05"), date("2026-10-19")))
    assertThat(rhythm.stageContaining(date("2026-10-18"))).isEqualTo(Stage(date("2026-10-05"), date("2026-10-19")))
    assertThat(rhythm.stageContaining(date("2026-10-19"))).isEqualTo(Stage(date("2026-10-19"), date("2026-11-02")))
    assertThat(rhythm.stageContaining(date("2026-10-04"))).isEqualTo(Stage(date("2026-09-21"), date("2026-10-05")))
  }

  @Test
  fun `stages cross month and year boundaries and daylight saving changes without drifting`() {
    val rhythm = PlanningRhythm(owner.id, PlanningRhythmUnit.WEEKS, 2, anchorDate = date("2026-10-05"), startDay = DayOfWeek.MONDAY)

    // DST ends 2026-10-25 in Europe; stages are date based and must keep their weekday.
    val december = rhythm.stageContaining(date("2026-12-31"))
    assertThat(december).isEqualTo(Stage(date("2026-12-28"), date("2027-01-11")))
    assertThat(december.start.dayOfWeek).isEqualTo(DayOfWeek.MONDAY)
    assertThat(rhythm.stageContaining(date("2027-03-29")).start.dayOfWeek).isEqualTo(DayOfWeek.MONDAY)
  }

  @Test
  fun `day rhythm starts at the chosen start date`() {
    val rhythm = PlanningRhythm(owner.id, PlanningRhythmUnit.DAYS, 10, anchorDate = date("2026-02-25"))

    val stage = rhythm.stageContaining(date("2026-03-07"))

    assertThat(stage).isEqualTo(Stage(date("2026-03-07"), date("2026-03-17")))
    assertThat(stage.lastDay).isEqualTo(date("2026-03-16"))
    assertThat(stage.lengthInDays).isEqualTo(10)
    assertThat(rhythm.stageAfter(stage)).isEqualTo(Stage(date("2026-03-17"), date("2026-03-27")))
  }

  @Test
  fun `stage contains its start but not its exclusive end`() {
    val stage = Stage(date("2026-10-05"), date("2026-10-19"))

    assertThat(stage.contains(date("2026-10-05"))).isTrue()
    assertThat(stage.contains(date("2026-10-18"))).isTrue()
    assertThat(stage.contains(date("2026-10-19"))).isFalse()
  }

  // -- service --------------------------------------------------------------------------

  @Test
  fun `getOverview returns null without rhythm`() {
    assertThat(service.getOverview("owner", wednesday).getOrNull()).isNull()
  }

  @Test
  fun `saving a week rhythm anchors it on the most recent start day so today is in the current stage`() {
    val overview = service.saveRhythm("owner", PlanningRhythmInput(PlanningRhythmUnit.WEEKS, 2, startDay = DayOfWeek.MONDAY), wednesday).getOrNull()!!

    assertThat(saved.captured.anchorDate).isEqualTo(date("2026-10-05"))
    assertThat(overview.currentStage).isEqualTo(Stage(date("2026-10-05"), date("2026-10-19")))
    assertThat(overview.nextStage).isEqualTo(Stage(date("2026-10-19"), date("2026-11-02")))
  }

  @Test
  fun `week rhythm defaults to monday and keeps its anchor when only the rules change`() {
    every { rhythmRepository.findByOwnerId(owner.id) } returns PlanningRhythm(owner.id, PlanningRhythmUnit.WEEKS, 2, anchorDate = date("2026-09-28"))

    service.saveRhythm("owner", PlanningRhythmInput(PlanningRhythmUnit.WEEKS, 2, maxProjects = 3, maxGoalsPerProject = 2), wednesday)

    assertThat(saved.captured.startDay).isEqualTo(DayOfWeek.MONDAY)
    assertThat(saved.captured.anchorDate).isEqualTo(date("2026-09-28"))
    assertThat(saved.captured.rules).isEqualTo(PlanningRules(maxProjects = 3, maxGoalsPerProject = 2))
  }

  @Test
  fun `changing the start day re-anchors the week rhythm`() {
    every { rhythmRepository.findByOwnerId(owner.id) } returns PlanningRhythm(owner.id, PlanningRhythmUnit.WEEKS, 2, anchorDate = date("2026-09-28"))

    service.saveRhythm("owner", PlanningRhythmInput(PlanningRhythmUnit.WEEKS, 2, startDay = DayOfWeek.WEDNESDAY), wednesday)

    assertThat(saved.captured.anchorDate).isEqualTo(wednesday)
  }

  @Test
  fun `day rhythm uses the given start date or today`() {
    service.saveRhythm("owner", PlanningRhythmInput(PlanningRhythmUnit.DAYS, 10, startDate = date("2026-10-01")), wednesday)
    assertThat(saved.captured.anchorDate).isEqualTo(date("2026-10-01"))

    service.saveRhythm("owner", PlanningRhythmInput(PlanningRhythmUnit.DAYS, 10), wednesday)
    assertThat(saved.captured.anchorDate).isEqualTo(wednesday)
  }

  @Test
  fun `rejects invalid lengths and rules`() {
    assertThat(service.saveRhythm("owner", PlanningRhythmInput(PlanningRhythmUnit.WEEKS, 0), wednesday)).isEqualTo(PlanningError.INVALID_LENGTH.left())
    assertThat(service.saveRhythm("owner", PlanningRhythmInput(PlanningRhythmUnit.WEEKS, 53), wednesday)).isEqualTo(PlanningError.INVALID_LENGTH.left())
    assertThat(service.saveRhythm("owner", PlanningRhythmInput(PlanningRhythmUnit.DAYS, 366), wednesday)).isEqualTo(PlanningError.INVALID_LENGTH.left())
    assertThat(service.saveRhythm("owner", PlanningRhythmInput(PlanningRhythmUnit.DAYS, 14, maxProjects = 0), wednesday)).isEqualTo(PlanningError.INVALID_RULE.left())
    verify(exactly = 0) { rhythmRepository.save(any()) }
  }
}
