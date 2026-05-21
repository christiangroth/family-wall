package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.annotation.Priority
import jakarta.enterprise.context.ApplicationScoped
import jakarta.ws.rs.Priorities
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerRequestFilter
import jakarta.ws.rs.core.NewCookie
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.ext.Provider
import mu.KLogging
import java.net.URI

// Validates every request that carries a session cookie:
//   - rejects deactivated users immediately
//   - rejects sessions issued before the user's sessionInvalidatedAt timestamp
//     (set on password change or admin deactivation)
// On rejection the session cookie is cleared and the browser redirects to the login page.
@Provider
@ApplicationScoped
@Priority(Priorities.AUTHENTICATION)
@Suppress("Unused")
class SessionValidationFilter(
    private val tokenEncryption: TokenEncryptionPort,
    private val userRepository: UserRepositoryPort,
) : ContainerRequestFilter {

    override fun filter(ctx: ContainerRequestContext) {
        val cookieValue = ctx.cookies[CookieAuthMechanism.COOKIE_NAME]?.value ?: return
        val decrypted = tokenEncryption.decrypt(cookieValue).getOrNull() ?: run {
            logger.warn { "Session cookie could not be decrypted; invalidating" }
            invalidateSession(ctx)
            return
        }
        val (username, issuedAt) = parsePayload(decrypted)
        val user = userRepository.findByUsername(Username(username)) ?: run {
            logger.warn { "Session cookie references unknown user: $username" }
            invalidateSession(ctx)
            return
        }
        if (!user.active) {
            logger.info { "Rejected session for deactivated user: $username" }
            invalidateSession(ctx)
            return
        }
        val invalidatedAt = user.sessionInvalidatedAt
        if (invalidatedAt != null && issuedAt != null && issuedAt < invalidatedAt.epochSecond) {
            logger.info { "Rejected stale session for user: $username (token issued $issuedAt, invalidated at ${invalidatedAt.epochSecond})" }
            invalidateSession(ctx)
        }
    }

    private fun parsePayload(decrypted: String): Pair<String, Long?> {
        val idx = decrypted.indexOf(PAYLOAD_SEPARATOR)
        if (idx == -1) return Pair(decrypted, null)
        return Pair(
            decrypted.substring(0, idx),
            decrypted.substring(idx + 1).toLongOrNull(),
        )
    }

    private fun invalidateSession(ctx: ContainerRequestContext) {
        val expiredCookie = NewCookie.Builder(CookieAuthMechanism.COOKIE_NAME)
            .value("")
            .path("/")
            .httpOnly(true)
            .maxAge(0)
            .build()
        ctx.abortWith(
            Response.temporaryRedirect(URI.create("/"))
                .cookie(expiredCookie)
                .build(),
        )
    }

    companion object : KLogging() {
        private const val PAYLOAD_SEPARATOR = "|"
    }
}
