package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.Either
import arrow.core.getOrElse
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.PersonalTemplates
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.PushError
import de.chrgroth.familywall.domain.port.push.PushSettingsPort
import io.quarkus.runtime.annotations.RegisterForReflection
import io.quarkus.security.Authenticated
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.GET
import jakarta.ws.rs.HeaderParam
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import java.time.Instant

/** View of the notification settings page. */
data class PushPageView(val available: Boolean, val devices: List<PushDeviceView>)

data class PushDeviceView(val endpoint: String, val label: String, val createdAt: Instant)

@RegisterForReflection
data class PushSubscribeRequest(val endpoint: String? = null, val p256dh: String? = null, val auth: String? = null, val deviceLabel: String? = null)

@RegisterForReflection
data class PushUnsubscribeRequest(val endpoint: String? = null)

@RegisterForReflection
data class PushPublicKeyResponse(val publicKey: String)

@RegisterForReflection
data class PushTestResponse(val devices: Int, val delivered: Int, val message: String)

@RegisterForReflection
data class PushStatusResponse(val status: String)

@RegisterForReflection
data class PushErrorResponse(val message: String)

/**
 * Push notification settings of the logged-in user: enable or disable push on the current device, remove devices and send a test
 * notification. Mutations must carry the `X-CSRF-Token` header; the CSRF filter validates its value, this resource rejects requests
 * without it. Every operation is bound to the logged-in user.
 */
@Path("/ui/me/notifications")
@ApplicationScoped
@Authenticated
class PushNotificationResource {
  @Inject
  lateinit var identity: SecurityIdentity

  @Inject
  lateinit var push: PushSettingsPort

  @Inject
  lateinit var messages: PersonalMessages

  @Inject
  lateinit var metrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun page(): Response = metrics.timed("page.personal.notifications") {
    val devices = push.listSubscriptions(username()).getOrElse { emptyList() }.map { PushDeviceView(it.endpoint, it.deviceLabel, it.createdAt) }
    Response.ok(PersonalTemplates.notifications(PushPageView(push.isAvailable(), devices))).build()
  }

  @GET
  @Path("/public-key")
  @Produces(MediaType.APPLICATION_JSON)
  fun publicKey(): Response = push.getPublicKey().fold(ifLeft = { error(it) }, ifRight = { Response.ok(PushPublicKeyResponse(it)).build() })

  @POST
  @Path("/subscriptions")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  fun subscribe(@HeaderParam(CSRF_HEADER) csrf: String?, request: PushSubscribeRequest?): Response = metrics.timed("rest.personal.push-subscribe") {
    if (csrf.isNullOrBlank()) return@timed forbidden()
    push.subscribe(username(), request?.endpoint.orEmpty(), request?.p256dh.orEmpty(), request?.auth.orEmpty(), request?.deviceLabel.orEmpty()).toResponse()
  }

  @POST
  @Path("/subscriptions/remove")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  fun unsubscribe(@HeaderParam(CSRF_HEADER) csrf: String?, request: PushUnsubscribeRequest?): Response = metrics.timed("rest.personal.push-unsubscribe") {
    if (csrf.isNullOrBlank()) return@timed forbidden()
    push.unsubscribe(username(), request?.endpoint.orEmpty()).toResponse()
  }

  @POST
  @Path("/test")
  @Produces(MediaType.APPLICATION_JSON)
  fun sendTest(@HeaderParam(CSRF_HEADER) csrf: String?): Response = metrics.timed("rest.personal.push-test") {
    if (csrf.isNullOrBlank()) return@timed forbidden()
    push.sendTest(username()).fold(
      ifLeft = { error(it) },
      ifRight = { result ->
        val message = if (result.devices == 0) messages.pushTestNoDevices() else messages.pushTestResult(result.delivered, result.devices)
        Response.ok(PushTestResponse(result.devices, result.delivered, message)).build()
      },
    )
  }

  private fun username(): String = identity.principal.name

  private fun Either<DomainError, Unit>.toResponse(): Response = fold(ifLeft = { error(it) }, ifRight = { Response.ok(PushStatusResponse("ok")).build() })

  private fun error(error: DomainError): Response = when (error) {
    PushError.KEYS_UNAVAILABLE -> status(Response.Status.SERVICE_UNAVAILABLE, messages.pushNotConfiguredError())
    PushError.INVALID_SUBSCRIPTION -> status(Response.Status.BAD_REQUEST, messages.pushInvalidSubscriptionError())
    PushError.SUBSCRIPTION_NOT_FOUND -> status(Response.Status.NOT_FOUND, messages.pushSubscriptionNotFoundError())
    PushError.USER_NOT_FOUND -> status(Response.Status.NOT_FOUND, messages.userNotFoundError())
    else -> status(Response.Status.BAD_REQUEST, messages.unexpectedError())
  }

  private fun forbidden(): Response = status(Response.Status.FORBIDDEN, messages.unexpectedError())

  private fun status(status: Response.Status, message: String): Response = Response.status(status).entity(PushErrorResponse(message)).build()

  private companion object {
    const val CSRF_HEADER = "X-CSRF-Token"
  }
}
