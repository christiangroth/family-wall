package de.chrgroth.familywall.adapter.out.nextcloud

import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.nextcloud.FetchRequest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CalendarObjectsFetcherTests {
  private val executor = Executors.newFixedThreadPool(6)
  private val range = FetchWindow(Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-31T00:00:00Z"))
  private val events = FetchRequest("/remote.php/dav/calendars/alice/personal/", CalendarObjectKind.VEVENT, range)
  private val tasks = FetchRequest("/remote.php/dav/calendars/alice/tasks/", CalendarObjectKind.VTODO, range)
  private val birthdays = FetchRequest("/remote.php/dav/calendars/alice/contact_birthdays/", CalendarObjectKind.VEVENT, range)
  private val calendarData = javaClass.getResourceAsStream("/nextcloud-calendar-data.xml")!!.use { String(it.readBytes()) }
  private val server = FakeNextcloud()
  private val clock = MutableClock()

  @AfterEach
  fun stop() {
    executor.shutdownNow()
  }

  private fun fetcher(transport: DavTransport = server) = CalendarObjectsFetcher(transport, executor, clock, Duration.ofSeconds(45))
  private fun staleFetcher(background: Executor) =
    CalendarObjectsFetcher(server, executor, clock, Duration.ofSeconds(45), maxStale = Duration.ofMinutes(10), refreshExecutor = background)
  private fun FakeNextcloud.requestsBy(method: String) = requests.count { it.startsWith(method) }

  @Test
  fun `first load reads all ctags with one PROPFIND and loads every calendar once`() {
    val result = fetcher().fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks, birthdays))

    assertThat(result.keys).containsExactlyInAnyOrder(events, tasks, birthdays)
    assertThat(result.getValue(events)).hasSize(2)
    assertThat(result.getValue(tasks)).hasSize(3)
    assertThat(server.requests).containsExactlyInAnyOrder(
      "PROPFIND 1 /remote.php/dav/calendars/alice/",
      "REPORT 1 /remote.php/dav/calendars/alice/personal/",
      "REPORT 1 /remote.php/dav/calendars/alice/tasks/",
      "REPORT 1 /remote.php/dav/calendars/alice/contact_birthdays/",
    )
  }

  @Test
  fun `fresh ctags are trusted so a second batch within the window makes no request`() {
    val fetcher = fetcher()
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))
    server.requests.clear()
    clock.advance(Duration.ofSeconds(30))

    val agenda = fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))
    // ctags listed by the first PROPFIND cover calendars not asked for yet, so only their data is loaded
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(birthdays))

    assertThat(agenda.getValue(tasks)).hasSize(3)
    assertThat(server.requests).containsExactly("REPORT 1 /remote.php/dav/calendars/alice/contact_birthdays/")
  }

  @Test
  fun `after the freshness window ctags are checked again and only changed calendars are reloaded`() {
    val fetcher = fetcher()
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))
    server.requests.clear()
    clock.advance(Duration.ofSeconds(46))
    server.ctags["/remote.php/dav/calendars/alice/tasks/"] = "changed"

    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))

    assertThat(server.requests).containsExactlyInAnyOrder("PROPFIND 1 /remote.php/dav/calendars/alice/", "REPORT 1 /remote.php/dav/calendars/alice/tasks/")
  }

  @Test
  fun `a calendar missing from the home listing is asked for on its own`() {
    val shared = FetchRequest("/remote.php/dav/calendars/bob/family/", CalendarObjectKind.VEVENT, range)

    fetcher().fetchAll("alice", "https://cloud", "Basic x", listOf(events, shared))

    assertThat(server.requestsBy("PROPFIND")).isEqualTo(3)
    assertThat(server.requests).contains("PROPFIND 1 /remote.php/dav/calendars/alice/", "PROPFIND 1 /remote.php/dav/calendars/bob/", "PROPFIND 0 /remote.php/dav/calendars/bob/family/")
  }

  @Test
  fun `calendars without ctag are never served from the cache`() {
    server.ctags["/remote.php/dav/calendars/alice/personal/"] = ""
    val fetcher = fetcher()

    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events))
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events))

    assertThat(server.requestsBy("REPORT")).isEqualTo(2)
  }

  @Test
  fun `one failing calendar fails the batch`() {
    server.failing += "/remote.php/dav/calendars/alice/tasks/"

    assertThatThrownBy { fetcher().fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks)) }
      .hasMessageContaining("REPORT /remote.php/dav/calendars/alice/tasks/ failed with status 500")
  }

  @Test
  fun `calendars are loaded in parallel`() {
    // every REPORT waits until all three run at the same time; loaded one after another they would time out
    val together = CountDownLatch(3)
    val parallel = DavTransport { method, url, body, headers ->
      if (method == "REPORT") {
        together.countDown()
        check(together.await(5, TimeUnit.SECONDS)) { "not parallel" }
      }
      server.send(method, url, body, headers)
    }

    val result = fetcher(parallel).fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks, birthdays))

    assertThat(result).hasSize(3)
  }

  @Test
  fun `cached data within the max age is answered right away and checked in the background`() {
    val background = CopyOnWriteArrayList<Runnable>()
    val fetcher = staleFetcher { background += it }
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))
    server.requests.clear()
    clock.advance(Duration.ofMinutes(5))
    server.ctags["/remote.php/dav/calendars/alice/tasks/"] = "changed"

    val stale = fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))

    assertThat(stale.getValue(tasks)).hasSize(3)
    assertThat(server.requests).isEmpty()
    assertThat(background).hasSize(1)

    background.single().run()

    assertThat(server.requests).containsExactlyInAnyOrder("PROPFIND 1 /remote.php/dav/calendars/alice/", "REPORT 1 /remote.php/dav/calendars/alice/tasks/")
  }

  @Test
  fun `only one background refresh per owner and batch runs at a time`() {
    val background = CopyOnWriteArrayList<Runnable>()
    val fetcher = staleFetcher { background += it }
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))
    clock.advance(Duration.ofMinutes(1))

    repeat(3) { fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks)) }
    assertThat(background).hasSize(1)

    background.single().run()
    clock.advance(Duration.ofMinutes(1))
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))

    assertThat(background).hasSize(2)
  }

  @Test
  fun `no background check while the ctags are fresh`() {
    val background = CopyOnWriteArrayList<Runnable>()
    val fetcher = staleFetcher { background += it }
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events))
    clock.advance(Duration.ofSeconds(30))

    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events))

    assertThat(background).isEmpty()
  }

  @Test
  fun `data older than the max age blocks the request until Nextcloud answered`() {
    val background = CopyOnWriteArrayList<Runnable>()
    val fetcher = staleFetcher { background += it }
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))
    server.requests.clear()
    clock.advance(Duration.ofMinutes(11))
    server.ctags["/remote.php/dav/calendars/alice/tasks/"] = "changed"

    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events, tasks))

    assertThat(background).isEmpty()
    assertThat(server.requests).containsExactlyInAnyOrder("PROPFIND 1 /remote.php/dav/calendars/alice/", "REPORT 1 /remote.php/dav/calendars/alice/tasks/")
  }

  @Test
  fun `a failing background refresh is only logged and the next one may run`() {
    val background = CopyOnWriteArrayList<Runnable>()
    val fetcher = staleFetcher { background += it }
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events))
    clock.advance(Duration.ofMinutes(1))
    server.failing += "/remote.php/dav/calendars/alice/"
    server.failing += "/remote.php/dav/calendars/alice/personal/"

    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events))
    background.single().run()
    fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events))

    assertThat(background).hasSize(2)
  }

  @Test
  fun `concurrent batches of one owner share one load`() {
    val reportStarted = CountDownLatch(1)
    val release = CountDownLatch(1)
    val slow = DavTransport { method, url, body, headers ->
      if (method == "REPORT") {
        reportStarted.countDown()
        check(release.await(5, TimeUnit.SECONDS)) { "not released" }
      }
      server.send(method, url, body, headers)
    }
    val fetcher = fetcher(slow)
    val pool = Executors.newFixedThreadPool(2)
    try {
      val first = pool.submit<Map<FetchRequest, *>> { fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events)) }
      check(reportStarted.await(5, TimeUnit.SECONDS))
      val second = pool.submit<Map<FetchRequest, *>> { fetcher.fetchAll("alice", "https://cloud", "Basic x", listOf(events)) }
      release.countDown()

      assertThat(first.get(5, TimeUnit.SECONDS)).containsKey(events)
      assertThat(second.get(5, TimeUnit.SECONDS)).containsKey(events)
      assertThat(server.requests).containsExactly("PROPFIND 1 /remote.php/dav/calendars/alice/", "REPORT 1 /remote.php/dav/calendars/alice/personal/")
    } finally {
      pool.shutdownNow()
    }
  }

  @Test
  fun `task query has no start so overdue tasks are loaded, event query keeps the whole window`() {
    val taskQuery = CalendarObjectsFetcher.calendarQuery(CalendarObjectKind.VTODO, range)
    val eventQuery = CalendarObjectsFetcher.calendarQuery(CalendarObjectKind.VEVENT, range)

    assertThat(taskQuery).contains("<c:time-range end=\"20261231T000000Z\"/>").doesNotContain("start=")
    assertThat(eventQuery).contains("<c:time-range start=\"20261201T000000Z\" end=\"20261231T000000Z\"/>")
  }

  @Test
  fun `an empty batch makes no request`() {
    assertThat(fetcher().fetchAll("alice", "https://cloud", "Basic x", emptyList())).isEmpty()
    assertThat(server.requests).isEmpty()
  }

  private inner class FakeNextcloud : DavTransport {
    val requests = CopyOnWriteArrayList<String>()
    val failing = ConcurrentHashMap.newKeySet<String>()
    val ctags = ConcurrentHashMap(
      mapOf(
        "/remote.php/dav/calendars/alice/personal/" to "1",
        "/remote.php/dav/calendars/alice/tasks/" to "2",
        "/remote.php/dav/calendars/alice/contact_birthdays/" to "3",
      ),
    )

    override fun send(method: String, url: String, body: String, headers: Map<String, String>): DavResponse {
      val path = java.net.URI(url).path
      requests += "$method ${headers["Depth"]} $path"
      return when {
        path in failing -> DavResponse(500, "")
        method == "PROPFIND" && path == "/remote.php/dav/calendars/alice/" -> DavResponse(207, listing())
        method == "PROPFIND" -> DavResponse(207, multistatus(response(path, "x")))
        else -> DavResponse(207, calendarData)
      }
    }

    private fun listing() = multistatus(
      response("/remote.php/dav/calendars/alice/", null) + response("/remote.php/dav/calendars/alice/inbox/", null) +
        ctags.entries.joinToString("") { (href, ctag) -> response(href, ctag) },
    )
    private fun multistatus(responses: String) = """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:" xmlns:cs="http://calendarserver.org/ns/">$responses</d:multistatus>"""
    private fun response(href: String, ctag: String?) =
      "<d:response><d:href>$href</d:href><d:propstat><d:prop>${ctag?.let { "<cs:getctag>$it</cs:getctag>" } ?: "<cs:getctag/>"}</d:prop></d:propstat></d:response>"
  }

  private class MutableClock(private var now: Instant = Instant.parse("2026-12-26T10:00:00Z")) : Clock() {
    fun advance(duration: Duration) {
      now = now.plus(duration)
    }
    override fun instant(): Instant = now
    override fun getZone() = ZoneOffset.UTC
    override fun withZone(zone: java.time.ZoneId?) = this
  }
}
