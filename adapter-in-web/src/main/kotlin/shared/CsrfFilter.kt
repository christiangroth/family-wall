package de.chrgroth.familywall.adapter.`in`.web

import jakarta.annotation.Priority
import jakarta.enterprise.context.ApplicationScoped
import jakarta.ws.rs.Priorities
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerRequestFilter
import jakarta.ws.rs.container.ContainerResponseContext
import jakarta.ws.rs.container.ContainerResponseFilter
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.ext.Provider
import mu.KLogging
import java.util.UUID

// Sets up a per-session CSRF nonce (cookie) and derives the CSRF token from it via HMAC.
// Validates the X-CSRF-Token header for AJAX requests (PUT, POST, DELETE, PATCH).
// HTML form submissions validate _csrf via @FormParam in their resource handlers.
@Provider
@ApplicationScoped
@Priority(Priorities.AUTHENTICATION + 1)
@Suppress("Unused")
class CsrfFilter(
    private val csrfTokenService: CsrfTokenService,
    private val csrfContext: CsrfContext,
) : ContainerRequestFilter, ContainerResponseFilter {

    override fun filter(ctx: ContainerRequestContext) {
        val existingNonce = ctx.cookies[NONCE_COOKIE]?.value
        if (existingNonce != null) {
            csrfContext.nonce = existingNonce
            csrfContext.isNewNonce = false
        } else {
            csrfContext.nonce = UUID.randomUUID().toString()
            csrfContext.isNewNonce = true
        }
        csrfContext.token = csrfTokenService.tokenForNonce(csrfContext.nonce)

        if (ctx.method in MUTATING_METHODS) {
            val headerToken = ctx.getHeaderString(CSRF_HEADER)
            if (headerToken != null && !csrfTokenService.validate(csrfContext.nonce, headerToken)) {
                logger.warn { "CSRF header validation failed: ${ctx.method} ${ctx.uriInfo.path}" }
                ctx.abortWith(Response.status(Response.Status.FORBIDDEN).entity("CSRF validation failed").build())
            }
        }
    }

    override fun filter(request: ContainerRequestContext, response: ContainerResponseContext) {
        if (csrfContext.isNewNonce) {
            response.headers.add(
                "Set-Cookie",
                "$NONCE_COOKIE=${csrfContext.nonce}; Path=/; SameSite=Strict; HttpOnly",
            )
        }
    }

    companion object : KLogging() {
        const val NONCE_COOKIE = "_csrf-nonce"
        const val CSRF_HEADER = "X-CSRF-Token"
        private val MUTATING_METHODS = setOf("POST", "PUT", "DELETE", "PATCH")
    }
}
