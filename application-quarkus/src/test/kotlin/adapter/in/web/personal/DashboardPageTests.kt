package de.chrgroth.familywall.adapter.`in`.web.personal

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.adapter.`in`.web.CsrfTokenService
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.calendar.Agenda
import de.chrgroth.familywall.domain.model.calendar.AgendaDay
import de.chrgroth.familywall.domain.model.calendar.AgendaEvent
import de.chrgroth.familywall.domain.model.calendar.AgendaTodo
import de.chrgroth.familywall.domain.model.calendar.AgendaTodoList
import de.chrgroth.familywall.domain.port.`in`.calendar.AgendaPort
import de.chrgroth.familywall.domain.port.`in`.load.LoadPort
import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import de.chrgroth.familywall.domain.model.load.DayLoad
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.user.LoginServicePort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.weather.WeatherQueryPort
import io.quarkus.test.InjectMock
import io.quarkus.test.junit.QuarkusTest
import io.quarkus.test.security.TestSecurity
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import jakarta.ws.rs.core.MediaType
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.endsWith
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.everyItem
import org.hamcrest.CoreMatchers.not
import org.hamcrest.CoreMatchers.notNullValue
import org.hamcrest.CoreMatchers.nullValue
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Registers a Mockito `any` matcher for a non-null Kotlin parameter (the matcher itself returns null). */
private fun anyDate(): LocalDate = any(LocalDate::class.java) ?: LocalDate.MIN

private val testUser = User(UserId("test-user-id"), Username("test-user"), "hash", setOf(UserRole.USER), Instant.EPOCH)

@QuarkusTest
@TestSecurity(user = "test-user", roles = ["USER"])
class DashboardPageTests {
  @InjectMock
  lateinit var users: UserRepositoryPort

  @InjectMock
  lateinit var weather: WeatherQueryPort

  @InjectMock
  lateinit var agenda: AgendaPort

  @InjectMock
  lateinit var load: LoadPort

  @BeforeEach
  fun setUp() {
    `when`(users.findByUsername(Username("test-user"))).thenReturn(testUser)
    `when`(weather.getWeather("test-user")).thenReturn(WeatherError.LOCATION_NOT_CONFIGURED.left())
    `when`(agenda.getAgenda(anyString(), anyDate(), anyDate())).thenReturn(NextcloudError.NOT_CONNECTED.left())
    `when`(load.getLoad(anyString(), anyDate(), anyDate())).thenReturn(NextcloudError.NOT_CONNECTED.left())
  }

  @Test
  fun `dashboard page renders the page shell with assets and localized labels`() {
    given().`when`().get("/ui/dashboard").then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(
        containsString("<title>Tagesübersicht</title>"),
        containsString("/dashboard/dashboard.css"),
        containsString("/dashboard/dashboard.js"),
        containsString("/dashboard/theme.js"),
        containsString("aria-label=\"Termine\""),
        containsString("id=\"load\""),
        containsString("data-agenda-unavailable=\"Termine und TODOs aus Nextcloud konnten gerade nicht geladen werden.\""),
        containsString("id=\"wxd\""),
      )
  }

  @Test
  fun `dashboard page renders the shared gear menu without administration for a non-admin`() {
    given().`when`().get("/ui/dashboard").then().statusCode(200).body(
      containsString("<template id=\"gm-tpl\">"),
      containsString("/dashboard/gear-menu.js"),
      containsString("data-testid=\"header-menu-button\""),
      containsString("data-testid=\"planning-link\""),
      containsString("data-testid=\"logout-link\""),
      not(containsString("data-testid=\"admin-link\"")),
    )
  }

  @Test
  fun `dashboard page links the web app manifest and registers the service worker`() {
    given().`when`().get("/ui/dashboard").then()
      .statusCode(200)
      .body(
        containsString("<link rel=\"manifest\" href=\"/manifest.webmanifest\">"),
        containsString("<meta name=\"apple-mobile-web-app-capable\" content=\"yes\">"),
        containsString("<script src=\"/sw-register.js\" defer></script>"),
      )
  }

  @Test
  fun `dashboard page starts in the loading state with the boot loader`() {
    given().`when`().get("/ui/dashboard").then().statusCode(200).body(
      containsString("data-boot data-loading>"),
      containsString("<script src=\"/dashboard/loading.js\"></script>"),
      containsString("<div class=\"fw-loader\" role=\"status\">"),
      containsString("<span class=\"fw-sr\">Lädt…</span>"),
    )
  }

  @Test
  fun `loading script is served and precached by the service worker`() {
    given().`when`().get("/dashboard/loading.js").then().statusCode(200).body(containsString("window.fwLoading"))
    given().`when`().get("/dashboard/base.css").then().statusCode(200).body(containsString(".fw-loader"))
    given().`when`().get("/sw.js").then().statusCode(200).body(containsString("'/dashboard/loading.js'"))
  }

  @Test
  fun `dashboard static assets are served`() {
    given().`when`().get("/dashboard/dashboard.js").then().statusCode(200).body(containsString("/api/dashboard"))
    given().`when`().get("/dashboard/base.css").then().statusCode(200).body(containsString("figtree.woff2"))
    given().`when`().get("/dashboard/figtree.woff2").then().statusCode(200)
  }

  @Test
  fun `root redirects authenticated users to the dashboard`() {
    given().redirects().follow(false).`when`().get("/").then()
      .statusCode(307)
      .header("Location", endsWith("/ui/dashboard"))
  }

  @Test
  fun `api delivers 29 empty days without any example data by default`() {
    val today = LocalDate.now()
    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .contentType(containsString("application/json"))
      .body("now", notNullValue())
      .body("load.days", hasSize<Any>(29))
      .body("load.days[0].label", equalTo("Heute"))
      .body("load.days[1].label", equalTo("Morgen"))
      .body("load.days[0].date", equalTo(today.toString()))
      .body("load.days[0].baseline", nullValue())
      .body("days", hasSize<Any>(28))
      .body("outlook", hasSize<Any>(3))
      .body("outlook[0].label", equalTo("Morgen"))
      .body("eventsToday", hasSize<Any>(0))
      .body("todoLists", hasSize<Any>(0))
      .body("weather", nullValue())
      .body("focus", nullValue())
      .body("birthdays", hasSize<Any>(0))
      .body("systems", hasSize<Any>(0))
  }

  private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant()

  private fun connectedAgenda(perDay: (LocalDate) -> AgendaDay) {
    val today = LocalDate.now()
    val to = today.plusDays(28)
    `when`(agenda.getAgenda("test-user", today, to)).thenReturn(Agenda(today, to, (0L..28L).map { perDay(today.plusDays(it)) }).right())
  }

  @Test
  fun `api uses agenda data for today, the three day outlook and the navigation`() {
    val today = LocalDate.now()
    connectedAgenda { day ->
      val events = when (day) {
        today -> listOf(AgendaEvent(at(day, 9), at(day, 10), false, "Arzt", "geheim", "Praxis", null, "Privat", null, true))
        today.plusDays(1) -> listOf(AgendaEvent(at(day, 10), at(day, 11), false, "Nextcloud-Termin", null, null, null, "Arbeit", null, false))
        else -> emptyList()
      }
      val todos = if (day == today) {
        listOf(
          AgendaTodoList("Haushalt", false, listOf(AgendaTodo("Müll", at(day, 18), false, false, false, null, null, "Haushalt", false, false))),
          AgendaTodoList("Spaß", true, listOf(AgendaTodo("Brettspiel", null, false, false, false, null, null, "Spaß", true, false))),
        )
      } else {
        emptyList()
      }
      AgendaDay(day, events, todos)
    }

    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("agendaUnavailable", equalTo(false))
      .body("eventsToday", hasSize<Any>(1))
      .body("eventsToday[0].start", equalTo("09:00"))
      .body("eventsToday[0].calendar", equalTo("Privat"))
      .body("eventsToday[0].private", equalTo(true))
      .body("eventsToday[0].title", nullValue())
      .body("eventsToday[0].location", nullValue())
      .body("todoLists.name", equalTo(listOf("Haushalt", "Spaß")))
      .body("todoLists.collapsed", equalTo(listOf(false, true)))
      .body("outlook[0].events[0].title", equalTo("Nextcloud-Termin"))
      .body("days", hasSize<Any>(28))
      .body("days[0].events[0].title", equalTo("Nextcloud-Termin"))
      .body(not(containsString("Arzt")), not(containsString("Praxis")), not(containsString("Routinen")))
  }

  @Test
  fun `api takes the load from the load port when nextcloud is connected`() {
    val today = LocalDate.now()
    connectedAgenda { day -> AgendaDay(day, emptyList(), emptyList()) }
    `when`(load.getLoad("test-user", today, today.plusDays(28))).thenReturn(
      (0L..28L).map { offset -> DayLoad(today.plusDays(offset), 2, 3, DashboardBaseline(4, 3, 6).takeIf { offset != 1L }) }.right(),
    )

    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("load.days", hasSize<Any>(29))
      .body("load.days[0].events", equalTo(2))
      .body("load.days[0].todos", equalTo(3))
      .body("load.days[0].baseline.median", equalTo(4))
      .body("load.days[0].baseline.p25", equalTo(3))
      .body("load.days[0].baseline.p75", equalTo(6))
      .body("load.days[1].events", equalTo(2))
      .body("load.days[1].baseline", nullValue())
  }

  @Test
  fun `api delivers the load without baseline while the history is built`() {
    connectedAgenda { day -> AgendaDay(day, emptyList(), emptyList()) }
    `when`(load.getLoad(anyString(), anyDate(), anyDate())).thenReturn(NextcloudError.REMOTE_FAILURE.left())

    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("load.days", hasSize<Any>(29))
      .body("load.days[0].events", equalTo(0))
      .body("load.days.baseline", everyItem(nullValue()))
  }

  @Test
  fun `api renders the dashboard with a hint flag when the agenda fails`() {
    `when`(agenda.getAgenda(anyString(), anyDate(), anyDate())).thenReturn(NextcloudError.REMOTE_FAILURE.left())

    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("agendaUnavailable", equalTo(true))
      .body("eventsToday", hasSize<Any>(0))
      .body("todoLists", hasSize<Any>(0))
      .body("days", hasSize<Any>(28))
      .body("weather", nullValue())
      .body("birthdays", hasSize<Any>(0))
  }

  @Test
  fun `api has no hint flag without nextcloud connection`() {
    given().`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("agendaUnavailable", equalTo(false))
  }

  @Test
  fun `api honours from and to and rejects invalid ranges`() {
    val today = LocalDate.now()
    given().queryParam("from", today.toString()).queryParam("to", today.plusDays(6).toString()).`when`().get("/api/dashboard").then()
      .statusCode(200)
      .body("load.days", hasSize<Any>(7))
    given().queryParam("from", today.toString()).queryParam("to", today.plusDays(29).toString()).`when`().get("/api/dashboard").then()
      .statusCode(400)
    given().queryParam("from", "not-a-date").`when`().get("/api/dashboard").then()
      .statusCode(400)
  }
}

@QuarkusTest
class DashboardPageUnauthenticatedTests {
  @Test
  fun `dashboard page redirects to login`() {
    given().redirects().follow(false).`when`().get("/ui/dashboard").then()
      .statusCode(307)
      .header("Location", endsWith("/"))
  }

  @Test
  fun `dashboard api is not delivered without authentication`() {
    given().redirects().follow(false).`when`().get("/api/dashboard").then()
      .statusCode(307)
      .header("Location", endsWith("/"))
  }
}

@QuarkusTest
class DashboardLoginRedirectTests {
  @InjectMock
  lateinit var loginService: LoginServicePort

  @Inject
  lateinit var csrfTokenService: CsrfTokenService

  @Test
  fun `successful login redirects to the dashboard`() {
    `when`(loginService.login("test-user", "secret")).thenReturn(testUser.right())
    val nonce = "dashboard-login-test-nonce"

    given()
      .redirects().follow(false)
      .cookie("_csrf-nonce", nonce)
      .contentType(MediaType.APPLICATION_FORM_URLENCODED)
      .formParam("username", "test-user")
      .formParam("password", "secret")
      .formParam("_csrf", csrfTokenService.tokenForNonce(nonce))
      .`when`()
      .post("/login")
      .then()
      .statusCode(303)
      .header("Location", endsWith("/ui/dashboard"))
      .header("Set-Cookie", containsString("app-session="))
  }
}
