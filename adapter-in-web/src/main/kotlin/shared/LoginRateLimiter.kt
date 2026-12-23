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

    /** True if the IP already used up its attempts in the current window; does not count as an attempt itself. */
    fun isBlocked(ip: String): Boolean {
        val window = attempts[ip] ?: return false
        synchronized(window) {
            prune(window, System.currentTimeMillis())
            return window.size >= MAX_ATTEMPTS
        }
    }

    /** Counts a failed attempt that was not checked via [isAllowed] (e.g. an invalid device token). */
    fun recordFailure(ip: String) {
        val window = attempts.computeIfAbsent(ip) { ArrayDeque() }
        synchronized(window) {
            val now = System.currentTimeMillis()
            prune(window, now)
            window.addLast(now)
            if (window.size == MAX_ATTEMPTS) logger.warn { "Rate limit reached for IP: $ip" }
        }
    }

    private fun prune(window: ArrayDeque<Long>, now: Long) {
        val cutoff = now - WINDOW_MS
        while (window.peekFirst()?.let { it < cutoff } == true) window.pollFirst()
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
        val ip = ClientIp.resolve(ctx.getHeaderString(ClientIp.FORWARDED_FOR_HEADER), routingContext.request().remoteAddress()?.host())
        if (!loginRateLimiter.isAllowed(ip)) {
            ctx.abortWith(Response.seeOther(URI.create("/?error=rate-limited")).build())
        }
    }

    companion object : KLogging()
}
