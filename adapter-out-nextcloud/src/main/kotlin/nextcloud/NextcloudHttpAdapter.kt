package de.chrgroth.familywall.adapter.out.nextcloud

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.nextcloud.*
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudClientPort
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectsPort
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.adapter.out.ical.ICalParser
import jakarta.enterprise.context.ApplicationScoped
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.xml.parsers.DocumentBuilderFactory

@ApplicationScoped
@Suppress("TooGenericExceptionCaught")
class NextcloudHttpAdapter(private val tokens: TokenEncryptionPort? = null) : NextcloudClientPort, CalendarObjectsPort {
  private val http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()
  private val cache = mutableMapOf<String, CachedObjects>()

  private data class CachedObjects(val ctag: String?, val kind: CalendarObjectKind, val range: FetchWindow, val items: List<CalendarObject>)

  @Synchronized
  override fun fetch(connection: NextcloudConnection, calendarHref: String, kind: CalendarObjectKind, range: FetchWindow): Either<DomainError, List<CalendarObject>> = try {
    val password = connection.encryptedAppPassword?.let { tokens?.decrypt(it)?.getOrNull() } ?: return NextcloudError.NOT_CONNECTED.left()
    val auth = "Basic " + Base64.getEncoder().encodeToString("${connection.loginName}:$password".toByteArray(StandardCharsets.UTF_8))
    val url = resolve(connection.serverUrl, calendarHref)
    val props = propfind(url, "<d:getctag/>", "0", auth)
    val ctag = props.getElementsByTagNameNS("*", "getctag").item(0)?.textContent
    val key = "${connection.ownerId}:$calendarHref"
    cache[key]?.takeIf { it.ctag == ctag && it.kind == kind && it.range == range }?.items?.right() ?: run {
      val query = calendarQuery(kind, range)
      val response = request("REPORT", url, query, "application/xml", mapOf("Depth" to "1", "Authorization" to auth))
      if (response.statusCode() !in 200..299) return NextcloudError.REMOTE_FAILURE.left()
      val items = parseCalendarObjects(parse(response.body()), kind)
      cache[key] = CachedObjects(ctag, kind, range, items)
      items.right()
    }
  } catch (_: Exception) { NextcloudError.REMOTE_FAILURE.left() }

  private fun calendarQuery(kind: CalendarObjectKind, range: FetchWindow): String {
    val start = range.from.toString().replace(":", "").replace("-", "").replace(".", "")
    val end = range.to.toString().replace(":", "").replace("-", "").replace(".", "")
    val expand = if (kind == CalendarObjectKind.VEVENT) "<c:expand start=\"$start\" end=\"$end\"/>" else ""
    return """<?xml version="1.0"?><c:calendar-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:prop><d:getetag/><c:calendar-data>$expand</c:calendar-data></d:prop><c:filter><c:comp-filter name="VCALENDAR"><c:comp-filter name="$kind"><c:time-range start="$start" end="$end"/></c:comp-filter></c:comp-filter></c:filter></c:calendar-query>"""
  }

  internal fun parseCalendarObjects(doc: org.w3c.dom.Document, kind: CalendarObjectKind): List<CalendarObject> {
    val nodes = doc.getElementsByTagNameNS("urn:ietf:params:xml:ns:caldav", "calendar-data")
    return (0 until nodes.length).flatMap { index ->
      val ical = nodes.item(index).textContent
      if (kind == CalendarObjectKind.VEVENT) ICalParser.parse(ical).map { CalendarObject.Event(it) }
      else ICalParser.parseTasks(ical).map { CalendarObject.Task(it) }
    }
  }

  override fun start(serverUrl: String): Either<DomainError, NextcloudLoginFlow> = try {
    val response = request("POST", "$serverUrl/index.php/login/v2", "", null)
    if (response.statusCode() !in 200..299) return NextcloudError.REMOTE_FAILURE.left()
    val json = response.body()
    NextcloudLoginFlow(jsonValue(json, "login"), jsonValue(json, "token"), jsonValue(json, "endpoint")).right()
  } catch (_: Exception) { NextcloudError.REMOTE_FAILURE.left() }

  override fun poll(endpoint: String, token: String): Either<DomainError, NextcloudPollResult> = try {
    val response = request("POST", endpoint, "token=${encode(token)}", "application/x-www-form-urlencoded")
    if (response.statusCode() == 404 || response.statusCode() == 202) return NextcloudPollResult.Pending.right()
    if (response.statusCode() !in 200..299) return NextcloudError.REMOTE_FAILURE.left()
    val json = response.body()
    NextcloudPollResult.Authorized(jsonValue(json, "loginName"), jsonValue(json, "appPassword")).right()
  } catch (_: Exception) { NextcloudError.REMOTE_FAILURE.left() }

  override fun discover(serverUrl: String, loginName: String, appPassword: String): Either<DomainError, List<DiscoveredCalendar>> = try {
    val base = "$serverUrl/remote.php/dav"
    val auth = "Basic " + Base64.getEncoder().encodeToString("$loginName:$appPassword".toByteArray(StandardCharsets.UTF_8))
    val principalDoc = propfind("$base", "<d:current-user-principal/>", "0", auth)
    val principal = href(principalDoc, "current-user-principal")
    val homeDoc = propfind(resolve(serverUrl, principal), "<c:calendar-home-set/>", "0", auth)
    val home = href(homeDoc, "calendar-home-set")
    val listing = propfind(resolve(serverUrl, home), "<d:displayname/><d:resourcetype/><c:calendar-color/><c:supported-calendar-component-set/><d:getctag/><d:sync-token/><d:owner/>", "1", auth)
    parseCalendars(listing).right()
  } catch (_: Exception) { NextcloudError.REMOTE_FAILURE.left() }

  private fun propfind(url: String, properties: String, depth: String, auth: String) = parse(request("PROPFIND", url, """<?xml version="1.0"?><d:propfind xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:prop>$properties</d:prop></d:propfind>""", "application/xml", mapOf("Depth" to depth, "Authorization" to auth)).also { if (it.statusCode() !in 200..299) error("PROPFIND failed") }.body())
  private fun request(method: String, url: String, body: String, contentType: String?, headers: Map<String, String> = emptyMap()): HttpResponse<String> {
    val builder = HttpRequest.newBuilder(URI(url)).header("User-Agent", "family-wall").apply { headers.forEach { (key, value) -> header(key, value) }; if (contentType != null) header("Content-Type", contentType) }
    val publisher = if (body.isEmpty()) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body)
    return http.send(builder.method(method, publisher).build(), HttpResponse.BodyHandlers.ofString())
  }
  private fun parse(xml: String) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true; setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); setFeature("http://xml.org/sax/features/external-general-entities", false); setFeature("http://xml.org/sax/features/external-parameter-entities", false) }.newDocumentBuilder().parse(xml.byteInputStream())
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
  private fun jsonValue(json: String, key: String): String = Regex("\\\"${Regex.escape(key)}\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"])*)\\\"").find(json)?.groupValues?.get(1)?.replace("\\\"", "\"") ?: error("missing $key")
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
}
