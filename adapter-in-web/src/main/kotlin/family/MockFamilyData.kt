package de.chrgroth.familywall.adapter.`in`.web.family

data class MockCalendar(val id: String, val name: String, val color: String, val url: String, val filterRule: String)

data class MockEvent(val title: String, val day: String, val time: String, val color: String, val emojis: List<String>, val mine: Boolean)

/**
 * Static mock data backing the click-through prototype for the Calendar feature
 * (docs/features-first-version.md). No persistence, no domain logic – purely for UI/UX exploration.
 * Family and member management is implemented for real, see [FamilyResource].
 */
object MockFamilyData {

  private val calendarsByFamilyId = mapOf(
    "schmidt-family" to listOf(
      MockCalendar("cal-schule", "Schule Lisa", "#1db954", "https://schule.example/lisa.ics", "Schule.*"),
      MockCalendar("cal-arbeit", "Arbeit Anna", "#0d6efd", "https://firma.example/anna.ics", "Meeting.*"),
    ),
  )

  val events = listOf(
    MockEvent("Elternabend", "today", "18:00", "#1db954", listOf("🧒"), mine = false),
    MockEvent("Teammeeting", "today", "10:00", "#0d6efd", listOf("👩"), mine = true),
    MockEvent("Zahnarzt", "tomorrow", "09:30", "#dc3545", listOf("👨"), mine = false),
    MockEvent("Wochenendausflug", "in6days", "all-day", "#1db954", listOf("👩", "👨", "🧒"), mine = true),
  )

  fun calendarsFor(familyId: String): List<MockCalendar> = calendarsByFamilyId[familyId] ?: emptyList()
}
