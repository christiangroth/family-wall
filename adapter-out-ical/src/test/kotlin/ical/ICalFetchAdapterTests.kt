package de.chrgroth.familywall.adapter.out.ical

import com.sun.net.httpserver.HttpServer
import de.chrgroth.familywall.domain.error.CalendarError
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.Base64

class ICalFetchAdapterTests {

  private val adapter = ICalFetchAdapter()
  private var server: HttpServer? = null

  @AfterEach
  fun stopServer() {
    server?.stop(0)
  }

  private fun startServer(handler: (com.sun.net.httpserver.HttpExchange) -> Unit): String {
    val httpServer = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    httpServer.createContext("/calendar.ics") { exchange -> handler(exchange) }
    httpServer.start()
    server = httpServer
    return "http://localhost:${httpServer.address.port}/calendar.ics"
  }

  @Test
  fun `fetch parses events from a reachable iCal feed`() {
    val ical = "BEGIN:VEVENT\nSUMMARY:Termin\nDTSTART:20260115T080000Z\nDTEND:20260115T090000Z\nEND:VEVENT"
    val url = startServer { exchange ->
      val body = ical.toByteArray(StandardCharsets.UTF_8)
      exchange.sendResponseHeaders(200, body.size.toLong())
      exchange.responseBody.use { it.write(body) }
    }

    val result = adapter.fetch(url, null, null)

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()).hasSize(1)
  }

  @Test
  fun `fetch sends basic auth header when credentials are configured`() {
    var receivedAuthHeader: String? = null
    val url = startServer { exchange ->
      receivedAuthHeader = exchange.requestHeaders.getFirst("Authorization")
      val body = ByteArray(0)
      exchange.sendResponseHeaders(200, body.size.toLong())
      exchange.responseBody.use { it.write(body) }
    }

    adapter.fetch(url, "user", "secret")

    val expected = "Basic " + Base64.getEncoder().encodeToString("user:secret".toByteArray())
    assertThat(receivedAuthHeader).isEqualTo(expected)
  }

  @Test
  fun `fetch fails when server responds with an error status`() {
    val url = startServer { exchange ->
      exchange.sendResponseHeaders(500, -1)
      exchange.responseBody.close()
    }

    val result = adapter.fetch(url, null, null)

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.FETCH_FAILED)
  }

  @Test
  fun `fetch fails when the url cannot be reached`() {
    val result = adapter.fetch("http://localhost:1/unreachable", null, null)

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.FETCH_FAILED)
  }

  @Test
  fun `fetch follows a redirect to the final ics location`() {
    val ical = "BEGIN:VEVENT\nSUMMARY:Termin\nDTSTART:20260115T080000Z\nDTEND:20260115T090000Z\nEND:VEVENT"
    val httpServer = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    httpServer.createContext("/redirect") { exchange ->
      exchange.responseHeaders.add("Location", "http://localhost:${httpServer.address.port}/calendar.ics")
      exchange.sendResponseHeaders(302, -1)
      exchange.responseBody.close()
    }
    httpServer.createContext("/calendar.ics") { exchange ->
      val body = ical.toByteArray(StandardCharsets.UTF_8)
      exchange.sendResponseHeaders(200, body.size.toLong())
      exchange.responseBody.use { it.write(body) }
    }
    httpServer.start()
    server = httpServer

    val result = adapter.fetch("http://localhost:${httpServer.address.port}/redirect", null, null)

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()).hasSize(1)
  }
}
