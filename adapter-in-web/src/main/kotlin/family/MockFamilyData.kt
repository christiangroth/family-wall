package de.chrgroth.familywall.adapter.`in`.web.family

data class MockMember(val name: String, val emoji: String, val status: String, val owner: Boolean)

data class MockFamily(val id: String, val name: String, val members: List<MockMember>, val currentUserIsOwner: Boolean)

data class MockInvitation(val familyName: String, val invitedBy: String)

data class MockCalendar(val id: String, val name: String, val color: String, val url: String, val filterRule: String)

data class MockEvent(val title: String, val day: String, val time: String, val color: String, val emojis: List<String>, val mine: Boolean)

/**
 * Static mock data backing the click-through prototype for the Family Management and Calendar
 * features (docs/features-first-version.md). No persistence, no domain logic – purely for UI/UX exploration.
 */
object MockFamilyData {

  val families = listOf(
    MockFamily(
      "schmidt-family",
      "Familie Schmidt",
      listOf(
        MockMember("Anna Schmidt", "👩", "ACTIVE", true),
        MockMember("Max Schmidt", "👨", "ACTIVE", false),
        MockMember("Lisa Schmidt", "🧒", "ACTIVE", false),
        MockMember("Tom Müller", "👨‍🦱", "INVITED", false),
      ),
      currentUserIsOwner = true,
    ),
    MockFamily(
      "weber-family",
      "Familie Weber",
      listOf(
        MockMember("Lukas Weber", "👨", "ACTIVE", true),
        MockMember("Anna Schmidt", "👩", "ACTIVE", false),
      ),
      currentUserIsOwner = false,
    ),
  )

  val invitations = listOf(MockInvitation("Familie Müller", "Tom Müller"))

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

  fun familyById(familyId: String): MockFamily = families.firstOrNull { it.id == familyId } ?: families.first()

  fun calendarsFor(familyId: String): List<MockCalendar> = calendarsByFamilyId[familyId] ?: emptyList()
}
