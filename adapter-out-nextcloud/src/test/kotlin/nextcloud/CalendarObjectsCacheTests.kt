package de.chrgroth.familywall.adapter.out.nextcloud

import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import java.time.Instant
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CalendarObjectsCacheTests {
  @Test
  fun `unchanged ctag reuses parsed objects and changed ctag refetches`() {
    val cache = CalendarObjectsCache()
    val range = FetchWindow(Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-31T00:00:00Z"))
    var fetches = 0
    fun fetch(ctag: String): List<de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject> =
      cache.get("user:/calendar/", ctag, CalendarObjectKind.VTODO, range) ?: run {
        fetches++
        emptyList<de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject>().also {
          cache.put("user:/calendar/", ctag, CalendarObjectKind.VTODO, range, it)
        }
      }

    fetch("one")
    fetch("one")
    assertThat(fetches).isEqualTo(1)
    fetch("two")
    assertThat(fetches).isEqualTo(2)
  }
}
