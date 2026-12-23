package de.chrgroth.familywall.adapter.out.slack

import com.sun.net.httpserver.HttpServer
import io.quarkus.runtime.ShutdownEvent
import io.quarkus.runtime.StartupEvent
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.util.Optional
import java.util.concurrent.CopyOnWriteArrayList

class SlackNotificationAdapterTests {

  private lateinit var server: HttpServer
  private val received = CopyOnWriteArrayList<Pair<String?, String>>()
  private var responseStatus = 200

  @BeforeEach
  fun startServer() {
    server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/hook") { exchange ->
      received += exchange.requestHeaders.getFirst("Content-Type") to exchange.requestBody.readAllBytes().decodeToString()
      val body = "ok".toByteArray()
      exchange.sendResponseHeaders(responseStatus, body.size.toLong())
      exchange.responseBody.use { it.write(body) }
    }
    server.start()
  }

  @AfterEach
  fun stopServer() {
    server.stop(0)
  }

  private fun webhook() = Optional.of("http://127.0.0.1:${server.address.port}/hook")

  private fun adapter(
    webhookUrl: Optional<String> = webhook(),
    username: String = "Family Wall",
    iconEmoji: String = ":robot_face:",
    enabled: Boolean = true,
  ) = SlackNotificationAdapter(
    applicationName = "Family Wall",
    version = "1.0.0-TEST",
    webhookUrl = webhookUrl,
    username = username,
    iconEmoji = iconEmoji,
    startupEnabled = enabled,
    stoppingEnabled = enabled,
    starterFailedEnabled = enabled,
    scheduledJobFailedEnabled = enabled,
  )

  @Test
  fun `startup posts version message with username and icon as json`() {
    adapter().onStartup(StartupEvent())

    assertThat(received).containsExactly(
      "application/json" to """{"text": "Family Wall 1.0.0-TEST started", "username": "Family Wall", "icon_emoji": ":robot_face:"}""",
    )
  }

  @Test
  fun `shutdown posts stop message`() {
    adapter().onShutdown(ShutdownEvent())

    assertThat(received.single().second).contains("\"text\": \"Family Wall 1.0.0-TEST about to stop\"")
  }

  @Test
  fun `starter and scheduled job failures are posted`() {
    val adapter = adapter()

    adapter.notifyStarterFailed("2026-12-drop-legacy-collections")
    adapter.notifyScheduledJobFailed("load-history", "")

    assertThat(received.map { it.second }).containsExactly(
      """{"text": "Family Wall 1.0.0-TEST: starter '2026-12-drop-legacy-collections' failed", "username": "Family Wall", "icon_emoji": ":robot_face:"}""",
      """{"text": "Family Wall 1.0.0-TEST: scheduled job 'load-history' failed (reason: unknown)", "username": "Family Wall", "icon_emoji": ":robot_face:"}""",
    )
  }

  @Test
  fun `disabled toggles suppress events but plain notifications are still sent`() {
    val adapter = adapter(enabled = false)

    adapter.onStartup(StartupEvent())
    adapter.onShutdown(ShutdownEvent())
    adapter.notifyStarterFailed("starter")
    adapter.notifyScheduledJobFailed("job", "boom")
    adapter.notify("Admin user created")

    assertThat(received.map { it.second }).containsExactly(
      """{"text": "Admin user created", "username": "Family Wall", "icon_emoji": ":robot_face:"}""",
    )
  }

  @Test
  fun `payload escapes special characters and omits blank username and icon`() {
    val payload = adapter(username = "", iconEmoji = "").payload("say \"hi\"\\\n\tdone\u0001")

    assertThat(payload).isEqualTo("""{"text": "say \"hi\"\\\n\tdone\u0001"}""")
  }

  @Test
  fun `without webhook url nothing is sent`() {
    val adapter = adapter(webhookUrl = Optional.empty())

    adapter.onStartup(StartupEvent())
    adapter.notify("message")
    adapter.notifyScheduledJobFailed("job", "boom")

    assertThat(received).isEmpty()
  }

  @Test
  fun `blank webhook url is treated as missing`() {
    adapter(webhookUrl = Optional.of("  ")).notify("message")

    assertThat(received).isEmpty()
  }

  @Test
  fun `error status from slack does not throw`() {
    responseStatus = 500

    assertThatCode { adapter().notify("message") }.doesNotThrowAnyException()
    assertThat(received).hasSize(1)
  }

  @Test
  fun `unreachable webhook does not throw`() {
    val url = webhook()
    server.stop(0)

    assertThatCode { adapter(webhookUrl = url).notify("message") }.doesNotThrowAnyException()
  }
}
