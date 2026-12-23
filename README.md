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

- Personal focus planning with projects, goals, stages, and a configurable planning rhythm.
- Login, sessions, profile, CSRF protection, rate limiting, and admin user management.
- Reduced `/health` page with overall status, build version, database status, starter status, and scheduled jobs overview (detailed logs and metrics live in Grafana Cloud).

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

## Slack system notifications

Set `SLACK_WEBHOOK_URL` (a Slack incoming webhook) to receive system events: application started/stopping with version, generated bootstrap
credentials, failed starters and failed scheduled jobs. It is optional; without it the application starts normally and sends nothing.

## Push notifications

Push notifications for the installed web app (iOS 16.4+) and desktop browsers need no configuration: the VAPID key pair is generated on first use
and stored in MongoDB, the private key encrypted with `APP_TOKEN_ENCRYPTION_KEY`. Keep that key stable: if the stored private key can no longer be
decrypted, push is unavailable. Users enable push per device under *Persönlicher Bereich → Benachrichtigungen*.

## Documentation

| Document                                                                          | Description                     |
|-----------------------------------------------------------------------------------|---------------------------------|
| [Architecture (arc42)](docs/arc42/arc42.md)                                       | Full architecture documentation |
| [Personal Dashboard Concept](docs/concepts/personal-dashboard/README.md)          | Personal dashboard concept      |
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
