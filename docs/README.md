# Technische Dokumentation

## Verzeichnisstruktur

```
docs/
├── README.md                ← diese Datei
├── adr/                     ← Architecture Decision Records
├── arc42/                   ← arc42-Architekturdokumentation
├── concepts/                ← Fachliche Konzepte für größere Vorhaben
├── coding-guidelines/       ← Coding Guidelines nach Rollen
├── releasenotes/            ← Release Notes und Changelog
```

## Navigation

| Bereich                                  | Zweck                                                               |
|------------------------------------------|---------------------------------------------------------------------|
| [adr/](adr/)                             | Einzelne Architekturentscheidungen mit Begründung                   |
| [arc42/](arc42/)                         | Vollständige Systemarchitektur nach arc42                           |
| [concepts/](concepts/)                   | Fachliche Konzepte, aus denen Umsetzungstickets abgeleitet werden   |
| [coding-guidelines/](coding-guidelines/) | Coding-Richtlinien nach Rollen (Architect, Backend, Frontend, Test) |
| [releasenotes/](releasenotes/)           | Version History und Changelog                                       |

## Konventionen

- **ADRs** werden in `adr/` abgelegt, nummeriert ab `0001-`.
- **arc42-Dokumentation** liegt in `arc42/arc42.md` als Single-File-Dokumentation.
- **Coding Guidelines** sind nach Rollen aufgeteilt (Architect, Backend Developer, Frontend Developer, Test Engineer).
- **Sprache**: Deutsch für Dokumentation, Englisch für Code.
