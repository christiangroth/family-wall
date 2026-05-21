package de.chrgroth.familywall.adapter.`in`.web

import io.vertx.ext.web.RoutingContext
import jakarta.annotation.Priority
import jakarta.enterprise.context.ApplicationScoped
import jakarta.ws.rs.Priorities
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerRequestFilter
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.ext.Provider
import mu.KLogging
import java.net.URI
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

@ApplicationScoped
class LoginRateLimiter {

    private val attempts: ConcurrentHashMap<String, ArrayDeque<Long>> = ConcurrentHashMap()

    fun isAllowed(ip: String): Boolean {
        val now = System.currentTimeMillis()
        val window = attempts.computeIfAbsent(ip) { ArrayDeque() }
        synchronized(window) {
            val cutoff = now - WINDOW_MS
            while (window.peekFirst()?.let { it < cutoff } == true) window.pollFirst()
            if (window.size >= MAX_ATTEMPTS) {
                logger.warn { "Rate limit exceeded for IP: $ip" }
                return false
            }
            window.addLast(now)
            return true
        }
    }

    companion object : KLogging() {
        const val MAX_ATTEMPTS = 10
        const val WINDOW_MS = 60_000L
    }
}

// Rejects POST /login requests that exceed MAX_ATTEMPTS within WINDOW_MS per client IP.
// Resolves the real client IP from X-Forwarded-For (set by Traefik/reverse proxy) and
// falls back to the direct TCP remote address for local dev mode.
@Provider
@ApplicationScoped
@Priority(Priorities.AUTHENTICATION - 1)
@Suppress("Unused")
class LoginRateLimitFilter(
    private val loginRateLimiter: LoginRateLimiter,
    private val routingContext: RoutingContext,
) : ContainerRequestFilter {

    override fun filter(ctx: ContainerRequestContext) {
        if (ctx.method != "POST" || ctx.uriInfo.path != "login") return
        val ip = ctx.getHeaderString("X-Forwarded-For")?.split(",")?.firstOrNull()?.trim()
            ?: routingContext.request().remoteAddress()?.host()
            ?: UNKNOWN_IP
        if (!loginRateLimiter.isAllowed(ip)) {
            ctx.abortWith(Response.seeOther(URI.create("/?error=rate-limited")).build())
        }
    }

    companion object : KLogging() {
        private const val UNKNOWN_IP = "unknown"
    }
}
