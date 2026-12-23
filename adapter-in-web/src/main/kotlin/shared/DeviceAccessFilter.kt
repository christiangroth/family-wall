package de.chrgroth.familywall.adapter.`in`.web

import io.quarkus.security.identity.SecurityIdentity
import jakarta.annotation.Priority
import jakarta.enterprise.context.ApplicationScoped
import jakarta.ws.rs.Priorities
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerRequestFilter
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.ext.Provider
import mu.KLogging

/** Defense in depth for device tokens: a device identity may only read the wall view; every other request is refused with 403. */
@Provider
@ApplicationScoped
@Priority(Priorities.AUTHORIZATION)
@Suppress("Unused")
class DeviceAccessFilter(private val identity: SecurityIdentity) : ContainerRequestFilter {

  override fun filter(ctx: ContainerRequestContext) {
    if (!DeviceAuthentication.isDevice(identity)) return
    val path = "/" + ctx.uriInfo.path.trimStart('/')
    if (!DeviceAuthentication.isAllowed(ctx.method, path)) {
      logger.warn { "Refused device request: ${ctx.method} $path" }
      ctx.abortWith(Response.status(Response.Status.FORBIDDEN).build())
    }
  }

  companion object : KLogging()
}
