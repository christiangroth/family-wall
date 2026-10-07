package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.ApiResult
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.error.WorkingHoursError
import de.chrgroth.familywall.domain.model.planning.WorkingHours
import de.chrgroth.familywall.domain.model.planning.WorkingTimeRange
import de.chrgroth.familywall.domain.port.`in`.planning.WorkingHoursPort
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.MultivaluedMap
import jakarta.ws.rs.core.Response
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeParseException
import java.time.format.TextStyle
import java.util.Locale

data class WorkingDayView(val day: String, val label: String, val ranges: String)

/**
 * Working hours are edited as one text field per weekday, e.g. `08:00-12:00, 13:00-16:30`; an empty field means no
 * working time on that day.
 */
@Path("/ui/me/working-hours")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class WorkingHoursResource {

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var workingHours: WorkingHoursPort

  @Inject
  private lateinit var messages: PersonalMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun page(): Response = httpResponseMetrics.timed("page.personal.working-hours") {
    val current = workingHours.getWorkingHours(securityIdentity.principal.name).getOrElse { null }
    Response.ok(PersonalTemplates.`working-hours`(current.toDayViews())).build()
  }

  @POST
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun save(form: MultivaluedMap<String, String>): Response = httpResponseMetrics.timed("rest.personal.working-hours-save") {
    val ranges = DayOfWeek.entries.flatMap { day ->
      parseRanges(day, form.getFirst(day.name).orEmpty())
        ?: return@timed Response.ok(ApiResult(false, messages.workingHoursInvalidFormatError(dayLabel(day)))).build()
    }
    workingHours.saveWorkingHours(securityIdentity.principal.name, ranges).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.workingHoursSavedMessage())).build() },
    )
  }

  // null when the text cannot be parsed; blank means no working time on that day.
  private fun parseRanges(day: DayOfWeek, text: String): List<WorkingTimeRange>? =
    text.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { part ->
      val bounds = part.split("-").map { it.trim() }
      if (bounds.size != 2) {
        return null
      }
      try {
        WorkingTimeRange(day, LocalTime.parse(bounds[0].padStart(TIME_LENGTH, '0')), LocalTime.parse(bounds[1].padStart(TIME_LENGTH, '0')))
      } catch (e: DateTimeParseException) {
        return null
      }
    }

  private fun WorkingHours?.toDayViews(): List<WorkingDayView> = DayOfWeek.entries.map { day ->
    WorkingDayView(
      day = day.name,
      label = dayLabel(day),
      ranges = this?.rangesOn(day).orEmpty().joinToString(", ") { "${it.start}-${it.end}" },
    )
  }

  private fun dayLabel(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, Locale.GERMAN)

  private fun errorMessage(code: String): String = when (code) {
    WorkingHoursError.INVALID_TIME_RANGE.code -> messages.workingHoursInvalidRangeError()
    WorkingHoursError.OVERLAPPING_TIME_RANGES.code -> messages.workingHoursOverlappingError()
    WorkingHoursError.TOO_MANY_TIME_RANGES.code -> messages.workingHoursTooManyError()
    WorkingHoursError.USER_NOT_FOUND.code -> messages.userNotFoundError()
    else -> messages.unexpectedError()
  }

  companion object {
    // "8:00" is accepted as "08:00"
    private const val TIME_LENGTH = 5
  }
}
