package de.chrgroth.familywall.domain.model.dashboard

import java.time.LocalDate

data class DashboardEvent(val start: String, val end: String, val title: String?, val calendar: String, val private: Boolean = false)
data class DashboardTodo(val title: String?, val due: String?, val done: Boolean, val private: Boolean = false)
data class DashboardTodoList(val name: String, val collapsed: Boolean, val todos: List<DashboardTodo>)
data class DashboardDay(val date: LocalDate, val events: List<DashboardEvent>, val todoLists: List<DashboardTodoList>)
data class DashboardLoadDay(val date: LocalDate, val events: Int, val todos: Int, val baseline: Int)
data class DashboardSnapshot(val from: LocalDate, val to: LocalDate, val days: List<DashboardDay>, val load: List<DashboardLoadDay>)
