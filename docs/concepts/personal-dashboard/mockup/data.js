// Shared, FABRICATED sample data for all mockups. "Now" is fixed so every mockup renders the same moment.
// Structure mirrors what a future backend would deliver from Nextcloud (CalDAV VEVENT/VTODO) and Grafana Cloud (Prometheus).
// Compact builders for the fabricated per-day data below (event / todo / private todo / private event).
const E = (start, end, title, calendar, x) => ({ start, end, title, calendar, ...x });
const EP = (start, end) => ({ start, end, title: null, calendar: "Privat", private: true });
const T = (title, due, recurring, x) => ({ title, due: due || null, recurring, done: false, ...x });
const TP = due => ({ title: null, private: true, due: due || null, done: false });
// Optional detail fields (shown in the popover, note icon in the lists): description (multi-line), location (events), url.
// Events shared by the outlook (23.-25.) and the day views, so both stay consistent.
const EV23 = [E("10:00", "11:00", "Weihnachtsbaum abholen", "Familie", { id: "baum", location: "Gärtnerei Lenz, Obstweg 4", description: "Baum ist auf Groth reserviert.\nNetz und Ständer im Kofferraum bereitlegen." }), E("15:00", "16:00", "Paket bei der Post abholen", "Privat", { description: "Abholschein steht in der Mail von heute früh. Ausweis mitnehmen." })];
const EV24 = [E("16:00", "17:00", "Kirche", "Familie", { location: "St. Martin" }), E("18:00", "23:00", "Bescherung bei Oma & Opa", "Familie", { location: "Bei Oma & Opa", description: "Geschenke für Oma und Opa im Auto.\nKartoffelsalat nicht vergessen." })];
const EV25 = [E("12:30", "15:00", "Mittagessen bei Schwiegereltern", "Familie")];

window.WALL = {
  now: "2026-12-22T10:40:00+01:00", // Dienstag

  weather: {
    location: "Zuhause",
    current: { temp: 3, feelsLike: -1, condition: "cloudy", text: "Bedeckt", wind: 18, precipProb: 20 },
    today: { min: 0, max: 5, sunrise: "08:34", sunset: "16:01" },
    hourly: [
      { time: "11", temp: 3, condition: "cloudy" },
      { time: "13", temp: 5, condition: "partly" },
      { time: "15", temp: 4, condition: "partly" },
      { time: "17", temp: 2, condition: "rain" },
      { time: "19", temp: 1, condition: "rain" },
      { time: "21", temp: 0, condition: "cloudy" }
    ],
    days: [
      { day: "Mi", min: -1, max: 4, condition: "sun" },
      { day: "Do", min: -2, max: 2, condition: "snow" },
      { day: "Fr", min: -3, max: 1, condition: "partly" }
    ]
  },

  // calendar = source calendar in Nextcloud; private = render as lock without text
  eventsToday: [
    { start: "08:00", end: "08:30", title: "Kinder zur Schule bringen", calendar: "Familie" },
    { start: "09:30", end: "10:00", title: "Daily Standup", calendar: "Arbeit", url: "https://meet.example.org/daily-standup" },
    { id: "review", start: "11:00", end: "12:00", title: "Architektur-Review Payment", calendar: "Arbeit", location: "Raum 3.14 oder Videokonferenz",
      description: "Themen:\n- Ablösung des Legacy-Gateways\n- Idempotenz bei Rückbuchungen\n- Zeitplan Q1\n\nFolien bitte vorab lesen.", url: "https://wiki.example.org/payment/architektur-review" },
    { start: "14:00", end: "14:45", title: "Zahnarzt Dr. Weber", calendar: "Privat", location: "Praxis Dr. Weber, Lindenstraße 12", description: "Kontrolle und Zahnreinigung. Versichertenkarte mitnehmen." },
    { start: "16:30", end: "17:00", title: null, calendar: "Privat", private: true },
    { start: "19:30", end: "21:30", title: "Weihnachtsessen mit Freunden", calendar: "Familie", location: "Trattoria Da Marco", description: "Tisch für 8 auf den Namen Groth.\nWein bringt Markus mit." }
  ],
  allDayToday: [{ title: "Letzter Schultag vor den Ferien", calendar: "Familie" }],

  outlook: [
    { date: "2026-12-23", label: "Morgen", weekday: "Mi", events: EV23 },
    { date: "2026-12-24", label: "Heiligabend", weekday: "Do", allDay: ["Heiligabend"], events: EV24 },
    { date: "2026-12-25", label: "1. Weihnachtstag", weekday: "Fr", allDay: ["1. Weihnachtstag"], events: EV25 }
  ],

  // Day views for 23.-28. (today = eventsToday/allDayToday/todoLists above). FABRICATED.
  // Counts match load.days: events = events.length, todos = non-collapsed todos (collapsed lists come on top).
  days: [
    { date: "2026-12-23", allDay: [], events: EV23, todoLists: [
      { name: "Routinen", collapsed: false, todos: [T("Medikamente nehmen", "07:30", "täglich"), T("Spülmaschine ausräumen", "07:45", "täglich"), T("Inbox Zero (Mail)", "12:30", "werktags"), T("10 Minuten Aufräumen", "18:00", "täglich"), T("Tagesrückblick schreiben", "22:00", "täglich")] },
      { name: "Arbeit", collapsed: false, todos: [T("Letzte Deployments vor Weihnachtspause prüfen", "09:00"), T("Review-Kommentare PR #415 beantworten", "10:30"), T("Übergabe-Doku an Team senden", "11:00"), T("Abwesenheit im Kalender eintragen", "12:00"), T("Backlog fürs neue Jahr sortieren", "14:00"), T("Abwesenheitsnotiz einrichten", "16:30"), T("Hosting-Rechnung prüfen"), T("Zeiterfassung Dezember abschließen")] },
      { name: "Haushalt", collapsed: false, todos: [T("Handwerker wegen Heizung anrufen", "09:15"), T("Großeinkauf Heiligabend", "14:00"), T("Baumschmuck aus dem Keller holen", "16:00"), T("Weihnachtsbaum aufstellen", "16:30"), T("Altpapier rausstellen", "19:00", "4-wöchentlich"), T("Gästezimmer beziehen")] },
      { name: "Weihnachten", collapsed: false, todos: [T("Geschenke für Oma besorgen", "11:30", undefined, { description: "Wollschal und das Buch über Seen.\nBuchhandlung am Markt hat es vorbestellt." }), TP(), TP("17:30"), T("Geschenke einpacken", "20:00"), T("Rezept für Heiligabend ausdrucken")] }
    ]},
    { date: "2026-12-24", allDay: [{ title: "Heiligabend", calendar: "Familie" }], events: EV24, todoLists: [
      { name: "Routinen", collapsed: false, todos: [T("Medikamente nehmen", "07:30", "täglich"), T("Spülmaschine ausräumen", "07:45", "täglich"), T("10 Minuten Aufräumen", "12:00", "täglich"), T("Tagesrückblick schreiben", "22:30", "täglich")] },
      { name: "Haushalt", collapsed: false, todos: [T("Kartoffelsalat vorbereiten", "11:00", undefined, { description: "Rezept von Oma: Brühe, Essig, Zwiebeln, Gurken." }), T("Müll rausbringen", "12:00"), T("Geschenke ins Auto laden", "15:00"), T("Heizung runterdrehen vor Abfahrt", "17:30")] },
      { name: "Weihnachten", collapsed: false, todos: [TP("09:00"), TP(), T("Letzte Geschenke einpacken", "10:00"), T("Karten bei den Nachbarn einwerfen", "11:30"), T("Gedicht mit den Kindern üben", "14:30"), T("Kamera und Handy laden", "15:30")] }
    ]},
    { date: "2026-12-25", allDay: [{ title: "1. Weihnachtstag", calendar: "Familie" }], events: EV25, todoLists: [
      { name: "Routinen", collapsed: false, todos: [T("Medikamente nehmen", "07:30", "täglich"), T("Spülmaschine ausräumen", "07:45", "täglich"), T("Pflanzen gießen", "09:00", "alle 3 Tage"), T("Wäsche aufhängen", "20:00", "Di, Fr"), T("Tagesrückblick schreiben", "22:00", "täglich")] },
      { name: "Weihnachten", collapsed: false, todos: [TP()] },
      { name: "Fun & Irgendwann", collapsed: true, todos: [T("Neues Brettspiel ausprobieren")] }
    ]},
    { date: "2026-12-26", allDay: [{ title: "2. Weihnachtstag", calendar: "Familie" }], events: [EP("11:00", "12:00"), E("14:00", "16:00", "Schlittschuhlaufen mit den Kindern", "Familie", { location: "Eisbahn am Stadtpark", description: "Schlittschuhe anprobieren, Handschuhe nicht vergessen." }), E("19:00", "22:00", "Spieleabend mit Nachbarn", "Privat")], todoLists: [
      { name: "Routinen", collapsed: false, todos: [T("Medikamente nehmen", "07:30", "täglich"), T("Spülmaschine ausräumen", "07:45", "täglich"), T("10 Minuten Aufräumen", "18:00", "täglich"), T("Tagesrückblick schreiben", "22:00", "täglich")] },
      { name: "Haushalt", collapsed: false, todos: [T("Altglas wegbringen", "10:30"), T("Reste vom Festessen verwerten", "12:00")] },
      { name: "Weihnachten", collapsed: false, todos: [TP(), T("Neue Spielsachen mit den Kindern aufbauen", "16:30")] },
      { name: "Fun & Irgendwann", collapsed: true, todos: [T("Lego-Set mit den Kindern bauen"), T("Neues Brettspiel ausprobieren")] }
    ]},
    { date: "2026-12-27", allDay: [{ title: "Geburtstag Tante Gabi", calendar: "Familie" }], events: [E("15:00", "17:00", "Geburtstagskaffee bei Tante Gabi", "Familie")], todoLists: [
      { name: "Routinen", collapsed: false, todos: [T("Medikamente nehmen", "07:30", "täglich"), T("Spülmaschine ausräumen", "07:45", "täglich"), T("10 Minuten Aufräumen", "18:00", "täglich"), T("Tagesrückblick schreiben", "22:00", "täglich")] },
      { name: "Arbeit", collapsed: false, todos: [T("Wochenplanung KW 53", "19:30")] },
      { name: "Haushalt", collapsed: false, todos: [T("Wocheneinkauf planen", "17:30"), T("Wäsche sortieren")] },
      { name: "Weihnachten", collapsed: false, todos: [T("Tante Gabi anrufen (Geburtstag)", "11:00"), TP("13:00")] },
      { name: "Lesen & Lernen", collapsed: true, todos: [T("Kotlin 2.3 Release Notes")] }
    ]},
    { date: "2026-12-28", allDay: [], events: [E("09:30", "10:00", "Daily Standup", "Arbeit"), E("10:30", "11:30", "Retro Q4", "Arbeit"), E("12:30", "13:30", "Mittagessen mit Kollegin", "Arbeit"), E("15:00", "15:45", "Kinderarzt Vorsorge", "Familie"), EP("17:15", "17:45")], todoLists: [
      { name: "Routinen", collapsed: false, todos: [T("Medikamente nehmen", "07:30", "täglich"), T("Spülmaschine ausräumen", "07:45", "täglich"), T("Pflanzen gießen", "09:00", "alle 3 Tage"), T("Inbox Zero (Mail)", "12:30", "werktags"), T("10 Minuten Aufräumen", "18:00", "täglich"), T("Tagesrückblick schreiben", "22:00", "täglich")] },
      { name: "Arbeit", collapsed: false, todos: [T("Mails der Feiertage sichten", "08:15"), T("Folien für Retro fertig", "10:15"), T("Tickets für Sprint 1/27 schneiden", "11:45"), T("Review-Kommentare PR #418 beantworten", "13:45"), T("Monitoring über die Feiertage auswerten", "14:00"), T("Zeiterfassung Dezember", "14:30", "monatlich"), T("Onboarding-Doku für neue Kollegin prüfen", "15:30"), T("Urlaubsübergabe zurücknehmen", "16:00"), T("Jahresziele 2027 entwerfen", "16:30"), T("Hosting-Rechnung freigeben", "17:00"), T("Wochenplanung KW 1"), T("Rückfragen vom Support beantworten"), T("Backup-Bericht ablegen")] },
      { name: "Haushalt", collapsed: false, todos: [T("Biotonne rausstellen", "07:30", "wöchentlich"), T("Handwerker Heizung nachfassen", "09:00"), T("Wocheneinkauf", "17:30"), T("Altglas wegbringen", "18:15"), T("Wäsche waschen", "19:00"), T("Staubsaugerbeutel bestellen")] },
      { name: "Weihnachten", collapsed: false, todos: [T("Geschenk umtauschen", "12:30"), TP(), T("Dankeskarten schreiben", "20:00"), T("Fotos der Feiertage sortieren")] },
      { name: "Server", collapsed: true, todos: [T("Hypervisor Updates einspielen"), T("Backup-Restore testen", null, "monatlich")] }
    ]}
  ],

  // Nextcloud task lists. collapsed = optional/fun list, shown collapsed (count only) by default.
  // due = planned time today (null = sometime today), recurring = RRULE present, done = completed today, overdue = from earlier day
  todoLists: [
    { name: "Routinen", collapsed: false, todos: [
      { title: "Medikamente nehmen", due: "07:30", recurring: "täglich", done: true },
      { title: "Spülmaschine ausräumen", due: "07:45", recurring: "täglich", done: true },
      { title: "Pflanzen gießen", due: "09:00", recurring: "alle 3 Tage", done: true },
      { title: "Inbox Zero (Mail)", due: "12:30", recurring: "werktags", done: false },
      { title: "10 Minuten Aufräumen", due: "18:00", recurring: "täglich", done: false },
      { title: "Wäsche aufhängen", due: "20:00", recurring: "Di, Fr", done: false },
      { title: "Tagesrückblick schreiben", due: "22:00", recurring: "täglich", done: false }
    ]},
    { name: "Arbeit", collapsed: false, todos: [
      { title: "Review-Kommentare PR #412 beantworten", due: "10:15", done: true },
      { title: "Folien für Architektur-Review fertig", due: "10:45", done: false, description: "Sequenzdiagramm für den Rückbuchungsfluss ergänzen.\nDanach PDF in den Wiki-Eintrag hängen.", url: "https://wiki.example.org/payment/architektur-review" },
      { title: "Urlaubsübergabe an Team schreiben", due: "15:30", done: false },
      { title: "Zeiterfassung Dezember", due: null, recurring: "monatlich", done: false },
      { title: "Onboarding-Doku für neue Kollegin prüfen", due: null, done: false, overdue: "seit Fr", url: "https://wiki.example.org/team/onboarding" }
    ]},
    { name: "Haushalt", collapsed: false, todos: [
      { title: "Einkaufsliste für Heiligabend", due: "13:00", done: false, description: "Kartoffeln, Würstchen, Gurken\nRotkohl, Klöße\nSchokolade für den Adventskalender-Rest" },
      { title: "Müll rausstellen (Gelber Sack)", due: "19:00", recurring: "14-tägig", done: false },
      { id: "heizung", title: "Handwerker wegen Heizung anrufen", due: null, done: false, overdue: "seit gestern", description: "Heizung gluckert im Kinderzimmer. Rückruf unter 0123 456 789 (Herr Brandt)." },
      { title: "Altglas wegbringen", due: null, done: false }
    ]},
    { name: "Weihnachten", collapsed: false, todos: [
      { title: null, private: true, due: null, done: false },
      { title: null, private: true, due: "17:00", done: false },
      { title: "Geschenke einpacken", due: "21:30", done: false },
      { title: "Weihnachtskarten verschicken", due: null, done: true },
      { title: "Plätzchen für Oma backen", due: null, done: false }
    ]},
    { name: "Server", collapsed: true, todos: [
      { title: "Hypervisor Updates einspielen", due: null, done: false },
      { title: "Backup-Restore testen", due: null, recurring: "monatlich", done: false },
      { title: "Grafana Alert für Disk tunen", due: null, done: false }
    ]},
    { name: "Fun & Irgendwann", collapsed: true, todos: [
      { title: "Neues Brettspiel ausprobieren", due: null, done: false },
      { title: "Playlist für Silvester bauen", due: null, done: false },
      { title: "Lego-Set mit den Kindern bauen", due: null, done: false },
      { title: "Fotobuch 2026 anfangen", due: null, done: false }
    ]},
    { name: "Lesen & Lernen", collapsed: true, todos: [
      { title: "Kapitel 4 'Designing Data-Intensive Apps'", due: null, done: false },
      { title: "Kotlin 2.3 Release Notes", due: null, done: false }
    ]}
  ],

  // Fokus (from family-wall "Persönliche Fokus-Planung"): one Etappe (stage) with a few focus projects; goals are one-liners (max 250 chars)
  // with optional due date and done flag. Independent of the selected day. FABRICATED.
  focus: {
    stage: { name: "Jahresende & Start 2027", start: "2026-12-14", end: "2027-01-10" },
    projects: [
      { name: "Wall-Dashboard", goals: [
        { title: "Gestaltungsrichtung festlegen", due: null, done: true },
        { title: "Detailansicht entwerfen", due: "2026-12-24", done: false }
      ]},
      { name: "Gesundheit", goals: [
        { title: "Jahrescheck vereinbaren", due: "2026-12-30", done: false },
        { title: "Dreimal pro Woche laufen", due: null, done: false }
      ]},
      { name: "Familie & Haus", goals: [
        { title: "Heizung prüfen lassen", due: "2026-12-23", done: false },
        { title: "Fotobuch 2026 bestellen", due: "2027-01-08", done: false },
        { title: "Kinderzimmer ausmisten", due: null, done: true }
      ]}
    ]
  },

  birthdays: [
    { date: "2026-12-27", name: "Tante Gabi", age: 61, inDays: 5 },
    { date: "2027-01-03", name: "Jonas (Patenkind)", age: 9, inDays: 12 },
    { date: "2027-01-08", name: "Markus", age: 42, inDays: 17 },
    { date: "2027-01-15", name: "Lena", age: 38, inDays: 24 },
    { date: "2027-01-18", name: "Opa Heinz", age: 80, inDays: 27 }
  ],

  // Auslastung (load) for the next 7 days, today included. Without sizes/weights yet, load = count of items.
  // events = appointments that day (all-day excluded), todos = TODOs due that day (incl. recurring instances, excl. optional/collapsed lists).
  // baseline = what is "normal" for that weekday, derived from history (median and typical range p25..p75 of the last 8 same weekdays).
  load: {
    method: "Anzahl Termine + TODOs; normal = Median der letzten 8 gleichen Wochentage",
    days: [
      { date: "2026-12-22", weekday: "Di", label: "Heute",       events: 6, todos: 21, baseline: { median: 22, p25: 18, p75: 26 } },
      { date: "2026-12-23", weekday: "Mi", label: "Morgen",      events: 2, todos: 24, baseline: { median: 21, p25: 17, p75: 25 } },
      { date: "2026-12-24", weekday: "Do", label: "Heiligabend", events: 2, todos: 14, baseline: { median: 22, p25: 18, p75: 25 } },
      { date: "2026-12-25", weekday: "Fr", label: "1. Feiertag", events: 1, todos: 6,  baseline: { median: 20, p25: 16, p75: 24 } },
      { date: "2026-12-26", weekday: "Sa", label: "2. Feiertag", events: 3, todos: 8,  baseline: { median: 14, p25: 11, p75: 17 } },
      { date: "2026-12-27", weekday: "So", label: "So 27.12.",   events: 1, todos: 9,  baseline: { median: 12, p25: 9,  p75: 15 } },
      { date: "2026-12-28", weekday: "Mo", label: "Mo 28.12.",   events: 5, todos: 29, baseline: { median: 23, p25: 19, p75: 27 } }
    ]
  },

  // Grafana Cloud / Prometheus. status: ok | warn | down. series = last 24h, 12 points (for small trend only where it carries meaning)
  systems: [
    { name: "other-app", status: "ok", metric: "99,98 %", label: "Uptime 30 T", detail: "p95 142 ms" },
    { name: "family-wall", status: "ok", metric: "99,91 %", label: "Uptime 30 T", detail: "p95 88 ms" },
    { name: "Server", status: "warn", metric: "81 %", label: "Disk", detail: "CPU 12 %, RAM 64 %" },
    { name: "Hypervisor", status: "ok", metric: "6 / 6", label: "VMs online", detail: "CPU 23 %" },
    { name: "Backups", status: "ok", metric: "03:12", label: "letzter Lauf", detail: "alle grün" },
    { name: "Alerts", status: "warn", metric: "1", label: "aktiv", detail: "Server Disk > 80 %" }
  ]
};

// Roundtrip: Auslastung covers today + 4 full weeks (29 days, 22.12. .. 19.01.). Days beyond the hand-written 7 simply repeat
// the day 7 positions earlier (same weekday): same events/todos and baseline, only the date/label differ. FABRICATED filler.
(function () {
  const W = window.WALL, WD = ["So", "Mo", "Di", "Mi", "Do", "Fr", "Sa"], p2 = n => String(n).padStart(2, "0");
  const strip = lists => lists.map(l => ({ name: l.name, collapsed: l.collapsed, todos: l.todos.map(t => { const { done, overdue, ...r } = t; return { ...r, done: false }; }) }));
  for (let i = 7; i < 29; i++) {
    const src = i - 7, s = W.load.days[src];
    const d = src === 0
      ? { allDay: W.allDayToday, events: W.eventsToday, todoLists: strip(W.todoLists) }
      : W.days.find(x => x.date === s.date);
    const o = new Date(2026, 11, 22 + i), date = o.getFullYear() + "-" + p2(o.getMonth() + 1) + "-" + p2(o.getDate());
    W.days.push({ date, allDay: d.allDay, events: d.events, todoLists: d.todoLists });
    W.load.days.push({
      date, weekday: WD[o.getDay()], label: WD[o.getDay()] + " " + p2(o.getDate()) + "." + p2(o.getMonth() + 1) + ".",
      events: d.events.length, todos: d.todoLists.filter(l => !l.collapsed).reduce((a, l) => a + l.todos.length, 0), baseline: s.baseline
    });
  }
})();
