package de.chrgroth.familywall.adapter.out.sample

import de.chrgroth.familywall.domain.model.dashboard.DashboardAllDayEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import de.chrgroth.familywall.domain.model.dashboard.DashboardEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardSystem
import de.chrgroth.familywall.domain.model.dashboard.DashboardSystemStatus
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodo
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodoList
import java.time.LocalTime

/**
 * FABRICATED sample content, taken from the approved dashboard mockup (`docs/concepts/personal-dashboard/mockup/data.js`). The mockup is written for
 * Tuesday, 22.12.2026; here the week is anchored at "today" instead: [WEEK] index 0 is today, 1 tomorrow, ... and later days repeat with a period of seven.
 */
internal object DashboardSampleData {

  internal class SampleDay(val allDay: List<DashboardAllDayEvent>, val events: List<DashboardEvent>, val todoLists: List<DashboardTodoList>, val baseline: DashboardBaseline)

  private fun t(hm: String): LocalTime = LocalTime.parse(hm)

  private fun e(
    start: String,
    end: String,
    title: String,
    calendar: String,
    id: String? = null,
    location: String? = null,
    description: String? = null,
    url: String? = null,
  ) = DashboardEvent(t(start), t(end), title, calendar, id = id, location = location, description = description, url = url)

  private fun ep(start: String, end: String) = DashboardEvent(t(start), t(end), "Privater Termin", "Privat", private = true, description = "Wird im Backend entfernt.")

  private fun td(
    title: String,
    due: String? = null,
    recurring: String? = null,
    done: Boolean = false,
    overdue: String? = null,
    id: String? = null,
    description: String? = null,
    url: String? = null,
  ) = DashboardTodo(title, due?.let(::t), done, recurring = recurring, overdue = overdue, id = id, description = description, url = url)

  private fun tp(due: String? = null, done: Boolean = false) = DashboardTodo("Geheimes Geschenk", due?.let(::t), done, private = true, description = "Wird im Backend entfernt.")

  private fun list(name: String, vararg todos: DashboardTodo, collapsed: Boolean = false) = DashboardTodoList(name, collapsed, todos.toList())

  private fun allDay(title: String) = DashboardAllDayEvent(title, "Familie")

  private val routinesDaily = arrayOf(td("Medikamente nehmen", "07:30", "täglich"), td("Spülmaschine ausräumen", "07:45", "täglich"))

  private val ev1 = listOf(
    e(
      "10:00", "11:00", "Weihnachtsbaum abholen", "Familie", id = "baum", location = "Gärtnerei Lenz, Obstweg 4",
      description = "Baum ist auf Groth reserviert.\nNetz und Ständer im Kofferraum bereitlegen.",
    ),
    e("15:00", "16:00", "Paket bei der Post abholen", "Privat", description = "Abholschein steht in der Mail von heute früh. Ausweis mitnehmen."),
  )
  private val ev2 = listOf(
    e("16:00", "17:00", "Kirche", "Familie", location = "St. Martin"),
    e(
      "18:00", "23:00", "Bescherung bei Oma & Opa", "Familie", location = "Bei Oma & Opa",
      description = "Geschenke für Oma und Opa im Auto.\nKartoffelsalat nicht vergessen.",
    ),
  )
  private val ev3 = listOf(e("12:30", "15:00", "Mittagessen bei Schwiegereltern", "Familie"))

  private val today = SampleDay(
    allDay = listOf(allDay("Letzter Schultag vor den Ferien")),
    events = listOf(
      e("08:00", "08:30", "Kinder zur Schule bringen", "Familie"),
      e("09:30", "10:00", "Daily Standup", "Arbeit", url = "https://meet.example.org/daily-standup"),
      e(
        "11:00", "12:00", "Architektur-Review Payment", "Arbeit", id = "review", location = "Raum 3.14 oder Videokonferenz",
        description = "Themen:\n- Ablösung des Legacy-Gateways\n- Idempotenz bei Rückbuchungen\n- Zeitplan Q1\n\nFolien bitte vorab lesen.",
        url = "https://wiki.example.org/payment/architektur-review",
      ),
      e(
        "14:00", "14:45", "Zahnarzt Dr. Weber", "Privat", location = "Praxis Dr. Weber, Lindenstraße 12",
        description = "Kontrolle und Zahnreinigung. Versichertenkarte mitnehmen.",
      ),
      ep("16:30", "17:00"),
      e(
        "19:30", "21:30", "Weihnachtsessen mit Freunden", "Familie", location = "Trattoria Da Marco",
        description = "Tisch für 8 auf den Namen Groth.\nWein bringt Markus mit.",
      ),
    ),
    todoLists = listOf(
      list(
        "Routinen",
        td("Medikamente nehmen", "07:30", "täglich", done = true),
        td("Spülmaschine ausräumen", "07:45", "täglich", done = true),
        td("Pflanzen gießen", "09:00", "alle 3 Tage", done = true),
        td("Inbox Zero (Mail)", "12:30", "werktags"),
        td("10 Minuten Aufräumen", "18:00", "täglich"),
        td("Wäsche aufhängen", "20:00", "Di, Fr"),
        td("Tagesrückblick schreiben", "22:00", "täglich"),
      ),
      list(
        "Arbeit",
        td("Review-Kommentare PR #412 beantworten", "10:15", done = true),
        td(
          "Folien für Architektur-Review fertig", "10:45",
          description = "Sequenzdiagramm für den Rückbuchungsfluss ergänzen.\nDanach PDF in den Wiki-Eintrag hängen.",
          url = "https://wiki.example.org/payment/architektur-review",
        ),
        td("Urlaubsübergabe an Team schreiben", "15:30"),
        td("Zeiterfassung Dezember", recurring = "monatlich"),
        td("Onboarding-Doku für neue Kollegin prüfen", overdue = "seit Fr", url = "https://wiki.example.org/team/onboarding"),
      ),
      list(
        "Haushalt",
        td("Einkaufsliste für Heiligabend", "13:00", description = "Kartoffeln, Würstchen, Gurken\nRotkohl, Klöße\nSchokolade für den Adventskalender-Rest"),
        td("Müll rausstellen (Gelber Sack)", "19:00", "14-tägig"),
        td(
          "Handwerker wegen Heizung anrufen", id = "heizung", overdue = "seit gestern",
          description = "Heizung gluckert im Kinderzimmer. Rückruf unter 0123 456 789 (Herr Brandt).",
        ),
        td("Altglas wegbringen"),
      ),
      list("Weihnachten", tp(), tp("17:00"), td("Geschenke einpacken", "21:30"), td("Weihnachtskarten verschicken", done = true), td("Plätzchen für Oma backen")),
      list("Server", td("Hypervisor Updates einspielen"), td("Backup-Restore testen", recurring = "monatlich"), td("Grafana Alert für Disk tunen"), collapsed = true),
      list(
        "Fun & Irgendwann",
        td("Neues Brettspiel ausprobieren"), td("Playlist für Silvester bauen"), td("Lego-Set mit den Kindern bauen"), td("Fotobuch 2026 anfangen"),
        collapsed = true,
      ),
      list("Lesen & Lernen", td("Kapitel 4 'Designing Data-Intensive Apps'"), td("Kotlin 2.3 Release Notes"), collapsed = true),
    ),
    baseline = DashboardBaseline(22, 18, 26),
  )

  /** One fabricated week, index 0 = today. */
  val WEEK: List<SampleDay> = listOf(
    today,
    SampleDay(
      emptyList(), ev1,
      listOf(
        list("Routinen", *routinesDaily, td("Inbox Zero (Mail)", "12:30", "werktags"), td("10 Minuten Aufräumen", "18:00", "täglich"), td("Tagesrückblick schreiben", "22:00", "täglich")),
        list(
          "Arbeit",
          td("Letzte Deployments vor Weihnachtspause prüfen", "09:00"), td("Review-Kommentare PR #415 beantworten", "10:30"), td("Übergabe-Doku an Team senden", "11:00"),
          td("Abwesenheit im Kalender eintragen", "12:00"), td("Backlog fürs neue Jahr sortieren", "14:00"), td("Abwesenheitsnotiz einrichten", "16:30"),
          td("Hosting-Rechnung prüfen"), td("Zeiterfassung Dezember abschließen"),
        ),
        list(
          "Haushalt",
          td("Handwerker wegen Heizung anrufen", "09:15"), td("Großeinkauf Heiligabend", "14:00"), td("Baumschmuck aus dem Keller holen", "16:00"),
          td("Weihnachtsbaum aufstellen", "16:30"), td("Altpapier rausstellen", "19:00", "4-wöchentlich"), td("Gästezimmer beziehen"),
        ),
        list(
          "Weihnachten",
          td("Geschenke für Oma besorgen", "11:30", description = "Wollschal und das Buch über Seen.\nBuchhandlung am Markt hat es vorbestellt."),
          tp(), tp("17:30"), td("Geschenke einpacken", "20:00"), td("Rezept für Heiligabend ausdrucken"),
        ),
      ),
      DashboardBaseline(21, 17, 25),
    ),
    SampleDay(
      listOf(allDay("Heiligabend")), ev2,
      listOf(
        list("Routinen", *routinesDaily, td("10 Minuten Aufräumen", "12:00", "täglich"), td("Tagesrückblick schreiben", "22:30", "täglich")),
        list(
          "Haushalt",
          td("Kartoffelsalat vorbereiten", "11:00", description = "Rezept von Oma: Brühe, Essig, Zwiebeln, Gurken."), td("Müll rausbringen", "12:00"),
          td("Geschenke ins Auto laden", "15:00"), td("Heizung runterdrehen vor Abfahrt", "17:30"),
        ),
        list(
          "Weihnachten",
          tp("09:00"), tp(), td("Letzte Geschenke einpacken", "10:00"), td("Karten bei den Nachbarn einwerfen", "11:30"), td("Gedicht mit den Kindern üben", "14:30"),
          td("Kamera und Handy laden", "15:30"),
        ),
      ),
      DashboardBaseline(22, 18, 25),
    ),
    SampleDay(
      listOf(allDay("1. Weihnachtstag")), ev3,
      listOf(
        list(
          "Routinen", *routinesDaily, td("Pflanzen gießen", "09:00", "alle 3 Tage"), td("Wäsche aufhängen", "20:00", "Di, Fr"),
          td("Tagesrückblick schreiben", "22:00", "täglich"),
        ),
        list("Weihnachten", tp()),
        list("Fun & Irgendwann", td("Neues Brettspiel ausprobieren"), collapsed = true),
      ),
      DashboardBaseline(20, 16, 24),
    ),
    SampleDay(
      listOf(allDay("2. Weihnachtstag")),
      listOf(
        ep("11:00", "12:00"),
        e(
          "14:00", "16:00", "Schlittschuhlaufen mit den Kindern", "Familie", location = "Eisbahn am Stadtpark",
          description = "Schlittschuhe anprobieren, Handschuhe nicht vergessen.",
        ),
        e("19:00", "22:00", "Spieleabend mit Nachbarn", "Privat"),
      ),
      listOf(
        list("Routinen", *routinesDaily, td("10 Minuten Aufräumen", "18:00", "täglich"), td("Tagesrückblick schreiben", "22:00", "täglich")),
        list("Haushalt", td("Altglas wegbringen", "10:30"), td("Reste vom Festessen verwerten", "12:00")),
        list("Weihnachten", tp(), td("Neue Spielsachen mit den Kindern aufbauen", "16:30")),
        list("Fun & Irgendwann", td("Lego-Set mit den Kindern bauen"), td("Neues Brettspiel ausprobieren"), collapsed = true),
      ),
      DashboardBaseline(14, 11, 17),
    ),
    SampleDay(
      listOf(allDay("Geburtstag Tante Gabi")),
      listOf(e("15:00", "17:00", "Geburtstagskaffee bei Tante Gabi", "Familie")),
      listOf(
        list("Routinen", *routinesDaily, td("10 Minuten Aufräumen", "18:00", "täglich"), td("Tagesrückblick schreiben", "22:00", "täglich")),
        list("Arbeit", td("Wochenplanung KW 53", "19:30")),
        list("Haushalt", td("Wocheneinkauf planen", "17:30"), td("Wäsche sortieren")),
        list("Weihnachten", td("Tante Gabi anrufen (Geburtstag)", "11:00"), tp("13:00")),
        list("Lesen & Lernen", td("Kotlin 2.3 Release Notes"), collapsed = true),
      ),
      DashboardBaseline(12, 9, 15),
    ),
    SampleDay(
      emptyList(),
      listOf(
        e("09:30", "10:00", "Daily Standup", "Arbeit"), e("10:30", "11:30", "Retro Q4", "Arbeit"), e("12:30", "13:30", "Mittagessen mit Kollegin", "Arbeit"),
        e("15:00", "15:45", "Kinderarzt Vorsorge", "Familie"), ep("17:15", "17:45"),
      ),
      listOf(
        list(
          "Routinen", *routinesDaily, td("Pflanzen gießen", "09:00", "alle 3 Tage"), td("Inbox Zero (Mail)", "12:30", "werktags"),
          td("10 Minuten Aufräumen", "18:00", "täglich"), td("Tagesrückblick schreiben", "22:00", "täglich"),
        ),
        list(
          "Arbeit",
          td("Mails der Feiertage sichten", "08:15"), td("Folien für Retro fertig", "10:15"), td("Tickets für Sprint 1/27 schneiden", "11:45"),
          td("Review-Kommentare PR #418 beantworten", "13:45"), td("Monitoring über die Feiertage auswerten", "14:00"), td("Zeiterfassung Dezember", "14:30", "monatlich"),
          td("Onboarding-Doku für neue Kollegin prüfen", "15:30"), td("Urlaubsübergabe zurücknehmen", "16:00"), td("Jahresziele 2027 entwerfen", "16:30"),
          td("Hosting-Rechnung freigeben", "17:00"), td("Wochenplanung KW 1"), td("Rückfragen vom Support beantworten"), td("Backup-Bericht ablegen"),
        ),
        list(
          "Haushalt",
          td("Biotonne rausstellen", "07:30", "wöchentlich"), td("Handwerker Heizung nachfassen", "09:00"), td("Wocheneinkauf", "17:30"),
          td("Altglas wegbringen", "18:15"), td("Wäsche waschen", "19:00"), td("Staubsaugerbeutel bestellen"),
        ),
        list("Weihnachten", td("Geschenk umtauschen", "12:30"), tp(), td("Dankeskarten schreiben", "20:00"), td("Fotos der Feiertage sortieren")),
        list("Server", td("Hypervisor Updates einspielen"), td("Backup-Restore testen", recurring = "monatlich"), collapsed = true),
      ),
      DashboardBaseline(23, 19, 27),
    ),
  )

  /** Grafana-like system tiles; the mockup's "Alerts" tile is left out on purpose (there are no alerts). */
  val SYSTEMS: List<DashboardSystem> = listOf(
    DashboardSystem("other-app", DashboardSystemStatus.OK, "99,98 %", "Uptime 30 T", "p95 142 ms"),
    DashboardSystem("family-wall", DashboardSystemStatus.OK, "99,91 %", "Uptime 30 T", "p95 88 ms"),
    DashboardSystem("Server", DashboardSystemStatus.WARN, "81 %", "Disk", "CPU 12 %, RAM 64 %"),
    DashboardSystem("Hypervisor", DashboardSystemStatus.OK, "6 / 6", "VMs online", "CPU 23 %"),
    DashboardSystem("Backups", DashboardSystemStatus.OK, "03:12", "letzter Lauf", "alle grün"),
  )
}
