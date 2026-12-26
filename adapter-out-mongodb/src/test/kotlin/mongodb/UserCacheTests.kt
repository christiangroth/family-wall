package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class UserCacheTests {
  private val clock = MutableClock()
  private val cache = UserCache(clock, Duration.ofSeconds(30))
  private val alice = User(UserId("id-alice"), Username("alice"), "hash", setOf(UserRole.USER), Instant.parse("2026-01-01T00:00:00Z"))
  private var stored: User? = alice
  private var loads = 0

  private fun load(): User? = stored.also { loads++ }

  @Test
  fun `repeated lookups within the ttl read the database once`() {
    repeat(5) { assertThat(cache.byUsername("alice", ::load)).isEqualTo(alice) }

    assertThat(loads).isEqualTo(1)
  }

  @Test
  fun `a lookup by username also serves the lookup by id`() {
    cache.byUsername("alice", ::load)

    assertThat(cache.byId("id-alice", ::load)).isEqualTo(alice)
    assertThat(loads).isEqualTo(1)
  }

  @Test
  fun `entries older than the ttl are read again`() {
    cache.byUsername("alice", ::load)
    clock.advance(Duration.ofSeconds(31))

    cache.byUsername("alice", ::load)

    assertThat(loads).isEqualTo(2)
  }

  @Test
  fun `a write clears the cache so role changes count right away`() {
    cache.byUsername("alice", ::load)
    stored = alice.copy(roles = setOf(UserRole.ADMIN))
    cache.invalidate()

    assertThat(cache.byUsername("alice", ::load)?.roles).containsExactly(UserRole.ADMIN)
  }

  @Test
  fun `a read racing with a write is not cached`() {
    cache.byUsername("alice") { alice.also { cache.invalidate() } }
    stored = alice.copy(passwordHash = "new")

    assertThat(cache.byUsername("alice", ::load)?.passwordHash).isEqualTo("new")
  }

  @Test
  fun `unknown users are not cached`() {
    stored = null
    assertThat(cache.byUsername("alice", ::load)).isNull()
    stored = alice

    assertThat(cache.byUsername("alice", ::load)).isEqualTo(alice)
    assertThat(loads).isEqualTo(2)
  }

  private class MutableClock(private var now: Instant = Instant.parse("2026-12-26T10:00:00Z")) : Clock() {
    fun advance(duration: Duration) {
      now = now.plus(duration)
    }
    override fun instant(): Instant = now
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
  }
}
