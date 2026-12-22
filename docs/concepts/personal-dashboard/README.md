# Persönliches Dashboard

Family Wall wird vom selbstgebauten Familienkalender zum persönlichen Tages-Dashboard umgebaut. Es zeigt Daten aus Nextcloud (Termine, TODOs, Geburtstage) und Grafana Cloud (Systeme) an und ergänzt eigene Daten (Fokus) sowie die Auslastung.

- [umbauplan.md](umbauplan.md): Umbauplan mit Entschlanken, Nextcloud, eigenen Daten, Monitoring sowie den getroffenen Entscheidungen
- [PRODUCT.md](PRODUCT.md): Produktkontext (Nutzer, Inhalte, Geräte, Prinzipien) für Design-Arbeit
- [mockup/dashboard.html](mockup/dashboard.html): klickbares Mockup mit Beispieldaten aus [mockup/data.js](mockup/data.js)

## Mockup ansehen

Die Datei `mockup/dashboard.html` direkt im Browser öffnen. Nützliche URL-Parameter:

| Parameter | Wirkung |
|---|---|
| `theme=light\|dark` | Farbschema erzwingen (sonst Systemeinstellung, Umschalter neben dem Datum) |
| `day=0..28` | Tag in der Navigation vorauswählen (0 = heute) |
| `detail=review` | Detail-Karte des Architektur-Reviews öffnen |
| `allok=1` | alle Systeme grün (eingeklappte Systeme-Kachel) |
| `tab=heute\|woche\|status` | Reiter in der Handy-Ansicht (Breite < 700 px) |

Die Beispieldaten sind frei erfunden. „Jetzt“ ist fest auf Dienstag, 22.12.2026, 10:40 Uhr gesetzt.
