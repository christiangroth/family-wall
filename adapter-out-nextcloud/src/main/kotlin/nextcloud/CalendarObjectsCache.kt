package de.chrgroth.familywall.adapter.out.nextcloud

import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind

internal class CalendarObjectsCache {
  private data class Entry(val ctag: String?, val kind: CalendarObjectKind, val range: FetchWindow, val items: List<CalendarObject>)
  private val entries = mutableMapOf<String, Entry>()

  @Synchronized
  fun get(key: String, ctag: String?, kind: CalendarObjectKind, range: FetchWindow): List<CalendarObject>? =
    entries[key]?.takeIf { it.ctag == ctag && it.kind == kind && it.range == range }?.items

  @Synchronized
  fun put(key: String, ctag: String?, kind: CalendarObjectKind, range: FetchWindow, items: List<CalendarObject>) {
    entries[key] = Entry(ctag, kind, range, items)
  }
}
