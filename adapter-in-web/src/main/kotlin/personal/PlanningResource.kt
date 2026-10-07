package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.ApiResult
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.error.PlanningError
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.port.`in`.planning.PlanningManagementPort
import de.chrgroth.familywall.domain.port.`in`.planning.PlanningRhythmInput
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.BeanParam
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.FormParam
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeParseException

@Path("/ui/me/stages/rhythm")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class PlanningResource {

  @Inject
  private lateinit var securityIdentity: SecurityIdentity

  @Inject
  private lateinit var planningManagement: PlanningManagementPort

  @Inject
  private lateinit var messages: PersonalMessages

  @Inject
  private lateinit var httpResponseMetrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun planning(): Response = httpResponseMetrics.timed("page.personal.planning") {
    Response.ok(PersonalTemplates.planning(planningView())).build()
  }

  @GET
  @Path("/stages")
  @Produces(MediaType.TEXT_HTML)
  fun stages(): Response = httpResponseMetrics.timed("fragment.personal.planning-stages") {
    Response.ok(PersonalTemplates.`planning$stages`(planningView())).build()
  }

  @POST
  @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
  @Produces(MediaType.APPLICATION_JSON)
  fun saveRhythm(@BeanParam form: PlanningRhythmForm): Response = httpResponseMetrics.timed("rest.personal.planning-save") {
    val input = form.toInput() ?: return@timed Response.ok(ApiResult(false, messages.planningInvalidInputError())).build()
    planningManagement.saveRhythm(securityIdentity.principal.name, input, LocalDate.now()).fold(
      ifLeft = { error -> Response.ok(ApiResult(false, errorMessage(error.code))).build() },
      ifRight = { Response.ok(ApiResult(true, messages.planningSavedMessage())).build() },
    )
  }

  private fun planningView(): PlanningView =
    planningManagement.getOverview(securityIdentity.principal.name, LocalDate.now()).getOrElse { null }.toPlanningView()

  private fun errorMessage(code: String): String = when (code) {
    PlanningError.INVALID_LENGTH.code -> messages.planningInvalidLengthError()
    PlanningError.INVALID_RULE.code -> messages.planningInvalidRuleError()
    PlanningError.USER_NOT_FOUND.code -> messages.userNotFoundError()
    else -> messages.unexpectedError()
  }
}

class PlanningRhythmForm {
  @FormParam("unit")
  var unit: String? = null

  @FormParam("length")
  var length: String? = null

  @FormParam("startDate")
  var startDate: String? = null

  @FormParam("startDay")
  var startDay: String? = null

  @FormParam("maxProjects")
  var maxProjects: String? = null

  @FormParam("maxGoalsPerProject")
  var maxGoalsPerProject: String? = null

  /** null when a value cannot be parsed at all; range checks are up to the domain. */
  fun toInput(): PlanningRhythmInput? {
    val parsedUnit = PlanningRhythmUnit.entries.find { it.name == unit } ?: return null
    val parsedLength = length?.trim()?.toIntOrNull() ?: return null
    val parsedStartDate = startDate?.takeIf { it.isNotBlank() }?.let {
      try {
        LocalDate.parse(it.trim())
      } catch (e: DateTimeParseException) {
        return null
      }
    }
    val parsedStartDay = startDay?.takeIf { it.isNotBlank() }?.let { day -> DayOfWeek.entries.find { it.name == day } ?: return null }
    return PlanningRhythmInput(
      unit = parsedUnit,
      length = parsedLength,
      startDate = parsedStartDate,
      startDay = parsedStartDay,
      maxProjects = parseLimit(maxProjects).getOrElse { return null },
      maxGoalsPerProject = parseLimit(maxGoalsPerProject).getOrElse { return null },
    )
  }

  // Blank means "no limit".
  private fun parseLimit(value: String?): Result<Int?> = when {
    value.isNullOrBlank() -> Result.success(null)
    else -> value.trim().toIntOrNull()?.let { Result.success(it) } ?: Result.failure(NumberFormatException(value))
  }
}
