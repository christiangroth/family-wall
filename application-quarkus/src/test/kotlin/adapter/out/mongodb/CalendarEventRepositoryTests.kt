package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarEventId
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.calendar.CalendarEventRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@QuarkusTest
class CalendarEventRepositoryTests {

  @Inject
  lateinit var eventRepository: CalendarEventRepositoryPort

  private fun event(
    calendarId: CalendarId,
    familyId: FamilyId,
    start: Instant = Instant.now().truncatedTo(ChronoUnit.MILLIS),
    assignedMemberIds: List<UserId> = emptyList(),
  ) = CalendarEvent(
    id = CalendarEventId(UUID.randomUUID().toString()),
    calendarId = calendarId,
    familyId = familyId,
    title = "Schule Lisa",
    start = start,
    end = start.plusSeconds(3600),
    assignedMemberIds = assignedMemberIds,
  )

  @Test
  fun `replaceEventsForCalendar stores events and findByFamilyId retrieves them`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val calendarId = CalendarId(UUID.randomUUID().toString())
    val memberId = UserId(UUID.randomUUID().toString())
    val event = event(calendarId, familyId, assignedMemberIds = listOf(memberId))

    eventRepository.replaceEventsForCalendar(calendarId, listOf(event))

    val found = eventRepository.findByFamilyId(familyId)
    assertThat(found).containsExactly(event)
  }

  @Test
  fun `replaceEventsForCalendar removes previous events for that calendar`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val calendarId = CalendarId(UUID.randomUUID().toString())
    val firstEvent = event(calendarId, familyId)
    eventRepository.replaceEventsForCalendar(calendarId, listOf(firstEvent))

    val secondEvent = event(calendarId, familyId)
    eventRepository.replaceEventsForCalendar(calendarId, listOf(secondEvent))

    val found = eventRepository.findByFamilyId(familyId)
    assertThat(found).containsExactly(secondEvent)
  }

  @Test
  fun `deleteByCalendarId removes all events of that calendar`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val calendarId = CalendarId(UUID.randomUUID().toString())
    eventRepository.replaceEventsForCalendar(calendarId, listOf(event(calendarId, familyId)))

    eventRepository.deleteByCalendarId(calendarId)

    assertThat(eventRepository.findByFamilyId(familyId)).isEmpty()
  }

  @Test
  fun `deleteEventsEndingBefore removes only events ending before the cutoff`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val calendarId = CalendarId(UUID.randomUUID().toString())
    val oldEvent = event(calendarId, familyId, start = Instant.now().truncatedTo(ChronoUnit.MILLIS).minus(30, ChronoUnit.DAYS))
    val recentEvent = event(calendarId, familyId)
    eventRepository.replaceEventsForCalendar(calendarId, listOf(oldEvent, recentEvent))

    eventRepository.deleteEventsEndingBefore(Instant.now().minus(14, ChronoUnit.DAYS))

    val found = eventRepository.findByFamilyId(familyId)
    assertThat(found).containsExactly(recentEvent)
  }
}
