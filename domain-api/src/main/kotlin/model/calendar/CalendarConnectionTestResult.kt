package de.chrgroth.familywall.domain.model.calendar

data class CalendarConnectionTestResult(
  val totalEventCount: Int,
  val upcomingEventCount: Int,
  val recurringEventCount: Int,
  val sampleTitles: List<String>,
)
