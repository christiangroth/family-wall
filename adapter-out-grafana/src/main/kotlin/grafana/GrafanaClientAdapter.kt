package de.chrgroth.familywall.adapter.out.grafana

import com.fasterxml.jackson.databind.ObjectMapper
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.GrafanaError
import de.chrgroth.familywall.domain.port.grafana.GrafanaClientPort
import jakarta.enterprise.context.ApplicationScoped
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets

@ApplicationScoped
class GrafanaClientAdapter(private val mapper: ObjectMapper) : GrafanaClientPort {
  private val http = HttpClient.newHttpClient()

  override fun discover(stackUrl: String, token: String): arrow.core.Either<DomainError, Pair<String, List<Pair<String, Set<String>>>>> = attempt {
    val datasources = get("$stackUrl/api/datasources", token)
    val datasource = mapper.readTree(datasources).firstOrNull { it.path("type").asText() == "prometheus" }
    checkNotNull(datasource)
    val uid = datasource.path("uid").asText()
    val valuesJson = mapper.readTree(get("$stackUrl/api/datasources/proxy/uid/$uid/api/v1/label/job/values", token))
    val jobs = valuesJson.path("data").mapNotNull { it.asText(null) }
    uid to jobs.map { job ->
      val query = "count by (__name__)({job=\"${escape(job)}\"})"
      val series = mapper.readTree(proxyQuery(stackUrl, uid, token, query)).path("data").path("result")
      job to series.mapNotNull { it.path("metric").path("__name__").asText(null) }.toSet()
    }
  }

  override fun values(stackUrl: String, datasourceUid: String, token: String, query: String): arrow.core.Either<DomainError, Map<String, Double>> = attempt {
    parseQueryValues(proxyQuery(stackUrl, datasourceUid, token, query))
  }

  internal fun parseQueryValues(json: String): Map<String, Double> {
    val result = mapper.readTree(json).path("data").path("result")
    return result.mapNotNull { item ->
      val value = item.path("value").takeIf { it.isArray && it.size() > 1 }?.get(1)?.asDouble()
      value?.let { item.path("metric").toString() to it }
    }.toMap()
  }

  private fun proxyQuery(stackUrl: String, uid: String, token: String, query: String) = get(
    "$stackUrl/api/datasources/proxy/uid/$uid/api/v1/query?query=${URLEncoder.encode(query, StandardCharsets.UTF_8)}", token,
  )

  private fun get(url: String, token: String): String {
    val request = HttpRequest.newBuilder(URI(url)).header("Authorization", "Bearer $token").GET().build()
    val response = http.send(request, HttpResponse.BodyHandlers.ofString())
    check(response.statusCode() in 200..299)
    return response.body()
  }

  private fun escape(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")
  private fun <T> attempt(action: () -> T): arrow.core.Either<DomainError, T> = runCatching(action).fold({ it.right() }, { GrafanaError.REMOTE_FAILURE.left() })
  private fun <T> T.right() = arrow.core.Either.Right(this)
  private fun DomainError.left() = arrow.core.Either.Left(this)
}
