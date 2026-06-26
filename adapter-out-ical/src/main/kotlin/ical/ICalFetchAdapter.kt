package de.chrgroth.familywall.adapter.out.ical

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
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

  override fun fetch(url: String, authUsername: String?, authPassword: String?): Either<DomainError, List<FetchedICalEvent>> {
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
      ICalParser.parse(response.body()).right()
    } catch (e: Exception) {
      logger.warn(e) { "iCal fetch failed for $url" }
      CalendarError.FETCH_FAILED.left()
    }
  }

  companion object : KLogging() {
    private const val HTTP_OK = 200
    private val httpClient: HttpClient = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()
  }
}
