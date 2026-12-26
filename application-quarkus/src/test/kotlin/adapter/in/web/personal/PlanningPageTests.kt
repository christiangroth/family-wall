package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.PlanningRules
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.planning.PlanningRhythmRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.endsWith
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID

@QuarkusTest
@TestSecurity(user = "planning-owner")
class PlanningPageTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var rhythmRepository: PlanningRhythmRepositoryPort

  private fun owner(): User = userRepository.findByUsername(Username("planning-owner")) ?: User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username("planning-owner"),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  ).also { userRepository.save(it) }

  private fun save(vararg params: Pair<String, String>) =
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParams(params.toMap())
      .`when`()
      .post("/ui/me/stages/rhythm")
      .then()
      .statusCode(200)

  @Test
  fun `saving a two week rhythm shows current and next stage`() {
    val owner = owner()

    save("unit" to "WEEKS", "length" to "2", "startDay" to "MONDAY", "maxProjects" to "3", "maxGoalsPerProject" to "")
      .body(containsString(""""ok":true"""))

    val rhythm = rhythmRepository.findByOwnerId(owner.id)!!
    assertThat(rhythm.anchorDate).isEqualTo(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
    assertThat(rhythm.rules).isEqualTo(PlanningRules(maxProjects = 3, maxGoalsPerProject = null))

    given().`when`().get("/ui/me/planning").then()
      .statusCode(200)
      .body(containsString("""data-testid="planning-current-stage""""))
      .body(containsString("""data-testid="planning-next-stage""""))
      .body(containsString("(14 Tage)"))

    given().`when`().get("/ui/me").then()
      .statusCode(200)
      .body(containsString("""data-testid="personal-area-current-stage""""))
  }

  @Test
  fun `saving a day rhythm uses the given start date`() {
    val owner = owner()

    save("unit" to "DAYS", "length" to "10", "startDate" to "2026-01-01").body(containsString(""""ok":true"""))

    assertThat(rhythmRepository.findByOwnerId(owner.id)).isEqualTo(
      PlanningRhythm(owner.id, PlanningRhythmUnit.DAYS, 10, LocalDate.parse("2026-01-01"), DayOfWeek.MONDAY, PlanningRules()),
    )
  }

  @Test
  fun `invalid input is rejected`() {
    owner()

    save("unit" to "WEEKS", "length" to "0").body(containsString(""""ok":false"""))
    save("unit" to "WEEKS", "length" to "zwei").body(containsString(""""ok":false"""))
    save("unit" to "DAYS", "length" to "10", "maxProjects" to "0").body(containsString(""""ok":false"""))
    save("unit" to "MONTHS", "length" to "1").body(containsString(""""ok":false"""))
  }

  @Test
  fun `former projects, stages and rhythm pages lead to the planning page`() {
    owner()

    listOf("/ui/me/projects", "/ui/me/stages", "/ui/me/stages/rhythm").forEach { path ->
      given().redirects().follow(false).`when`().get(path).then()
        .statusCode(303)
        .header("Location", endsWith("/ui/me/planning"))
    }
  }

  @Test
  fun `planning page shows stages, project tree and rhythm in the dashboard style`() {
    owner()

    given().`when`().get("/ui/me/planning").then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(
        containsString("<title>Planen</title>"),
        containsString("/dashboard/dashboard.css"),
        containsString("/dashboard/planning.css"),
        containsString("/dashboard/planning.js"),
        containsString("""name="csrf-token""""),
        containsString("""id="plan-stages""""),
        containsString("""data-testid="project-tree""""),
        containsString("""id="planningForm""""),
        containsString("""data-testid="theme-toggle-button""""),
      )
    given().`when`().get("/ui/me/planning/body").then()
      .statusCode(200)
      .body(containsString("""id="plan-rhythm""""), not(containsString("<title>")))
  }

  @Test
  fun `planning page leads back to where it was opened from`() {
    owner()

    given().`when`().get("/ui/me/planning?from=dashboard").then()
      .statusCode(200)
      .body(containsString("""<a href="/ui/dashboard" class="hb" data-testid="back-link">← Tagesübersicht</a>"""))
    given().`when`().get("/ui/me/planning?from=settings").then()
      .statusCode(200)
      .body(containsString("""<a href="/ui/me" class="hb" data-testid="back-link">← Einstellungen</a>"""))
  }

  @Test
  fun `planning page falls back to the settings for unknown or external back targets`() {
    owner()

    listOf("/ui/me/planning", "/ui/me/planning?from=https://evil.example", "/ui/me/planning?from=//evil.example").forEach { url ->
      given().`when`().get(url).then()
        .statusCode(200)
        .body(containsString("""<a href="/ui/me" class="hb" data-testid="back-link">"""), not(containsString("evil.example")))
    }
  }
}
