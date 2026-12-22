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

- Personal focus planning with projects, goals, stages, planning rhythm, working hours, and personal iCal calendars/task lists.
- Login, sessions, profile, CSRF protection, rate limiting, and admin user management.
- Health and monitoring pages, including scheduler, MongoDB, and HTTP metrics.
- iCal feeds are fetched on demand for personal calendars and stage planning.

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
