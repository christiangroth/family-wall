package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.user.User
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Users read within the last [ttl], by username and by id, so the many lookups of one request (authentication, session check, every dashboard
 * widget) reach MongoDB only once. Every write clears the whole cache, so role, password and session changes count right away; a read that raced
 * with a write is not cached (generation check). Misses are not cached. Thread-safe.
 */
internal class UserCache(private val clock: Clock = Clock.systemUTC(), private val ttl: Duration = TTL) {
  private data class Entry(val user: User, val readAt: Instant)

  private val byUsername = ConcurrentHashMap<String, Entry>()
  private val byId = ConcurrentHashMap<String, Entry>()
  private val generation = AtomicLong()

  fun byUsername(username: String, load: () -> User?): User? = cached(byUsername, username, load)

  fun byId(id: String, load: () -> User?): User? = cached(byId, id, load)

  fun invalidate() {
    generation.incrementAndGet()
    byUsername.clear()
    byId.clear()
  }

  private fun cached(entries: ConcurrentHashMap<String, Entry>, key: String, load: () -> User?): User? {
    val now = clock.instant()
    entries[key]?.takeIf { !it.readAt.plus(ttl).isBefore(now) }?.let { return it.user }
    val before = generation.get()
    val user = load() ?: return null
    if (generation.get() == before) {
      val entry = Entry(user, now)
      byUsername[user.username.value] = entry
      byId[user.id.value] = entry
      // a write between the check and the puts above must not leave the old user behind
      if (generation.get() != before) invalidate()
    }
    return user
  }

  companion object {
    private val TTL: Duration = Duration.ofSeconds(30)
  }
}
