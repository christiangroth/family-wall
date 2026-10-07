package de.chrgroth.familywall.adapter.out.ical

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.port.out.calendar.FetchWindow
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.port.out.calendar.ICalFetchPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Base64

@ApplicationScoped
@Suppress("TooGenericExceptionCaught")
class ICalFetchAdapter : ICalFetchPort {

  // Instance property (not in the companion object): a companion-object val is a static field, eagerly built during
  // class-init, which native-image bakes into the build-time image heap ("An object of type
  // 'jdk.internal.net.http.HttpClientFacade' was found in the image heap") - as an instance property it's only
  // created when Quarkus/ArC actually instantiates this bean at runtime (#77).
  private val httpClient: HttpClient = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()

  override fun fetch(url: String, authUsername: String?, authPassword: String?, window: FetchWindow?): Either<DomainError, List<FetchedICalEvent>> =
    fetchBody(url, authUsername, authPassword).map { ICalParser.parse(it, window = window) }

  override fun fetchTasks(url: String, authUsername: String?, authPassword: String?, window: FetchWindow?): Either<DomainError, List<FetchedICalTask>> =
    fetchBody(url, authUsername, authPassword).map { ICalParser.parseTasks(it, window = window) }

  private fun fetchBody(url: String, authUsername: String?, authPassword: String?): Either<DomainError, String> {
    return try {
      val requestBuilder = HttpRequest.newBuilder().uri(URI.create(url)).GET()
      if (!authUsername.isNullOrBlank()) {
        val credentials = Base64.getEncoder().encodeToString("$authUsername:${authPassword.orEmpty()}".toByteArray())
        requestBuilder.header("Authorization", "Basic $credentials")
      }
      val response = httpClient.send(requestBuilder.build(), HttpResponse.BodyHandlers.ofString())
      if (response.statusCode() != HTTP_OK) {
        logger.warn { "iCal fetch failed for $url with status ${response.statusCode()}" }
        return CalendarError.FETCH_FAILED.left()
      }
      response.body().right()
    } catch (e: Exception) {
      logger.warn(e) { "iCal fetch failed for $url" }
      CalendarError.FETCH_FAILED.left()
    }
  }

  companion object : KLogging() {
    private const val HTTP_OK = 200
  }
}
