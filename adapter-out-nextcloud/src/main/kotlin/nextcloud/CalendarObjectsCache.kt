package de.chrgroth.familywall.adapter.out.nextcloud

import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/** Parsed calendar objects per calendar and kind, valid as long as the calendar's ctag and the requested window are unchanged. Thread-safe. */
internal class CalendarObjectsCache {
  private data class Entry(val ctag: String, val kind: CalendarObjectKind, val range: FetchWindow, val items: List<CalendarObject>)
  private val entries = ConcurrentHashMap<String, Entry>()

  // Without a ctag a change cannot be detected, so such calendars are never served from the cache.
  fun get(key: String, ctag: String?, kind: CalendarObjectKind, range: FetchWindow): List<CalendarObject>? =
    ctag?.let { entries[key]?.takeIf { it.ctag == ctag && it.kind == kind && it.range == range }?.items }

  fun put(key: String, ctag: String?, kind: CalendarObjectKind, range: FetchWindow, items: List<CalendarObject>) {
    if (ctag == null) entries.remove(key) else entries[key] = Entry(ctag, kind, range, items)
  }
}

/**
 * The last known ctag per calendar with the time it was read. Within the freshness window the ctag is trusted without asking Nextcloud again,
 * so agenda, load and birthdays of one dashboard request check each calendar only once. Thread-safe.
 */
internal class CtagCache {
  private data class Entry(val ctag: String?, val readAt: Instant)
  private val entries = ConcurrentHashMap<String, Entry>()

  /** The ctag read at most [freshness] before [now]; the outer null means "unknown or stale", the inner one "the calendar has no ctag". */
  fun fresh(key: String, now: Instant, freshness: Duration): Result? =
    entries[key]?.takeIf { !it.readAt.plus(freshness).isBefore(now) }?.let { Result(it.ctag) }

  fun put(key: String, ctag: String?, readAt: Instant) {
    entries[key] = Entry(ctag, readAt)
  }

  data class Result(val ctag: String?)
}
