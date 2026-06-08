# Family Wall

## Tech Stack

| Layer      | Technology                                                      |
|------------|-----------------------------------------------------------------|
| Backend    | Kotlin · Quarkus · Gradle                                       |
| Frontend   | Quarkus Qute (SSR) · Vanilla JS (fetch API) · Bootstrap 5 · SSE |
| Database   | MongoDB Atlas                                                   |
| Deployment | Docker Swarm · Traefik · Server                                    |
| Monitoring | Grafana Cloud (Prometheus metrics + Loki logs)                  |

## Features

### Family Management

- Any registered user can create a family with a name; each family receives a UUID in the database.
- The family owner can invite other users to the family, assign each member an emoji, and remove members.
- Invited users see open invitations on their dashboard and can accept or decline them.
- After login, users with no family are shown the top-level dashboard (`/ui/dashboard`) with the option to create one.
- After login, users who belong to exactly one family are taken directly to the family dashboard (`/ui/{familyId}/dashboard`). The breadcrumb navigation allows jumping back to the top-level dashboard.
- Family owners additionally see a link to the user-management page (`/ui/{familyId}/users`), which is only accessible to the owner.

### Appointments (Calendar)

- Any family member can add iCal calendars to the family (URL + optional authentication + colour).
- Each calendar is read-only and is polled every 15 minutes; entries older than 14 days are automatically deleted.
- Per calendar, filter rules (regex on event title) can be defined to assign matching events to one or more family members.
- The family dashboard shows a calendar view: by default all events are displayed; if assignments exist the user's own events are highlighted and the view can be toggled between "all" and "mine only".
- The calendar always shows today plus the next two days; the user can switch to "today only" or "today + next 6 days".

## Quick Start (Local Development)

**Prerequisites:** JDK 21+ and a MongoDB Atlas cluster.

1. **Initialize the project from template:**
   ```bash
   ./init-project.sh
   ```
   This interactive script will guide you through setting up your project name, slug, and base package.

2. Copy the required environment variables into a local `.env` file (see [arc42.md](docs/arc42/arc42.md) — *Deployment View* for the full list).
3. Start the application in dev mode with live reload:

```bash
./gradlew :application-quarkus:quarkusDev
```

## Documentation

| Document                                                                          | Description                     |
|-----------------------------------------------------------------------------------|---------------------------------|
| [Architecture (arc42)](docs/arc42/arc42.md)                                       | Full architecture documentation |
| [ADRs](docs/adr/)                                                                 | Architecture Decision Records   |
| [Features – First Version](docs/features-first-version.md)                        | Technical TODO list for MVP     |
| [Release Notes](docs/releasenotes/RELEASENOTES.md)                                | Version history                 |
| [Coding Guidelines – Architect](docs/coding-guidelines/role-architect.md)         | Architectural conventions       |
| [Coding Guidelines – Backend](docs/coding-guidelines/role-backend-developer.md)   | Backend coding conventions      |
| [Coding Guidelines – Frontend](docs/coding-guidelines/role-frontend-developer.md) | Frontend coding conventions     |
| [Coding Guidelines – Reviewer](docs/coding-guidelines/role-reviewer.md)           | Code review conventions         |
| [Coding Guidelines – Test Engineer](docs/coding-guidelines/role-test-engineer.md) | Testing conventions             |

## Building & Testing

```bash
# Full build (includes tests and static analysis)
./gradlew build

# Tests only
./gradlew test
```

## License

[MIT](LICENSE)
