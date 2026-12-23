package de.chrgroth.familywall.adapter.out.slack

import de.chrgroth.familywall.domain.port.out.notification.LoadHistoryFailure
import de.chrgroth.familywall.domain.port.out.notification.LoadHistoryRun
import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import io.quarkus.runtime.ShutdownEvent
import io.quarkus.runtime.StartupEvent
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import mu.KLogging
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Optional

/**
 * Sends system notifications (lifecycle and infrastructure events) to a configured Slack incoming webhook.
 *
 * The webhook URL is set via the `SLACK_WEBHOOK_URL` environment variable in production; without it every notification
 * is a no-op. Individual events can be switched off via the `app.slack.system-notifications.*` properties. Sending never
 * throws: failures are only logged so a Slack outage cannot break startup, jobs or requests.
 */
@ApplicationScoped
@Suppress("Unused", "TooGenericExceptionCaught", "LongParameterList")
class SlackNotificationAdapter(
  @param:ConfigProperty(name = "quarkus.application.name")
  private val applicationName: String,
  @param:ConfigProperty(name = "quarkus.application.version")
  private val version: String,
  @param:ConfigProperty(name = "app.slack.webhook-url")
  private val webhookUrl: Optional<String>,
  @param:ConfigProperty(name = "app.slack.username")
  private val username: String,
  @param:ConfigProperty(name = "app.slack.icon-emoji")
  private val iconEmoji: String,
  @param:ConfigProperty(name = "app.slack.system-notifications.startup")
  private val startupEnabled: Boolean,
  @param:ConfigProperty(name = "app.slack.system-notifications.stopping")
  private val stoppingEnabled: Boolean,
  @param:ConfigProperty(name = "app.slack.system-notifications.starter-failed")
  private val starterFailedEnabled: Boolean,
  @param:ConfigProperty(name = "app.slack.system-notifications.scheduled-job-failed")
  private val scheduledJobFailedEnabled: Boolean,
  @param:ConfigProperty(name = "app.slack.system-notifications.load-history-failed")
  private val loadHistoryFailedEnabled: Boolean,
) : NotificationPort {

  private val enabled: Boolean = webhookUrl.orElse("").isNotBlank()

  // Lazy instance property (not in the companion object): a static HttpClient would be built during class init, which
  // native-image bakes into the build-time image heap and rejects. Lazily it is only created on the first actual send.
  private val httpClient: HttpClient by lazy { HttpClient.newBuilder().connectTimeout(TIMEOUT).build() }

  init {
    if (enabled) {
      logger.info { "Slack notifications enabled (webhook URL configured)" }
    } else {
      logger.debug { "Slack notifications disabled (no webhook URL configured)" }
    }
  }

  @Suppress("UnusedParameter")
  fun onStartup(@Observes event: StartupEvent) {
    if (startupEnabled) send(startupMessage())
  }

  @Suppress("UnusedParameter")
  fun onShutdown(@Observes event: ShutdownEvent) {
    if (stoppingEnabled) send(shutdownMessage())
  }

  internal fun startupMessage(): String = "$applicationName $version started"

  internal fun shutdownMessage(): String = "$applicationName $version about to stop"

  override fun notify(message: String) {
    send(message)
  }

  override fun notifyStarterFailed(starterId: String) {
    if (starterFailedEnabled) send("$applicationName $version: starter '$starterId' failed")
  }

  override fun notifyScheduledJobFailed(jobId: String, reason: String) {
    if (scheduledJobFailedEnabled) send("$applicationName $version: scheduled job '$jobId' failed (reason: ${reason.ifBlank { "unknown" }})")
  }

  override fun notifyLoadHistoryFailed(run: LoadHistoryRun, failures: List<LoadHistoryFailure>) {
    if (loadHistoryFailedEnabled && failures.isNotEmpty()) send(loadHistoryFailedMessage(run, failures))
  }

  internal fun loadHistoryFailedMessage(run: LoadHistoryRun, failures: List<LoadHistoryFailure>): String = buildString {
    append("$applicationName $version: load history (${run.name.lowercase()}) failed for ${failures.size} user(s)")
    failures.forEach { append("\n• user ${it.userId}: ${it.reason.ifBlank { "unknown" }}") }
  }

  private fun send(text: String) {
    if (!enabled) {
      logger.debug { "Slack notification skipped (no webhook URL configured)" }
      return
    }
    try {
      val request = HttpRequest.newBuilder()
        .uri(URI.create(webhookUrl.get()))
        .timeout(TIMEOUT)
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(payload(text)))
        .build()
      val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
      if (response.statusCode() != HTTP_OK) {
        logger.warn { "Slack notification failed with status ${response.statusCode()}: ${response.body()}" }
      } else {
        logger.info { "Slack notification sent" }
      }
    } catch (e: InterruptedException) {
      Thread.currentThread().interrupt()
      logger.error(e) { "Sending Slack notification interrupted" }
    } catch (e: Exception) {
      logger.error(e) { "Failed to send Slack notification" }
    }
  }

  internal fun payload(text: String): String = buildString {
    append("""{"text": ${toJsonString(text)}""")
    if (username.isNotBlank()) append(""", "username": ${toJsonString(username)}""")
    if (iconEmoji.isNotBlank()) append(""", "icon_emoji": ${toJsonString(iconEmoji)}""")
    append("}")
  }

  private fun toJsonString(value: String): String = buildString {
    append('"')
    for (char in value) {
      when {
        char == '"' -> append("\\\"")
        char == '\\' -> append("\\\\")
        char == '\n' -> append("\\n")
        char == '\r' -> append("\\r")
        char == '\t' -> append("\\t")
        char < ' ' -> append("\\u%04x".format(char.code))
        else -> append(char)
      }
    }
    append('"')
  }

  companion object : KLogging() {
    private const val HTTP_OK = 200
    private val TIMEOUT: Duration = Duration.ofSeconds(10)
  }
}
