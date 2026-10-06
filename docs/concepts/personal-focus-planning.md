# Konzept: Persönliche Fokus-Planung

* Status: Entwurf
* Datum: 2026-10-06

## 1. Motivation und Abgrenzung

Family Wall beantwortet heute die Frage **„Was ist relevant?“**: Die Familienansicht aggregiert Termine aller
Familienmitglieder und macht sie im Alltag sichtbar.

Dieses Konzept ergänzt eine vorgelagerte, persönliche Ebene, die die Frage **„Was möchte ich relevant machen?“**
beantwortet. In einem persönlichen Bereich wählt jede Person für einen wiederkehrenden Planungszeitraum (eine
*Etappe*) aus, auf welche Projekte und Ziele sie sich konzentriert. Das ist kein spezielles „Freizeitplanungs-Feature“,
sondern ein allgemeines Konzept:

```
Person → Zeitraum (Etappe) → Fokus (Projekte + Ziele) → zugehörige Termine und Aufgaben
```

Beispiele: „Musik + Servermigration“ für einen Erwachsenen, „diese zwei Wochen Vokabeln selbstständig üben“ oder
„Sporttasche selbst packen“ für ein Kind.

### Rollenverteilung

| System                 | Rolle                                    |
|------------------------|------------------------------------------|
| Fokus-Planung (Etappe) | Auswählen                                |
| Nextcloud              | Termine und Aufgaben (Datenbasis)        |
| Family Wall            | Im Alltag sichtbar machen                |

### Nicht-Ziele

- Family Wall wird **kein Projektmanagementsystem**: keine Aufgabenverwaltung, keine Zeiterfassung, keine
  Abhängigkeiten zwischen Projekten, keine Freitext-Dokumentation („wall of text“).
- Kalender und Aufgaben bleiben **read-only**. Family Wall legt keine Termine oder Tasks in Nextcloud an; Zeitblöcke
  für eine Etappe plant man weiterhin direkt in Nextcloud.
- Die Fokus-Planung ist **nicht Kern der Familienansicht**. Ob und wie der aktuelle Fokus später auf der Family Wall
  erscheint, ist ein Ausblick (siehe Abschnitt 9) und nicht Teil dieses Schnitts.

## 2. Begriffe

| Begriff                         | Bedeutung                                                                                          |
|---------------------------------|----------------------------------------------------------------------------------------------------|
| Persönliche Kalenderquelle      | Ein Nextcloud-Kalender (VEVENT) eines Users, als persönliche Einstellung hinterlegt                 |
| Persönliche Aufgabenliste       | Eine Nextcloud-Aufgabenliste (VTODO) eines Users, als persönliche Einstellung hinterlegt            |
| Familienkalender-Referenz       | Verknüpfung einer persönlichen Kalenderquelle mit einer Familie, inkl. Filter- und Zuordnungsregeln |
| Projekt                         | Knoten in einer persönlichen, hierarchischen Projektstruktur (z.B. `IT > Coding > Family-Wall`)    |
| Projektziel                     | Einzeiliges Ziel an einem Projekt (max. 250 Zeichen), optional mit Fälligkeitsdatum                |
| Planungsrhythmus                | Persönliche Einstellung, wie lang eine Etappe ist und wann sie beginnt                              |
| Etappe                          | Ein konkreter Zeitraum, der sich aus dem Planungsrhythmus ergibt                                   |
| Etappenplanung                  | Auswahl von Projekten und optionalen Etappenzielen für eine Etappe                                 |
| Arbeitszeiten                   | Persönliche Einstellung typischer Arbeitszeiten pro Wochentag                                       |

## 3. Persönliche Kalenderquellen und Aufgabenlisten

Kalender werden heute pro Familie hinterlegt (`FamilyCalendar`: iCal-URL, optionale Basic-Auth, Farbe,
Filterregeln). Künftig hinterlegt jeder User seine Quellen **einmal persönlich**:

- **Liste von Kalendern** (Nextcloud, VEVENT): Name, iCal-URL (`?export`), optionale Basic-Auth-Credentials, Farbe.
- **Liste von Aufgabenlisten** (Nextcloud, VTODO): Name, iCal-URL (`?export`), optionale Basic-Auth-Credentials, Farbe.

Beide Listen sind Teil der persönlichen Einstellungen (außerhalb von Familien). Für beide gibt es — wie heute — einen
Verbindungstest. Die bestehende Fetch-Infrastruktur (`ICalFetchPort`, `webcal://`-Normalisierung, Redirects) wird
wiederverwendet. Die Aufgabenlisten erfordern eine Erweiterung des Parsers um `VTODO` (`SUMMARY`, `DUE`, `DTSTART`,
`STATUS`/`COMPLETED`, `RRULE`). Erledigte Aufgaben werden ignoriert, Aufgaben ohne Datum werden in der Etappenansicht
nicht im Kalenderraster, sondern in einer separaten Liste „ohne Datum“ angezeigt.

Credentials gehören künftig einer Person und nicht mehr einer Familie; andere Familienmitglieder sehen sie nicht.

## 4. Familienkalender als Referenzen

Die Kalender pro Familie werden durch **Referenzen auf persönliche Kalenderquellen** ersetzt. Die bisherige
Funktionalität bleibt erhalten:

- Eine Familienkalender-Referenz verweist auf genau eine persönliche Kalenderquelle eines aktiven Familienmitglieds.
- **Sichtbarkeitsfilter** (neu, ein oder mehrere): Regex-Muster auf den Titel, wahlweise als Include- oder
  Exclude-Regel. Damit fließt nicht der gesamte persönliche Kalender in den Familienkalender. Ohne Filter fließt —
  wie heute — alles ein.
- **Zuordnungsregeln** (bestehend, `CalendarFilterRule`): Regex-Muster → Familienmitglied, unverändert übernommen.
- Name und Farbe kommen aus der persönlichen Quelle, die Farbe kann pro Referenz überschrieben werden.

Berechtigungen:

- Anlegen und Löschen einer Referenz darf nur der **Eigentümer der persönlichen Quelle** (niemand soll fremde
  persönliche Kalender in eine Familie ziehen können).
- Filter- und Zuordnungsregeln darf — wie heute — jedes aktive Familienmitglied bearbeiten.
- Verlässt der Eigentümer die Familie oder löscht er die Quelle, werden die zugehörigen Referenzen entfernt.

Datenhaltung: Events werden einmal pro persönlicher Quelle gepollt und gespeichert. Die Familienansicht projiziert sie
über die Referenzen (Sichtbarkeitsfilter + Zuordnungsregeln) auf die Familie. Polling-Intervall, Retention und SSE-Refresh
der Familien-Dashboards bleiben erhalten; ein Poll einer Quelle triggert den Refresh aller referenzierenden Familien.

**Migration:** Jeder bestehende `FamilyCalendar` wird zu einer persönlichen Kalenderquelle des **Familien-Owners**
plus einer Referenz mit den bisherigen Zuordnungsregeln und ohne Sichtbarkeitsfilter. Verhalten und Darstellung der
Familienansicht bleiben dadurch unverändert.

## 5. Persönlicher Bereich: Projekte und Ziele

Neuer Bereich außerhalb von Familien (z.B. `/ui/me/...`), nur für den jeweiligen User sichtbar.

### Projekte

- Hierarchisch organisiert, beliebige Tiefe, z.B.:
  - `IT > Coding > Family-Wall`
  - `IT > Coding > Template App`
  - `IT > Server > Password-Manager`
  - `Musik > BDS > Echoes of Reverie`
- Operationen: anlegen (als Wurzel oder unter einem Elternprojekt), umbenennen, verschieben, archivieren, löschen.
- Löschen eines Projekts mit Kindern erfordert eine Bestätigung und löscht den Teilbaum. Projekte, die in einer
  laufenden oder vergangenen Etappe gewählt sind, werden archiviert statt gelöscht, damit die Etappenhistorie
  konsistent bleibt.
- Projektname: einzeilig, Pflicht, eindeutig unter Geschwistern.

### Projektziele

- Pro Projekt (auf jeder Ebene) beliebig viele Ziele.
- Ziel = einzeiliger Text, max. **250 Zeichen**, Pflicht; optional ein **Fälligkeitsdatum**.
- Ziele können als erledigt markiert, bearbeitet und gelöscht werden.

## 6. Planungsrhythmus und Regeln

Persönliche Einstellung, genau ein Planungsrhythmus pro User:

| Einheit | Parameter                                   | Beginn der Etappen                                     |
|---------|---------------------------------------------|--------------------------------------------------------|
| Tage    | Länge `x` Tage (≥ 1), Startdatum            | Startdatum + n · x Tage                                |
| Wochen  | Länge `x` Wochen (≥ 1), Starttag (Default Mo) | Erster gewählter Wochentag ab Einrichtung, dann alle x Wochen |

Bei Wochen wird beim Speichern ein Ankerdatum (erster Starttag ab Einrichtung) fixiert, damit die Berechnung bei
x > 1 stabil bleibt.

Daraus berechnet die Domain die **aktuelle** und die **nächste Etappe** (Start inkl., Ende exkl.). Eine Änderung des
Rhythmus wirkt nur auf künftige Etappen; bereits geplante Etappen behalten ihren Zeitraum.

**Regeln** (optional, pro Rhythmus):

- Maximale Anzahl gewählter Projekte pro Etappe.
- Maximale Anzahl Etappenziele pro gewähltem Projekt.

Regeln werden bei der Etappenplanung validiert (Domain-Fehler, im UI direkt sichtbar).

## 7. Etappenplanung

- Die nächste Etappe kann **vorbereitet** werden, die aktuelle Etappe kann weiterhin angepasst werden.
- Man wählt Projekte auf beliebiger Hierarchieebene (z.B. `Musik` als Ganzes oder gezielt `IT > Server > Password-Manager`).
- Pro gewähltem Projekt optional Etappenziele: einzeilig, max. 250 Zeichen. Bestehende Projektziele können als
  Vorlage übernommen werden.
- Die Regeln des Planungsrhythmus (max. Projekte, max. Ziele pro Projekt) werden durchgesetzt.
- Vergangene Etappen bleiben lesbar (Historie), sind aber nicht mehr editierbar.

## 8. Etappen-Kalenderansicht

Während der Planung sieht man für den Zeitraum der Etappe einen **read-only Kalender**, um abschätzen zu können, wie
viel Zeit überhaupt zur Verfügung steht:

- Alle Termine der persönlichen Kalenderquellen und alle fälligen Aufgaben der persönlichen Aufgabenlisten.
- Wiederholungen (`RRULE`, `EXDATE`, `COUNT`, `UNTIL`) werden über den **gesamten Etappenzeitraum** expandiert
  dargestellt. Der heutige Parser expandiert nur ein festes 14-Tage-Fenster; das Expansionsfenster muss
  parametrierbar werden.
- **Arbeitszeiten** als persönliche Einstellung: pro Wochentag kein, ein oder mehrere Zeitfenster (z.B. Mo–Fr
  08:00–16:30). Sie werden als eigene, visuell abgesetzte Einträge eingeblendet.
- Die Ansicht ist reine Visualisierung, es gibt keine Bearbeitung.
- Ein **„Neu laden“-Button** holt alle Quellen frisch, z.B. nachdem man parallel in Nextcloud Zeitblöcke für die
  Etappe eingeplant hat.

Technisch wird die Etappenansicht **on demand** aus den Quellen berechnet und nicht aus den gepollten Familien-Events,
weil Etappen weiter in der Zukunft liegen können als Polling-Fenster und Retention abdecken. Ein kurzlebiger Cache
(pro User und Etappe) ist zulässig, „Neu laden“ umgeht ihn.

## 9. Ausblick (nicht Teil dieses Schnitts)

- Aktuellen Fokus (gewählte Projekte und Etappenziele) einer Person auf der Familienansicht anzeigen.
- Fokus für Kinder, z.B. kleine Checklisten (Schulsachen, Zimmer, Sportzeug).
- Verknüpfung von Projekten mit Nextcloud-Aufgabenlisten oder Kalenderkategorien.

## 10. Architektur-Hinweise

- Neue Bounded Contexts in `domain-api`/`domain-impl`: `personal` (Quellen, Arbeitszeiten), `project`
  (Projekte, Ziele), `planning` (Rhythmus, Regeln, Etappen). Der bestehende Kontext `calendar` wird auf Referenzen
  umgebaut.
- Aggregate: `PersonalCalendarSource`, `PersonalTaskList`, `FamilyCalendarReference`, `Project` (Baum über
  `parentId`), `PlanningRhythm` (inkl. Regeln und Arbeitszeiten als persönliche Einstellungen), `Stage`
  (Etappenplanung).
- Alle persönlichen Daten sind strikt an den eingeloggten User gebunden; Zugriffe auf fremde IDs liefern `NOT_FOUND`.
- Etappenberechnung (Rhythmus → Etappen) ist reine Domain-Logik ohne I/O und vollständig unit-testbar.
- Die Etappen-Kalenderansicht ist ein Kandidat für ein Read Model nach ADR 0007, aber erst wenn sie nachweislich
  langsam ist.

## 11. Umsetzungsschnitt

Die Umsetzung erfolgt in einzeln releasebaren Tickets mit dem gemeinsamen Präfix **„Persönliche Fokus-Planung“**
(siehe GitHub-Issues `Persönliche Fokus-Planung (x/y)`). Jedes Ticket baut auf den vorherigen auf, hinterlässt aber
für sich einen vollständigen, nutzbaren Stand.
