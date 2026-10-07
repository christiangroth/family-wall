package de.chrgroth.familywall.adapter.`in`.web.family

import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

private fun testUser(username: String) = User(
  id = UserId(UUID.randomUUID().toString()),
  username = Username(username),
  passwordHash = "hash",
  roles = setOf(UserRole.USER),
  createdAt = Instant.now(),
)

@QuarkusTest
@TestSecurity(user = "family-owner")
class FamilyPageTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var familyRepository: FamilyRepositoryPort

  private lateinit var owner: User

  private fun setUp() {
    owner = userRepository.findByUsername(Username("family-owner")) ?: testUser("family-owner").also { userRepository.save(it) }
  }

  @Test
  fun `dashboard page is available and displays personal area and create family tiles`() {
    setUp()

    given()
      .`when`()
      .get("/ui/dashboard")
      .then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("""href="/ui/me" class="card app-card p-4 h-100 text-decoration-none" data-testid="personal-area-tile""""))
      .body(containsString("""data-testid="create-family-tile""""))
      .body(containsString("""data-bs-target="#createFamilyModal""""))
      .body(not(containsString("""data-testid="personal-area-nav-link"""")))
  }

  @Test
  fun `dashboard families fragment contains tiles`() {
    setUp()

    given()
      .`when`()
      .get("/ui/dashboard/families")
      .then()
      .statusCode(200)
      .body(containsString("""data-testid="personal-area-tile""""))
      .body(containsString("""data-testid="create-family-tile""""))
  }

  @Test
  fun `create family succeeds and appears in dashboard`() {
    setUp()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "Schmidt-${UUID.randomUUID()}")
      .`when`()
      .put("/ui/families")
      .then()
      .statusCode(200)
      .contentType(containsString("application/json"))
      .body(containsString(""""ok":true"""))
  }

  @Test
  fun `create family fails with blank name`() {
    setUp()

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("name", "")
      .`when`()
      .put("/ui/families")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
  }

  @Test
  fun `family dashboard page shows family name for active member`() {
    setUp()
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .get("/ui/${family.id.value}/dashboard")
      .then()
      .statusCode(200)
      .body(containsString(family.name))
  }

  @Test
  fun `family dashboard page returns 404 for unknown family`() {
    setUp()

    given()
      .`when`()
      .get("/ui/${UUID.randomUUID()}/dashboard")
      .then()
      .statusCode(404)
  }

  @Test
  fun `users page displays members table`() {
    setUp()
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .get("/ui/${family.id.value}/users")
      .then()
      .statusCode(200)
      .body(containsString("""data-testid="members-table""""))
      .body(containsString("family-owner"))
  }

  @Test
  fun `users table endpoint returns table fragment`() {
    setUp()
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .get("/ui/${family.id.value}/users/table")
      .then()
      .statusCode(200)
      .body(containsString("""data-testid="members-table""""))
  }

  @Test
  fun `invite member succeeds for owner`() {
    setUp()
    val invitee = testUser("invitee-${UUID.randomUUID()}")
    userRepository.save(invitee)
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("username", invitee.username.value)
      .`when`()
      .post("/ui/families/${family.id.value}/members")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }

  @Test
  fun `invite member fails for unknown invitee`() {
    setUp()
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("username", "no-such-user")
      .`when`()
      .post("/ui/families/${family.id.value}/members")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
      .body(containsString("Benutzer nicht gefunden."))
  }

  @Test
  fun `remove member succeeds for owner`() {
    setUp()
    val memberUser = testUser("member-${UUID.randomUUID()}")
    userRepository.save(memberUser)
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(
        FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE),
        FamilyMember(userId = memberUser.id, status = FamilyMemberStatus.ACTIVE),
      ),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .delete("/ui/families/${family.id.value}/members/${memberUser.username.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }

  @Test
  fun `set own emoji succeeds`() {
    setUp()
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    given()
      .contentType("application/x-www-form-urlencoded")
      .formParam("emoji", "🎉")
      .`when`()
      .post("/ui/families/${family.id.value}/emoji")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }

  @Test
  fun `delete family succeeds for owner`() {
    setUp()
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = owner.id,
      members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .delete("/ui/families/${family.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }

  @Test
  fun `delete family fails for non-owner`() {
    setUp()
    val otherOwner = testUser("other-owner-${UUID.randomUUID()}")
    userRepository.save(otherOwner)
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = otherOwner.id,
      members = listOf(
        FamilyMember(userId = otherOwner.id, status = FamilyMemberStatus.ACTIVE),
        FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE),
      ),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .delete("/ui/families/${family.id.value}")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":false"""))
      .body(containsString("Nur der Besitzer"))
  }

  @Test
  fun `accept invitation succeeds for invited member`() {
    setUp()
    val invitingOwner = testUser("inviting-owner-${UUID.randomUUID()}")
    userRepository.save(invitingOwner)
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = invitingOwner.id,
      members = listOf(
        FamilyMember(userId = invitingOwner.id, status = FamilyMemberStatus.ACTIVE),
        FamilyMember(userId = owner.id, status = FamilyMemberStatus.INVITED),
      ),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .post("/ui/families/${family.id.value}/accept")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }

  @Test
  fun `decline invitation succeeds for invited member`() {
    setUp()
    val invitingOwner = testUser("inviting-owner-${UUID.randomUUID()}")
    userRepository.save(invitingOwner)
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = invitingOwner.id,
      members = listOf(
        FamilyMember(userId = invitingOwner.id, status = FamilyMemberStatus.ACTIVE),
        FamilyMember(userId = owner.id, status = FamilyMemberStatus.INVITED),
      ),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .post("/ui/families/${family.id.value}/decline")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }
}

@QuarkusTest
@TestSecurity(user = "family-member-leaving")
class FamilyLeaveTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var familyRepository: FamilyRepositoryPort

  @Test
  fun `leave family succeeds for non-owner member`() {
    val leavingUser = testUser("family-member-leaving")
    userRepository.save(leavingUser)
    val ownerUser = testUser("leave-test-owner-${UUID.randomUUID()}")
    userRepository.save(ownerUser)
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = ownerUser.id,
      members = listOf(
        FamilyMember(userId = ownerUser.id, status = FamilyMemberStatus.ACTIVE),
        FamilyMember(userId = leavingUser.id, status = FamilyMemberStatus.ACTIVE),
      ),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .post("/ui/families/${family.id.value}/leave")
      .then()
      .statusCode(200)
      .body(containsString(""""ok":true"""))
  }
}

@QuarkusTest
@TestSecurity(user = "family-non-member")
class FamilyAccessControlTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var familyRepository: FamilyRepositoryPort

  @Test
  fun `non-member cannot view family dashboard`() {
    userRepository.save(testUser("family-non-member"))
    val ownerUser = testUser("access-test-owner-${UUID.randomUUID()}")
    userRepository.save(ownerUser)
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = ownerUser.id,
      members = listOf(FamilyMember(userId = ownerUser.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    given()
      .`when`()
      .get("/ui/${family.id.value}/dashboard")
      .then()
      .statusCode(403)
  }
}

@QuarkusTest
class FamilyPageUnauthenticatedTests {

  @Test
  fun `unauthenticated access to dashboard redirects`() {
    given()
      .redirects().follow(false)
      .`when`()
      .get("/ui/dashboard")
      .then()
      .statusCode(307)
  }
}

@QuarkusTest
@TestSecurity(user = "family-redirect-sole-member")
class FamilySoleFamilyDashboardTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var familyRepository: FamilyRepositoryPort

  @Test
  fun `dashboard shows family tile instead of redirecting when user has exactly one family`() {
    val user = userRepository.findByUsername(Username("family-redirect-sole-member"))
      ?: testUser("family-redirect-sole-member").also { userRepository.save(it) }
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = user.id,
      members = listOf(FamilyMember(userId = user.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    given()
      .redirects().follow(false)
      .`when`()
      .get("/ui/dashboard")
      .then()
      .statusCode(200)
      .body(containsString("""href="/ui/${family.id.value}/dashboard" class="card app-card p-4 h-100 text-decoration-none" data-testid="family-tile""""))
      .body(containsString(family.name))
      .body(containsString("""data-testid="personal-area-tile""""))
      .body(containsString("""data-testid="create-family-tile""""))
  }
}

@QuarkusTest
@TestSecurity(user = "family-redirect-sole-member-with-invite")
class FamilySoleFamilyWithInvitationTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Inject
  lateinit var familyRepository: FamilyRepositoryPort

  @Test
  fun `dashboard shows pending invitation and family tile when user has one family and a pending invitation`() {
    val user = userRepository.findByUsername(Username("family-redirect-sole-member-with-invite"))
      ?: testUser("family-redirect-sole-member-with-invite").also { userRepository.save(it) }
    val ownedFamily = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt-Family-${UUID.randomUUID()}",
      ownerId = user.id,
      members = listOf(FamilyMember(userId = user.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(ownedFamily)
    val otherOwner = testUser("other-owner-${UUID.randomUUID()}")
    userRepository.save(otherOwner)
    val invitingFamily = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Mueller-Family-${UUID.randomUUID()}",
      ownerId = otherOwner.id,
      members = listOf(
        FamilyMember(userId = otherOwner.id, status = FamilyMemberStatus.ACTIVE),
        FamilyMember(userId = user.id, status = FamilyMemberStatus.INVITED),
      ),
    )
    familyRepository.save(invitingFamily)

    given()
      .redirects().follow(false)
      .`when`()
      .get("/ui/dashboard")
      .then()
      .statusCode(200)
      .body(containsString("""data-testid="invitations-list""""))
      .body(containsString("""data-testid="accept-invitation-button""""))
      .body(containsString("""data-testid="decline-invitation-button""""))
      .body(containsString(invitingFamily.name))
      .body(containsString("""href="/ui/${ownedFamily.id.value}/dashboard""""))
      .body(not(containsString("""href="/ui/${invitingFamily.id.value}/dashboard"""")))
  }
}

@QuarkusTest
@TestSecurity(user = "family-owner-without-families")
class FamilyEmptyStateTests {

  @Inject
  lateinit var userRepository: UserRepositoryPort

  @Test
  fun `dashboard shows personal area and create family tiles when user has no families and no invitations`() {
    userRepository.findByUsername(Username("family-owner-without-families")) ?: testUser("family-owner-without-families").also { userRepository.save(it) }

    given()
      .`when`()
      .get("/ui/dashboard")
      .then()
      .statusCode(200)
      .body(containsString("""data-testid="personal-area-tile""""))
      .body(containsString("""data-testid="create-family-tile""""))
      .body(not(containsString("""data-testid="family-tile"""")))
      .body(not(containsString("""data-testid="invitations-list"""")))
  }
}
