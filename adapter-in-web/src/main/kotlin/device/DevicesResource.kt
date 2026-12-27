package de.chrgroth.familywall.adapter.`in`.web.device

import arrow.core.Either
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.error.DeviceError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.device.DashboardWidget
import de.chrgroth.familywall.domain.model.device.DeviceToken
import de.chrgroth.familywall.domain.model.device.ViewPreset
import de.chrgroth.familywall.domain.model.device.ViewPresetId
import de.chrgroth.familywall.domain.port.device.DeviceTokenPort
import de.chrgroth.familywall.domain.port.device.ViewPresetsPort
import io.quarkus.runtime.annotations.RegisterForReflection
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.DELETE
import jakarta.ws.rs.GET
import jakarta.ws.rs.HeaderParam
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@RegisterForReflection
data class DeviceCreateRequest(val name: String? = null)

/** [link] contains the token; it is only returned once, right after creating the device. */
@RegisterForReflection
data class DeviceCreatedResponse(val id: String, val name: String, val link: String)

@RegisterForReflection
data class ViewPresetRequest(val widgets: List<String>? = null, val fontScalePercent: Int? = null)

@RegisterForReflection
data class ViewPresetDto(val id: String, val widgets: List<String>, val fontScalePercent: Int)

@RegisterForReflection
data class DeviceErrorResponse(val message: String)

/** One row of the views table on the settings page. */
data class ViewPresetView(val id: String, val label: String, val fontScalePercent: Int, val widgets: List<WidgetOptionView>)

data class WidgetOptionView(val key: String, val label: String, val enabled: Boolean)

data class DeviceView(val id: String, val name: String, val createdAt: String, val lastUsedAt: String?)

fun ViewPreset.toDto(): ViewPresetDto = ViewPresetDto(id.key, DashboardWidget.entries.filter { it in widgets }.map { it.key }, fontScalePercent)

/**
 * Settings page "Ansichten und Geräte": the user's view presets (tiles and font size per preset) and the device tokens for read-only devices
 * such as the wall monitor. Mutations must carry the `X-CSRF-Token` header, whose value the CsrfFilter validates.
 */
@Path("/ui/me/devices")
@ApplicationScoped
@Authenticated
@Suppress("Unused")
class DevicesResource {
  @Inject
  lateinit var identity: SecurityIdentity

  @Inject
  lateinit var deviceTokens: DeviceTokenPort

  @Inject
  lateinit var viewPresets: ViewPresetsPort

  @Inject
  lateinit var messages: PersonalMessages

  @Inject
  lateinit var metrics: HttpResponseMetrics

  private val username get() = identity.principal.name

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun page(): Response = metrics.timed("page.personal.devices") {
    val presets = viewPresets.getPresets(username).getOrNull() ?: return@timed Response.status(Response.Status.NOT_FOUND).build()
    val devices = deviceTokens.list(username).getOrNull().orEmpty()
    Response.ok(PersonalTemplates.devices(presets.map { it.toView() }, devices.map { it.toView() })).build()
  }

  @POST
  @Path("/tokens")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  fun createToken(@HeaderParam(CSRF_HEADER) csrf: String?, request: DeviceCreateRequest?): Response = metrics.timed("rest.personal.device-create") {
    if (csrf.isNullOrBlank()) return@timed forbidden()
    deviceTokens.create(username, request?.name.orEmpty()).toResponse { created ->
      Response.status(Response.Status.CREATED)
        .header("Cache-Control", "no-store")
        .entity(DeviceCreatedResponse(created.device.id, created.device.name, "/device#${created.token}"))
        .build()
    }
  }

  @DELETE
  @Path("/tokens/{id}")
  fun revokeToken(@HeaderParam(CSRF_HEADER) csrf: String?, @PathParam("id") id: String): Response = metrics.timed("rest.personal.device-revoke") {
    if (csrf.isNullOrBlank()) return@timed forbidden()
    deviceTokens.revoke(username, id).toResponse { Response.noContent().build() }
  }

  @PUT
  @Path("/views/{id}")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  fun saveView(@HeaderParam(CSRF_HEADER) csrf: String?, @PathParam("id") id: String, request: ViewPresetRequest?): Response =
    metrics.timed("rest.personal.view-save") {
      if (csrf.isNullOrBlank()) return@timed forbidden()
      val presetId = ViewPresetId.fromKey(id) ?: return@timed error(Response.Status.NOT_FOUND, messages.devicesViewInvalidError())
      val widgetKeys = request?.widgets.orEmpty()
      val widgets = widgetKeys.mapNotNull { DashboardWidget.fromKey(it) }.toSet()
      val fontScale = request?.fontScalePercent
      if (fontScale == null || widgets.size != widgetKeys.distinct().size) return@timed error(Response.Status.BAD_REQUEST, messages.devicesViewInvalidError())
      viewPresets.savePreset(username, ViewPreset(presetId, widgets, fontScale)).toResponse { Response.ok(it.toDto()).build() }
    }

  @DELETE
  @Path("/views/{id}")
  @Produces(MediaType.APPLICATION_JSON)
  fun resetView(@HeaderParam(CSRF_HEADER) csrf: String?, @PathParam("id") id: String): Response = metrics.timed("rest.personal.view-reset") {
    if (csrf.isNullOrBlank()) return@timed forbidden()
    val presetId = ViewPresetId.fromKey(id) ?: return@timed error(Response.Status.NOT_FOUND, messages.devicesViewInvalidError())
    viewPresets.resetPreset(username, presetId).toResponse { Response.ok(it.toDto()).build() }
  }

  private fun <T> Either<DomainError, T>.toResponse(onSuccess: (T) -> Response): Response = fold(
    ifLeft = { error ->
      when (error) {
        DeviceError.INVALID_NAME -> error(Response.Status.BAD_REQUEST, messages.devicesNameInvalidError())
        DeviceError.TOO_MANY -> error(Response.Status.BAD_REQUEST, messages.devicesTooManyError())
        DeviceError.INVALID_VIEW -> error(Response.Status.BAD_REQUEST, messages.devicesViewInvalidError())
        DeviceError.NOT_FOUND -> error(Response.Status.NOT_FOUND, messages.devicesNotFoundError())
        DeviceError.USER_NOT_FOUND -> error(Response.Status.NOT_FOUND, messages.userNotFoundError())
        else -> error(Response.Status.BAD_REQUEST, messages.unexpectedError())
      }
    },
    ifRight = onSuccess,
  )

  private fun error(status: Response.Status, message: String): Response = Response.status(status).entity(DeviceErrorResponse(message)).build()

  private fun forbidden(): Response = error(Response.Status.FORBIDDEN, messages.unexpectedError())

  private fun ViewPreset.toView(): ViewPresetView = ViewPresetView(
    id = id.key,
    label = when (id) {
      ViewPresetId.PC_LANDSCAPE -> messages.devicesViewPcLandscape()
      ViewPresetId.PC_PORTRAIT -> messages.devicesViewPcPortrait()
      ViewPresetId.PHONE -> messages.devicesViewPhone()
      ViewPresetId.WALL -> messages.devicesViewWall()
    },
    fontScalePercent = fontScalePercent,
    widgets = DashboardWidget.entries.map { WidgetOptionView(it.key, widgetLabel(it), it in widgets) },
  )

  private fun widgetLabel(widget: DashboardWidget): String = when (widget) {
    DashboardWidget.EVENTS -> messages.devicesWidgetEvents()
    DashboardWidget.TODOS -> messages.devicesWidgetTodos()
    DashboardWidget.ROUTINES -> messages.devicesWidgetRoutines()
    DashboardWidget.LOAD -> messages.devicesWidgetLoad()
    DashboardWidget.FOCUS -> messages.devicesWidgetFocus()
    DashboardWidget.WEATHER -> messages.devicesWidgetWeather()
    DashboardWidget.OUTLOOK -> messages.devicesWidgetOutlook()
    DashboardWidget.BIRTHDAYS -> messages.devicesWidgetBirthdays()
    DashboardWidget.SYSTEMS -> messages.devicesWidgetSystems()
  }

  private fun DeviceToken.toView(): DeviceView = DeviceView(id, name, format(createdAt), lastUsedAt?.let(::format))

  private fun format(instant: Instant): String = DATE_TIME.format(instant)

  private companion object {
    const val CSRF_HEADER = "X-CSRF-Token"
    val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault())
  }
}
