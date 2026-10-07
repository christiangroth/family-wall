package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.planning.WorkingTimeRange
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.planning.WorkingHoursRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.util.UUID

@QuarkusTest
@TestSecurity(user = "working-hours-owner")
class WorkingHoursPageTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var workingHoursRepository: WorkingHoursRepositoryPort

  private fun owner(): User = userRepository.findByUsername(Username("working-hours-owner")) ?: User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username("working-hours-owner"),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  ).also { userRepository.save(it) }

  private fun save(vararg days: Pair<DayOfWeek, String>) =
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParams(days.associate { (day, ranges) -> day.name to ranges })
      .`when`()
      .post("/ui/me/working-hours")
      .then()
      .statusCode(200)

  @Test
  fun `working hours are saved per weekday and shown again`() {
    val owner = owner()

    save(DayOfWeek.MONDAY to "8:00-12:00, 13:00-16:30", DayOfWeek.FRIDAY to "08:00-12:00", DayOfWeek.SUNDAY to "")
      .body(containsString(""""ok":true"""))

    assertThat(workingHoursRepository.findByOwnerId(owner.id)!!.ranges).containsExactly(
      WorkingTimeRange(DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(12, 0)),
      WorkingTimeRange(DayOfWeek.MONDAY, LocalTime.of(13, 0), LocalTime.of(16, 30)),
      WorkingTimeRange(DayOfWeek.FRIDAY, LocalTime.of(8, 0), LocalTime.of(12, 0)),
    )

    given().`when`().get("/ui/me/working-hours").then()
      .statusCode(200)
      .body(containsString("""value="08:00-12:00, 13:00-16:30""""))
      .body(containsString("Montag"))
  }

  @Test
  fun `invalid format and overlapping ranges are rejected`() {
    owner()

    save(DayOfWeek.MONDAY to "acht bis zwölf").body(containsString(""""ok":false""")).body(containsString("Montag"))
    save(DayOfWeek.TUESDAY to "08:00-12:00, 11:00-13:00").body(containsString(""""ok":false"""))
    save(DayOfWeek.WEDNESDAY to "12:00-08:00").body(containsString(""""ok":false"""))
  }

  @Test
  fun `personal area links working hours`() {
    owner()

    given().`when`().get("/ui/me").then().body(containsString("""href="/ui/me/working-hours""""))
  }
}
