package de.chrgroth.familywall.adapter.out.nextcloud

import de.chrgroth.familywall.adapter.out.ical.ICalParser
import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.nextcloud.FetchRequest
import mu.KLogging
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.concurrent.withLock

internal data class DavResponse(val status: Int, val body: String)

/** Sends one WebDAV request (XML body) and returns status and body; the HTTP layer of [CalendarObjectsFetcher], replaceable in tests. */
internal fun interface DavTransport {
  fun send(method: String, url: String, body: String, headers: Map<String, String>): DavResponse
}

/**
 * Loads calendar objects of many calendars of one connection at once:
 * - the ctags of all calendars below a calendar home come from one PROPFIND (Depth 1) instead of one request per calendar,
 * - a ctag read within [ctagFreshness] is trusted without asking Nextcloud again,
 * - calendars whose ctag and window are unchanged come from the [CalendarObjectsCache], the others are loaded in parallel on [executor],
 * - stale-while-revalidate: if every requested calendar is cached and its ctag was read within [maxStale], the batch is answered from the cache
 *   right away; a ctag older than [ctagFreshness] is checked again in the background on [refreshExecutor] (at most one refresh per owner and batch),
 * - single-flight: loads of one owner run one after another, so a concurrent batch waits and then finds the calendars just loaded in the cache.
 * Any failing request fails the whole batch (thrown), the caller maps it to a domain error; a failing background refresh is only logged.
 */
internal class CalendarObjectsFetcher(
  private val transport: DavTransport,
  private val executor: Executor,
  private val clock: Clock = Clock.systemUTC(),
  private val ctagFreshness: Duration = CTAG_FRESHNESS,
  private val slowRequest: Duration = SLOW_REQUEST,
  private val maxStale: Duration = Duration.ZERO,
  private val refreshExecutor: Executor = Executor { it.run() },
) {
  private val objects = CalendarObjectsCache()
  private val ctags = CtagCache()
  private val ownerLocks = ConcurrentHashMap<String, ReentrantLock>()
  private val refreshing = ConcurrentHashMap.newKeySet<String>()

  fun fetchAll(owner: String, serverUrl: String, auth: String, requests: List<FetchRequest>): Map<FetchRequest, List<CalendarObject>> {
    val unique = requests.distinct()
    if (unique.isEmpty()) return emptyMap()
    val cached = cached(owner, Call(serverUrl, auth), unique)
    if (cached != null) {
      if (cached.needsCheck) refreshInBackground(owner, serverUrl, auth, unique)
      logger.debug { "Nextcloud fetch of ${unique.size} calendars answered from cache${if (cached.needsCheck) ", ctag check in background" else ""}" }
      return cached.items
    }
    return ownerLocks.computeIfAbsent(owner) { ReentrantLock() }.withLock { load(owner, serverUrl, auth, unique) }
  }

  /** All requested calendars from the cache if each ctag was read within [maxStale] (at least [ctagFreshness]), else null. */
  private fun cached(owner: String, call: Call, unique: List<FetchRequest>): Cached? {
    val now = clock.instant()
    val limit = maxOf(maxStale, ctagFreshness)
    var needsCheck = false
    val items = unique.associateWith { request ->
      val key = ctagKey(owner, call.path(request.calendarHref))
      val known = ctags.fresh(key, now, limit) ?: return null
      if (ctags.fresh(key, now, ctagFreshness) == null) needsCheck = true
      objects.get(objectKey(owner, request), known.ctag, request.kind, request.range) ?: return null
    }
    return Cached(items, needsCheck)
  }

  @Suppress("TooGenericExceptionCaught")
  private fun refreshInBackground(owner: String, serverUrl: String, auth: String, unique: List<FetchRequest>) {
    val key = "$owner:${unique.toSet().hashCode()}"
    if (!refreshing.add(key)) return
    val refresh = Runnable {
      try {
        ownerLocks.computeIfAbsent(owner) { ReentrantLock() }.withLock { load(owner, serverUrl, auth, unique) }
      } catch (e: Exception) {
        logger.warn { "Nextcloud background refresh of ${unique.size} calendars failed: ${e::class.simpleName}: ${e.message}" }
      } finally {
        refreshing.remove(key)
      }
    }
    try {
      refreshExecutor.execute(refresh)
    } catch (e: RejectedExecutionException) {
      refreshing.remove(key)
      logger.debug { "Nextcloud background refresh rejected: ${e.message}" }
    }
  }

  private fun load(owner: String, serverUrl: String, auth: String, unique: List<FetchRequest>): Map<FetchRequest, List<CalendarObject>> {
    val started = System.nanoTime()
    val call = Call(serverUrl, auth)
    val known = resolveCtags(owner, call, unique.map { it.calendarHref }.distinct())
    val results = ConcurrentHashMap<FetchRequest, List<CalendarObject>>()
    val misses = unique.filter { request ->
      objects.get(objectKey(owner, request), known.getValue(request.calendarHref), request.kind, request.range)?.also { results[request] = it } == null
    }
    runParallel(misses) { request ->
      val items = call.report(request)
      objects.put(objectKey(owner, request), known.getValue(request.calendarHref), request.kind, request.range, items)
      results[request] = items
    }
    val millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
    val summary = { "Nextcloud fetch of ${unique.size} calendars took ${millis}ms with ${call.requests.get()} requests (${unique.size - misses.size} from cache)" }
    if (call.requests.get() > 0) logger.info(summary) else logger.debug(summary)
    return unique.associateWith { results.getValue(it) }
  }

  /** The current ctag per href: fresh ones from the cache, the others with one PROPFIND per calendar home (in parallel if there are several homes). */
  private fun resolveCtags(owner: String, call: Call, hrefs: List<String>): Map<String, String?> {
    val now = clock.instant()
    val result = ConcurrentHashMap<String, CtagCache.Result>()
    val stale = hrefs.filter { href -> ctags.fresh(ctagKey(owner, call.path(href)), now, ctagFreshness)?.also { result[href] = it } == null }
    runParallel(stale.groupBy { call.path(it).substringBeforeLast('/') }.entries.toList()) { (collection, members) ->
      val listed = call.ctagsBelow(collection).orEmpty()
      listed.forEach { (path, ctag) -> ctags.put(ctagKey(owner, path), ctag, now) }
      members.forEach { href ->
        val path = call.path(href)
        // A calendar missing from the listing (or a collection that cannot be listed) is asked for on its own.
        val ctag = if (path in listed) listed[path] else call.ctag(href).also { ctags.put(ctagKey(owner, path), it, now) }
        result[href] = CtagCache.Result(ctag)
      }
    }
    return hrefs.associateWith { result.getValue(it).ctag }
  }

  private fun <T> runParallel(items: List<T>, action: (T) -> Unit) {
    if (items.size <= 1) return items.forEach(action)
    val futures = items.map { item -> CompletableFuture.runAsync({ action(item) }, executor) }
    try {
      CompletableFuture.allOf(*futures.toTypedArray()).join()
    } catch (e: CompletionException) {
      throw e.cause ?: e
    }
  }

  private fun objectKey(owner: String, request: FetchRequest) = "$owner:${request.calendarHref}:${request.kind}"
  private fun ctagKey(owner: String, path: String) = "$owner:$path"

  private class Cached(val items: Map<FetchRequest, List<CalendarObject>>, val needsCheck: Boolean)

  /** The requests of one batch, counted and timed; failures throw with method, path and status only (never credentials). */
  private inner class Call(private val serverUrl: String, private val auth: String) {
    val requests = AtomicInteger()

    fun path(href: String): String = URI(serverUrl).resolve(href).path.trimEnd('/')

    fun ctagsBelow(collection: String): Map<String, String?>? {
      val response = send("PROPFIND", resolve("$collection/"), PROPFIND_CTAG, "1")
      if (response.status !in SUCCESS) return null
      val doc = parseXml(response.body)
      val responses = doc.getElementsByTagNameNS("DAV:", "response")
      return (0 until responses.length).associate { index ->
        val element = responses.item(index) as Element
        path(element.getElementsByTagNameNS("DAV:", "href").item(0).textContent.trim()) to ctagOf(element)
      }
    }

    fun ctag(href: String): String? = ctagOf(parseXml(ensureSuccess("PROPFIND", href, send("PROPFIND", resolve(href), PROPFIND_CTAG, "0")).body).documentElement)

    fun report(request: FetchRequest): List<CalendarObject> {
      val response = ensureSuccess("REPORT", request.calendarHref, send("REPORT", resolve(request.calendarHref), calendarQuery(request.kind, request.range), "1"))
      return parseCalendarObjects(parseXml(response.body), request.kind)
    }

    private fun send(method: String, url: String, body: String, depth: String): DavResponse {
      requests.incrementAndGet()
      val started = System.nanoTime()
      val response = transport.send(method, url, body, mapOf("Depth" to depth, "Authorization" to auth))
      val millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
      if (millis > slowRequest.toMillis()) logger.warn { "Slow Nextcloud request: $method ${URI(url).path} took ${millis}ms (status ${response.status})" }
      return response
    }

    private fun ensureSuccess(method: String, href: String, response: DavResponse): DavResponse =
      response.also { if (it.status !in SUCCESS) error("$method $href failed with status ${it.status}") }

    private fun resolve(href: String) = URI(serverUrl).resolve(href).toString()
  }

  companion object : KLogging() {
    private val CTAG_FRESHNESS: Duration = Duration.ofSeconds(45)
    private val SLOW_REQUEST: Duration = Duration.ofSeconds(2)
    private val SUCCESS = 200..299
    private const val PROPFIND_CTAG =
      """<?xml version="1.0"?><d:propfind xmlns:d="DAV:" xmlns:cs="http://calendarserver.org/ns/"><d:prop><cs:getctag/></d:prop></d:propfind>"""

    private fun ctagOf(element: Element): String? = element.getElementsByTagNameNS("*", "getctag").item(0)?.textContent?.trim()?.takeIf(String::isNotEmpty)

    fun parseXml(xml: String): Document = DocumentBuilderFactory.newInstance().apply {
      isNamespaceAware = true
      setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
      setFeature("http://xml.org/sax/features/external-general-entities", false)
      setFeature("http://xml.org/sax/features/external-parameter-entities", false)
    }.newDocumentBuilder().parse(xml.byteInputStream())

    /**
     * Events are limited to the window. Tasks only by its end: a task due before the window is still open (overdue) and has to be shown, so the time range
     * has no start (RFC 4791 9.9); tasks closed long ago are dropped again when the agenda picks the tasks of each day.
     */
    fun calendarQuery(kind: CalendarObjectKind, range: FetchWindow): String {
      val start = range.from.toString().replace(":", "").replace("-", "").replace(".", "")
      val end = range.to.toString().replace(":", "").replace("-", "").replace(".", "")
      val expand = if (kind == CalendarObjectKind.VEVENT) "<c:expand start=\"$start\" end=\"$end\"/>" else ""
      val timeRange = if (kind == CalendarObjectKind.VEVENT) "<c:time-range start=\"$start\" end=\"$end\"/>" else "<c:time-range end=\"$end\"/>"
      return """<?xml version="1.0"?><c:calendar-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:prop><d:getetag/><c:calendar-data>$expand</c:calendar-data></d:prop><c:filter><c:comp-filter name="VCALENDAR"><c:comp-filter name="$kind">$timeRange</c:comp-filter></c:comp-filter></c:filter></c:calendar-query>"""
    }

    fun parseCalendarObjects(doc: Document, kind: CalendarObjectKind): List<CalendarObject> {
      val nodes = doc.getElementsByTagNameNS("urn:ietf:params:xml:ns:caldav", "calendar-data")
      return (0 until nodes.length).flatMap { index ->
        val ical = nodes.item(index).textContent
        if (kind == CalendarObjectKind.VEVENT) ICalParser.parse(ical).map { CalendarObject.Event(it) } else ICalParser.parseTasks(ical).map { CalendarObject.Task(it) }
      }
    }
  }
}
