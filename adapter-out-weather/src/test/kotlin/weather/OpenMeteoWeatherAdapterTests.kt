package de.chrgroth.familywall.adapter.out.weather

import com.sun.net.httpserver.HttpServer
import de.chrgroth.familywall.domain.error.WeatherError
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicReference

class OpenMeteoWeatherAdapterTests {
  private lateinit var server: HttpServer
  private lateinit var baseUrl: String
  private lateinit var adapter: OpenMeteoWeatherAdapter
  private val lastRequestUri = AtomicReference<String>()
  private val responseStatus = AtomicReference(200)
  private val responseBody = AtomicReference("{}")

  @BeforeEach
  fun setUp() {
    server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/") { exchange ->
      lastRequestUri.set(exchange.requestURI.toString())
      val bytes = responseBody.get().toByteArray(StandardCharsets.UTF_8)
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(responseStatus.get(), bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    }
    server.start()
    baseUrl = "http://127.0.0.1:${server.address.port}"
    adapter = OpenMeteoWeatherAdapter(baseUrl, baseUrl)
  }

  @AfterEach
  fun tearDown() {
    server.stop(0)
  }

  private fun fixture(name: String): String =
    javaClass.getResourceAsStream("/$name")!!.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }

  @Test
  fun `searchLocations parses geocoding fixture and encodes query parameters`() {
    responseBody.set(fixture("open-meteo-geocoding.json"))

    val result = adapter.searchLocations("München").getOrNull()!!

    assertThat(lastRequestUri.get()).startsWith("/v1/search?name=M%C3%BCnchen")
    assertThat(lastRequestUri.get()).contains("language=de", "format=json")
    assertThat(result).hasSize(2)
    assertThat(result[0].name).isEqualTo("München")
    assertThat(result[0].latitude).isEqualTo(48.13743)
    assertThat(result[0].longitude).isEqualTo(11.57549)
    assertThat(result[0].country).isEqualTo("Deutschland")
    assertThat(result[0].admin1).isEqualTo("Bayern")
    assertThat(result[0].timezone).isEqualTo("Europe/Berlin")
    assertThat(result[1].admin1).isEqualTo("Thüringen")
  }

  @Test
  fun `searchLocations returns empty list when results field is absent`() {
    responseBody.set(fixture("open-meteo-geocoding-empty.json"))

    val result = adapter.searchLocations("Zzznonexistent").getOrNull()!!

    assertThat(result).isEmpty()
  }

  @Test
  fun `searchLocations maps non-2xx and invalid JSON to REMOTE_FAILURE`() {
    responseStatus.set(503)
    responseBody.set("service unavailable")
    assertThat(adapter.searchLocations("Berlin").leftOrNull()).isEqualTo(WeatherError.REMOTE_FAILURE)

    responseStatus.set(200)
    responseBody.set("{not json")
    assertThat(adapter.searchLocations("Berlin").leftOrNull()).isEqualTo(WeatherError.REMOTE_FAILURE)
  }

  @Test
  fun `fetchForecast parses current, hourly, daily, and sun times from fixture`() {
    responseBody.set(fixture("open-meteo-forecast.json"))

    val forecast = adapter.fetchForecast(48.13743, 11.57549).getOrNull()!!

    assertThat(lastRequestUri.get()).contains("latitude=48.13743", "longitude=11.57549", "timezone=auto", "forecast_days=4")
    assertThat(forecast.timezone).isEqualTo("Europe/Berlin")
    assertThat(forecast.currentTime).isEqualTo(LocalDateTime.of(2026, 12, 22, 10, 30))
    assertThat(forecast.current.temperatureCelsius).isEqualTo(3.2)
    assertThat(forecast.current.apparentTemperatureCelsius).isEqualTo(-0.8)
    assertThat(forecast.current.weatherCode).isEqualTo(3)
    assertThat(forecast.current.windSpeedKmh).isEqualTo(18.4)
    assertThat(forecast.current.precipitationProbabilityPercent).isEqualTo(20)

    assertThat(forecast.hourly).hasSize(3)
    assertThat(forecast.hourly[1].precipitationProbabilityPercent).isNull()
    assertThat(forecast.hourly[2].time).isEqualTo(LocalDateTime.of(2026, 12, 22, 17, 0))
    assertThat(forecast.hourly[2].weatherCode).isEqualTo(61)

    assertThat(forecast.daily).hasSize(4)
    assertThat(forecast.daily[0].date).isEqualTo(LocalDate.of(2026, 12, 22))
    assertThat(forecast.daily[0].minTemperatureCelsius).isEqualTo(0.2)
    assertThat(forecast.daily[0].maxTemperatureCelsius).isEqualTo(5.1)
    assertThat(forecast.daily[0].sunrise).isEqualTo(LocalDateTime.of(2026, 12, 22, 8, 3))
    assertThat(forecast.daily[0].sunset).isEqualTo(LocalDateTime.of(2026, 12, 22, 16, 20))
  }

  @Test
  fun `fetchForecast maps HTTP error and malformed JSON to REMOTE_FAILURE`() {
    responseStatus.set(500)
    responseBody.set("error")
    assertThat(adapter.fetchForecast(48.1, 11.5).leftOrNull()).isEqualTo(WeatherError.REMOTE_FAILURE)

    responseStatus.set(200)
    responseBody.set("{}")
    assertThat(adapter.fetchForecast(48.1, 11.5).leftOrNull()).isEqualTo(WeatherError.REMOTE_FAILURE)
  }

  @Test
  fun `fetchForecast accepts response without optional hourly and daily sections`() {
    responseBody.set(
      """{"current":{"time":"2026-12-22T10:30","temperature_2m":3.2,"apparent_temperature":-0.8,"weather_code":3,"wind_speed_10m":18.4}}""",
    )

    val forecast = adapter.fetchForecast(48.1, 11.5).getOrNull()!!

    assertThat(forecast.current.temperatureCelsius).isEqualTo(3.2)
    assertThat(forecast.hourly).isEmpty()
    assertThat(forecast.daily).isEmpty()
  }
}
