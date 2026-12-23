package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.domain.port.device.DeviceTokenPort
import io.quarkus.security.identity.SecurityIdentity
import io.quarkus.security.runtime.QuarkusSecurityIdentity
import io.vertx.core.http.Cookie
import io.vertx.core.http.CookieSameSite
import io.vertx.ext.web.RoutingContext
import jakarta.enterprise.context.ApplicationScoped
import java.security.Principal

/**
 * Read-only access for a device (e.g. the wall monitor) via the device cookie, which holds the device token. A device identity carries no
 * roles, only the [DEVICE_ID_ATTRIBUTE], and is only established for the read requests of the wall view ([isAllowed]); for every other
 * request the device cookie is ignored, so the request stays anonymous. [DeviceAccessFilter] additionally refuses everything else for device
 * identities. Failed token checks count against the login rate limit of the client IP. The token itself is never logged.
 */
@ApplicationScoped
class DeviceAuthentication(
  private val deviceTokens: DeviceTokenPort,
  private val rateLimiter: LoginRateLimiter,
) {

  fun authenticate(context: RoutingContext): SecurityIdentity? {
    val token = context.request().getCookie(COOKIE_NAME)?.value ?: return null
    if (!isAllowed(context.request().method().name(), context.normalizedPath())) return null
    val ip = ClientIp.resolve(context.request().getHeader(ClientIp.FORWARDED_FOR_HEADER), context.request().remoteAddress()?.host())
    if (rateLimiter.isBlocked(ip)) return null
    val access = deviceTokens.authenticate(token) ?: run {
      rateLimiter.recordFailure(ip)
      context.response().addCookie(expiredCookie())
      return null
    }
    return QuarkusSecurityIdentity.builder()
      .setPrincipal(Principal { access.username })
      .setAnonymous(false)
      .addAttribute(DEVICE_ID_ATTRIBUTE, access.deviceId)
      .build()
  }

  companion object {
    const val COOKIE_NAME = "app-device"
    const val DEVICE_ID_ATTRIBUTE = "device-id"

    /** Long-lived on purpose: the wall monitor should keep working until the token is revoked (browsers cap this at 400 days). */
    const val COOKIE_MAX_AGE_SECONDS = 400L * 24 * 60 * 60

    private val READ_METHODS = setOf("GET", "HEAD")
    private val ALLOWED_PATHS = setOf("/ui/dashboard", "/api/dashboard")

    /** The only requests a device may make: reading the dashboard page and its data. */
    fun isAllowed(method: String, path: String): Boolean = method.uppercase() in READ_METHODS && path.trimEnd('/').ifEmpty { "/" } in ALLOWED_PATHS

    fun isDevice(identity: SecurityIdentity): Boolean = !identity.isAnonymous && identity.getAttribute<Any?>(DEVICE_ID_ATTRIBUTE) != null

    fun cookie(token: String, secure: Boolean): Cookie = Cookie.cookie(COOKIE_NAME, token)
      .setPath("/")
      .setMaxAge(COOKIE_MAX_AGE_SECONDS)
      .setHttpOnly(true)
      .setSecure(secure)
      .setSameSite(CookieSameSite.LAX)

    fun expiredCookie(): Cookie = Cookie.cookie(COOKIE_NAME, "").setPath("/").setMaxAge(0).setHttpOnly(true)
  }
}

/** The real client IP: the first X-Forwarded-For entry (set by the reverse proxy), else the TCP remote address (local dev mode). */
object ClientIp {
  const val FORWARDED_FOR_HEADER = "X-Forwarded-For"
  private const val UNKNOWN_IP = "unknown"

  fun resolve(forwardedFor: String?, remoteHost: String?): String =
    forwardedFor?.split(",")?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: remoteHost ?: UNKNOWN_IP
}
