package de.chrgroth.familywall.adapter.out.nextcloud

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.fasterxml.jackson.databind.ObjectMapper
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.nextcloud.*
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudClientPort
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectsPort
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.nextcloud.FetchRequest
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import mu.KLogging
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Base64
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@ApplicationScoped
@Suppress("TooGenericExceptionCaught")
// No default values for the parameters: Kotlin would add a no-arg constructor, which CDI picks, leaving the token decryption unset.
class NextcloudHttpAdapter @Inject constructor(
  private val tokens: TokenEncryptionPort,
  // How old cached calendar data may be before a dashboard request waits for Nextcloud again; younger data is answered right away and checked in the background.
  @param:ConfigProperty(name = "family-wall.nextcloud.max-stale", defaultValue = "10m") private val maxStale: Duration,
) : NextcloudClientPort, CalendarObjectsPort {
  private val http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(CONNECT_TIMEOUT).build()
  private val mapper = ObjectMapper()

  private val executor: ExecutorService = Executors.newFixedThreadPool(PARALLEL_REQUESTS) { task -> Thread(task, "nextcloud-fetch").apply { isDaemon = true } }
  // Own threads for background refreshes: they wait for loads on [executor], so sharing that pool could exhaust it.
  private val refreshExecutor: ExecutorService = Executors.newFixedThreadPool(PARALLEL_REFRESHES) { task -> Thread(task, "nextcloud-refresh").apply { isDaemon = true } }
  private val fetcher = CalendarObjectsFetcher(
    transport = { method, url, body, headers -> request(method, url, body, "application/xml", headers).let { DavResponse(it.statusCode(), it.body()) } },
    executor = executor,
    maxStale = maxStale,
    refreshExecutor = refreshExecutor,
  )

  @PreDestroy
  fun shutdown() {
    refreshExecutor.shutdownNow()
    executor.shutdownNow()
  }

  override fun fetchAll(connection: NextcloudConnection, requests: List<FetchRequest>): Either<DomainError, Map<FetchRequest, List<CalendarObject>>> = try {
    if (requests.isEmpty()) {
      emptyMap<FetchRequest, List<CalendarObject>>().right()
    } else {
      val password = connection.encryptedAppPassword?.let { tokens.decrypt(it).getOrNull() }
        ?: return failed("fetch of ${requests.size} calendars", "app password missing or not decryptable")
      val auth = "Basic " + Base64.getEncoder().encodeToString("${connection.loginName}:$password".toByteArray(StandardCharsets.UTF_8))
      fetcher.fetchAll(connection.ownerId.toString(), connection.serverUrl, auth, requests).right()
    }
  } catch (e: Exception) { failed("fetch of ${requests.size} calendars", e) }

  internal fun parseCalendarObjects(doc: org.w3c.dom.Document, kind: CalendarObjectKind): List<CalendarObject> = CalendarObjectsFetcher.parseCalendarObjects(doc, kind)

  override fun start(serverUrl: String): Either<DomainError, NextcloudLoginFlow> = try {
    val response = request("POST", "$serverUrl/index.php/login/v2", "", null)
    if (response.statusCode() !in 200..299) return failed("login flow start at $serverUrl", "status ${response.statusCode()}")
    val json = response.body()
    NextcloudLoginFlow(jsonValue(json, "login"), jsonValue(json, "token"), jsonValue(json, "endpoint")).right()
  } catch (e: Exception) { failed("login flow start at $serverUrl", e) }

  override fun poll(endpoint: String, token: String): Either<DomainError, NextcloudPollResult> = try {
    val response = request("POST", endpoint, "token=${encode(token)}", "application/x-www-form-urlencoded")
    if (response.statusCode() == 404 || response.statusCode() == 202) return NextcloudPollResult.Pending.right()
    if (response.statusCode() !in 200..299) return failed("login flow poll at $endpoint", "status ${response.statusCode()}")
    val json = response.body()
    NextcloudPollResult.Authorized(jsonValue(json, "loginName"), jsonValue(json, "appPassword")).right()
  } catch (e: Exception) { failed("login flow poll at $endpoint", e) }

  override fun discover(serverUrl: String, loginName: String, appPassword: String): Either<DomainError, List<DiscoveredCalendar>> = try {
    val base = "$serverUrl/remote.php/dav"
    val auth = "Basic " + Base64.getEncoder().encodeToString("$loginName:$appPassword".toByteArray(StandardCharsets.UTF_8))
    val principalDoc = propfind("$base", "<d:current-user-principal/>", "0", auth)
    val principal = href(principalDoc, "current-user-principal")
    val homeDoc = propfind(resolve(serverUrl, principal), "<c:calendar-home-set/>", "0", auth)
    val home = href(homeDoc, "calendar-home-set")
    val listing = propfind(resolve(serverUrl, home), "<d:displayname/><d:resourcetype/><a:calendar-color/><c:supported-calendar-component-set/><cs:getctag/><d:sync-token/><d:owner/>", "1", auth)
    parseCalendars(listing).right()
  } catch (e: Exception) { failed("calendar discovery at $serverUrl", e) }

  private fun propfind(url: String, properties: String, depth: String, auth: String) = parse(request("PROPFIND", url, """<?xml version="1.0"?><d:propfind xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav" xmlns:a="http://apple.com/ns/ical/" xmlns:cs="http://calendarserver.org/ns/"><d:prop>$properties</d:prop></d:propfind>""", "application/xml", mapOf("Depth" to depth, "Authorization" to auth)).also { if (it.statusCode() !in 200..299) error("PROPFIND failed") }.body())
  private fun request(method: String, url: String, body: String, contentType: String?, headers: Map<String, String> = emptyMap()): HttpResponse<String> {
    val builder = HttpRequest.newBuilder(URI(url)).timeout(REQUEST_TIMEOUT).header("User-Agent", "family-wall").apply { headers.forEach { (key, value) -> header(key, value) }; if (contentType != null) header("Content-Type", contentType) }
    val publisher = if (body.isEmpty()) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body)
    return http.send(builder.method(method, publisher).build(), HttpResponse.BodyHandlers.ofString())
  }
  private fun parse(xml: String) = CalendarObjectsFetcher.parseXml(xml)
  private fun text(doc: org.w3c.dom.Document, path: String): String {
    val parts = path.split('/')
    var node: org.w3c.dom.Node = doc.documentElement
    parts.forEach { name ->
      node = (node as org.w3c.dom.Element).getElementsByTagNameNS("*", name).item(0) ?: error("missing $name")
    }
    return node.textContent
  }
  private fun href(doc: org.w3c.dom.Document, property: String): String = doc.getElementsByTagNameNS("*", property).item(0).let { (it as org.w3c.dom.Element).getElementsByTagNameNS("*", "href").item(0).textContent }
  private fun resolve(base: String, href: String) = URI(base).resolve(href).toString()
  private fun encode(value: String) = java.net.URLEncoder.encode(value, StandardCharsets.UTF_8)
  // A real JSON parser: Nextcloud escapes slashes ("https:\/\/..."), which a pattern match would keep in the URLs.
  internal fun jsonValue(body: String, key: String): String = mapper.readTree(body).findValue(key)?.takeIf { it.isTextual }?.asText() ?: error("missing $key")
  internal fun parseCalendars(doc: org.w3c.dom.Document): List<DiscoveredCalendar> {
    val responses = doc.getElementsByTagNameNS("DAV:", "response")
    return (0 until responses.length).mapNotNull { index ->
      val response = responses.item(index) as org.w3c.dom.Element
      fun first(name: String) = response.getElementsByTagNameNS("*", name).item(0)?.textContent?.trim()?.takeIf(String::isNotEmpty)
      val href = first("href") ?: return@mapNotNull null
      val components = response.getElementsByTagNameNS("*", "comp").let { nodes -> (0 until nodes.length).mapNotNull { (nodes.item(it) as? org.w3c.dom.Element)?.getAttribute("name")?.takeIf(String::isNotBlank) }.toSet() }
      if (components.isEmpty()) return@mapNotNull null
      DiscoveredCalendar(href, first("displayname") ?: href.substringAfterLast('/'), first("calendar-color"), components, response.getElementsByTagNameNS("*", "owner").length > 0, first("getctag"), first("sync-token"))
    }
  }

  // Failures are logged without credentials (the exception message never carries the app password or the poll token).
  private fun <T> failed(what: String, cause: Exception): Either<DomainError, T> {
    logger.warn { "Nextcloud $what failed: ${cause::class.simpleName}: ${cause.message}" }
    return NextcloudError.REMOTE_FAILURE.left()
  }

  private fun <T> failed(what: String, reason: String): Either<DomainError, T> {
    logger.warn { "Nextcloud $what failed: $reason" }
    return NextcloudError.REMOTE_FAILURE.left()
  }

  companion object : KLogging() {
    private val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(10)
    private val REQUEST_TIMEOUT: Duration = Duration.ofSeconds(30)
    private const val PARALLEL_REQUESTS = 6
    private const val PARALLEL_REFRESHES = 2
  }
}
