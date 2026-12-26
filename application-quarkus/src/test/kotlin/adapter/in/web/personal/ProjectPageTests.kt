package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

@QuarkusTest
@TestSecurity(user = "project-owner")
class ProjectPageTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var projectRepository: ProjectRepositoryPort

  private fun ensureUser(username: String): User = userRepository.findByUsername(Username(username)) ?: User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username(username),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  ).also { userRepository.save(it) }

  private fun owner(): User = ensureUser("project-owner").also { owner ->
    projectRepository.deleteAll(projectRepository.findByOwnerId(owner.id).map { it.id })
  }

  private fun project(ownerId: UserId, name: String, parentId: ProjectId? = null, status: ProjectStatus = ProjectStatus.ACTIVE) =
    Project(ProjectId(UUID.randomUUID().toString()), ownerId, parentId, name, status).also { projectRepository.save(it) }

  private fun create(name: String, parentId: ProjectId? = null) =
    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", name)
      .formParam("parentId", parentId?.value.orEmpty())
      .`when`()
      .put("/ui/me/projects")
      .then()
      .statusCode(200)

  @Test
  fun `personal area overview links the planning page`() {
    owner()

    given()
      .`when`()
      .get("/ui/me")
      .then()
      .statusCode(200)
      .body(containsString("""href="/ui/me/planning?from=settings""""))
      .body(containsString("""href="/ui/dashboard" class="shell-back" data-testid="back-link""""))
      .body(not(containsString("""href="/ui/me/projects"""")))
      .body(not(containsString("""href="/ui/me/stages"""")))
  }

  @Test
  fun `pages under the settings lead back to the settings overview`() {
    owner()

    listOf("/ui/me/connections", "/ui/me/devices", "/ui/me/notifications", "/ui/profile").forEach { url ->
      given()
        .`when`()
        .get(url)
        .then()
        .statusCode(200)
        .body(containsString("""href="/ui/me" class="shell-back" data-testid="back-link""""))
        .body(containsString("/dashboard/shell.css"))
    }
  }

  @Test
  fun `projects page shows empty state`() {
    owner()

    given()
      .`when`()
      .get("/ui/me/planning")
      .then()
      .statusCode(200)
      .body(containsString("""data-testid="projects-empty""""))
  }

  @Test
  fun `projects can be created as hierarchy and are rendered with their path`() {
    val owner = owner()

    create("IT").body(containsString(""""ok":true"""))
    val it = projectRepository.findByOwnerId(owner.id).single()
    create("Coding", it.id).body(containsString(""""ok":true"""))
    create("coding", it.id).body(containsString(""""ok":false"""))

    val coding = projectRepository.findByOwnerId(owner.id).single { project -> project.parentId == it.id }
    assertThat(coding.name).isEqualTo("Coding")

    given()
      .`when`()
      .get("/ui/me/planning/body")
      .then()
      .statusCode(200)
      .body(containsString("IT › Coding"))
  }

  @Test
  fun `projects of other users are neither shown nor changeable`() {
    owner()
    val foreign = project(ensureUser("project-stranger").id, "Fremdes Projekt")

    given().`when`().get("/ui/me/planning").then().body(not(containsString("Fremdes Projekt")))

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Gekapert")
      .`when`()
      .post("/ui/me/projects/${foreign.id.value}/name")
      .then()
      .body(containsString(""""ok":false"""))
    given().`when`().delete("/ui/me/projects/${foreign.id.value}").then().body(containsString(""""ok":false"""))

    assertThat(projectRepository.findById(foreign.id)?.name).isEqualTo("Fremdes Projekt")
  }

  @Test
  fun `rename, move, archive and restore a project`() {
    val owner = owner()
    val it = project(owner.id, "IT")
    val music = project(owner.id, "Musik")
    val server = project(owner.id, "Server", it.id)

    given().contentType("application/x-www-form-urlencoded").formParam("name", "Server")
      .`when`().post("/ui/me/projects/${server.id.value}/name").then().body(containsString(""""ok":true"""))
    given().contentType("application/x-www-form-urlencoded").formParam("parentId", music.id.value)
      .`when`().post("/ui/me/projects/${server.id.value}/parent").then().body(containsString(""""ok":true"""))
    given().contentType("application/x-www-form-urlencoded").formParam("status", "ARCHIVED")
      .`when`().post("/ui/me/projects/${server.id.value}/status").then().body(containsString(""""ok":true"""))

    val updated = projectRepository.findById(server.id)
    assertThat(updated?.name).isEqualTo("Server")
    assertThat(updated?.parentId).isEqualTo(music.id)
    assertThat(updated?.status).isEqualTo(ProjectStatus.ARCHIVED)

    given().`when`().get("/ui/me/planning/body").then().body(containsString("""data-testid="project-archived-badge""""))

    given().contentType("application/x-www-form-urlencoded").formParam("status", "ACTIVE")
      .`when`().post("/ui/me/projects/${server.id.value}/status").then().body(containsString(""""ok":true"""))
    assertThat(projectRepository.findById(server.id)?.status).isEqualTo(ProjectStatus.ACTIVE)
  }

  @Test
  fun `moving a project into its own subtree fails`() {
    val owner = owner()
    val it = project(owner.id, "IT")
    val coding = project(owner.id, "Coding", it.id)

    given().contentType("application/x-www-form-urlencoded").formParam("parentId", coding.id.value)
      .`when`().post("/ui/me/projects/${it.id.value}/parent").then().body(containsString(""""ok":false"""))

    assertThat(projectRepository.findById(it.id)?.parentId).isNull()
  }

  @Test
  fun `deleting a project deletes its subtree`() {
    val owner = owner()
    val it = project(owner.id, "IT")
    project(owner.id, "Coding", it.id).also { coding -> project(owner.id, "Family-Wall", coding.id) }
    val music = project(owner.id, "Musik")

    given().`when`().delete("/ui/me/projects/${it.id.value}").then().body(containsString(""""ok":true"""))

    assertThat(projectRepository.findByOwnerId(owner.id)).containsExactly(music)
  }

  @Test
  fun `goals can be added, completed, edited and deleted and are shown in the tree`() {
    val owner = owner()
    val project = project(owner.id, "Family-Wall")
    val base = "/ui/me/projects/${project.id.value}/goals"

    given().contentType("application/x-www-form-urlencoded").formParam("text", "Release 1.0").formParam("dueDate", "2020-01-31")
      .`when`().put(base).then().body(containsString(""""ok":true"""))
    val goal = projectRepository.findById(project.id)!!.goals.single()
    assertThat(goal.dueDate).isEqualTo(LocalDate.parse("2020-01-31"))

    given().`when`().get("/ui/me/planning/body").then()
      .body(containsString("Release 1.0"))
      .body(containsString("31.01.2020"))
      .body(containsString("""data-testid="project-open-goal-count">1"""))

    given().contentType("application/x-www-form-urlencoded").formParam("status", "DONE")
      .`when`().post("$base/${goal.id.value}/status").then().body(containsString(""""ok":true"""))
    assertThat(projectRepository.findById(project.id)!!.goals.single().status).isEqualTo(ProjectGoalStatus.DONE)
    val doneAt = projectRepository.findById(project.id)!!.goals.single().doneAt!!
    assertThat(projectRepository.findById(project.id)!!.goals.single().dueDate).isEqualTo(LocalDate.parse("2020-01-31"))
    given().`when`().get("/ui/me/planning/body").then()
      .body(containsString("erledigt am " + doneAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))))

    given().contentType("application/x-www-form-urlencoded").formParam("text", "Release 2.0").formParam("dueDate", "")
      .`when`().post("$base/${goal.id.value}").then().body(containsString(""""ok":true"""))
    val updated = projectRepository.findById(project.id)!!.goals.single()
    assertThat(updated.text).isEqualTo("Release 2.0")
    assertThat(updated.dueDate).isNull()

    given().`when`().delete("$base/${goal.id.value}").then().body(containsString(""""ok":true"""))
    assertThat(projectRepository.findById(project.id)!!.goals).isEmpty()
  }

  @Test
  fun `adding a goal fails for too long text and invalid dates`() {
    val owner = owner()
    val project = project(owner.id, "Family-Wall")
    val base = "/ui/me/projects/${project.id.value}/goals"

    given().contentType("application/x-www-form-urlencoded").formParam("text", "x".repeat(251))
      .`when`().put(base).then().body(containsString(""""ok":false"""))
    given().contentType("application/x-www-form-urlencoded").formParam("text", "Gültig").formParam("dueDate", "31.12.2026")
      .`when`().put(base).then().body(containsString(""""ok":false"""))

    assertThat(projectRepository.findById(project.id)!!.goals).isEmpty()
  }

  @Test
  fun `archiving a project archives its whole subtree`() {
    val owner = owner()
    val parent = project(owner.id, "IT")
    val child = project(owner.id, "Coding", parent.id)
    val grandChild = project(owner.id, "Family-Wall", child.id)

    given().contentType("application/x-www-form-urlencoded").formParam("status", "ARCHIVED")
      .`when`().post("/ui/me/projects/${parent.id.value}/status").then().body(containsString(""""ok":true"""))

    assertThat(listOf(parent, child, grandChild).map { projectRepository.findById(it.id)?.status }).containsOnly(ProjectStatus.ARCHIVED)
  }
}
