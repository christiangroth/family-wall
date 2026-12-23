package de.chrgroth.familywall.adapter.out.sample

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class DashboardSampleAdapterTests {
  private val adapter = DashboardSampleAdapter()
  private val now = LocalDateTime.of(2027, 3, 9, 7, 15)
  private val today = now.toLocalDate()

  @Test
  fun `delivers one empty day per date`() {
    val data = adapter.load("alice", today, today.plusDays(28), now)

    assertThat(data.days.map { it.date }).isEqualTo((0L..28L).map { today.plusDays(it) })
    assertThat(data.days).allSatisfy {
      assertThat(it.allDay).isEmpty()
      assertThat(it.events).isEmpty()
      assertThat(it.todoLists).isEmpty()
      assertThat(it.baseline).isNull()
    }
  }

  @Test
  fun `delivers no birthdays, systems or weather`() {
    val data = adapter.load("alice", today, today, now)

    assertThat(data.birthdays).isEmpty()
    assertThat(data.systems).isEmpty()
    assertThat(data.sampleWeather).isNull()
  }
}
