package de.chrgroth.familywall.adapter.`in`.web.device

import de.chrgroth.familywall.adapter.`in`.web.ClientIp
import de.chrgroth.familywall.adapter.`in`.web.DeviceAuthentication
import de.chrgroth.familywall.adapter.`in`.web.HttpResponseMetrics
import de.chrgroth.familywall.adapter.`in`.web.LoginRateLimiter
import de.chrgroth.familywall.adapter.`in`.web.Templates
import de.chrgroth.familywall.domain.port.device.DeviceTokenPort
import io.quarkus.runtime.annotations.RegisterForReflection
import io.vertx.ext.web.RoutingContext
import jakarta.annotation.security.PermitAll
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response

@RegisterForReflection
data class DeviceSessionRequest(val token: String? = null)

/**
 * Activation of a device link `/device#<token>`. The token sits in the URL fragment, so it never reaches the server, proxies or access logs
 * as part of a URL; the page posts it in the body to [activate], which checks it (rate limited like the login) and stores it in the
 * HttpOnly device cookie. From then on the device can read the wall view without logging in.
 */
@Path("/device")
@ApplicationScoped
@PermitAll
@Suppress("Unused")
class DeviceSessionResource {
  @Inject
  lateinit var deviceTokens: DeviceTokenPort

  @Inject
  lateinit var rateLimiter: LoginRateLimiter

  @Inject
  lateinit var routingContext: RoutingContext

  @Inject
  lateinit var metrics: HttpResponseMetrics

  @GET
  @Produces(MediaType.TEXT_HTML)
  fun page(): Response = metrics.timed("page.device") {
    Response.ok(Templates.device()).header("Referrer-Policy", "no-referrer").header("Cache-Control", "no-store").build()
  }

  @POST
  @Path("/session")
  @Consumes(MediaType.APPLICATION_JSON)
  fun activate(request: DeviceSessionRequest?): Response = metrics.timed("rest.device.session") {
    val httpRequest = routingContext.request()
    val ip = ClientIp.resolve(httpRequest.getHeader(ClientIp.FORWARDED_FOR_HEADER), httpRequest.remoteAddress()?.host())
    if (!rateLimiter.isAllowed(ip)) return@timed Response.status(TOO_MANY_REQUESTS).build()
    val token = request?.token?.trim().orEmpty()
    if (deviceTokens.authenticate(token) == null) return@timed Response.status(Response.Status.UNAUTHORIZED).build()
    val secure = httpRequest.isSSL || httpRequest.getHeader("X-Forwarded-Proto").equals("https", ignoreCase = true)
    routingContext.response().addCookie(DeviceAuthentication.cookie(token, secure))
    Response.noContent().header("Cache-Control", "no-store").build()
  }

  private companion object {
    const val TOO_MANY_REQUESTS = 429
  }
}
