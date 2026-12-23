package de.chrgroth.familywall.domain.load

import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.model.load.LoadItem
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class LoadCounterTests {
  private val zone = ZoneId.of("Europe/Berlin")
  private val day = LocalDate.of(2026, 12, 22)
  private val counter = LoadCounter(UnitWeightCountingStrategy(), zone)

  private fun at(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant()

  @Test
  fun `counts timed events on every overlapped day but never all-day events`() {
    val events = listOf(
      FetchedICalEvent("Meeting", at(day, 9), at(day, 10)),
      FetchedICalEvent("Overnight", at(day, 22), at(day.plusDays(1), 2)),
      FetchedICalEvent("Feiertag", at(day, 0), at(day.plusDays(1), 0), isAllDay = true),
      FetchedICalEvent("Ends at midnight", at(day.minusDays(1), 20), at(day, 0)),
    )

    val counts = counter.count(day, day.plusDays(1), events, emptyList())

    assertThat(counts[day]).isEqualTo(DayCount(2, 0))
    assertThat(counts[day.plusDays(1)]).isEqualTo(DayCount(1, 0))
  }

  @Test
  fun `counts todos on their due day, falling back to the start, done or not, and ignores undated todos`() {
    val todos = listOf(
      FetchedICalTask("Due", null, at(day, 18)),
      FetchedICalTask("Start only", at(day, 8), null),
      FetchedICalTask("Due wins over start", at(day, 8), at(day.plusDays(1), 8)),
      FetchedICalTask("Done", null, at(day, 12), completed = at(day, 13)),
      FetchedICalTask("Undated", null, null),
      FetchedICalTask("Before range", null, at(day.minusDays(3), 8)),
    )

    val counts = counter.count(day, day.plusDays(1), emptyList(), todos)

    assertThat(counts).containsOnlyKeys(day, day.plusDays(1))
    assertThat(counts[day]).isEqualTo(DayCount(0, 3))
    assertThat(counts[day.plusDays(1)]).isEqualTo(DayCount(0, 1))
  }

  @Test
  fun `delivers zero for days without items`() {
    assertThat(counter.count(day, day.plusDays(2), emptyList(), emptyList()).values).containsOnly(DayCount(0, 0))
  }

  @Test
  fun `uses the counting strategy as weight per item`() {
    val byHours = LoadCountingStrategy { item ->
      when (item) {
        is LoadItem.Event -> Duration.between(item.start, item.end).toHours().toInt()
        is LoadItem.Todo -> 2
      }
    }
    val counts = LoadCounter(byHours, zone).count(
      day, day,
      listOf(FetchedICalEvent("Workshop", at(day, 9), at(day, 12))),
      listOf(FetchedICalTask("Due", null, at(day, 18))),
    )

    assertThat(counts[day]).isEqualTo(DayCount(3, 2))
  }
}
