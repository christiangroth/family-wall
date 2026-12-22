# Umbauplan: Family Wall wird zum persönlichen Dashboard

Stand: 2026-12-22. Grundlage: Mockup [`mockup/dashboard.html`](mockup/dashboard.html), [`PRODUCT.md`](PRODUCT.md), Inventur von `family-wall` (main, ~247 Kotlin-Dateien, ~22k Zeilen). Umsetzung als Issue-Serie „Persönliches Dashboard (1/15)…(15/15)“ (Issues #1–#13; die Teile 1/15 und 2/15 wurden vor dem Umzug in das neue Repository abgeschlossen).

**Zielbild:** Family Wall ist die Login-Hülle und Konfiguration. Nextcloud (Termine, TODOs, Geburtstage) und Grafana Cloud (Systeme) werden nur angebunden, nicht nachgebaut. Eigene Daten gibt es nur dort, wo keine externe Quelle existiert: Fokus (Etappen, Projekte, Ziele) und die Auslastungs-Historie. Jede Person hat ihr eigenes Dashboard mit eigenen Verbindungen.

```
Browser (Dashboard-Seite, Vanilla JS aus dem Mockup)
   │  GET /api/dashboard?from=…&to=…   (ein JSON, gecacht)
   ▼
family-wall (Quarkus, native)
   ├─ Login, Sessions, CSRF            (bleibt)
   ├─ Verbindungen + Einstellungen     (neu, Mongo, Secrets verschlüsselt)
   ├─ Fokus: Projekte/Ziele/Etappen    (bleibt, entschlackt)
   ├─ Auslastungs-Snapshots            (neu, klein)
   ├─ CalDAV-Adapter ──────────► Nextcloud
   ├─ Grafana-Adapter ─────────► Grafana Cloud (Prometheus-Metriken)
   └─ Wetter-Adapter ──────────► Open-Meteo (ohne Key)
```

---

## 1) Entschlanken

Grundsatz: alles weg, was Daten selbst hält, die es in Nextcloud schon gibt, oder was Familien-Plattform ist.

| Bereich | Entscheidung | Grund |
|---|---|---|
| Familien, Einladungen, Mitglieder, Emojis, Familien-Dashboard (`/ui/{familyId}/…`, SSE-Events) | **weg** | jede Person hat ihr eigenes Dashboard; Teilen läuft über Nextcloud-Freigaben |
| Familienkalender, Filterregeln (Regex), Zuordnung zu Mitgliedern | **weg** | ersetzt durch Kalender-Auswahl aus Nextcloud |
| `calendar_event`-Speicher, 15-Min-Polling, `CalendarPollScheduler` | **weg** | Termine werden live per CalDAV geholt und nur im Speicher gecacht |
| `adapter-out-ical` (iCal-URL-Fetch) | **umbauen** zu `adapter-out-caldav` | der RFC-5545-Parser ist native-tauglich und bleibt die Basis |
| Persönliche Kalenderquellen (`personal_calendar`, URL je Liste, Verbindungstest) | **weg** | ersetzt durch eine einzige Nextcloud-Verbindung mit automatischer Erkennung |
| FreestylePlan (`/plans`, Raster, Wochen, Auswertungen) | **weg** | nicht Teil des Dashboards |
| Etappen-Kalenderansicht, Arbeitszeiten (`working_hours`) | **weg** | das Dashboard ist die Kalenderansicht; Arbeitszeiten werden nicht mehr gebraucht |
| Projekte, Ziele, Etappen, Planungsrhythmus | **bleibt** | einzige Quelle für Fokus |
| Login, Cookie-Session, CSRF, Rate Limiter, Profil, Admin-Benutzerverwaltung | **bleibt** | Login-Hülle |
| `TokenEncryptionPort` (AES-GCM) | **bleibt** | für das Nextcloud-App-Passwort und den Grafana-Token |
| Slack-Adapter | **weg** | Systemzustand steht im Dashboard; Push-Benachrichtigungen sind später ein eigenes Thema |
| `/logs`, `/config`, `/mongodb-viewer`, `/health`-Snippets | **auf `/health` reduzieren** | Logs und Metriken liegen in Grafana Cloud |
| Starter-Migrationen (3 Altlasten) | **weg** | nach dem Aufräumen ersetzt durch eine einzige Migration „Collections löschen“ |
| Deployment, Alloy, Grafana-Dashboards, Native-Build, CI | **bleibt** | |

**Mongo:** `family`, `family_calendar`, `calendar_event`, `freestyle_plan`, `personal_calendar` und `working_hours` werden entfernt. Vorher Backup (`mongodump`), dann löscht eine einmalige Starter-Migration die Collections.

**Umsetzung in Schritten** (je ein PR, jeweils grün gebaut und deployt):
1. FreestylePlan entfernen
2. Familie, Familienkalender, Polling und Slack entfernen; Startseite wird vorübergehend `/ui/me`
3. Persönliche Kalenderquellen, Etappen-Kalender und Arbeitszeiten entfernen
4. Monitoring-Seiten reduzieren; Migration löscht die Collections; Altlast-Starter raus

Erwartung: etwa 40–50 % weniger Code. Von den Domain-Kontexten bleiben nur `user`, `focus` und `settings`.

---

## 2) Nextcloud integrieren

### Verbinden ohne URL-Wust
- **Nextcloud Login Flow v2.** Im UI gibt man nur die Server-Adresse ein und klickt „Verbinden“. family-wall startet den Flow (`POST /index.php/login/v2`) und öffnet die Nextcloud-Anmeldeseite. Dort meldet man sich an und bestätigt. family-wall fragt im Hintergrund den Poll-Endpunkt ab und bekommt Login-Name und App-Passwort, ohne dass jemand sie abtippt. Das App-Passwort wird verschlüsselt gespeichert und ist in Nextcloud einzeln widerrufbar.
- **Automatische Erkennung.** Ein `PROPFIND` auf `current-user-principal` und `calendar-home-set`, danach Depth 1, liefert **alle** Kalender und TODO-Listen auf einmal. Zu jedem Eintrag kommen Name, Farbe, Typ (`supported-calendar-component-set`: VEVENT oder VTODO), ob er freigegeben ist, und `sync-token`/`getctag`.
- **Konfiguration als eine Tabelle** statt 30 URLs. Pro Kalender oder Liste wählt man eine Rolle per Auswahlfeld:
  - *Termine*, *TODO-Liste*, *TODO-Liste (optional, eingeklappt)*, *Geburtstage*, *ausblenden*
  - dazu der Schalter *immer privat*

  Sinnvolle Vorbelegung: VEVENT wird zu *Termine*, VTODO zu *TODO-Liste*, `contact_birthdays` zu *Geburtstage*. **Neu angelegte Listen** erscheinen automatisch mit einer Standardrolle, die man einstellen kann (*anzeigen* oder *ausblenden*). Man muss also nie wieder etwas nachtragen.
- **Welches Konto?** Empfehlung für den Start: das eigene Konto über Login Flow. Lesend sind wir dann durch den Code, nicht durch Nextcloud. Für später ist so auch das Abhaken von TODOs möglich. Alternative ist der früher besprochene Benutzer `dashboard` mit Freigaben nur zum Lesen; der Login Flow funktioniert damit genauso. → *Entscheidung offen.*

### Daten holen
- Ein `REPORT calendar-query` pro Kalender mit Zeitraum heute −8 Wochen bis +29 Tage. Wiederholungen werden aufgelöst (RRULE und EXDATE), per Server-`expand` oder im eigenen Parser (siehe Spike).
- **Aktualisierung:** Alle 1–2 Minuten wird nur `getctag`/`sync-token` geprüft. Neu geladen wird nur, was sich geändert hat. Gecacht wird im Speicher, es gibt keine Event-Collection mehr.
- Ein Endpunkt `GET /api/dashboard?from&to` liefert genau die Struktur aus `mockup/data.js`. Das Frontend des Mockups wird damit fast 1:1 übernommen.

### Geburtstage erkennen
- Nextcloud erzeugt pro Benutzer den Systemkalender **`contact_birthdays`** aus dem Adressbuch. Seine Einträge tragen `X-NEXTCLOUD-BC-FIELD-TYPE:BDAY` und `X-NEXTCLOUD-BC-YEAR`; daraus ergibt sich das Alter („wird 61“). Er wird automatisch an der URI erkannt und bekommt die Rolle *Geburtstage*.
- Fallback, z. B. beim `dashboard`-Benutzer oder wenn der Kalender deaktiviert ist: die `BDAY`-Felder per CardDAV direkt aus dem Adressbuch lesen. Das ist dieselbe Verbindung, nur ein zusätzlicher `PROPFIND`.

### Private Termine und TODOs erkennen
Der Eintrag gilt als privat, wenn eine dieser Bedingungen zutrifft:
1. Er hat `CLASS:PRIVATE` oder `CLASS:CONFIDENTIAL`. Das setzt man in Nextcloud Kalender über „Sichtbarkeit“ bzw. in Tasks über „Klassifizierung“ (die Tasks-Unterstützung wird im Spike geprüft).
2. Er liegt in einem Kalender oder einer Liste mit dem Schalter *immer privat*.
3. Optional: Er hat die Kategorie oder das Tag `privat`.

**Wichtig:** Das Backend entfernt bei privaten Einträgen Titel, Beschreibung, Ort und Link, **bevor** das JSON rausgeht. Ins Frontend kommen nur Zeit, Kalender und `private: true`. Das Ausblenden passiert also nicht per CSS.

### TODO-Semantik
| Darstellung | Regel |
|---|---|
| für den Tag fällig | `DUE` (oder `DTSTART`) liegt an diesem Tag |
| überfällig | `DUE` liegt vor heute und der Status ist nicht `COMPLETED` |
| erledigt | `COMPLETED` liegt am gewählten Tag |
| wiederkehrend | `RRULE` vorhanden |
| Details | `DESCRIPTION`, `LOCATION`, `URL` |

Offen: Was passiert mit TODOs **ohne** Fälligkeit? Vorschlag: Pro Liste wählbar, ob sie unter „heute irgendwann“ erscheinen oder ausgeblendet bleiben.

### Auslastung
- Gezählt wird pro Tag: Termine (ohne ganztägige) plus fällige TODOs aus nicht-optionalen Listen.
- **Normalwert:** Median sowie p25 und p75 der letzten 8 gleichen Wochentage. Er wird beim ersten Verbinden aus den CalDAV-Daten der letzten 8 Wochen berechnet. Danach legt ein nächtlicher Job einen Snapshot pro Tag an (Collection `load_snapshot`, nur Zahlen). So bleibt die Historie stabil, auch wenn alte TODOs gelöscht werden.
- Später sind Gewichte möglich, z. B. Termindauer, TODO-Priorität (`PRIORITY`) oder Kategorie. Dann ändert sich nur die Zählfunktion.

---

## 3) Eigene Daten integrieren (Fokus)

- Fokus bleibt in family-wall. Weil das Dashboard selbst in family-wall läuft, **braucht es keine externe API**: `/api/dashboard` enthält direkt die aktuelle Etappe mit ihren Projekten und Zielen.
- **Erfassung direkt im Dashboard**, also schnelle Dinge mit einem Klick:
  - Ziel abhaken: Klick auf den Kreis
  - Ziel hinzufügen: „+ Ziel“ als einzeiliges Eingabefeld direkt im Projekt (Ziele sind sowieso einzeilig)
  - Fälligkeit setzen: kleine Datumsauswahl in der Detail-Karte
- **Eigene Planungsseite** für Strukturelles, erreichbar über „Planen →“ im Kopf der Fokus-Kachel. Dort laufen Projektbaum, Etappenplanung, Rhythmus und Regeln. Die bestehenden `/ui/me/projects` und `/ui/me/stages` werden dafür auf eine Seite reduziert, im Stil des Dashboards.
- Im Wandmodus (siehe unten) ist Bearbeiten ausgeschaltet.

---

## 4) Monitoring integrieren

### Verbinden
- Man trägt Grafana-Cloud-Stack-URL und **Service-Account-Token (Viewer)** ein. Mehr ist nicht nötig: Prometheus läuft über den Datasource-Proxy von Grafana (`/api/datasources/proxy/uid/<prom>/api/v1/...` bzw. `/api/ds/query`), es gibt also keine eigenen Prometheus-Zugangsdaten. Die Prometheus-Datasource wird automatisch gefunden (`/api/datasources`).

### Systeme ohne PromQL und ohne Alerts
In Grafana gibt es keine Alert-Regeln, nur Metriken. Abgefragt am 2026-12-22 im Prometheus von Grafana Cloud, 221 Metriken; vorhandene `job`-Werte:
- **Apps:** `prometheus.scrape.familywall`, `.other_app`, `.template_app`, `.app-c`
- **Infrastruktur:** `integrations/unix` (Server), `hypervisor` (Hypervisor), `traefik`, `integrations/self`
- **Backups:** `password_manager_backup_*`

Deshalb leitet family-wall den Status selbst ab:

- **Automatische Erkennung:** Die Label-Werte von `job` werden gelesen (`/api/v1/label/job/values`). Jeder Job wird als System vorgeschlagen. Welche Metrik-Familien er hat, bestimmt die passende **Vorlage**:

  | Vorlage | erkannt an | Status (Standard-Schwellen, anpassbar) | Kennzahl |
  |---|---|---|---|
  | App (Quarkus) | `http_server_*` | `up == 0` rot, Anteil 5xx > 1 % gelb, > 5 % rot | Verfügbarkeit 30 T, p95 |
  | Host | `node_*` | Disk > 80 % gelb, > 90 % rot; RAM > 90 % gelb | Disk %, CPU, RAM |
  | Hypervisor | `hypervisor_*` | VM/LXC nicht `up` rot | x / y online |
  | Reverse Proxy | `traefik_*` | 5xx-Anteil wie bei App | Requests/min |
  | Backup | `*_backup_*` | letzter Erfolg > 26 h gelb, > 48 h rot | Uhrzeit des letzten Laufs |

- **Konfiguration:** Eine Liste der erkannten Systeme, jeweils mit Haken (anzeigen ja/nein), Anzeigename und vorgeschlagener Vorlage. Die Schwellen lassen sich überschreiben. Man tippt kein PromQL; die Vorlagen enthalten die Queries.
- Optional später: eigene Kennzahl aus einem vorhandenen Dashboard-Panel übernehmen (`/api/search`, dann Panel-Query über `/api/ds/query`).
- Wenn später doch Grafana-Alerts entstehen, kann eine zusätzliche Statusquelle sie einbeziehen. Nötig ist das nicht.
- Darstellung nach dem Prinzip „Ausnahme statt Vollanzeige“: Ist alles grün, wird die Kachel zur einzeiligen Zusammenfassung. Bei Gelb oder Rot klappt sie auf.

### Wetter
- Open-Meteo ohne API-Key. Den Ort wählt man über eine Ortssuche (Geocoding-API) in den Einstellungen.

---

## Querschnitt

- **Einstellungsseite „Verbindungen“:** Nextcloud (verbinden, Status, erkannte Kalender und Listen mit Rolle), Grafana (verbinden, Systeme und Panels auswählen), Wetter (Ort), Ansichten. Gespeichert pro Benutzer in `user_settings`, Secrets in einer eigenen Collection verschlüsselt.
- **Ansichten pro Gerät:** Voreinstellungen `pc-quer`, `pc-hoch`, `phone`, `wand`, jeweils mit Widgets an/aus und Schriftgröße. Ausgewählt per `?view=` oder pro Gerät gemerkt.
- **Wand- oder Kioskgerät:** Geräte-Token pro Gerät (Link mit Token, nur lesend, widerrufbar). So muss sich der Monitor nicht anmelden.
- **Native-Image:** Für CalDAV und Grafana genügen Quarkus-REST-Client und JSON. Für iCal wird der eigene Parser erweitert (RRULE-Auflösung) statt ical4j einzubauen, weil ical4j Reflection braucht und das im Native-Image Ärger macht. Das klärt der Spike endgültig.
- **Name:** Das Repo kann vorerst `family-wall` bleiben. Eine Umbenennung ist eine eigene Entscheidung.

## Reihenfolge und Spike

0. **Spike (½ Tag) gegen die echte Nextcloud:**
   - Login Flow v2
   - Discovery
   - `contact_birthdays` beim eigenen Konto und beim Konto mit Freigabe
   - `CLASS` bei Tasks
   - `expand` bei VTODO
   - Abfragezeiten bei 30 Listen
1. Entschlanken (4 PRs, siehe oben)
2. Dashboard-Seite aus dem Mockup plus `/api/dashboard` mit Beispieldaten
3. Nextcloud: Verbindung, Discovery, Rollen-Tabelle, Termine, TODOs, Geburtstage, Privat
4. Auslastung mit Snapshot-Job
5. Fokus im Dashboard, schnelle Erfassung, Planungsseite verschlanken
6. Grafana: Verbindung, Job-Erkennung, Vorlagen; Wetter
7. Ansichten pro Gerät und Wand-Token

## Spike-Ergebnisse (2026-12-22, Teil 2/15)

Geprüft gegen die echte Nextcloud (`nextcloud.example.org`, eigenes Konto) und Grafana Cloud. Erfasst wurden nur Kennzahlen, keine Inhalte.

| Annahme | Ergebnis | Folge für die Umsetzung |
|---|---|---|
| Login Flow v2 liefert ein App-Passwort | ✅ funktioniert, das Gerät erscheint in Nextcloud als einzeln widerrufbar | wie geplant (#6) |
| Discovery per PROPFIND | ✅ 31 Kalender bzw. Listen in ~0,6 s: 4 mit VEVENT, 28 mit VTODO (eine Liste kann beides), 1 freigegeben; alle haben `getctag` und `sync-token` | wie geplant; Rollen-Tabelle hat ~31 Zeilen |
| Geburtstagskalender `contact_birthdays` | ✅ vorhanden: 17 Einträge im Testzeitraum, 16 davon `BDAY`, 14 mit `X-NEXTCLOUD-BC-YEAR` | nur `FIELD-TYPE:BDAY` anzeigen (die übrigen Typen wie Jahrestage vorerst ignorieren); ohne Jahr kein Alter anzeigen. CardDAV-Fallback ist vorerst nicht nötig (#8) |
| Privat über `CLASS` | ⚠️ technisch lesbar, aber **in keinem einzigen** Termin oder TODO gesetzt; auch `CATEGORIES` ist ungenutzt | Hauptmechanismus ist der Schalter **„immer privat“ pro Kalender bzw. Liste**. `CLASS:PRIVATE/CONFIDENTIAL` wird zusätzlich ausgewertet, falls es künftig gesetzt wird (#7) |
| Server-`expand` von Wiederholungen | VEVENT ✅ (Nextcloud liefert einzelne Termine mit `RECURRENCE-ID`). VTODO ❌: Nextcloud entfernt nur die `RRULE` und liefert keine Einzeltermine | Termine: Server-`expand`. TODOs: Wiederholungen **lokal** im eigenen Parser ab `DUE`/`DTSTART` auflösen (native-tauglich, kein ical4j) (#7) |
| Datenmenge und Abfragezeit | ⚠️ Zeitraum −8 Wochen bis +29 Tage über alle Listen: 123 Termine, **1965 TODOs** (1556 erledigt, 1211 mit `RRULE`, 235 ohne `DUE`), **~18 s** | Die Historie nur einmalig für die Normalwerte laden, als Hintergrundjob (#9). Das laufende Aktualisieren lädt nur heute bis +29 Tage und nur Listen mit geändertem `getctag`; besser noch inkrementell per `sync-collection`-REPORT mit `sync-token` (#7) |
| TODO-Felder | `DUE` bei 1730, `DTSTART` bei 1447, `DESCRIPTION` bei 1109 TODOs; `PRIORITY` und `RELATED-TO` ungenutzt | Ausblenden ohne Fälligkeit betrifft ~12 %. Gewichte für die Auslastung eher über die Termindauer als über `PRIORITY` (#9) |
| Grafana-Datasource-Proxy | ✅ Prometheus-Datasource über `/api/datasources` gefunden; `job`-Werte (8) und `up` über `/api/datasources/proxy/uid/<uid>/api/v1/…` in ~0,6 s | wie geplant. Getestet wurde mit einem Editor-Token; ob ein Viewer-Token reicht, prüft #11. `up` gibt es nur für 5 Jobs, die Vorlagen dürfen sich also nicht allein auf `up` stützen (#11) |

## Entscheidungen (2026-12-22)

1. **Nextcloud-Konto:** eigenes Konto über Login Flow v2. Lesend ist das Dashboard durch den Code; das Abhaken kommt später.
2. **TODOs ohne Fälligkeit:** vorerst ausblenden. Pro Liste einschaltbar machen wir erst, wenn es gebraucht wird.
3. **Admin-Seiten:** Ein reduziertes `/health` reicht. `/logs`, `/config` und `/mongodb-viewer` fallen weg.
4. **Systemstatus:** Es gibt keine Grafana-Alerts. Der Status kommt aus Metrik-Vorlagen mit automatischer Job-Erkennung (siehe Abschnitt 4).
5. **Mehrbenutzer:** vorerst nur Chris. Die Familie folgt später. Für das Kind braucht es voraussichtlich ein eigenes, reduziertes Design und eine andere Datenauswahl; das wird ein eigenes Konzept. Das Datenmodell (Einstellungen und Verbindungen pro Benutzer) bleibt trotzdem von Anfang an benutzerbezogen.
