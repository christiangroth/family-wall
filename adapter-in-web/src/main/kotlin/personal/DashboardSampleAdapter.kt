package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.dashboard.*
import de.chrgroth.familywall.domain.port.out.dashboard.DashboardDataPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@ApplicationScoped
class DashboardSampleAdapter : DashboardDataPort {
  override fun load(from: LocalDate, to: LocalDate): DashboardSnapshot {
    val days = (0..ChronoUnit.DAYS.between(from, to).toInt()).map { offset ->
      val date = from.plusDays(offset.toLong())
      DashboardDay(date, if (offset == 0) listOf(DashboardEvent("09:30", "10:00", "Daily Standup", "Arbeit"), DashboardEvent("11:00", "12:00", "Architektur-Review", "Arbeit")) else emptyList(),
        listOf(DashboardTodoList("Routinen", false, listOf(DashboardTodo("Medikamente nehmen", "07:30", offset == 0), DashboardTodo("Tagesrückblick schreiben", "22:00", false))),
          DashboardTodoList("Privat", false, listOf(DashboardTodo(null, "17:00", false, private = true))),
          DashboardTodoList("Irgendwann", true, listOf(DashboardTodo("Optionales Vorhaben", null, false)))) )
    }
    return DashboardSnapshot(from, to, days, days.map { DashboardLoadDay(it.date, it.events.size, it.todoLists.sumOf { list -> if (list.collapsed) 0 else list.todos.size }, 3) })
  }
}
