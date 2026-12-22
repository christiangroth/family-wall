package de.chrgroth.familywall.adapter.out.sample

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DashboardSampleAdapterTests {
  private val adapter = DashboardSampleAdapter()
  private val now = LocalDateTime.of(2027, 3, 9, 7, 15)
  private val today = now.toLocalDate()

  @Test
  fun `delivers one day per date for four weeks anchored at today`() {
    val data = adapter.load("alice", today, today.plusDays(28), now)

    assertThat(data.days).hasSize(29)
    assertThat(data.days.map { it.date }).isEqualTo((0L..28L).map { today.plusDays(it) })
    assertThat(data.days.map { it.events.size }).startsWith(6, 2, 2, 1, 3, 1, 5, 6)
  }

  @Test
  fun `repeated days have no done or overdue todos`() {
    val days = adapter.load("alice", today, today.plusDays(7), now).days
    val todosOf = { i: Int -> days[i].todoLists.flatMap { it.todos } }

    assertThat(todosOf(0).any { it.done }).isTrue
    assertThat(todosOf(0).any { it.overdue != null }).isTrue
    assertThat(todosOf(7).none { it.done || it.overdue != null }).isTrue
    assertThat(todosOf(7).map { it.title }).isEqualTo(todosOf(0).map { it.title })
  }

  @Test
  fun `delivers private entries with content so that the domain has to strip them`() {
    val day = adapter.load("alice", today, today, now).days.single()

    assertThat(day.events.filter { it.private }).allSatisfy { assertThat(it.title).isNotNull }
    assertThat(day.todoLists.flatMap { it.todos }.filter { it.private }).isNotEmpty.allSatisfy { assertThat(it.title).isNotNull }
  }

  @Test
  fun `has no alerts system, birthdays and focus relative to today and sample weather`() {
    val data = adapter.load("alice", today, today, now)

    assertThat(data.systems.map { it.name }).doesNotContain("Alerts").contains("Server")
    assertThat(data.birthdays.map { it.date }).allSatisfy { assertThat(it).isAfter(today).isBefore(today.plusDays(29)) }
    assertThat(data.focus!!.stage.start).isBefore(today)
    assertThat(data.sampleWeather!!.hourly.first().time).isEqualTo(LocalDateTime.of(2027, 3, 9, 8, 0))
    assertThat(data.sampleWeather!!.days.first().date).isEqualTo(LocalDate.of(2027, 3, 10))
  }
}
